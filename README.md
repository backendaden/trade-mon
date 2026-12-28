# Trade-Mon

**A full-stack home improvement marketplace that matches homeowners with local contractors.**

Customers post projects, find and compare contractors, accept quotes, e-sign contracts, and rate the work when it is done. Contractors browse open projects in their trade, send quotes, manage their schedule, and track each job from start to finish.

Built with **Java 21 + Spring Boot**, **React 19**, and **PostgreSQL**.

---

## Highlights

- **Contractor matching algorithm.** Filters contractors by trade, distance, and real availability, then ranks them on seven weighted criteria (distance, skills, experience, reviews, track record, availability, workmanship). Customers set how much each one matters, and every ranking comes with a plain-English explanation. Full write-up in [`docs/MATCHING.md`](docs/MATCHING.md).
- **Security built in.** BCrypt password hashing, server-side sessions, per-user authorization taken from the session (not from ids in the request), parameterized SQL, server-side input validation, login lockout, rate limiting on matching, security event logging, and file uploads checked by their actual bytes and stored under random names.
- **Tested.** 300+ automated tests: 227 backend tests (JUnit 5, Mockito, MockMvc) with 84% line coverage, and 83 frontend tests (Vitest, Testing Library).
- **Complete job flow.** Project posts with photos, quotes, contracts with e-signing (typed signature or DocuSeal), scheduling around contractor hours and days off, job status history, and ratings that are only allowed after a finished job.
- **Documented.** REST API reference in [`docs/API.md`](docs/API.md), and a comment on every Java class.

---

## Features

**Customers:** post and edit projects with photos, get trade and materials suggestions from the job description, find and save contractors, compare and accept or decline quotes, sign contracts, follow job status, and rate finished jobs.

**Contractors:** build a profile with trade, experience, credentials, and work photos, browse open projects in their trade, send and withdraw quotes, create material estimates, set weekly hours and days off, schedule jobs, update job status, and sign contracts.

---

## Tech stack

| Part | Tech |
|---|---|
| Backend | Java 21, Spring Boot 4.1, Spring Data JPA, REST API (Maven) |
| Frontend | React 19, React Router, Vite |
| Database | PostgreSQL |
| Testing | JUnit 5, Mockito, MockMvc, JaCoCo, Vitest, Testing Library |
| Other | BCrypt (spring-security-crypto), DocuSeal e-signing (optional) |

---

# Running it locally

The project is three pieces:

| Piece | Tech | Runs on |
|---|---|---|
| `backend/` | Java 21, Spring Boot 4.1.1 REST API (Maven) | http://localhost:8080 |
| `frontend/` | React 19 + Vite 8 single-page app (plain JavaScript) | http://localhost:5173 |
| `database/` | PostgreSQL schema + seed/migration scripts | PostgreSQL on :5432 |

---

## Prerequisites

Install these first:

- **Java 21** (JDK) — check with `java -version`
- **Node.js 20+** and npm — check with `node -v`
- **PostgreSQL 14+** running locally on port 5432, with a `postgres` superuser

Maven is **not** required separately — the backend ships the Maven Wrapper
(`mvnw` / `mvnw.cmd`).

### Libraries (installed automatically)

You do not install these by hand: the Maven Wrapper downloads the backend
libraries on the first `mvnw` run (from `backend/pom.xml`), and `npm install`
downloads the frontend ones (from `frontend/package.json`).

**Backend** (Java 21, Spring Boot 4.1.1):

| Library | Version | Used for |
|---|---|---|
| spring-boot-starter-webmvc | 4.1.1 (Boot) | REST controllers, JSON, sessions, file uploads |
| spring-boot-starter-data-jpa | 4.1.1 (Boot) | Database access: JPA/Hibernate repositories and `JdbcClient` (parameterized SQL) |
| postgresql (JDBC driver) | 42.7.x (Boot-managed) | Connecting to PostgreSQL |
| spring-security-crypto | 7.1.x (Boot-managed) | BCrypt password hashing only (no full Spring Security) |
| spring-boot-starter-data-jpa-test, spring-boot-starter-webmvc-test | 4.1.1 (Boot) | Tests: JUnit 5, Mockito, MockMvc |

**Frontend** (Node.js 20+):

| Library | Version | Used for |
|---|---|---|
| react, react-dom | 19.2 | The user interface |
| react-router-dom | 7.18 | Page navigation |
| @docuseal/react | 1.0.75 | Optional DocuSeal e-signing form |
| vite, @vitejs/plugin-react | 8.3 / 6.1 | Dev server and production build |
| vitest, @testing-library/react, @testing-library/user-event, jsdom | 5.1 / 16.3 / 14.6 / 31.0 | Frontend tests |
| eslint (+ react-hooks, react-refresh plugins) | 10.10 | Linting |

**Database:** PostgreSQL 14 or newer. No extensions are needed.

