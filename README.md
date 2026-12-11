# Bright Path Tutoring Centre: Data Foundation

A PostgreSQL database and Java data-access layer for a one-to-one tutoring centre. It answers the manager's
questions, **makes a double-booked tutor impossible**, and keeps the full history of rates, reschedules and changes.

| Evidence | Result |
|---|---|
| The rule that must never break | Refused by the database itself: `sql/03_rule_tests.sql`, 10 of 10 tests pass |
| Business questions Q1–Q5 | `sql/04_queries.sql`; expected answers below |
| Java data-access layer | Student and Session CRUD over JDBC, parameterised statements only; `mvn test` runs 13 unit tests, plus 9 DAO tests against the database when `DB_URL` is set |
| Model and decisions | [MODEL.md](MODEL.md) (written and reviewed before the schema) |
| Design rationale and improvement | [DESIGN.md](DESIGN.md) |

## Prerequisites

- Docker (or any PostgreSQL 16+ with the `btree_gist` extension, which ships with PostgreSQL)
- JDK 21 or newer, and Maven 3.9+

## Run it (Windows PowerShell)

```powershell
# 1. Start PostgreSQL 18 and create the database (choose your own local password)
docker run --name brightpath-db -e POSTGRES_PASSWORD=choose-a-password -p 5432:5432 -d postgres:18
docker exec -i brightpath-db psql -U postgres -c "CREATE DATABASE brightpath;"

# 2. Build the schema, load the data, prove the rules, answer the questions, add the billing views
Get-Content -Raw sql\01_schema.sql            | docker exec -i brightpath-db psql -U postgres -d brightpath -v ON_ERROR_STOP=1
Get-Content -Raw sql\02_seed.sql              | docker exec -i brightpath-db psql -U postgres -d brightpath -v ON_ERROR_STOP=1
Get-Content -Raw sql\03_rule_tests.sql        | docker exec -i brightpath-db psql -U postgres -d brightpath -v ON_ERROR_STOP=1
Get-Content -Raw sql\04_queries.sql           | docker exec -i brightpath-db psql -U postgres -d brightpath -v ON_ERROR_STOP=1
Get-Content -Raw sql\05_improvement_billing.sql | docker exec -i brightpath-db psql -U postgres -d brightpath -v ON_ERROR_STOP=1

# 3. Tests and demo. Both need the database from steps 1-2 running and seeded.
#    Settings come from the environment, never from the code.
$env:DB_URL      = "jdbc:postgresql://localhost:5432/brightpath"
$env:DB_USER     = "postgres"
$env:DB_PASSWORD = "choose-a-password"
mvn test                  # 22 tests; without DB_URL set, the 9 database tests are skipped
mvn -q compile exec:java  # the demo
```

On macOS or Linux, use `docker exec -i brightpath-db psql ... < sql/01_schema.sql` and `export DB_URL=...`.
`01_schema.sql` and `02_seed.sql` can be re-run at any time; they rebuild from scratch.

## Expected results

| Question | Output columns | Answer (February 2025) |
|---|---|---|
| Q1 Sessions delivered per tutor | `tutor`, `sessions_delivered` | Mr Adjei 13, Mr Tetteh 12, Ms Bonsu 7, **Ms Owusu 0** |
| Q2 Revenue by subject | `subject`, `revenue_ghs` | English 700.00, Science 620.00, French 440.00, Maths 340.00 |
| Q3 Students slipping on attendance | `student`, `cancelled`, `no_shows`, `cancelled_or_missed` | Selorm Agbeko, 2, 2, 4 |
| Q4 Abena Osei's Science session of 19 Feb | `session_id`, `scheduled_for`, `status`, `replaces_session`, `tutor`, `rate_charged_ghs` | 36 (12 Feb, RESCHEDULED) → 37 (13 Feb, RESCHEDULED) → 38 (19 Feb, COMPLETED, 60.00) |
| Q5 Kojo Mensah's rate on 10 Feb | `full_name`, `hourly_rate_ghs`, `effective_from` | Kojo Mensah, 60.00, 2025-01-01 (rose to 70 on 15 Feb) |

The demo creates, reads, updates, lists and deletes a student and a session, shows the database refusing a
double booking for Mr Adjei, then removes everything it created.

## How the loaded data differs from the CSV export

- **Session 40 is not loaded.** It double-books Mr Adjei at 2025-02-25 13:00 with session 39, which the schema
  refuses. Effect: Mr Adjei has one fewer delivered session, and Maths revenue is GHS 70 lower. Raised with the
  manager (MODEL.md, A5).
- **Rates are a history.** Kojo Mensah 60 → 70 and Abena Osei 50 → 60 from 2025-02-15; sessions before that date
  are charged at the old rate.
- **No-shows are not counted as delivered or billed** (A17). Guardian emails are stored lower-case (A12).

## Repository layout

```
MODEL.md                        ERD and ambiguity log (committed before any schema)
DESIGN.md                       design rationale, notes storage decision, improvement
sql/01_schema.sql               tables, keys, constraints, both double-booking guards, audit trigger
sql/02_seed.sql                 data cleaned from data/*.csv
sql/03_rule_tests.sql           proof the database refuses forbidden changes
sql/04_queries.sql              answers to BUSINESS_QUESTIONS.md
sql/05_improvement_billing.sql  family billing views
src/main/java/com/brightpath    db (connections, transactions), model, dao, demo
src/test/java/com/brightpath    unit tests
data/                           the original CSV export
```
