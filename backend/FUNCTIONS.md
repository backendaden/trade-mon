# Backend functions and features (Version 4)

This file sits in the `backend` folder next to the code. It lists what the backend does and
the Java functions behind each use case, so everything can be found in one place. Class names
are under `src/main/java/com/homeimprove/backend/`. Every function is called by a screen in
the React app, so it can be demonstrated live.

## What the backend contains

| Feature | Endpoints | Main classes |
|---|---|---|
| Accounts and login | `POST /api/users/signup`, `/login`, `/logout`, `PUT` and `DELETE /api/users/{id}` | `UserController`, `AccountService`, `AccountDeletionService` |
| Contractor work photos | `GET /api/work-photos/{id}` | `WorkPhotoController`, `WorkPhotoService` |
| Project requests | `/api/project-requests` (create, list, view, edit, delete) | `ProjectRequestController`, `ProjectRequestService` |
| Quotes | `/api/quotes` (send, edit, list, accept, decline, withdraw) | `QuoteController`, `QuoteService` |
| Contracts and e-signature | `/api/contracts` (create, sign, decline) | `ContractController`, `ContractService`, `DocusealClient`, `ContractDocument` |
| Job status | `/api/job-status` | `JobStatusController`, `JobStatusService` |
| Material estimates | `/api/material-estimates` (create, list, delete) | `MaterialEstimateController`, `MaterialEstimateService` |
| Availability and days off | `/api/contractor-schedule` (create, list, view, edit, delete) | `ContractorScheduleController`, `ContractorScheduleService` |
| Favorites | `/api/favorites` | `FavoriteController`, `FavoriteService` |
| Ratings | `/api/ratings` (create/replace, list mine, list a contractor's, delete) | `RatingController`, `RatingService` |
| Matching (see `../docs/MATCHING.md`) | `/api/match/...` | `MatchController`, `MatchingService`, `AvailabilityService` and helpers |

Tests are in `src/test/java`: `AccountServiceTest`, `ContractServiceTest`, `ContractControllerTest`,
`MaterialEstimateServiceTest`, `MaterialEstimateControllerTest`, `MaterialEstimateViewTest`,
`JobStatusTest`, `SkillMatcherTest`, `RatingServiceTest`, `AvailabilityServiceTest`, `AccountDeletionTest` and the matching tests.


## 1. Core use case functions (user input and database)

| # | Function | Class | Use case |
|---|---|---|---|
| 1 | `signup(request, photos)` | `AccountService` | A new customer or contractor creates an account: validates every field, hashes the password, saves the user and photos |
| 2 | `login(request)` | `AccountService` | Finds the account by username or email and checks the BCrypt hash |
| 3 | `open(request)` | `ProjectRequestService` | A customer posts a project request |
| 4 | `findOpenForContractor(contractorId)` | `ProjectRequestService` | A contractor sees the open projects in their trade |
| 5 | `submit(request)` | `QuoteService` | A contractor sends a quote on a project |
| 6 | `accept(quoteId, customerId)` | `QuoteService` | A customer accepts one quote; the others on that project are declined and the project closes |
| 7 | `save(request)` | `FavoriteService` | A customer saves a contractor |
| 8 | `submit(customerId, contractorId, stars, comment)` | `RatingService` | A customer rates a contractor, **only after that contractor completed a job for them** (one rating per pair; a new one replaces the old) |
| 9 | `create(contractorId, request)` | `ContractService` | A contractor drafts a contract for an accepted quote |
| 10 | `sign(contractId, userId, fullName, agreed)` | `ContractService` | Each party signs in turn |
| 11 | `update(userId, quoteId, change)` | `JobStatusService` | A contractor changes a job's status (scheduled, in progress, on hold, completed); saved in one database transaction |
| 12 | `view(userId)` | `JobStatusService` | A customer or contractor sees their jobs with each job's status history |
| 13 | `submit(userId, request)` | `MaterialEstimateService` | A contractor saves a material estimate; each line is checked and the total is calculated |
| 14 | `visibleEstimates(userId)` | `MaterialEstimateService` | Lists the estimates the user is allowed to see |
| 14a | `update(id, customerId, request)` / `delete(id, customerId)` | `ProjectRequestService` | The owner edits or deletes an open project (trade locked once quoted; awarded projects are kept) |
| 14b | `decline(quoteId, customerId)` / `withdraw(quoteId, contractorId)` | `QuoteService` | A customer declines one quote; a contractor withdraws an unanswered quote |
| 14c | `delete(userId, estimateId)` | `MaterialEstimateService` | A contractor deletes their own estimate while the project is open |
| 14d | `rateableJobs(customerId)` / `reviewsOf(contractorId)` / `delete(customerId, ratingId)` | `RatingService` | Finished jobs a customer can rate, a contractor's public reviews, deleting your own rating |
| 14e | `windowFor(contractorId, startDate)` | `AvailabilityService` | Free working days in the two weeks from a start date (weekly hours, days off, scheduled jobs) |
| 14f | `delete(sessionUserId, accountId, password)` | `AccountDeletionService` | A user deletes their own account; refused while they have accepted jobs, schedules or contracts |

## 2. File operations (contractor work photos)

| # | Function | Class | What it does |
|---|---|---|---|
| 15 | `check(photos)` | `WorkPhotoService` | Checks every uploaded photo before anything is saved: at most 5, at most 5 MB each, real JPEG/PNG/WebP by file header |
| 16 | `store(contractorId, photos, written)` | `WorkPhotoService` | Creates the upload folder if needed and copies each photo to disk with `Files.copy` |
| 17 | `fileFor(photo)` | `WorkPhotoService` | Finds a stored photo's file, refusing any path outside the upload folder |
| 18 | `deleteQuietly(files)` | `WorkPhotoService` | Removes files if a signup fails part way, so no orphans are left |

## 3. Security functions

| # | Function | Class | What it does |
|---|---|---|---|
| 19 | `encode` / `matches` (BCrypt), `requirePassword(...)` | `AccountService` | Password rules and one-way hashing; old plain-text rows are upgraded on first login |
| 20 | `requireUsername` / `requireEmail` / `requirePhone` / `requireZip` | `AccountService` | Validate and clean every signup field before it reaches the database |
| 21 | `startSession(request, userId)` | `UserController` | Starts a server session (30 minute timeout) and replaces any earlier one |
| 22 | `requireContractor(userId)` | `JobStatusService` | Only a logged-in contractor can change a job's status |
| 23 | `checkParty(contract, userId)` | `ContractService` | Only the two people on a contract can open or sign it |
| 24 | `accept(...)` ownership check | `QuoteService` | A customer can only accept a quote that was sent to them |
| 25 | `submit(...)` role and range checks | `RatingService` | Only customers rate, only contractors are rated, only after a completed job, stars 1 to 5, comment cleaned and limited |
| 25a | `canSeeQuotes(projectId, userId)` | `ProjectRequestService` | Only a project's owner can list all of its quotes (contractors cannot see each other's prices) |
| 25b | `secondsLocked` / `recordFailure` / `recordSuccess` | `LoginAttemptGuard` | Login lockout: 5 wrong passwords for an account (or 20 from one address) in 15 minutes give 429 Too Many Requests with Retry-After |
| 25c | `Created.at(path, id, body)` | `Created` (controller) | Every create answers 201 Created with a Location header pointing at the new resource (see `../docs/API.md`) |

