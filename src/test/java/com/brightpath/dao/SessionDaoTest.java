package com.brightpath.dao;

import com.brightpath.db.Database;
import com.brightpath.model.TutoringSession;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs against the seeded database (sql/01_schema.sql, sql/02_seed.sql); removes everything it creates. */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class SessionDaoTest {

    private static final long CENTRE_MANAGER = 1;
    private static final long MR_ADJEI = 1;    // booked 2025-02-25 13:00-14:00 (session 39)
    private static final long MS_OWUSU = 4;    // no sessions in the seed data
    private static final long MATHS = 1;
    private static final long FRENCH = 4;

    private final SessionDao sessions = new SessionDao();

    @Test
    void createsReadsUpdatesAndDeletesSession() {
        TutoringSession booked = sessions.create(owusuFrench("2025-03-10T15:00:00Z", "2025-03-10T16:00:00Z"),
                CENTRE_MANAGER);
        try {
            assertNotNull(booked.sessionId());
            assertEquals(booked.startsAt().toInstant(),
                    sessions.findById(booked.sessionId()).orElseThrow().startsAt().toInstant());

            TutoringSession moved = withTimes(booked, "2025-03-10T16:00:00Z", "2025-03-10T17:00:00Z");
            assertTrue(sessions.update(moved, CENTRE_MANAGER));
            assertEquals(moved.startsAt().toInstant(),
                    sessions.findById(booked.sessionId()).orElseThrow().startsAt().toInstant());

            assertTrue(sessions.findByTutor(MS_OWUSU).stream()
                    .anyMatch(s -> s.sessionId().equals(booked.sessionId())));
        } finally {
            assertTrue(sessions.delete(booked.sessionId(), CENTRE_MANAGER));
        }
        assertTrue(sessions.findById(booked.sessionId()).isEmpty());
    }

    @Test
    void refusesDoubleBookingOfTutor() {
        TutoringSession clash = new TutoringSession(null, MR_ADJEI, MATHS,
                OffsetDateTime.parse("2025-02-25T13:30:00Z"), OffsetDateTime.parse("2025-02-25T14:30:00Z"),
                "SCHEDULED", 1, null, CENTRE_MANAGER);

        BookingConflictException e = assertThrows(BookingConflictException.class,
                () -> sessions.create(clash, CENTRE_MANAGER));

        assertEquals("Tutor 1 is already booked between 2025-02-25T13:30Z and 2025-02-25T14:30Z", e.getMessage());
    }

    @Test
    void refusesMovingSessionOntoAnotherBooking() {
        TutoringSession first = sessions.create(owusuFrench("2025-03-11T15:00:00Z", "2025-03-11T16:00:00Z"),
                CENTRE_MANAGER);
        TutoringSession second = sessions.create(owusuFrench("2025-03-11T16:00:00Z", "2025-03-11T17:00:00Z"),
                CENTRE_MANAGER);
        try {
            TutoringSession overlapping = withTimes(second, "2025-03-11T15:30:00Z", "2025-03-11T16:30:00Z");

            BookingConflictException e = assertThrows(BookingConflictException.class,
                    () -> sessions.update(overlapping, CENTRE_MANAGER));

            assertEquals("Tutor 4 is already booked between 2025-03-11T15:30Z and 2025-03-11T16:30Z", e.getMessage());
        } finally {
            sessions.delete(second.sessionId(), CENTRE_MANAGER);
            sessions.delete(first.sessionId(), CENTRE_MANAGER);
        }
    }

    @Test
    void recordsWhoMadeEachChange() throws SQLException {
        TutoringSession booked = sessions.create(owusuFrench("2025-03-12T15:00:00Z", "2025-03-12T16:00:00Z"),
                CENTRE_MANAGER);
        try {
            assertEquals(CENTRE_MANAGER, lastChangedBy(booked.sessionId(), "INSERT"));
        } finally {
            sessions.delete(booked.sessionId(), CENTRE_MANAGER);
        }
        assertEquals(CENTRE_MANAGER, lastChangedBy(booked.sessionId(), "DELETE"));
    }

    @Test
    void reportsMissingSessionWithoutError() {
        assertTrue(sessions.findById(Long.MAX_VALUE).isEmpty());
        assertFalse(sessions.delete(Long.MAX_VALUE, CENTRE_MANAGER));
    }

    private static TutoringSession owusuFrench(String startsAt, String endsAt) {
        return new TutoringSession(null, MS_OWUSU, FRENCH, OffsetDateTime.parse(startsAt),
                OffsetDateTime.parse(endsAt), "SCHEDULED", 1, null, CENTRE_MANAGER);
    }

    private static TutoringSession withTimes(TutoringSession session, String startsAt, String endsAt) {
        return new TutoringSession(session.sessionId(), session.tutorId(), session.subjectId(),
                OffsetDateTime.parse(startsAt), OffsetDateTime.parse(endsAt), session.status(),
                session.maxStudents(), session.rescheduledFromId(), session.bookedBy());
    }

    private static long lastChangedBy(long sessionId, String action) throws SQLException {
        String sql = "SELECT changed_by FROM audit_log WHERE table_name = 'session' AND action = ? "
                + "AND row_key ->> 'session_id' = ? ORDER BY audit_id DESC LIMIT 1";
        try (Connection connection = Database.open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, action);
            statement.setString(2, Long.toString(sessionId));
            try (ResultSet row = statement.executeQuery()) {
                assertTrue(row.next(), "no audit entry for " + action + " of session " + sessionId);
                return row.getLong(1);
            }
        }
    }
}
