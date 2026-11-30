# TRADE-MON — Home Improvement Marketplace

TRADE-MON connects homeowners (customers) with local tradespeople (contractors).
Customers post projects, search and rate contractors, compare quotes, and sign
contracts; contractors browse open projects, send quotes, schedule jobs, and
e-sign contracts.

The project is three independent pieces:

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

---

## Setup

### 1. Database

The schema script creates the `homeimprove` database, all tables, and demo seed
data in one step. Run it against the **`postgres`** maintenance database (the
script issues its own `CREATE DATABASE` and switches into it):

```bash
psql -U postgres -f database/schema.sql
```

That single file is enough for a fresh setup — every table (users, projects,
quotes, contracts, favorites, ratings, material estimates, job status,
scheduling, work photos) and all constraints are included.

> The incremental `add_*.sql` scripts in `database/` are only for **upgrading an
> existing** database that was created from an older version. A fresh install
> does not need them.

**Database credentials** are configured in
`backend/src/main/resources/application.properties`:

```
spring.datasource.url=jdbc:postgresql://localhost:5432/homeimprove
spring.datasource.username=postgres
spring.datasource.password=postgres
```

If your local `postgres` user has a different password, update it there (or set
the `SPRING_DATASOURCE_PASSWORD` environment variable).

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

---

## Test login credentials

These accounts are created by `database/schema.sql`:

| Role | Username | Password |
|---|---|---|
| Customer | `testuser` | `testpass` |
| Contractor | `dave_plumbing` | `testpass` |

Four more demo contractors are seeded (`bergen_pipes`, `kellerelectric`,
`vance_hvac`, `summit_roofing`), all with password `testpass`, so the matching
and quoting features have data to work with. You can also create your own
account from the **Sign Up** page.

> Passwords are stored with BCrypt. Seed passwords are plaintext until the first
> login, which transparently upgrades them to a hash; the same password keeps
> working.

---

## What you can do

**As a customer:** sign up, post a project (with photos), search contractors by
trade and ZIP, rate and save favorites, receive and compare quotes, accept one,
and sign the resulting contract.

**As a contractor:** sign up (with trade, experience, optional credentials and
up to 5 work photos), browse open projects in your trade, send and edit quotes,
build material estimates, set availability, schedule jobs, update job status,
and sign contracts.

---

## Running the tests

From `backend/` (requires PostgreSQL running and the `homeimprove` database to
exist, because the tests load the full Spring context against the real
database):

```bash
# Windows
.\mvnw.cmd test
# bash
./mvnw test
```

Lint the frontend from `frontend/`:

```bash
npm run lint
```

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
  schema.sql      full schema + seed (use this for a fresh install)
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
Spring Security filter chain, and the checked-in datasource credentials are for
local development only.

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
