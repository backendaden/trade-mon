# Version 3 — Submit Material Estimate

## What changed

The existing form now posts real data to `POST /api/material-estimates`. A contractor selects an open project in their trade, adds materials, and submits. The Java service checks the authenticated account, project, and every material, calculates the total using `BigDecimal`, and saves the estimate and all items in a single database transaction. Success displays the database ID and server-calculated total, then clears the material rows. Failed submissions keep the entered values.

Project eligibility reuses the existing open-project rules: only open projects in the contractor's trade appear. Awarded projects are rejected. No quote is required first. Past-estimate viewing is a separate existing feature and was not changed.

No dependencies were added. The existing datasource and `ddl-auto=none` configuration are reused. There is no sample-data fallback for this feature or authentication.

### Added files

- `backend/src/main/java/com/homeimprove/backend/controller/MaterialEstimateController.java`: submission and project-list routes; readable HTTP errors.
- `backend/src/main/java/com/homeimprove/backend/service/MaterialEstimateService.java`: contractor/project checks, validation, calculation, transaction.
- `backend/src/main/java/com/homeimprove/backend/model/MaterialEstimateRequest.java`: request DTO; client identity and totals are not accepted as authoritative.
- `backend/src/main/java/com/homeimprove/backend/model/MaterialEstimate.java`: saved estimate header.
- `backend/src/main/java/com/homeimprove/backend/model/MaterialEstimateItem.java`: material value object mapped to the item table.
- `backend/src/main/java/com/homeimprove/backend/repository/MaterialEstimateRepository.java`: standard JPA repository.
- `database/add_material_estimates.sql`: two tables, foreign keys, validation constraints, and indexes. Re-running it is safe. It inserts no data.
- `backend/src/test/java/com/homeimprove/backend/service/MaterialEstimateServiceTest.java`: calculation, validation, authorization, and no-save-on-invalid-input tests.
- `backend/src/test/java/com/homeimprove/backend/controller/MaterialEstimateControllerTest.java`: HTTP, session identity, malformed JSON, safe database errors, and CORS tests.

### Modified files

- `frontend/src/pages/MaterialEstimate.jsx`: retains the existing form; adds project selection, real submission, pending/error states, and matching validation/rounding.
- `frontend/src/pages/MaterialEstimate.css`: applies the existing field styling to the project selector.
- `backend/src/main/java/com/homeimprove/backend/controller/UserController.java`: establishes a servlet session after successful existing login/signup; adds logout invalidation. Existing response bodies are unchanged.
- `frontend/src/pages/Login.jsx` and `Signup.jsx`: include session credentials and the client header.
- `frontend/src/components/AppShell.jsx`: the existing logout button now invalidates the server session.
- `frontend/src/js/demoServer.js`: material estimate and authentication requests always reach the actual backend, even if another feature activated demo mode.

## Security and validation

The original application verified passwords but returned only a browser-held user object. This feature uses a server session created only after successful authentication through the existing AccountService. The estimate endpoint derives contractor identity from that session, rechecks the account role in the database, requires JSON and `X-Requested-With: TradeMon`, and allows credentialed browser requests only from the existing `http://localhost:5173` origin. Sessions expire after 30 idle minutes; logout invalidates them. A missing/expired session returns 401; unauthorized roles/trades return 403. This does not retrofit authentication onto unrelated legacy endpoints.

- 1–100 materials per submission.
- Names: trimmed, required, maximum 100 characters.
- Quantities: greater than zero, at most 1,000,000, at most three decimal places.
- Unit costs: $0–$1,000,000, at most two decimal places.
- Descriptions: optional, trimmed, maximum 1,000 characters.
- Total: each quantity × unit cost rounds half-up to cents before summing; maximum $999,999,999,999.99.
- JPA binds database values; database errors return a generic message rather than SQL details.
- Submission is disabled while a request is pending. This is not a general idempotency mechanism: if a connection fails after a commit, verify the database before retrying.

## Setup and test locally

Use Java 21, PostgreSQL, and the project's existing Node/Maven setup. The source archive excludes dependencies, build outputs, Git history, and your private `application.properties`. Keep your original `backend/src/main/resources/application.properties`, or copy the existing `.example` file and supply your real database credentials. No configuration changes are needed for an already working database.

1. Back up your existing database. From the project root, apply **only the new migration** to that database (replace the database/user if your configuration differs):

   ```powershell
   psql -U postgres -d homeimprove -v ON_ERROR_STOP=1 -f database/add_material_estimates.sql
   ```

   Do not rerun `schema.sql` on your existing database. For a fresh database, create the existing tables using your team's setup, then apply this migration. The original schema contains legacy demo inserts; this feature does not require them.

2. Start the backend in `backend`:

   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

3. Start the frontend in `frontend`:

   ```powershell
   npm ci
   npm run dev
   ```

4. Open `http://localhost:5173`. Log in again (or sign up) using a real contractor account. An earlier browser-only login does not establish the new session. Use the same `localhost` hostname for frontend/backend.
5. Ensure a real customer has created an open project matching that contractor's trade through the existing New Project flow. Go to **New estimate**, select the project, and enter the actual material names, quantities, costs, and optional descriptions.
6. Submit. Check the confirmation ID and total. Verify the saved data in PostgreSQL using the returned ID:

   ```sql
   SELECT * FROM material_estimates WHERE id = <returned_id>;
   SELECT * FROM material_estimate_items
   WHERE estimate_id = <returned_id> ORDER BY item_index;
   ```

7. Try an empty name, zero/negative quantity, negative cost, too many decimal places, and an empty material list. These must not create rows. A zero unit cost and a blank description are valid. Use browser Network tools to edit/replay a request and verify server validation still rejects invalid data even when frontend validation is bypassed.
8. Confirm a request without the session returns 401, a customer session returns 403, and logout prevents later submission with the old session. Changing `contractorId` or `totalCost` in JSON cannot change the saved identity or total. If the project is awarded after the form loads, submission must fail.
9. Stop the backend and try submission. A connection error must appear; no fake success or browser-only estimate is created. Check persisted records before retrying an interrupted submission.

Run automated checks from `backend`:

```powershell
.\mvnw.cmd "-Dtest=AccountServiceTest,MaterialEstimateServiceTest,MaterialEstimateControllerTest" test
```

With the configured database available, run ` .\mvnw.cmd test` to include the existing application-context test. From `frontend`, run `npm run build`.

## Verification in this environment

- Java production and test source compilation passed with the project's existing dependencies.
- Frontend production build passed.
- All 17 existing account and new service/controller tests passed when executed through a temporary reflection runner because the machine's cached Maven Surefire plugin was incomplete. The runner invokes the existing JUnit assertions, per-test setup, and temporary-directory fields. No fallback runner or dependency changes were added to the project.
- Targeted lint checks pass for the changed React pages. The existing demo server has an unrelated `no-useless-assignment` warning/error; it was not rewritten.
- Live PostgreSQL/JPA persistence and full browser integration were **not verified**: sandbox network access blocked the isolated local database connection, and network permission was not granted. Your original database was not modified. Apply the migration and perform the manual checks above before treating this as fully integration-tested.