## 4. Error handling functions

| # | Function | Class | What it does |
|---|---|---|---|
| 26 | `denied`, `invalid`, `malformed`, `databaseError` | `JobStatusController` | Turn failures into a JSON message with the right status (401, 403, 400, 500); database details are logged, not shown |
| 27 | `denied`, `invalid`, `databaseError` | `RatingController` | Same for ratings |
| 28 | `signup` / `login` error paths | `UserController` | 400 with a plain message for bad input, 401 for a wrong password, 429 while locked out |

## 5. Collections instead of vectors and pointers

Java has no raw pointers, so object references and the collection classes play that role:

| C++ idea | Java used here | Where |
|---|---|---|
| `std::vector` | `ArrayList` / `List` | `WorkPhotoService.check` (list of checked photos), `ProjectRequestService.findOpenForContractor` (list of responses), `JobStatusService.view` (jobs and their history) |
| `std::set` | `Set.of(...)` | `JobStatusService` (the four valid statuses) |
| Pointer that may be null | `Optional<T>` | `WorkPhotoService.fileFor`, `AccountService.login` |

---

## Contractor matching

Matching has its own functions, tests and write-up in `../docs/MATCHING.md`. In Version 4 it
filters and scores by availability, and each criterion has its own 1 to 5 importance setting
that never moves the others:

`MatchingService.run`, `MatchScorer`, `MatchWeights` (`fromImportance`, `importanceMap`),
`AvailabilityService.windowFor`, `ZipLocator.milesBetween` and
`MatchReportService.save`/`history`/`exportCsv` (which also read and write files), plus
`MatchRateLimiter.tryAcquire` as a security function.
