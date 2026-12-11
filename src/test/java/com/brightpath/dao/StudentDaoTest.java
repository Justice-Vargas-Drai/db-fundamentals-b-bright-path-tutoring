package com.brightpath.dao;

import com.brightpath.model.Student;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs against the seeded database (sql/01_schema.sql, sql/02_seed.sql); removes everything it creates. */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = ".+")
class StudentDaoTest {

    private static final long GUARDIAN_FRIMPONG = 1;
    private static final long ADWOA_FRIMPONG = 1;   // has sessions in the seed data

    private final StudentDao students = new StudentDao();

    @Test
    void createsReadsUpdatesAndDeletesStudent() {
        Student created = students.create(new Student(null, GUARDIAN_FRIMPONG, "Test Student"));
        try {
            assertNotNull(created.studentId());
            assertEquals(created, students.findById(created.studentId()).orElseThrow());

            Student renamed = new Student(created.studentId(), GUARDIAN_FRIMPONG, "Test Student Renamed");
            assertTrue(students.update(renamed));
            assertEquals("Test Student Renamed", students.findById(created.studentId()).orElseThrow().fullName());

            assertTrue(students.findAll().contains(renamed));
        } finally {
            assertTrue(students.delete(created.studentId()));
        }
        assertTrue(students.findById(created.studentId()).isEmpty());
    }

    @Test
    void reportsMissingStudentWithoutError() {
        assertTrue(students.findById(Long.MAX_VALUE).isEmpty());
        assertFalse(students.update(new Student(Long.MAX_VALUE, GUARDIAN_FRIMPONG, "Nobody")));
        assertFalse(students.delete(Long.MAX_VALUE));
    }

    @Test
    void refusesToDeleteStudentWithSessionHistory() {
        DataAccessException e = assertThrows(DataAccessException.class, () -> students.delete(ADWOA_FRIMPONG));

        assertEquals("Could not delete student " + ADWOA_FRIMPONG + ": it refers to a record that does not exist, "
                + "or other records still depend on it", e.getMessage());
        assertTrue(students.findById(ADWOA_FRIMPONG).isPresent());
    }

    @Test
    void refusesStudentWithUnknownGuardian() {
        DataAccessException e = assertThrows(DataAccessException.class,
                () -> students.create(new Student(null, Long.MAX_VALUE, "Orphan Student")));

        assertEquals("Could not create student: it refers to a record that does not exist, "
                + "or other records still depend on it", e.getMessage());
    }
}
