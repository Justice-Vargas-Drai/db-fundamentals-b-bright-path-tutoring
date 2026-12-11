-- Bright Path Tutoring Centre: proof that the database itself enforces the rules.
-- Run after 01_schema.sql and 02_seed.sql. Every test runs inside a transaction that is rolled back,
-- so the seed data is left unchanged. Each test prints PASS, or stops the script with FAIL.

BEGIN;
SELECT set_config('app.staff_id', '1', true);  -- the Centre manager is "working" for these tests

-- T1. The double booking from the raw data (session 40) is refused.
DO $$
BEGIN
    INSERT INTO session (tutor_id, subject_id, starts_at, ends_at, booked_by)
    VALUES (1, 1, '2025-02-25 13:00+00', '2025-02-25 14:00+00', 1);
    RAISE EXCEPTION 'FAIL T1: Mr Adjei was double-booked at 2025-02-25 13:00';
EXCEPTION WHEN exclusion_violation THEN
    RAISE NOTICE 'PASS T1: exact same slot refused';
END $$;

-- T2. A partial overlap is refused too (13:30 starts inside 13:00-14:00).
DO $$
BEGIN
    INSERT INTO session (tutor_id, subject_id, starts_at, ends_at, booked_by)
    VALUES (1, 1, '2025-02-25 13:30+00', '2025-02-25 14:30+00', 1);
    RAISE EXCEPTION 'FAIL T2: overlapping session accepted';
EXCEPTION WHEN exclusion_violation THEN
    RAISE NOTICE 'PASS T2: overlapping slot refused';
END $$;

-- T3. Back-to-back sessions are allowed (14:00 starts exactly when 13:00-14:00 ends).
DO $$
BEGIN
    INSERT INTO session (tutor_id, subject_id, starts_at, ends_at, booked_by)
    VALUES (1, 1, '2025-02-25 14:00+00', '2025-02-25 15:00+00', 1);
    RAISE NOTICE 'PASS T3: back-to-back session accepted';
END $$;

-- T4. A cancelled or rescheduled session frees the slot: Abena's original 2025-02-12 18:00 slot
--     (session 36, RESCHEDULED) can be booked again for Mr Tetteh.
DO $$
BEGIN
    INSERT INTO session (tutor_id, subject_id, starts_at, ends_at, booked_by)
    VALUES (3, 2, '2025-02-12 18:00+00', '2025-02-12 19:00+00', 1);
    RAISE NOTICE 'PASS T4: slot of a rescheduled session is free again';
END $$;

-- T5. A second student cannot be added to a one-to-one session (the side door, A15).
DO $$
BEGIN
    INSERT INTO session_participant (session_id, student_id) VALUES (39, 2);
    RAISE EXCEPTION 'FAIL T5: second student added to one-to-one session 39';
EXCEPTION WHEN check_violation THEN
    RAISE NOTICE 'PASS T5: second student in a one-to-one session refused';
END $$;

-- T6. A one-to-one session cannot be reopened over a clash: un-cancelling must still respect guard 1.
DO $$
BEGIN
    INSERT INTO session (tutor_id, subject_id, starts_at, ends_at, status, booked_by)
    VALUES (1, 1, '2025-02-25 13:00+00', '2025-02-25 14:00+00', 'CANCELLED', 1);  -- allowed: cancelled
    UPDATE session SET status = 'SCHEDULED'
    WHERE tutor_id = 1 AND starts_at = '2025-02-25 13:00+00' AND status = 'CANCELLED';
    RAISE EXCEPTION 'FAIL T6: cancelled clash was reopened';
EXCEPTION WHEN exclusion_violation THEN
    RAISE NOTICE 'PASS T6: reopening a clashing cancelled session refused';
END $$;

-- T7. A group session takes several students, but not more than its capacity.
DO $$
DECLARE
    v_session bigint;
BEGIN
    INSERT INTO session (tutor_id, subject_id, starts_at, ends_at, max_students, booked_by)
    VALUES (4, 4, '2025-03-03 15:00+00', '2025-03-03 16:00+00', 2, 1)
    RETURNING session_id INTO v_session;
    INSERT INTO session_participant (session_id, student_id) VALUES (v_session, 1), (v_session, 2);
    BEGIN
        INSERT INTO session_participant (session_id, student_id) VALUES (v_session, 3);
        RAISE EXCEPTION 'FAIL T7: third student added to a group of two';
    EXCEPTION WHEN check_violation THEN
        RAISE NOTICE 'PASS T7: group of two takes two students, refuses a third';
    END;
END $$;

-- T8. Capacity cannot be lowered below the students already booked.
DO $$
BEGIN
    UPDATE session SET max_students = 1
    WHERE tutor_id = 4 AND starts_at = '2025-03-03 15:00+00';
    RAISE EXCEPTION 'FAIL T8: capacity dropped below booked students';
EXCEPTION WHEN check_violation THEN
    RAISE NOTICE 'PASS T8: capacity cannot drop below booked students';
END $$;

-- T9. Every change is audited with who made it.
DO $$
DECLARE
    v_before bigint;
    v_after  bigint;
BEGIN
    SELECT count(*) INTO v_before FROM audit_log;
    UPDATE student_rate SET hourly_rate_ghs = 75
    WHERE student_id = 2 AND effective_from = '2025-02-15';
    SELECT count(*) INTO v_after FROM audit_log WHERE changed_by = 1 AND table_name = 'student_rate';
    IF v_after < 1 OR (SELECT count(*) FROM audit_log) <> v_before + 1 THEN
        RAISE EXCEPTION 'FAIL T9: rate change not audited';
    END IF;
    RAISE NOTICE 'PASS T9: rate change audited with the staff member';
END $$;

-- T10. A change with no staff member set is refused.
DO $$
BEGIN
    PERFORM set_config('app.staff_id', '', true);
    UPDATE session SET status = 'CANCELLED' WHERE session_id = 31;
    RAISE EXCEPTION 'FAIL T10: anonymous change accepted';
EXCEPTION WHEN insufficient_privilege THEN
    RAISE NOTICE 'PASS T10: change without a staff member refused';
END $$;

ROLLBACK;
