package com.brightpath.dao;

import java.sql.SQLException;
import java.time.OffsetDateTime;

/** The database refused a booking because the tutor already has a live session overlapping that time. */
public class BookingConflictException extends DataAccessException {

    private static final long serialVersionUID = 1L;

    public BookingConflictException(long tutorId, OffsetDateTime startsAt, OffsetDateTime endsAt, SQLException cause) {
        super("Tutor " + tutorId + " is already booked between " + startsAt + " and " + endsAt, cause);
    }
}
