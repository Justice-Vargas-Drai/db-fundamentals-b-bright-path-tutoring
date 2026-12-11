package com.brightpath.model;

import java.util.Objects;

/** A learner. {@code studentId} is null until the database has assigned one. */
public record Student(Long studentId, long guardianId, String fullName) {

    public Student {
        Objects.requireNonNull(fullName, "fullName");
        if (fullName.isBlank()) {
            throw new IllegalArgumentException("A student needs a name");
        }
    }
}
