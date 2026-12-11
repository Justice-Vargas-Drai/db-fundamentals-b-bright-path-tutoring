package com.brightpath.model;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TutoringSessionTest {

    private static final OffsetDateTime ONE_PM = OffsetDateTime.parse("2025-02-25T13:00:00Z");
    private static final OffsetDateTime TWO_PM = OffsetDateTime.parse("2025-02-25T14:00:00Z");

    @Test
    void acceptsSessionThatEndsAfterItStarts() {
        TutoringSession session = new TutoringSession(null, 1, 1, ONE_PM, TWO_PM, "SCHEDULED", 1, null, 1);

        assertEquals(ONE_PM, session.startsAt());
        assertEquals(TWO_PM, session.endsAt());
    }

    @Test
    void refusesSessionThatEndsBeforeItStarts() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> new TutoringSession(null, 1, 1, TWO_PM, ONE_PM, "SCHEDULED", 1, null, 1));

        assertEquals("A session must end after it starts", e.getMessage());
    }

    @Test
    void refusesSessionWithNoLength() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> new TutoringSession(null, 1, 1, ONE_PM, ONE_PM, "SCHEDULED", 1, null, 1));

        assertEquals("A session must end after it starts", e.getMessage());
    }

    @Test
    void refusesMissingStatus() {
        NullPointerException e = assertThrows(NullPointerException.class,
                () -> new TutoringSession(null, 1, 1, ONE_PM, TWO_PM, null, 1, null, 1));

        assertEquals("status", e.getMessage());
    }
}
