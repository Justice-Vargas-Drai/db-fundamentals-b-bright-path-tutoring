# Bright Path Tutoring Centre: Data Model

The design for the database I will build, written **before** any schema exists.
Today the centre keeps its records in the CSV files in `data/`; those are quoted here only as evidence
of the problems this design fixes. "Today" is 2025-02-28, as set in `BUSINESS_QUESTIONS.md`.

## The rule the model must make impossible

A tutor booked for two students in the same slot. The raw data already breaks it:
Mr Adjei, 2025-02-25 13:00, sessions 39 (Adwoa Frimpong) and 40 (Kojo Mensah), both `COMPLETED`.

Two guards make it impossible by design:

1. **No overlapping sessions for a tutor.** The check sits on the session (tutor + time range), so a
   future group session is one booking for the tutor, not a clash.
2. **No extra students in a session.** Each session has a capacity (`max_students`, 1 for one-to-one).
   A trigger locks the session row, counts the active participants and refuses one beyond capacity,
   so nobody can add a second student to a one-to-one booking, even with two bookings at the same instant.

## Conceptual model

```mermaid
erDiagram
    GUARDIAN ||--|{ STUDENT : "is billed for"
    STUDENT ||--|{ STUDENT_RATE : "is charged"
    TUTOR }o--o{ SUBJECT : "teaches"
    TUTOR ||--o{ SESSION : "delivers"
    SUBJECT ||--o{ SESSION : "is taught in"
    SESSION }o--|{ STUDENT : "is attended by"
    SESSION |o--o| SESSION : "replaces"
    STAFF ||--o{ AUDIT_LOG : "makes"
```

## Logical model

```mermaid
erDiagram
    GUARDIAN {
        bigint guardian_id PK
        text full_name
        text phone
        text email UK "stored lower-case"
    }
    STUDENT {
        bigint student_id PK
        bigint guardian_id FK
        text full_name
    }
    STAFF {
        bigint staff_id PK
        text full_name
        text role
    }
    STUDENT_RATE {
        bigint student_rate_id PK
        bigint student_id FK
        numeric hourly_rate_ghs
        date effective_from "unique per student"
        bigint set_by FK "staff"
        timestamptz recorded_at
    }
    TUTOR {
        bigint tutor_id PK
        text full_name
    }
    SUBJECT {
        bigint subject_id PK
        text name UK
    }
    TUTOR_SUBJECT {
        bigint tutor_id PK, FK
        bigint subject_id PK, FK
    }
    SESSION {
        bigint session_id PK
        bigint tutor_id FK
        bigint subject_id FK
        timestamptz starts_at
        timestamptz ends_at
        text status "SCHEDULED, COMPLETED, CANCELLED, RESCHEDULED"
        smallint max_students "1 = one-to-one; more = group"
        bigint rescheduled_from_id FK, UK "the session it replaces"
        bigint booked_by FK "staff"
    }
    SESSION_PARTICIPANT {
        bigint session_id PK, FK
        bigint student_id PK, FK
        text attendance "ATTENDED, NO_SHOW, CANCELLED; empty until held"
    }
    PROGRESS_NOTE {
        bigint session_id PK, FK
        bigint student_id PK, FK
        text body
        timestamptz written_at
    }
    AUDIT_LOG {
        bigint audit_id PK
        text table_name
        jsonb row_key "primary key of the changed row"
        text action "INSERT, UPDATE, DELETE"
        bigint changed_by FK "staff"
        timestamptz changed_at
        jsonb old_data
        jsonb new_data
    }
    GUARDIAN ||--|{ STUDENT : "billed for"
    STUDENT ||--|{ STUDENT_RATE : "has"
    STAFF ||--o{ STUDENT_RATE : "sets"
    TUTOR ||--o{ TUTOR_SUBJECT : ""
    SUBJECT ||--o{ TUTOR_SUBJECT : ""
    TUTOR ||--o{ SESSION : "delivers"
    SUBJECT ||--o{ SESSION : "covers"
    STAFF ||--o{ SESSION : "books"
    SESSION ||--|{ SESSION_PARTICIPANT : "has"
    STUDENT ||--o{ SESSION_PARTICIPANT : "takes part in"
    SESSION |o--o| SESSION : "rescheduled from"
    SESSION_PARTICIPANT ||--o| PROGRESS_NOTE : "has"
    STAFF ||--o{ AUDIT_LOG : "made"
```

Key choices, each traced to the brief:

- **Surrogate keys everywhere.** Names are not identifiers: "Mr Tetteh" is a tutor *and* Fiifi's guardian.
- **Students join sessions through `SESSION_PARTICIPANT`.** Group sessions need more rows, not a new schema.
- **Capacity on the session.** One-to-one today (`max_students = 1`); group sessions only raise the number.
- **Rate history, not a rate column.** "The old rate vanishes" is fixed by keeping every rate with its start date.
- **Reschedules are rows.** Each reschedule is a new session pointing at the one it replaced, so the chain is the history.
- **No tutor on `PROGRESS_NOTE`.** The writer is the session's tutor; storing it again would break 3NF.

