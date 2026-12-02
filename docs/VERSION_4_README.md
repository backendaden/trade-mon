# Trade-Mon: Code Version 4

Version 4 finishes the original statement of needs. It adds availability to matching, a
1 to 5 importance rating for each part of a match (with settings that no longer push each
other down), the "rate only after a completed job" rule, the missing create/read/update/
delete operations, example data for every feature, and updated setup instructions.

Setup is in the main `README.md`. Short version:

    psql -U postgres -f database/schema.sql        (database + example data)
    cd backend  && .\mvnw.cmd spring-boot:run       (API on :8080)
    cd frontend && npm install && npm run dev       (app on :5173)

Every example account uses the password `testpass` (list in `README.md`).

## What changed

### 1. Matching considers availability

- New `AvailabilityService` counts each contractor's **free working days** in the two weeks
  from the customer's chosen start date, using their weekly hours, days off and scheduled jobs.
- Contractors with **no free day are filtered out before scoring**, as the Milestone 1 design
  planned ("narrow candidates by trade and availability before scoring even begins").
- Availability is now the **sixth scored criterion** (10 or more free days = 100).
- New **Earliest start** date field and **Soonest available** sort on the Matches page.
- Each card shows "8 free days in 2 weeks, first Mon, Nov 30"; contractors who never set
  hours are marked "Mon-Fri assumed".

### 2. Priority ranking: 1 to 5 importance, and settings that stay put

- Each criterion has **Off, 1, 2, 3, 4, 5** importance buttons next to its slider. They set
  the same number (importance n = n × 20 on the 0 to 100 slider).
- **Moving one setting never changes another.** Before, each slider showed its share of 100,
  so raising one made the others drop. Now each slider shows its own value; the shares are
  worked out only for the final score and shown once, after the run.
- The server accepts the ratings directly too: `importance=3,2,2,2,1,2`.
- Defaults are on the 1 to 5 steps: distance 3, skills 2, experience 2, reviews 2, track
  record 1, availability 2.

### 3. Ratings only after a completed job

- `RatingService.submit` refuses a rating unless the customer has an accepted quote with that
  contractor whose latest job status is **completed**. The message says why.
- Ratings moved from the Matches page to **Job status → Rate your finished jobs**, which
  lists only finished jobs. Customers can submit, update or delete their rating there.
- The example data only has ratings on completed jobs.

### 4. Missing CRUD operations

| Entity | Added in Version 4 | Endpoint |
|---|---|---|
| Project requests | Update, delete (owner, while open; trade locked once quoted) | `PUT`, `DELETE /api/project-requests/{id}` |
| Quotes | Customer declines one quote; contractor withdraws an unanswered quote | `POST /api/quotes/{id}/decline`, `DELETE /api/quotes/{id}` |
| Ratings | List my finished jobs and ratings; list a contractor's reviews; delete my rating | `GET /api/ratings/mine`, `GET /api/ratings?contractorId=`, `DELETE /api/ratings/{id}` |
| Material estimates | Delete (owner, while the project is open) | `DELETE /api/material-estimates/{id}` |
| Users | Delete your own account (password required) | `DELETE /api/users/{id}` |

Each has a button in the app: Edit/Delete on **My projects**, Decline on **Quotes**, Withdraw on
**Quotes sent**, Delete on **Past estimates**, the rating section on **Job status**, and Delete
my account on **Profile**.

Already complete before Version 4 (unchanged): availability and days off (full CRUD), favorites
(create, list, delete), contracts (create, view, sign, decline), job status (create history
entries, view), profiles (create, view, update), work photos (create, view, delete).

Account deletion (**Profile → Delete my account**) is refused while the account has accepted
jobs, schedules or contracts, because those records belong to the other person too. Otherwise
the account goes with everything that is only its own: open projects and their quotes, quotes
sent, ratings, estimates, favorites, availability and work photos (`AccountDeletionService`).

### 5. Security fix found along the way

`GET /api/project-requests/{id}/quotes` returned every quote on a project to anyone. It now
answers only the project's owner, so contractors cannot see each other's prices.

### 6. Example data

`database/sample_data.sql`, loaded at the end of `schema.sql`: 4 customers, 10 contractors
(at least two in every trade), weekly hours, days off, a fully scheduled contractor, 8 projects,
14 quotes, job history in every status, ratings on completed jobs only, 2 contracts, a
material estimate and favorites. Dates are relative to the day it is loaded.

## Original requirements and use cases

From the statement of needs and the Milestone 1 increments:

| Requirement / use case | Status | Where |
|---|---|---|
| Customer registration and profile | Done | Sign up, Profile (`AccountService`) |
| Contractor registration and profile (5 trades, service area, experience, credentials, work photos) | Done | Sign up, Profile (`AccountService`, `WorkPhotoService`) |
| Project request posting with photos | Done, plus edit/delete in V4 | New project, My projects (`ProjectRequestService`) |
| Contractor bids (quotes) | Done, plus withdraw in V4 | Open projects, Submit quote, Quotes sent (`QuoteService`) |
| Trade and availability filtering | **Done in V4** | Matching (`MatchingService`, `AvailabilityService`) |
| Matching and scoring | Done, availability and 1 to 5 importance in V4 | Matches, Match history (`MatchingService`) |
| Quote comparison | Done, plus decline in V4 | Quotes (`QuoteService`) |
| Material cost entry, itemized materials and prices | Done, plus delete in V4 | Material estimate (`MaterialEstimateService`) |
| Customer cost view | Done | Past estimates, Quote details |
| Availability calendar | Done | Availability, Schedule (`ContractorScheduleService`, `ScheduledJobService`) |
| Job status tracking | Done | Job status, Update job status (`JobStatusService`) |
| E-signatures | Done | Contracts (`ContractService`, DocuSeal or typed name) |
| Ratings and reviews | **Rule added in V4: only after a completed job** | Job status (`RatingService`) |
| Favorites | Done | Saved (`FavoriteService`) |

## How to demo it

1. **Availability filter:** log in as `testuser`, open **Matches**, search Plumbing, ZIP 16001.
   Only dave_plumbing is ranked; the steps say 1 contractor was removed with no free day
   (bergen_pipes is fully scheduled).
2. **Independent settings:** drag Distance to 100 or click Availability **5**. The other
   numbers do not move; the ranking updates.
3. **Start date:** search General Carpentry with a start date one week out. oakwood_trim's
   free days drop because of their vacation week.
4. **Rating rule:** still as `testuser`, open **Job status**. Only the two completed jobs can
   be rated. Logged in as `maria_g` (job still in progress) there is nothing to rate.
5. **CRUD:** on **My projects** edit or delete the open tile project; on **Quotes** decline a
   quote; as `floorcraft`, withdraw a quote on **Quotes sent**.

## Code documentation

Every Java class has a comment at the top saying what it is for; controllers list each
endpoint they serve and repositories explain their queries and locks. `backend/FUNCTIONS.md`
maps the functions to use cases.

## Tests

Backend (`.\mvnw.cmd test` in `backend`, needs PostgreSQL running): 183 tests. New or updated
for Version 4: `AccountDeletionTest`, `AvailabilityServiceTest`, `MatchingServiceTest` (availability filter, sort,
unchanged weights, start date), `MatchWeightsTest` (importance), `RatingServiceTest`
(completed-job rule, delete), `MatchReportServiceTest`.

Frontend (`npm test` in `frontend`): 56 tests, including `match-controls.test.jsx`, which
checks that moving one slider or importance button leaves every other setting unchanged, and
`delete-account.test.jsx`.
