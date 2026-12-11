-- Bright Path Tutoring Centre: answers to BUSINESS_QUESTIONS.md. Run after 01_schema.sql and 02_seed.sql.
-- "Today" is 2025-02-28, so "last month" is February 2025. Times are Accra time (GMT), so the
-- month runs from 2025-02-01 00:00+00 (inclusive) to 2025-03-01 00:00+00 (exclusive).
-- "Delivered" and "billed" mean the session was COMPLETED and the student ATTENDED (MODEL.md A17).




-- 1. **How many sessions did each tutor deliver last month?** Completed sessions per tutor in
--    February. Include tutors who delivered none.

-- Q1. Sessions each tutor delivered in February, including tutors who delivered none.
-- Note: LEFT JOIN from tutor keeps every tutor; the February filter sits inside the joined subquery,
--       because a WHERE on the session columns would turn it back into an inner join and drop Ms Owusu.
SELECT t.full_name                    AS tutor,
       count(d.session_id)            AS sessions_delivered
FROM tutor t
         LEFT JOIN (
    SELECT DISTINCT s.session_id, s.tutor_id          -- DISTINCT: a group session counts once, however many attend
    FROM session s
             JOIN session_participant p ON p.session_id = s.session_id
    WHERE s.status = 'COMPLETED'
      AND p.attendance = 'ATTENDED'
      AND s.starts_at >= TIMESTAMPTZ '2025-02-01 00:00+00'
      AND s.starts_at <  TIMESTAMPTZ '2025-03-01 00:00+00'
) d ON d.tutor_id = t.tutor_id
GROUP BY t.tutor_id, t.full_name
ORDER BY sessions_delivered DESC, tutor;





-- 2. **Which subjects bring in the most revenue?** Revenue by subject for completed sessions in
--    February, charged at the rate that applied on the day of each session.

-- Q2. Revenue by subject in February, each session charged at the rate in force on its day.
-- Note: for each attended session, LATERAL picks the student's latest rate that started on or before
--       the session date; revenue = rate x hours, and every subject is listed even with no revenue.
SELECT sub.name                                       AS subject,
       coalesce(sum(r.hourly_rate_ghs
                        * extract(epoch FROM s.ends_at - s.starts_at) / 3600), 0)::numeric(10, 2)
                                                      AS revenue_ghs
FROM subject sub
         LEFT JOIN session s
                   ON s.subject_id = sub.subject_id
                       AND s.status = 'COMPLETED'
                       AND s.starts_at >= TIMESTAMPTZ '2025-02-01 00:00+00'
      AND s.starts_at <  TIMESTAMPTZ '2025-03-01 00:00+00'
LEFT JOIN session_participant p
ON p.session_id = s.session_id
    AND p.attendance = 'ATTENDED'
    LEFT JOIN LATERAL (
    SELECT sr.hourly_rate_ghs
    FROM student_rate sr
    WHERE sr.student_id = p.student_id
    AND sr.effective_from <= (s.starts_at AT TIME ZONE 'Africa/Accra')::date
    ORDER BY sr.effective_from DESC
    LIMIT 1
    ) r ON true
GROUP BY sub.subject_id, sub.name
ORDER BY revenue_ghs DESC, subject;




-- 3. **Which students are slipping on attendance?** Students with two or more sessions in
--    February that were cancelled or missed (no-show).

-- Q3. Students slipping on attendance: two or more February sessions cancelled or missed.
-- Note: counts a session against a student when the session was CANCELLED, or the student was a
--       NO_SHOW or withdrew (CANCELLED); RESCHEDULED sessions are excluded because they were delivered later (A7).
SELECT st.full_name                                   AS student,
       count(*) FILTER (WHERE s.status = 'CANCELLED' OR p.attendance = 'CANCELLED') AS cancelled,
    count(*) FILTER (WHERE p.attendance = 'NO_SHOW')                            AS no_shows,
    count(*)                                       AS cancelled_or_missed
FROM student st
         JOIN session_participant p ON p.student_id = st.student_id
         JOIN session s             ON s.session_id = p.session_id
WHERE s.starts_at >= TIMESTAMPTZ '2025-02-01 00:00+00'
  AND s.starts_at <  TIMESTAMPTZ '2025-03-01 00:00+00'
  AND (s.status = 'CANCELLED' OR p.attendance IN ('NO_SHOW', 'CANCELLED'))
GROUP BY st.student_id, st.full_name
HAVING count(*) >= 2
ORDER BY cancelled_or_missed DESC, student;




-- 4. **A session's full history, for a disputed bill.** For Abena Osei's Science session that
--    finally took place on 2025-02-19, every time it was rescheduled, and the rate she was
--    charged.

-- Q4. Full history of Abena Osei's Science session that took place on 2025-02-19, for a disputed bill.
-- Note: a recursive query starts at the delivered session and follows rescheduled_from_id back to the
--       original booking; the rate shown is the one in force on the day the session was finally delivered.
WITH RECURSIVE chain AS (
        SELECT s.session_id, s.tutor_id, s.starts_at, s.status, s.rescheduled_from_id, 0 AS steps_back
    FROM session s
             JOIN session_participant p ON p.session_id = s.session_id
             JOIN student st            ON st.student_id = p.student_id
             JOIN subject sub           ON sub.subject_id = s.subject_id
    WHERE st.full_name = 'Abena Osei'
      AND sub.name = 'Science'
      AND s.status = 'COMPLETED'
      AND (s.starts_at AT TIME ZONE 'Africa/Accra')::date = DATE '2025-02-19'
UNION ALL
    SELECT earlier.session_id, earlier.tutor_id, earlier.starts_at, earlier.status,
           earlier.rescheduled_from_id, chain.steps_back + 1
FROM session earlier
         JOIN chain ON chain.rescheduled_from_id = earlier.session_id
    )
SELECT c.session_id,
       c.starts_at AT TIME ZONE 'Africa/Accra'        AS scheduled_for,
       c.status,
       c.rescheduled_from_id                          AS replaces_session,
       t.full_name                                    AS tutor,
       CASE WHEN c.status = 'COMPLETED' THEN r.hourly_rate_ghs END AS rate_charged_ghs
FROM chain c
         JOIN tutor t ON t.tutor_id = c.tutor_id
         LEFT JOIN LATERAL (
    SELECT sr.hourly_rate_ghs
    FROM student_rate sr
             JOIN student st ON st.student_id = sr.student_id
    WHERE st.full_name = 'Abena Osei'
      AND sr.effective_from <= (c.starts_at AT TIME ZONE 'Africa/Accra')::date
ORDER BY sr.effective_from DESC
    LIMIT 1
    ) r ON true
ORDER BY c.steps_back DESC;    -- original booking first, delivered session last




-- 5. **What was a student's rate on a given date?** For example, Kojo Mensah on 2025-02-10.

-- Q5. A student's rate on a given date: Kojo Mensah on 2025-02-10.
-- Note: the rate in force is the latest one whose effective_from is on or before the date asked about;
--       the Java layer runs the same query with the student and date as parameters.
SELECT st.full_name, sr.hourly_rate_ghs, sr.effective_from
FROM student st
         JOIN student_rate sr ON sr.student_id = st.student_id
WHERE st.full_name = 'Kojo Mensah'
  AND sr.effective_from <= DATE '2025-02-10'
ORDER BY sr.effective_from DESC
    LIMIT 1;
