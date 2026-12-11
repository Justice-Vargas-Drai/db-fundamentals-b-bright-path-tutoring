package com.brightpath.model;

import java.time.OffsetDateTime;
import java.util.Objects;

/** One booked slot with a tutor. {@code sessionId} is null until the database has assigned one. */
public record TutoringSession(
        Long sessionId,
        long tutorId,
        long subjectId,
        OffsetDateTime startsAt,
        OffsetDateTime endsAt,
        String status,
        int maxStudents,
        Long rescheduledFromId,
        long bookedBy) {

    public TutoringSession {
        Objects.requireNonNull(startsAt, "startsAt");
        Objects.requireNonNull(endsAt, "endsAt");
        Objects.requireNonNull(status, "status");
        if (!endsAt.isAfter(startsAt)) {
            throw new IllegalArgumentException("A session must end after it starts");
        }
    }
}
