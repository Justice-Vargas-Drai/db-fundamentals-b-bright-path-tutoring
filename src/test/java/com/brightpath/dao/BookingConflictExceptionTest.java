package com.brightpath.dao;

import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class BookingConflictExceptionTest {

    @Test
    void namesTheTutorAndTheClashingTime() {
        SQLException cause = new SQLException("conflicting key value violates exclusion constraint", "23P01");

        BookingConflictException e = new BookingConflictException(1,
                OffsetDateTime.parse("2025-02-25T13:00:00Z"), OffsetDateTime.parse("2025-02-25T14:00:00Z"), cause);

        assertEquals("Tutor 1 is already booked between 2025-02-25T13:00Z and 2025-02-25T14:00Z", e.getMessage());
        assertSame(cause, e.getCause());
    }
}
