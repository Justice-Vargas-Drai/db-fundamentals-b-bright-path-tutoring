package com.brightpath.dao;

import com.brightpath.db.Database;
import com.brightpath.model.TutoringSession;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Create, read, update and delete for tutoring sessions. Every statement is parameterised.
 * Changes run in a transaction on behalf of a staff member, so the database audit log records who made them.
 */
public final class SessionDao {

    private static final String COLUMNS = "session_id, tutor_id, subject_id, starts_at, ends_at, status, "
            + "max_students, rescheduled_from_id, booked_by";
    private static final String INSERT =
            "INSERT INTO session (tutor_id, subject_id, starts_at, ends_at, status, max_students, "
                    + "rescheduled_from_id, booked_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING session_id";
    private static final String SELECT_BY_ID = "SELECT " + COLUMNS + " FROM session WHERE session_id = ?";
    private static final String SELECT_BY_TUTOR =
            "SELECT " + COLUMNS + " FROM session WHERE tutor_id = ? ORDER BY starts_at";
    private static final String UPDATE =
            "UPDATE session SET tutor_id = ?, subject_id = ?, starts_at = ?, ends_at = ?, status = ?, "
                    + "max_students = ? WHERE session_id = ?";
    private static final String DELETE = "DELETE FROM session WHERE session_id = ?";

    /**
     * Books a session and returns it with its generated id.
     *
     * @throws BookingConflictException if the tutor already has a live session overlapping that time
     */
    public TutoringSession create(TutoringSession session, long staffId) {
        try {
            long id = Database.inTransaction(staffId, connection -> {
                try (PreparedStatement statement = connection.prepareStatement(INSERT)) {
                    statement.setLong(1, session.tutorId());
                    statement.setLong(2, session.subjectId());
                    statement.setObject(3, session.startsAt());
                    statement.setObject(4, session.endsAt());
                    statement.setString(5, session.status());
                    statement.setInt(6, session.maxStudents());
                    if (session.rescheduledFromId() == null) {
                        statement.setNull(7, Types.BIGINT);
                    } else {
                        statement.setLong(7, session.rescheduledFromId());
                    }
                    statement.setLong(8, session.bookedBy());
                    try (ResultSet row = statement.executeQuery()) {
                        if (!row.next()) {
                            throw new DataAccessException("Could not create session: the database returned no id");
                        }
                        return row.getLong(1);
                    }
                }
            });
            return new TutoringSession(id, session.tutorId(), session.subjectId(), session.startsAt(),
                    session.endsAt(), session.status(), session.maxStudents(),
                    session.rescheduledFromId(), session.bookedBy());
        } catch (SQLException e) {
            throw fail("create session", session, e);
        }
    }

    public Optional<TutoringSession> findById(long sessionId) {
        try (Connection connection = Database.open();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_ID)) {
            statement.setLong(1, sessionId);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? Optional.of(map(row)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw SqlErrors.translate("read session " + sessionId, e);
        }
    }

    public List<TutoringSession> findByTutor(long tutorId) {
        try (Connection connection = Database.open();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_TUTOR)) {
            statement.setLong(1, tutorId);
            try (ResultSet rows = statement.executeQuery()) {
                List<TutoringSession> sessions = new ArrayList<>();
                while (rows.next()) {
                    sessions.add(map(rows));
                }
                return sessions;
            }
        } catch (SQLException e) {
            throw SqlErrors.translate("list sessions of tutor " + tutorId, e);
        }
    }

    /**
     * Changes tutor, subject, time, status and capacity.
     *
     * @return true if a session was changed, false if no session has that id
     * @throws BookingConflictException if the new time clashes with another live session of the tutor
     */
    public boolean update(TutoringSession session, long staffId) {
        long id = Objects.requireNonNull(session.sessionId(), "A session must have an id to be updated");
        try {
            return Database.inTransaction(staffId, connection -> {
                try (PreparedStatement statement = connection.prepareStatement(UPDATE)) {
                    statement.setLong(1, session.tutorId());
                    statement.setLong(2, session.subjectId());
                    statement.setObject(3, session.startsAt());
                    statement.setObject(4, session.endsAt());
                    statement.setString(5, session.status());
                    statement.setInt(6, session.maxStudents());
                    statement.setLong(7, id);
                    return statement.executeUpdate() == 1;
                }
            });
        } catch (SQLException e) {
            throw fail("update session " + id, session, e);
        }
    }

    /** @return true if a session was deleted, false if no session has that id */
    public boolean delete(long sessionId, long staffId) {
        try {
            return Database.inTransaction(staffId, connection -> {
                try (PreparedStatement statement = connection.prepareStatement(DELETE)) {
                    statement.setLong(1, sessionId);
                    return statement.executeUpdate() == 1;
                }
            });
        } catch (SQLException e) {
            throw SqlErrors.translate("delete session " + sessionId, e);
        }
    }

    private static DataAccessException fail(String action, TutoringSession session, SQLException e) {
        if (SqlErrors.EXCLUSION_VIOLATION.equals(e.getSQLState())) {
            return new BookingConflictException(session.tutorId(), session.startsAt(), session.endsAt(), e);
        }
        return SqlErrors.translate(action, e);
    }

    private static TutoringSession map(ResultSet row) throws SQLException {
        return new TutoringSession(
                row.getLong("session_id"),
                row.getLong("tutor_id"),
                row.getLong("subject_id"),
                row.getObject("starts_at", OffsetDateTime.class),
                row.getObject("ends_at", OffsetDateTime.class),
                row.getString("status"),
                row.getInt("max_students"),
                row.getObject("rescheduled_from_id", Long.class),
                row.getLong("booked_by"));
    }
}
