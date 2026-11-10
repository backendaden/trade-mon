# Trade-Mon: Code Version 3 (functional Java backend)

Trade-Mon connects small contractors with customers. A customer describes a job, the
system ranks the best-fitting contractors, contractors send quotes, and both sides handle
contracts, scheduling and job status. Version 3 is the working backend behind the
Version 2 screens.

## Technology

| Layer | Technology |
|---|---|
| Frontend | React 19, Vite, react-router |
| Backend | Java 21, Spring Boot (REST controllers, services, Spring Data JPA, JDBC) |
| Database | PostgreSQL (`homeimprove`) |
| Passwords | BCrypt (spring-security-crypto) |
| Tests | JUnit 5, Mockito, MockMvc |

## Running it

1. Create the database and load the schema: `psql -U postgres -f database/schema.sql`
   (an existing database can use the matching `database/add_*.sql` scripts instead).
2. Copy `backend/src/main/resources/application.properties.example` to
   `application.properties` and put in your PostgreSQL password.
3. Backend: `cd backend`, then `.\mvnw.cmd spring-boot:run` (port 8080).
4. Frontend: `cd frontend`, `npm install`, `npm run dev` (port 5173).
5. Log in with a demo account (see `database/schema.sql`) or sign up.

## How the assignment's requirements are met

| Requirement | Where |
|---|---|
| 15+ Java functions for core use cases | `backend/FUNCTIONS.md` lists 28, grouped by use case, file operations, security and error handling |
| Collections instead of C++ vectors and pointers | `ArrayList`/`List` (dynamic arrays, the Java equivalent of `std::vector`), `HashMap` (ZIP lookup), `ArrayDeque` (rate limiter), `Optional` instead of null pointers |
| File operations | `WorkPhotoService` checks, stores, serves and deletes contractor work photos (the extra matching feature also reads and writes files: `ZipLocator`, `MatchReportService`) |
| User input and database connectivity | Signup, login, project requests, quotes, ratings, contracts, job status and matching all take user input and read or write PostgreSQL through repositories and `JdbcClient` |
| Formatted output on the Version 2 screens | Quotes, Job status, Contracts, Material estimates, Profile, Matches (ranked cards with score ring) and more |
| Security functions | See below |
| Error handling functions | See below |
| Documentation | This file, `MATCHING.md`, `backend/FUNCTIONS.md`, Javadoc on every matching class |

## Extra feature: matching

Added on top of the milestone requirements. See `MATCHING.md` for the full algorithm with a worked
example. In short: five criteria (distance, skills, experience, reviews, track record) are
each scored 0 to 100, weighted (customers can change the weights), added up, ranked and
explained, and every run is saved so it can be reviewed and exported.

## Security

- **Password hashing:** `AccountService` stores BCrypt hashes. Old plain-text rows are
  upgraded to hashes on first login. Passwords are never returned (`UserResponse` has none).
- **Login sessions:** login starts a server session (30 minute timeout). Quotes, contracts,
  estimates, job status, ratings and match history read the user from that session.
- **Request marking:** state-changing endpoints require an `X-Requested-With: TradeMon`
  header, which a cross-site form cannot send.
- **Input validation:** `AccountService.require*`, `MatchQuery.validated`,
  `MatchWeights.validated`, `SkillMatcher.cleanSkills`, `RatingService.submit`.
- **Ownership checks:** history and exports return only the logged-in user's rows.
  `RatingService` takes the customer from the session, not the request body.
- **Rating integrity:** stars 1 to 5, only customers rate contractors, one rating per pair
  (a new one replaces the old), so ratings cannot be stuffed to move a match score.
- **Rate limiting:** `MatchRateLimiter` allows 30 match runs a minute per client.
- **File safety:** report run ids must match `[a-f0-9]{8}`, so no request can reach another
  file; uploaded photos are type-checked and stored outside the web root.
- **CSV injection:** exported cells starting with `=`, `+`, `-` or `@` get a leading
  apostrophe (`MatchReportService.csvCell`).
- **Secrets:** `application.properties` is git-ignored; only the `.example` file is tracked.

Known limits (documented, not hidden): Favorites and some older read endpoints still accept an
id from the request; credentials and ratings are self-reported and unverified.

## Error handling

- Every controller turns failures into a JSON `{ "message": ... }` with a suitable status:
  400 for bad input, 401 for not logged in, 403 for not allowed, 404 for not found,
  429 for too many requests, 500 for server faults (details are logged, not sent).
- `MatchController` and `RatingController` have `@ExceptionHandler` methods; services throw
  `IllegalArgumentException` with a message written for the user.
- File problems are wrapped (`UncheckedIOException`) and reported as a plain message.
  If the report file cannot be written, the ranking still returns.
- The frontend shows each message next to the form and handles an unreachable server.

## Tests

`.\mvnw.cmd test` in `backend`. New for Version 3: `MatchScorerTest`, `MatchWeightsTest`,
`ZipLocatorTest`, `MatchingServiceTest`, `MatchRateLimiterTest`, `MatchReportServiceTest`,
`RatingServiceTest`.

## Project layout

    backend/    Spring Boot application (controller, service, repository, model)
    frontend/   React application
    database/   schema.sql and upgrade scripts
    docs/       this documentation
