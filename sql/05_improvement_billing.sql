-- Bright Path Tutoring Centre: improvement beyond the brief. Run after 01_schema.sql and 02_seed.sql.
--
-- The centre bills families, but nothing in the brief produces a bill, and disputed bills are the
-- manager's sharpest pain. These two views give one shared definition of "what a family owes":
--   session_charge            one line per billable attendance, priced at the rate in force on the day
--   family_monthly_statement  one row per guardian per month: what to invoice
-- Revenue reports and invoices read the same view, so they can never disagree.

DROP VIEW IF EXISTS family_monthly_statement;  -- depends on session_charge, so it goes first
DROP VIEW IF EXISTS session_charge;

-- Billable means: the session was COMPLETED and the student ATTENDED (MODEL.md A17).
-- LEFT JOIN on the rate, so a student with no rate on file shows up with an empty amount
-- instead of silently disappearing from the bill.
CREATE VIEW session_charge AS
SELECT s.session_id,
       p.student_id,
       st.guardian_id,
       s.subject_id,
       s.tutor_id,
       (s.starts_at AT TIME ZONE 'Africa/Accra')::date                         AS session_date,
       r.hourly_rate_ghs,
       round(r.hourly_rate_ghs * extract(epoch FROM s.ends_at - s.starts_at) / 3600, 2) AS amount_ghs
FROM session s
JOIN session_participant p ON p.session_id = s.session_id
                          AND p.attendance = 'ATTENDED'
JOIN student st            ON st.student_id = p.student_id
LEFT JOIN LATERAL (
    SELECT sr.hourly_rate_ghs
    FROM student_rate sr
    WHERE sr.student_id = p.student_id
      AND sr.effective_from <= (s.starts_at AT TIME ZONE 'Africa/Accra')::date
    ORDER BY sr.effective_from DESC
    LIMIT 1
) r ON true
WHERE s.status = 'COMPLETED';

CREATE VIEW family_monthly_statement AS
SELECT g.guardian_id,
       g.full_name                                             AS guardian,
       g.email,
       date_trunc('month', c.session_date)::date               AS month,
       count(*)                                                AS sessions_billed,
       count(*) FILTER (WHERE c.amount_ghs IS NULL)            AS sessions_missing_rate,
       coalesce(sum(c.amount_ghs), 0)::numeric(10, 2)          AS total_ghs
FROM guardian g
JOIN session_charge c ON c.guardian_id = g.guardian_id
GROUP BY g.guardian_id, g.full_name, g.email, date_trunc('month', c.session_date);

-- Example 1: every family's February invoice total.
SELECT guardian, email, sessions_billed, sessions_missing_rate, total_ghs
FROM family_monthly_statement
WHERE month = DATE '2025-02-01'
ORDER BY total_ghs DESC, guardian;

-- Example 2: the line items behind one invoice, for a parent who disputes it (Mrs Osei, February).
SELECT c.session_date, st.full_name AS student, sub.name AS subject, t.full_name AS tutor,
       c.hourly_rate_ghs, c.amount_ghs
FROM session_charge c
JOIN student st  ON st.student_id = c.student_id
JOIN subject sub ON sub.subject_id = c.subject_id
JOIN tutor t     ON t.tutor_id = c.tutor_id
JOIN guardian g  ON g.guardian_id = c.guardian_id
WHERE g.email = 'osei.g@example.com'
  AND c.session_date >= DATE '2025-02-01'
  AND c.session_date <  DATE '2025-03-01'
ORDER BY c.session_date;
