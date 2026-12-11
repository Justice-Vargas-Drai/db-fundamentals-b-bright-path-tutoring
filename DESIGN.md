# Bright Path Tutoring Centre: Design Rationale

Why the database looks the way it does. The model and every ambiguity decision (A1–A18) are in
[MODEL.md](MODEL.md); this file explains the reasoning behind them.

## 1. Key modelling and normalisation decisions

| Problem in the CSV export | Normal form it breaks | What the schema does instead |
|---|---|---|
| `tutors.csv` stores `Maths; Science` in one cell | 1NF (one value per cell) | `tutor_subject`: one row per tutor and subject |
| Student and guardian details repeated on every session row; Fiifi's guardian email appears in two spellings | 3NF (guardian depends on the student, not the session) | `guardian` and `student` stored once; sessions point to them by key |
| The rate column shows today's rate on every past session | 3NF (the rate depends on the student and the date, not the session) | `student_rate` history with `effective_from`; the rate is looked up by session date |
| `rescheduled_from` holds a date-time as text | Not a key; cannot be joined reliably | `rescheduled_from_id` is a foreign key to the session it replaced |
| Names used as identifiers ("Mr Tetteh" is a tutor and a guardian) | Ambiguous keys | Surrogate keys (`bigint` identity) everywhere |

Values that can be worked out are not stored: the amount charged, sessions delivered and revenue are all
computed from the rate history and attendance, so they can never disagree with their source.

**Referential actions are business rules.** `ON DELETE RESTRICT` on everything that history or billing depends
on: a student, tutor, session, rate or attendance record cannot be deleted while records point to it, because a
past bill must stay explainable. `ON DELETE CASCADE` only where the child has no meaning without its parent:
a tutor's subject list, and a progress note without its participation.

## 2. The rule that must never break

A tutor is never booked for two students in the same slot. Two database-level guards make it impossible,
whatever application or script writes to the database:

1. **Overlap exclusion** (`no_tutor_double_booking`): no two `SCHEDULED` or `COMPLETED` sessions for the same tutor
   may have overlapping `[starts_at, ends_at)` ranges. A `UNIQUE (tutor_id, starts_at)` would only catch an identical
   start time and miss a 13:30 session inside 13:00–14:00.
2. **Capacity trigger**: a session holds at most `max_students` active participants (1 today). The trigger locks the
   session row before counting, so two bookings at the same instant queue up instead of both seeing a free place.

`sql/03_rule_tests.sql` proves both (10 tests, each rolled back), and the Java demo shows the refusal surfacing as
a `BookingConflictException`.

## 3. History and audit

| Need from the brief | How it is met |
|---|---|
| "The old rate vanishes" | Rates are rows with a start date and are never overwritten; Q5 reads the rate for any date |
| Reconstruct a session's reschedules | Each reschedule is a new session linked to the one it replaced; Q4 walks the chain |
| Who changed a rate or session, and when | A trigger writes `audit_log` on every insert, update and delete of `student_rate`, `session` and `session_participant`, with old and new values as JSON |

The application states the staff member at the start of each transaction (`Database.inTransaction`). The
trigger **refuses** any change with no staff member set, so "who changed it" can never be blank. `row_key` is JSON
so it holds both single keys and the composite key of `session_participant`.

## 4. The change that is coming: group sessions

Group sessions need **no rebuild**, because the model already treats a session as one booking with a list of
participants:

- **Booking a group**: create one session with `max_students` above 1 and add a participant row per student.
  Test T7 already books a group of two and refuses a third.
- **The tutor rule still holds**: the overlap check is on the session, so a group is one booking for the tutor.
- **Attendance per student**: each participant has their own `ATTENDED`, `NO_SHOW` or `CANCELLED`.
- **Reports already cope**: Q1 counts distinct sessions, so a group counts once; Q2, Q3 and the billing views work
  per participant.

The one open point is the **price** of a group seat, which the brief does not give. It is an additive change:

```sql
ALTER TABLE student_rate
    ADD COLUMN session_kind text NOT NULL DEFAULT 'ONE_TO_ONE' CHECK (session_kind IN ('ONE_TO_ONE', 'GROUP')),
    DROP CONSTRAINT student_rate_student_id_effective_from_key,
    ADD UNIQUE (student_id, session_kind, effective_from);
```

Existing rates become one-to-one rates unchanged, and the rate lookup gains one condition on the session kind.

## 5. Where the free-form notes belong: the relational database

**Recommendation: keep progress notes in PostgreSQL, in their own table, one note per student per session.**

- **Every note belongs to one student in one session.** That is a relationship, and a foreign key guarantees the
  session and student exist. A separate document store could hold a note for a session that was deleted.
- **"Varying shape and length" is not a reason to leave.** `text` has no practical length limit. If tutors later
  use templates with fields (scores, homework set), a `jsonb` column stores document-shaped data in the same
  database, with the same transactions and backups.
- **The volume is tiny**: one short paragraph per session, about 20 a month today.
- **Notes about children are sensitive.** One database means one set of access controls, one backup and one audit
  approach, instead of two to secure.
- **A second store has real costs**: another system to run, and no transaction across both stores, so a session and
  its note could be saved or deleted out of step.

I would revisit this only if notes grow into files (audio, photos of work), which belong in object storage with a
link in the table, or into heavy text search, which PostgreSQL full-text search covers first.

## 6. One improvement beyond the brief: family billing statements

The centre bills families, but nothing produces a bill, and disputed bills are the manager's sharpest pain.
`sql/05_improvement_billing.sql` adds two views:

- `session_charge`: one line per billable attendance (session `COMPLETED`, student `ATTENDED`), priced at the rate
  in force on the day.
- `family_monthly_statement`: one row per guardian per month, ready to invoice.

**Why it matters:** invoices and revenue reports now read the same definition of "billable", so they cannot
disagree. February invoices total GHS 2,100, exactly the Q2 revenue. When a parent disputes a bill, the line items
show the rate that applied on each date: Mrs Osei's statement shows Abena at GHS 50 before 15 February and GHS 60
after. A student with no rate on file shows up as `sessions_missing_rate` instead of silently vanishing from the bill.

## 7. Open questions for the manager

1. Session 39 or 40 on 25 February 13:00: which really took place? Only 39 is loaded (A5).
2. Should no-shows be billed? Today they are not (A17).
3. Is `tutors.csv` current? 18 sessions have a tutor teaching outside their listed subjects (A6).
4. Who cancels sessions? Today every cancellation counts against the student (A11).
5. Nine progress notes do not match their session's subject (for example "Fractions now solid" on an English
   session), which suggests notes are being copied between sessions.
