package com.brightpath.demo;

import com.brightpath.dao.BookingConflictException;
import com.brightpath.dao.DataAccessException;
import com.brightpath.dao.SessionDao;
import com.brightpath.dao.StudentDao;
import com.brightpath.model.Student;
import com.brightpath.model.TutoringSession;

import java.time.OffsetDateTime;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Runs every operation of both DAOs against the database, then cleans up after itself.
 * The console lines are the demo's report to the person running it; failures are logged with their stack trace.
 */
public final class Demo {

    private static final Logger LOG = Logger.getLogger(Demo.class.getName());

    // Fixed ids from sql/02_seed.sql. The demo runs against that seed data and leaves it unchanged.
    private static final long CENTRE_MANAGER = 1;      // staff
    private static final long GUARDIAN_FRIMPONG = 1;   // guardian
    private static final long MR_ADJEI = 1;            // tutor, already booked 2025-02-25 13:00 (session 39)
    private static final long MS_OWUSU = 4;            // tutor with no sessions
    private static final long MATHS = 1;               // subject
    private static final long FRENCH = 4;              // subject

    private Demo() {
    }

    public static void main(String[] args) {
        try {
            studentDemo();
            sessionDemo();
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, "Demo stopped: " + e.getMessage(), e);
            System.exit(1);
        }
    }

    private static void studentDemo() {
        StudentDao students = new StudentDao();
        System.out.println("== Students: create, read, update, list, delete ==");

        Student created = students.create(new Student(null, GUARDIAN_FRIMPONG, "Demo Student"));
        System.out.println("Created:  " + created);

        System.out.println("Read:     " + students.findById(created.studentId()).orElseThrow());

        students.update(new Student(created.studentId(), created.guardianId(), "Demo Student Renamed"));
        System.out.println("Updated:  " + students.findById(created.studentId()).orElseThrow());

        System.out.println("Listed:   " + students.findAll().size() + " students in total");

        System.out.println("Deleted:  " + students.delete(created.studentId()));
        System.out.println("Gone:     " + students.findById(created.studentId()).isEmpty());

        try {
            students.delete(1);
            System.out.println("UNEXPECTED: a student with sessions was deleted");
        } catch (DataAccessException e) {
            System.out.println("Refused (student 1 has sessions): " + e.getMessage());
        }
    }

    private static void sessionDemo() {
        SessionDao sessions = new SessionDao();
        System.out.println("\n== Sessions: create, read, update, list, delete ==");

        TutoringSession booked = sessions.create(new TutoringSession(null, MS_OWUSU, FRENCH,
                OffsetDateTime.parse("2025-03-10T15:00:00Z"), OffsetDateTime.parse("2025-03-10T16:00:00Z"),
                "SCHEDULED", 1, null, CENTRE_MANAGER), CENTRE_MANAGER);
        System.out.println("Created:  " + booked);

        System.out.println("Read:     " + sessions.findById(booked.sessionId()).orElseThrow());

        TutoringSession moved = new TutoringSession(booked.sessionId(), booked.tutorId(), booked.subjectId(),
                OffsetDateTime.parse("2025-03-10T16:00:00Z"), OffsetDateTime.parse("2025-03-10T17:00:00Z"),
                booked.status(), booked.maxStudents(), booked.rescheduledFromId(), booked.bookedBy());
        sessions.update(moved, CENTRE_MANAGER);
        System.out.println("Updated:  " + sessions.findById(booked.sessionId()).orElseThrow().startsAt());

        System.out.println("Listed:   Ms Owusu has " + sessions.findByTutor(MS_OWUSU).size() + " session(s)");

        // The rule the business fears most: Mr Adjei is already booked 2025-02-25 13:00-14:00 (session 39).
        try {
            sessions.create(new TutoringSession(null, MR_ADJEI, MATHS,
                    OffsetDateTime.parse("2025-02-25T13:00:00Z"), OffsetDateTime.parse("2025-02-25T14:00:00Z"),
                    "SCHEDULED", 1, null, CENTRE_MANAGER), CENTRE_MANAGER);
            System.out.println("UNEXPECTED: a double booking was accepted");
        } catch (BookingConflictException e) {
            System.out.println("Refused double booking: " + e.getMessage());
        }

        System.out.println("Deleted:  " + sessions.delete(booked.sessionId(), CENTRE_MANAGER));
        System.out.println("Gone:     " + sessions.findById(booked.sessionId()).isEmpty());
    }
}
