package com.brightpath.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StudentTest {

    @Test
    void keepsItsValues() {
        Student student = new Student(7L, 3L, "Esi Quaye");

        assertEquals(7L, student.studentId().longValue());
        assertEquals(3L, student.guardianId());
        assertEquals("Esi Quaye", student.fullName());
    }

    @Test
    void refusesBlankName() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> new Student(null, 1L, "   "));

        assertEquals("A student needs a name", e.getMessage());
    }

    @Test
    void refusesMissingName() {
        NullPointerException e = assertThrows(NullPointerException.class,
                () -> new Student(null, 1L, null));

        assertEquals("fullName", e.getMessage());
    }
}