---

## Setup

### 1. Database

The schema script creates the `homeimprove` database, every table, and the
example data in one step. Run it against the **`postgres`** maintenance
database (the script issues its own `CREATE DATABASE` and switches into it).
Run it from the project folder so it can find `sample_data.sql` next to it:

```bash
psql -U postgres -f database/schema.sql
```

On Windows, if `psql` is not on your PATH, use its full path, for example
`& "C:\Program Files\PostgreSQL\17\bin\psql.exe" -U postgres -f database\schema.sql`.

That single file is enough for a fresh setup: every table (users, projects,
quotes, contracts, favorites, ratings, material estimates, job status,
scheduling, availability, work photos), all constraints, and the example data
in `database/sample_data.sql` (see [Example data](#example-data)).

For an existing database, do not rerun the fresh schema or seed scripts.
Apply the additive schedule migration (keeps every existing row):

```bash
psql -U YOUR_LOCAL_DB_USER -d homeimprove -v ON_ERROR_STOP=1 -f database/add_schedule_cancellation.sql
```

Older installations still need their applicable `add_*.sql` migrations first.

To check an existing database for records that break the integrity rules
(read-only, changes nothing): `psql -U postgres -d homeimprove -f database/check_v4_record_integrity.sql`.
Every result should be empty.

**Database credentials are local to each developer.** PostgreSQL usernames,
passwords, ports, and database names may differ. Use your own existing database
account; do not change a teammate's password or assume everyone uses `postgres`.

If `backend/src/main/resources/application.properties` does not exist, copy
`application.properties.example` to that path. Do not overwrite an existing local
configuration. Set these values locally (placeholders below are not credentials):

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/homeimprove
spring.datasource.username=YOUR_LOCAL_DB_USER
spring.datasource.password=YOUR_LOCAL_DB_PASSWORD
```

Alternatively set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and
`SPRING_DATASOURCE_PASSWORD` in your IDE's private run configuration or local
environment before starting the backend. Environment values override the file.
Use the same local username with `psql -U`; let psql prompt for the password.
Keep credentials out of Git, screenshots, logs, and shared archives. Local
`application.properties` remains git-ignored. This changes connection settings,
not any PostgreSQL account's password.

### 2. Backend (API on :8080)

```bash
cd backend

# Windows PowerShell:
.\mvnw.cmd spring-boot:run

# macOS / Linux / Git Bash:
./mvnw spring-boot:run
```

Leave this running. It serves the REST API at `http://localhost:8080/api/...`.

### 3. Frontend (web app on :5173)

In a **second terminal**:

```bash
cd frontend
npm install
npm run dev
```

Open **http://localhost:5173** in your browser.

### 4. (Optional) Contract e-signing

Contracts can be signed two ways. With **no configuration**, each party signs by
typing the full name on their account — this works out of the box. To use
DocuSeal's hosted e-signature flow instead, set a free test-mode key before
starting the backend:

```bash
# PowerShell
$env:DOCUSEAL_API_KEY = "your-test-key"
# bash
export DOCUSEAL_API_KEY=your-test-key
```

(Get a free test key from https://console.docuseal.com/api — test documents are
watermarked and not legally binding.)

### 5. Project suggestions, rough materials lists and workmanship

These three helpers use fixed keyword rules and tables (`RuleEstimator`), in the same style as
the matching algorithm, so the same input always gives the same answer and every number can be
explained. They need no setup.

- **Suggest trade and details** (New project): after the customer describes the job, the trade
  and kind of job are picked from keywords in the description, and the size from its wording.
  The customer checks and corrects the suggestion before saving.
  Code: `ProjectSuggestionService.suggest`, `POST /api/project-requests/suggest`.
- **Rough materials list** (My projects → Estimate materials): a typical materials list with a
  low-to-high cost per line for the kinds of job the description mentions, from a fixed table
  per trade (materials only, not labor, not a quote). The server totals it and saves it on the
  project; contractors see it under the project in **Open projects**.
  Code: `ProjectSuggestionService.estimateMaterials`, `POST /api/project-requests/{id}/rough-materials`.
- **Workmanship** (the seventh matching criterion): quality and problem words in customers'
  reviews plus credit for posting work photos; contractors with neither count as a neutral 50.
  Details in `docs/MATCHING.md`.

Existing databases need `database/add_inspiration_photos.sql` (the "how I want it to look"
project photo table) and `database/add_rough_materials.sql`; a fresh `schema.sql` already has them.

---

## Example data

`database/sample_data.sql` (loaded by `schema.sql`) fills the app with enough
data to show every feature. **Every account's password is `testpass`.**

| Role | Username | Trade / notes |
|---|---|---|
| Customer | `testuser` | Two finished jobs to rate, an open tile project with quotes |
| Customer | `maria_g` | A furnace job in progress, an open electrical project |
| Customer | `james_k` | A deck job on hold, a direct quote waiting |
| Customer | `priya_s` | A finished roof repair, an open water-heater project |
| Contractor | `dave_plumbing` | Plumbing, 16057; two days off this week |
| Contractor | `bergen_pipes` | Plumbing, 16127; **fully scheduled**, so matching filters them out |
| Contractor | `kellerelectric` | Electrical, 16057 |
| Contractor | `brightwire` | Electrical, 16066; works Tue, Thu, Sat only |
| Contractor | `vance_hvac` | HVAC, 16066 |
| Contractor | `coolbreeze_hvac` | HVAC, 16001; works Mon, Wed, Fri |
| Contractor | `oakwood_trim` | General Carpentry, 16001; vacation next week |
| Contractor | `summit_roofing` | General Carpentry, 16001 |
| Contractor | `tile_masters` | Tiling/Flooring, 16001 |
| Contractor | `floorcraft` | Tiling/Flooring, 16057; **no weekly hours set** (Mon-Fri assumed) |

It also includes 8 project requests (open and awarded), 14 quotes (sent,
accepted, declined), job status history in every state, ratings **only** on
completed jobs, a signed contract and one waiting for the customer, a
material estimate, and saved favorites.

> Passwords are stored with BCrypt. Seed passwords are plaintext until the first
> login, which transparently upgrades them to a hash; the same password keeps
> working. Remove the `\ir sample_data.sql` line at the end of `schema.sql` for a
> database with no demo accounts.

**Tip:** the session cookie is shared by every tab in one browser. To be a
customer and a contractor at the same time, use two browsers (or one normal and
one private window).

---

## What you can do

**As a customer:** sign up, post a project (with photos), edit or delete it
while it is open, find matches (by trade, ZIP, start date, radius and how
important each part of the match is to you), save favorites, compare quotes,
accept or decline them, sign the contract, follow job status, and **rate a
contractor once they finish a job for you** (update or delete the rating later).
Either role can delete their account from **Profile** (password required; not
possible while they have accepted jobs or contracts).

**As a contractor:** sign up (with trade, experience, optional credentials and
up to 5 work photos), browse open projects in your trade, send, edit and
withdraw quotes, build, edit, and delete material estimates, set weekly availability
and days off (these feed matching), schedule jobs, cancel scheduled jobs, update job status, and sign
contracts.

See `docs/VERSION_4_README.md` for what changed in Version 4 and how each
original requirement is covered, `docs/MATCHING.md` for how matching works, and
`docs/API.md` for every REST endpoint with its method, headers and status codes.

Either party can keep a copy of a contract: **Print / Save as PDF** on the contract
page prints just the agreement, terms and signatures (choose "Save as PDF" as the printer).

---

## Running the tests

Backend integration tests require a **disposable PostgreSQL database**, initialized
with the schema and migrations. Never point tests at your development or shared
database: some concurrency tests commit their fixtures. Set `TRADEMON_TEST_DB_URL`,
`TRADEMON_TEST_DB_USER`, and `TRADEMON_TEST_DB_PASSWORD` to the disposable database.
The default URL intentionally points to an unavailable port.
Set `TRADEMON_DISPOSABLE_DB=true` to enable the integrity and committed-fixture
tests as well; the complete suite should have no skipped tests.

From `backend/`: `./mvnw test` (PowerShell: `.\mvnw.cmd test`).
From `frontend/`: `npm ci`, `npm test`, `npm run lint`, and `npm run build`.

### Test coverage

Both sides produce a coverage report:

| | Command | Report | Coverage |
|---|---|---|---|
| Backend (JaCoCo) | `.\mvnw.cmd test` (runs it automatically) | `backend/target/site/jacoco/index.html` | 84% of lines, 87% of methods (227 tests) |
| Frontend (Vitest, V8) | `npm run coverage` | `frontend/coverage/index.html` | 65% of lines (83 tests) |

Open the `index.html` files in a browser to see every class and file, with the lines the tests
run shown in green and the ones they miss in red. Highlights: `ApiFlowTest` drives a whole job
(post, quote, withdraw, estimate, accept, complete, rate, match history) over HTTP against the
real database; `RestConventionsTest` checks `201 Created` + `Location` and the login lockout;
`tests/pages.test.jsx` renders every main page against answers recorded from the real backend
(`tests/fixtures/sample-api.json`). The report folders are not committed.

### Working with branches

`main` always holds working code. Each change is made on its own branch and merged back once its
tests pass, so GitHub shows what each change was and who reviewed it:

```bash
git checkout main
git pull origin main                      # start from the latest code
git checkout -b feature/short-name        # e.g. feature/contract-pdf
# ...edit, then run the tests...
git add -A
git commit -m "Describe the change"
git push -u origin feature/short-name
```

Then on GitHub, open a **pull request** from the branch into `main`, ask a teammate to look it
over, and press **Merge**. Afterwards: `git checkout main`, `git pull origin main`, and delete the
branch with `git branch -d feature/short-name`.

Estimate edits reuse server-side validation and cent rounding, keep the estimate
identity, and are allowed only for its contractor while the project is open.
Select **Cancel Scheduled Job** on **Schedule a job** after selecting a scheduled
job. Only the schedule is canceled; the project, accepted quote, and contract stay
unchanged. Only its contractor may cancel; completed jobs are protected. Cancellation
retains the scheduled job row, accepted quote, contract, and job history, releases its
time slot, and increments the schedule version. Select the same job to schedule again.
The API action is `POST /api/scheduled-jobs/{quoteId}/cancel-schedule`; the previous
`/{quoteId}/cancel` route remains a compatibility alias with identical authorization.
The renamed migration is idempotent: databases that already have the `cancelled`
column remain compatible. No existing rows or historical notes are rewritten.

---

## Project structure

```
backend/
  src/main/java/com/homeimprove/backend/
    controller/   REST endpoints
    service/      business logic & validation
    repository/   Spring Data JPA interfaces
    model/        JPA entities + request/response shapes
  src/main/resources/application.properties
frontend/
  src/
    pages/        one component per route
    components/   shared UI (AppShell, SkillInput, …)
    js/, hooks/   API helpers and data hooks
database/
  schema.sql      full schema; loads sample_data.sql at the end (use this for a fresh install)
  sample_data.sql example accounts, projects, quotes, jobs, ratings, schedules
  add_*.sql       incremental migrations (upgrading an existing DB only)
docs/             design, UX, matching and threat-model notes
```

---

## Security notes

- **Authentication:** login/signup establish a server-side session; the browser
  sends it on protected calls (`credentials: include` + an `X-Requested-With`
  header). Passwords are hashed with BCrypt.
- **Authorization:** mutating and account-scoped endpoints (profile edit, quotes,
  favorites, project requests, contracts, ratings, job status, photo import)
  take the acting user from the **session**, not from an id in the request, so a
  user cannot read or change another account's data by changing an id.
- **SQL injection:** all data access goes through Spring Data JPA / parameterized
  queries — no string-concatenated SQL.
- **Input validation:** every form is validated server-side; errors return a
  clear message with the correct HTTP status, and the database stays available
  after failures.
- **Uploaded files:** work photos are validated by their magic bytes (not the
  file name or client-reported type), saved under a random server-generated
  name outside any client control, and served only by database id. See below.

This is coursework-stage code: it uses an in-memory session rather than a full
Spring Security filter chain, and requires deployment-specific session/TLS configuration for production.

---

## How contractor work photos are handled

When a contractor adds work photos at sign-up, `POST /api/users/signup` is a
multipart request: the account JSON plus up to **5** image files.

1. **Validation first (before anything is saved).** Each file must be **5 MB or
   smaller** and must actually be a **JPEG, PNG, or WebP** — decided from the
   file's first bytes (magic number), not the file name or the browser-reported
   type. If any file fails, the whole sign-up is rejected and nothing is written.
2. **Stored on disk under a safe random name.** Each valid file is written to the
   uploads folder (`app.uploads.dir`, default `backend/uploads/work-photos/`,
   git-ignored) with a random UUID file name and the correct extension. The
   original file name from the browser is never used.
3. **Recorded in the database.** A `work_photos` row is saved with the
   contractor's id, the stored file name, and the detected content type — the
   image bytes live on disk, only the reference lives in the database.
4. **Served back by id only.** Customers see a contractor's photos on match
   cards via `GET /api/work-photos/{id}`, which looks the file up by its database
   id and streams it; the uploads folder is never served directly, and no path or
   name from the request can reach the filesystem.
5. **Clean-up on failure.** If the account can't be saved after files were
   written, the written files are deleted, so no orphaned image is ever linked to
   a half-created account.

So a submitted picture ends up as a UUID-named file in
`backend/uploads/work-photos/` plus one `work_photos` row pointing at it — and is
shown to customers only through the id-based endpoint.


### Photo persistence and restarts

Project photo data is stored in PostgreSQL, not only in browser storage.
Contractor photo metadata is in PostgreSQL and image bytes are in `app.uploads.dir`.
Set `APP_UPLOADS_DIR` to a stable absolute directory in your local environment
(or a persistent volume when deploying). Keep the same directory across restarts;
back up both it and the database. The relative default resolves from the backend's
working directory, so starting from another directory without this override can
make existing files appear missing. Do not clear uploads during a rebuild.

Photo writes use transactions and an owner lock. Failed transactions remove new
files; deletion removes the file only after the database commit. A process crash
between filesystem and database operations can still leave an unreferenced file;
there is no destructive startup cleanup.
