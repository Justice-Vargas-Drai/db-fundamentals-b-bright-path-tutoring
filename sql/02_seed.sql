-- Bright Path Tutoring Centre: seed data, cleaned from data/*.csv. Run after 01_schema.sql.
-- Session ids are kept from sessions.csv so every row can be traced back to the export.
--
-- Deliberate differences from the raw export (see MODEL.md):
--   * Session 40 is NOT loaded (A5). It double-books Mr Adjei at 2025-02-25 13:00 with session 39,
--     which the schema refuses. Effect: Mr Adjei delivers one fewer session in February, and
--     Maths revenue is GHS 70 lower (Kojo Mensah's rate on 2025-02-25). Raised with the manager.
--   * Rates are a history (A9): every student's earliest known rate applies from 2025-01-01;
--     Kojo Mensah 60 -> 70 and Abena Osei 50 -> 60 from 2025-02-15, as in rate_changes.csv.
--   * A CSV status becomes a session status plus a participant attendance (A2, A17):
--       COMPLETED   -> session COMPLETED,   attendance ATTENDED
--       NO_SHOW     -> session COMPLETED,   attendance NO_SHOW
--       CANCELLED   -> session CANCELLED,   attendance empty
--       RESCHEDULED -> session RESCHEDULED, attendance empty
--   * Guardian emails are stored lower-case (A12); times are Accra time, which is GMT (A13).

BEGIN;

INSERT INTO staff (staff_id, full_name, role) VALUES
                                                  (1, 'Centre manager', 'MANAGER'),
                                                  (2, 'Data migration', 'SYSTEM');    -- the one-off import is recorded honestly as its own actor

SELECT set_config('app.staff_id', '2', true);  -- every audited row below is logged as the import

INSERT INTO guardian (guardian_id, full_name, phone, email) VALUES
                                                                (1, 'Mrs Frimpong', '0244555001', 'frimpong.g@example.com'),
                                                                (2, 'Mr Mensah',    '0201110002', 'mensah.g@example.com'),
                                                                (3, 'Mrs Osei',     '0209990003', 'osei.g@example.com'),
                                                                (4, 'Mr Tetteh',    '0559990004', lower('TETTEH.G@example.com')),  -- one guardian, two spellings in the CSV
                                                                (5, 'Mrs Iddrisu',  '0246660005', 'iddrisu.g@example.com'),
                                                                (6, 'Mr Agbeko',    '0277770006', 'agbeko.g@example.com'),
                                                                (7, 'Mrs Quaye',    '0244880007', 'quaye.g@example.com');

INSERT INTO student (student_id, guardian_id, full_name) VALUES
                                                             (1, 1, 'Adwoa Frimpong'),
                                                             (2, 2, 'Kojo Mensah'),
                                                             (3, 3, 'Abena Osei'),
                                                             (4, 4, 'Fiifi Tetteh'),
                                                             (5, 5, 'Maimuna Iddrisu'),
                                                             (6, 6, 'Selorm Agbeko'),
                                                             (7, 7, 'Esi Quaye');

INSERT INTO tutor (tutor_id, full_name) VALUES
                                            (1, 'Mr Adjei'), (2, 'Ms Bonsu'), (3, 'Mr Tetteh'), (4, 'Ms Owusu');

INSERT INTO subject (subject_id, name) VALUES
                                           (1, 'Maths'), (2, 'Science'), (3, 'English'), (4, 'French');

INSERT INTO tutor_subject (tutor_id, subject_id) VALUES
                                                     (1, 1), (1, 2),   -- Mr Adjei:  Maths, Science
                                                     (2, 3), (2, 4),   -- Ms Bonsu:  English, French
                                                     (3, 2), (3, 1),   -- Mr Tetteh: Science, Maths
                                                     (4, 4), (4, 3);   -- Ms Owusu:  French, English

INSERT INTO student_rate (student_id, hourly_rate_ghs, effective_from, set_by) VALUES
                                                                                   (1, 80, DATE '2025-01-01', 2),
                                                                                   (2, 60, DATE '2025-01-01', 2),
                                                                                   (3, 50, DATE '2025-01-01', 2),
                                                                                   (4, 60, DATE '2025-01-01', 2),
                                                                                   (5, 60, DATE '2025-01-01', 2),
                                                                                   (6, 80, DATE '2025-01-01', 2),
                                                                                   (7, 60, DATE '2025-01-01', 2),
                                                                                   (2, 70, DATE '2025-02-15', 1),   -- rate_changes.csv: Kojo Mensah, by the Centre manager
                                                                                   (3, 60, DATE '2025-02-15', 1);   -- rate_changes.csv: Abena Osei, by the Centre manager

-- The sessions export, one row per session, already reduced to what the model keeps.
CREATE TEMPORARY TABLE import_session (
    session_id          bigint,
    student_name        text,
    tutor_name          text,
    subject_name        text,
    starts_local        timestamp,
    csv_status          text,
    rescheduled_from_id bigint,
    progress_note       text
) ON COMMIT DROP;

INSERT INTO import_session VALUES
                               ( 1, 'Selorm Agbeko', 'Mr Adjei', 'Science', '2025-02-03 16:00', 'COMPLETED', NULL, NULL),
                               ( 2, 'Esi Quaye', 'Mr Tetteh', 'English', '2025-02-04 15:00', 'COMPLETED', NULL, 'Fractions now solid; start decimals next week.'),
                               ( 3, 'Kojo Mensah', 'Mr Adjei', 'Science', '2025-02-04 16:00', 'COMPLETED', NULL, NULL),
                               ( 4, 'Selorm Agbeko', 'Mr Tetteh', 'English', '2025-02-04 17:00', 'COMPLETED', NULL, 'Fractions now solid; start decimals next week.'),
                               ( 5, 'Selorm Agbeko', 'Ms Bonsu', 'Science', '2025-02-05 15:00', 'COMPLETED', NULL, 'Struggled with essay structure.'),
                               ( 6, 'Abena Osei', 'Ms Bonsu', 'English', '2025-02-05 16:00', 'COMPLETED', NULL, 'Struggled with essay structure.'),
                               ( 7, 'Maimuna Iddrisu', 'Ms Bonsu', 'French', '2025-02-05 17:00', 'COMPLETED', NULL, 'Struggled with essay structure.'),
                               ( 8, 'Esi Quaye', 'Mr Adjei', 'English', '2025-02-06 16:00', 'COMPLETED', NULL, 'Struggled with essay structure.'),
                               ( 9, 'Kojo Mensah', 'Ms Bonsu', 'French', '2025-02-06 17:00', 'COMPLETED', NULL, 'Needs more practice reading aloud.'),
                               (10, 'Adwoa Frimpong', 'Mr Adjei', 'Science', '2025-02-07 16:00', 'COMPLETED', NULL, NULL),
                               (11, 'Esi Quaye', 'Mr Adjei', 'Maths', '2025-02-07 17:00', 'COMPLETED', NULL, NULL),
                               (12, 'Abena Osei', 'Mr Tetteh', 'English', '2025-02-10 15:00', 'COMPLETED', NULL, 'Needs more practice reading aloud.'),
                               (13, 'Fiifi Tetteh', 'Mr Tetteh', 'French', '2025-02-11 15:00', 'COMPLETED', NULL, 'Needs more practice reading aloud.'),
                               (14, 'Abena Osei', 'Mr Tetteh', 'English', '2025-02-11 16:00', 'COMPLETED', NULL, 'Struggled with essay structure.'),
                               (15, 'Selorm Agbeko', 'Mr Tetteh', 'French', '2025-02-11 17:00', 'CANCELLED', NULL, NULL),
                               (16, 'Selorm Agbeko', 'Mr Tetteh', 'French', '2025-02-12 15:00', 'COMPLETED', NULL, 'Excellent progress, ahead of the class.'),
                               (17, 'Adwoa Frimpong', 'Ms Bonsu', 'Science', '2025-02-12 16:00', 'COMPLETED', NULL, 'Fractions now solid; start decimals next week.'),
                               (18, 'Fiifi Tetteh', 'Mr Tetteh', 'Science', '2025-02-12 17:00', 'COMPLETED', NULL, 'Fractions now solid; start decimals next week.'),
                               (19, 'Esi Quaye', 'Mr Adjei', 'French', '2025-02-14 15:00', 'COMPLETED', NULL, 'Struggled with essay structure.'),
                               (20, 'Maimuna Iddrisu', 'Mr Tetteh', 'Science', '2025-02-17 16:00', 'COMPLETED', NULL, 'Needs more practice reading aloud.'),
                               (21, 'Selorm Agbeko', 'Ms Bonsu', 'English', '2025-02-18 17:00', 'COMPLETED', NULL, NULL),
                               (22, 'Abena Osei', 'Mr Tetteh', 'English', '2025-02-19 15:00', 'COMPLETED', NULL, NULL),
                               (23, 'Abena Osei', 'Mr Adjei', 'French', '2025-02-19 17:00', 'NO_SHOW', NULL, NULL),
                               (24, 'Kojo Mensah', 'Mr Adjei', 'Maths', '2025-02-20 15:00', 'COMPLETED', NULL, 'Excellent progress, ahead of the class.'),
                               (25, 'Kojo Mensah', 'Ms Bonsu', 'Science', '2025-02-20 16:00', 'NO_SHOW', NULL, NULL),
                               (26, 'Fiifi Tetteh', 'Mr Adjei', 'English', '2025-02-21 16:00', 'COMPLETED', NULL, NULL),
                               (27, 'Abena Osei', 'Mr Adjei', 'Science', '2025-02-24 15:00', 'COMPLETED', NULL, 'Excellent progress, ahead of the class.'),
                               (28, 'Adwoa Frimpong', 'Mr Adjei', 'English', '2025-02-24 17:00', 'COMPLETED', NULL, 'Struggled with essay structure.'),
                               (29, 'Kojo Mensah', 'Mr Adjei', 'English', '2025-02-25 16:00', 'COMPLETED', NULL, 'Needs more practice reading aloud.'),
                               (30, 'Maimuna Iddrisu', 'Mr Tetteh', 'Maths', '2025-02-26 16:00', 'COMPLETED', NULL, NULL),
                               (31, 'Kojo Mensah', 'Mr Tetteh', 'Maths', '2025-02-27 15:00', 'COMPLETED', NULL, NULL),
                               (32, 'Abena Osei', 'Mr Adjei', 'French', '2025-02-27 17:00', 'COMPLETED', NULL, 'Excellent progress, ahead of the class.'),
                               (33, 'Selorm Agbeko', 'Ms Bonsu', 'English', '2025-02-04 14:00', 'NO_SHOW', NULL, NULL),
                               (34, 'Selorm Agbeko', 'Ms Bonsu', 'English', '2025-02-11 14:00', 'CANCELLED', NULL, NULL),
                               (35, 'Selorm Agbeko', 'Ms Bonsu', 'English', '2025-02-18 14:00', 'NO_SHOW', NULL, NULL),
                               (36, 'Abena Osei', 'Mr Tetteh', 'Science', '2025-02-12 18:00', 'RESCHEDULED', NULL, NULL),
                               (37, 'Abena Osei', 'Mr Tetteh', 'Science', '2025-02-13 18:00', 'RESCHEDULED', 36, NULL),
                               (38, 'Abena Osei', 'Mr Tetteh', 'Science', '2025-02-19 18:00', 'COMPLETED', 37, NULL),
                               (39, 'Adwoa Frimpong', 'Mr Adjei', 'Maths', '2025-02-25 13:00', 'COMPLETED', NULL, NULL),
                               -- 40 (Kojo Mensah, Mr Adjei, Maths, 2025-02-25 13:00) left out: double-books Mr Adjei with 39 (A5).
                               (41, 'Fiifi Tetteh', 'Ms Bonsu', 'French', '2025-02-26 14:00', 'COMPLETED', NULL, NULL);

INSERT INTO session (session_id, tutor_id, subject_id, starts_at, ends_at, status,
                     max_students, rescheduled_from_id, booked_by)
SELECT i.session_id,
       t.tutor_id,
       s.subject_id,
       i.starts_local AT TIME ZONE 'Africa/Accra',
       (i.starts_local + interval '60 minutes') AT TIME ZONE 'Africa/Accra',  -- every export row is 60 min
       CASE i.csv_status WHEN 'NO_SHOW' THEN 'COMPLETED' ELSE i.csv_status END,
       1,                                                                      -- all one-to-one today
       i.rescheduled_from_id,
       2
FROM import_session i
         JOIN tutor   t ON t.full_name = i.tutor_name
         JOIN subject s ON s.name      = i.subject_name
ORDER BY i.session_id;

INSERT INTO session_participant (session_id, student_id, attendance)
SELECT i.session_id,
       st.student_id,
       CASE i.csv_status WHEN 'COMPLETED' THEN 'ATTENDED'
                         WHEN 'NO_SHOW'   THEN 'NO_SHOW' END
FROM import_session i
         JOIN student st ON st.full_name = i.student_name;

INSERT INTO progress_note (session_id, student_id, body, written_at)
SELECT i.session_id,
       st.student_id,
       i.progress_note,
       (i.starts_local + interval '60 minutes') AT TIME ZONE 'Africa/Accra'  -- written after the session
FROM import_session i
         JOIN student st ON st.full_name = i.student_name
WHERE i.progress_note IS NOT NULL;

-- Explicit ids were used above, so move each id generator past the highest id.
SELECT setval(pg_get_serial_sequence('staff',    'staff_id'),    (SELECT max(staff_id)    FROM staff));
SELECT setval(pg_get_serial_sequence('guardian', 'guardian_id'), (SELECT max(guardian_id) FROM guardian));
SELECT setval(pg_get_serial_sequence('student',  'student_id'),  (SELECT max(student_id)  FROM student));
SELECT setval(pg_get_serial_sequence('tutor',    'tutor_id'),    (SELECT max(tutor_id)    FROM tutor));
SELECT setval(pg_get_serial_sequence('subject',  'subject_id'),  (SELECT max(subject_id)  FROM subject));
SELECT setval(pg_get_serial_sequence('session',  'session_id'),  (SELECT max(session_id)  FROM session));

COMMIT;