## Ambiguity log

| # | What the brief left unclear | Decision | Why |
|---|---|---|---|
| A1 | How a reschedule is stored | New session row linked to the old one; the old one becomes `RESCHEDULED` | The chain answers Q4 directly and matches the data (36 → 37 → 38) |
| A2 | Whether status belongs to the session or the student | Session: `SCHEDULED`, `COMPLETED`, `CANCELLED`, `RESCHEDULED`. Participant: `ATTENDED`, `NO_SHOW`, `CANCELLED` (withdrew from a session that still runs) | In a group session one student can miss or leave a session that still happens |
| A3 | Whether to store the rate charged on each session | No; look it up in `STUDENT_RATE` by session date | Derivable data stored twice can disagree (3NF) |
| A4 | What "the same slot" means | Any overlap of `[starts_at, ends_at)` for one tutor; only `SCHEDULED` and `COMPLETED` block | 13:00–14:00 and 13:30–14:30 clash; back-to-back sessions don't; a cancelled or rescheduled slot frees the tutor |
| A5 | Sessions 39 and 40 clash in the data | Load 39 (the earlier record); leave 40 out and raise it with the manager. Effect: Mr Adjei delivers one fewer session in February and Maths revenue is GHS 70 lower (Kojo's rate on 02-25); stated again in the seed script and README | My rule forbids loading both; the data cannot say which really happened, and inventing a new time would be fabricating data |
| A6 | 18 of 41 sessions have a tutor outside their `tutors.csv` subjects | Store tutor–subject, but do not enforce it on sessions | The brief never states this rule; enforcing it would reject real sessions. `tutors.csv` is probably out of date |
| A7 | What counts as "slipping" (Q3) | Per student: the session was `CANCELLED`, or their participation was `NO_SHOW` or `CANCELLED`. `RESCHEDULED` does not count | A reschedule is still delivered; the brief says "cancelled or missed" |
| A8 | Which date fixes the rate | The day the session takes place | Q2: "the rate that applied on the day of each session" |
| A9 | Rates before the data starts | Each student's earliest known rate is in force from 2025-01-01 (Kojo 60, Abena 50, others their CSV rate) | No session predates February; the CSV rate is current and only Kojo and Abena changed |
| A10 | How "who changed it and when" is captured | `STAFF` table, plus an `AUDIT_LOG` filled by a database trigger on `STUDENT_RATE`, `SESSION` and `SESSION_PARTICIPANT`. `row_key` is JSON, so it holds single and composite keys. The application tells the database which staff member is working at the start of each transaction, and the trigger reads it | The app cannot forget to log what the database logs itself; attendance changes affect bills, so they are audited too |
| A11 | Who cancelled a cancelled session | Not recorded in the data; Q3 counts every cancellation against the student | Flagged for the manager; a `cancelled_by` column can be added later without a rebuild |
| A12 | Guardians | One guardian per student; siblings can share one; email stored lower-case | Fiifi's email appears as `tetteh.g@` and `TETTEH.G@`; that is one person |
| A13 | Times | Stored as `timestamptz`; the centre runs on Accra time (GMT, no daylight saving) | Overlap checks need unambiguous instants |
| A14 | Progress notes | Kept per participant (one note per student per session); storage choice justified in the design rationale | In a group session each student needs their own note |
| A15 | How many students a session can hold | Each session has a capacity: 1 for one-to-one, more for group. A trigger locks the session row (`SELECT … FOR UPDATE`) before counting, and withdrawn (`CANCELLED`) participants do not count | A `CHECK` cannot count rows, and without the lock two bookings at the same instant could both pass |
| A16 | Whether the rate belongs to the student, the subject or the tutor | The student | The brief says "a student's hourly rate", and the data shows one rate per student across all subjects |
| A17 | What a one-to-one no-show looks like, and whether it is billed | Session `COMPLETED` (the tutor held the slot), participant `NO_SHOW`. "Delivered" (Q1) and "billed" (Q2) both mean a participant `ATTENDED`, so no-shows are neither. Affects sessions 23, 25, 33, 35 | The CSV keeps `NO_SHOW` apart from `COMPLETED`. Many centres charge for no-shows, so this is flagged for the manager; a billing-policy column can be added later |
| A18 | How group sessions will be priced | Today, one hourly rate per student. When group sessions arrive, a group rate is added alongside the one-to-one rate (keyed by student and session type), an addition, not a rebuild; detailed in the design rationale | The brief announces group sessions but says nothing about their price |