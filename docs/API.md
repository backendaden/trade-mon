# TRADE-MON REST API

The backend (Spring Boot, `http://localhost:8080`) exposes a JSON REST API under `/api`. The
React frontend uses nothing else, so every screen in the app maps to the endpoints below.

## Conventions

**Methods.** `GET` reads, `POST` creates (or runs an action such as accept or sign), `PUT`
replaces an existing resource, and `DELETE` removes one.

**Request headers**

| Header | When | Why |
|---|---|---|
| `Content-Type: application/json` | Every request with a JSON body | Bodies are JSON, except sign-up and work photo uploads, which are `multipart/form-data` |
| `X-Requested-With: TradeMon` | Every request that changes data, and logging in | A browser will not send this custom header from another site, so cross-site form posts (CSRF) are refused. Logging in without it does not start a session |
| `Cookie: JSESSIONID=...` | Every request after logging in | The session cookie identifies the user; the user is never taken from an id in the URL or body |

**Response headers**

| Header | When |
|---|---|
| `Location` | On every `201 Created`: the URL of the new resource, which a `GET` can read back |
| `Retry-After` | On `429 Too Many Requests`: seconds to wait before trying again |
| `Cache-Control: no-store` | On personal data (contracts, estimates, schedules, your own profile), so browsers and proxies do not keep copies |
| `Content-Disposition: attachment` | On match history CSV exports |

**Status codes**

| Code | Meaning in this API |
|---|---|
| `200 OK` | Read, update or action succeeded; the body is the result |
| `201 Created` | A new resource was created; see the `Location` header |
| `204 No Content` | Succeeded with nothing to return (logging out) |
| `400 Bad Request` | Invalid input; `{"message": "..."}` says what to fix |
| `401 Unauthorized` | Not logged in, or the session expired (30 minutes idle) |
| `403 Forbidden` | Logged in, but not allowed (someone else's record, wrong role, missing `X-Requested-With`) |
| `404 Not Found` | The record does not exist or is not visible to you |
| `409 Conflict` | The change clashes with existing data (a schedule overlap, an account with active jobs) |
| `429 Too Many Requests` | Too many failed logins or matching runs; see `Retry-After` |
| `500 / 502 / 503` | Server, DocuSeal or database problem; the message is safe to show |

Every error body has the same shape: `{"message": "plain-English explanation"}`.

## Authentication

1. `POST /api/users/signup` or `POST /api/users/login` (with `X-Requested-With: TradeMon`)
   starts a server session and sets the `JSESSIONID` cookie (HttpOnly).
2. Each later request sends the cookie; the server reads the user and their role from the session.
3. `POST /api/users/logout` ends the session.

Passwords are stored as BCrypt hashes. Roles (`customer`, `contractor`) and ownership are
checked on every request: for example only a quote's contractor can edit it and only its
customer can accept it. **Login lockout:** five wrong passwords for one account within 15
minutes lock that account for the rest of the window, and twenty from one network address lock
that address (`LoginAttemptGuard`). The answer is `429` with `Retry-After` and never reveals
whether the account exists. Matching runs are limited to 30 a minute per client.

## Endpoints

### Accounts: `/api/users`

| Method | Path | Who | Purpose | Success |
|---|---|---|---|---|
| POST | `/signup` | anyone | Create an account (multipart: `account` JSON + up to 5 `photos`) and log in | 201, `Location: /api/users/{id}` |
| POST | `/login` | anyone | Log in with username or email + password | 200 (429 when locked) |
| POST | `/logout` | logged in | End the session | 204 |
| GET | `` | anyone | Public list of accounts (no email, phone or credentials) | 200 |
| GET | `/{id}` | that user | Your own full profile | 200 |
| PUT | `/{id}` | that user | Update your profile | 200 |
| DELETE | `/{id}` | that user | Delete your account (body `{"password": ...}`); 409 while you have jobs or contracts | 200 |

### Work photos: `/api/work-photos`

| Method | Path | Who | Purpose | Success |
|---|---|---|---|---|
| GET | `/{id}` | anyone | One work photo (image bytes) | 200 |
| POST | `` | contractor | Add photos (multipart) | 200 |
| DELETE | `/{id}` | its contractor | Remove a photo | 200 |

### Project requests: `/api/project-requests`

| Method | Path | Who | Purpose | Success |
|---|---|---|---|---|
| POST | `` | customer | Post a project (trade, description, ZIP, up to 4 + 4 photos) | 201, `Location: /api/project-requests/{id}` |
| GET | `?customerId=` / `?openForContractorId=` | owner / contractor | My projects, or open projects in my trade | 200 |
| GET | `/{id}` | anyone | One project | 200 |
| PUT | `/{id}` | owner | Edit an open project | 200 |
| DELETE | `/{id}` | owner | Delete an open project (and its quotes and estimates) | 200 |
| GET | `/{id}/quotes` | owner | All quotes on the project | 200 |
| GET | `/{id}/matches` | anyone | Matching for this project | 200 |
| POST | `/suggest` | customer | Suggest trade, project type and size from the description | 200 |
| POST | `/{id}/rough-materials` | owner | Build and save a rough materials list and cost range | 200 |
| POST | `/{id}/photos/import` | owner | Move photos saved in the browser onto the project | 200 |

### Quotes: `/api/quotes`

| Method | Path | Who | Purpose | Success |
|---|---|---|---|---|
| POST | `` | contractor | Send a quote | 201, `Location: /api/quotes/{id}` |
| GET | `?customerId=` / `?contractorId=` | that user | Quotes received or sent | 200 |
| GET | `/{id}` | its two parties | One quote | 200 |
| PUT | `/{id}` | its contractor | Edit an unanswered quote | 200 |
| DELETE | `/{id}` | its contractor | Withdraw an unanswered quote | 200 |
| POST | `/{id}/accept` | its customer | Accept (other quotes on the project are declined) | 200 |
| POST | `/{id}/decline` | its customer | Decline this quote | 200 |

### Material estimates: `/api/material-estimates`

| Method | Path | Who | Purpose | Success |
|---|---|---|---|---|
| GET | `` | logged in | Estimates you may see | 200 |
| GET | `/{id}` | its contractor or the project's customer | One estimate | 200 |
| GET | `/projects` | contractor | Open projects you can estimate | 200 |
| POST | `` | contractor | Save an itemized estimate (server computes totals) | 201, `Location: /api/material-estimates/{id}` |
| PUT | `/{id}` | its contractor | Replace an estimate while the project is open | 200 |
| DELETE | `/{id}` | its contractor | Delete an estimate while the project is open | 200 |

### Contracts: `/api/contracts`

| Method | Path | Who | Purpose | Success |
|---|---|---|---|---|
| POST | `` | contractor | Create a contract from an accepted quote | 201, `Location: /api/contracts/{id}` |
| GET | `` | logged in | Your contracts | 200 |
| GET | `/{id}` | its two parties | One contract | 200 |
| POST | `/{id}/sign` | its two parties | Sign by typing your full name (`{"fullName", "agreed"}`) | 200 |
| POST | `/{id}/decline` | the party whose turn it is to sign | Decline the contract | 200 |
| GET | `/{id}/signing-link` | its two parties | DocuSeal signing form (when DocuSeal is set up) | 200 |
| GET | `/{id}/signed-files` | its two parties | Signed PDF and audit trail from DocuSeal | 200 |

### Availability and days off: `/api/contractor-schedule`

| Method | Path | Who | Purpose | Success |
|---|---|---|---|---|
| GET | `/availability`, `/availability/{day}` | contractor | Weekly working days and hours | 200 |
| POST | `/availability` | contractor | Add a working day | 201, `Location: .../availability/{day}` |
| PUT | `/availability/{day}` | contractor | Change a day's hours | 200 |
| DELETE | `/availability/{day}` | contractor | Remove a day | 200 |
| GET | `/time-off`, `/time-off/{date}` | contractor | Days off | 200 |
| POST | `/time-off` | contractor | Add a day off | 201, `Location: .../time-off/{date}` |
| PUT | `/time-off/{date}` | contractor | Move a day off | 200 |
| DELETE | `/time-off/{date}` | contractor | Remove a day off | 200 |

Changes that would clash with a booked job answer `409 Conflict`.

### Scheduled jobs: `/api/scheduled-jobs`

| Method | Path | Who | Purpose | Success |
|---|---|---|---|---|
| GET | `` | logged in | Your accepted jobs and when they are booked | 200 |
| PUT | `/{quoteId}` | its contractor | Book or move a job (checked against hours, days off, other jobs; versioned) | 200 |
| POST | `/{quoteId}/cancel` | its contractor | Cancel a booking | 200 |

### Job status: `/api/job-status`

| Method | Path | Who | Purpose | Success |
|---|---|---|---|---|
| GET | `` | contractor | Your assigned jobs | 200 |
| GET | `/view` | logged in | Your jobs with their status history | 200 |
| PUT | `/{id}` | its contractor | Post a new status (scheduled, in progress, on hold, completed) | 200 |

### Ratings: `/api/ratings`

| Method | Path | Who | Purpose | Success |
|---|---|---|---|---|
| POST | `` | customer | Rate a contractor after a completed job (a new rating replaces the old) | 200 |
| GET | `/mine` | customer | Your finished jobs and the rating you gave each | 200 |
| GET | `?contractorId=` | anyone | A contractor's reviews | 200 |
| DELETE | `/{id}` | its customer | Delete your rating | 200 |

### Favorites: `/api/favorites`

| Method | Path | Who | Purpose | Success |
|---|---|---|---|---|
| GET | `` | customer | Saved contractors | 200 |
| POST | `` | customer | Save a contractor (saving twice is harmless) | 200 |
| DELETE | `` | customer | Remove a saved contractor | 200 |

### Matching: `/api/match`

| Method | Path | Who | Purpose | Success |
|---|---|---|---|---|
| GET | `/run` | anyone | Full matching run: steps, weights, ranked contractors (see `MATCHING.md`) | 200 (429 when over the limit) |
| GET | `` | anyone | Plain ranked list | 200 |
| GET | `/weights` | anyone | Default weights and what each criterion means | 200 |
| GET | `/history` | logged in | Your saved runs | 200 |
| GET | `/history/{runId}/export` | that user | One run as CSV | 200 |
| GET | `/history/{runId}/report` | that user | One run as a text report | 200 |

## Example

```http
POST /api/quotes HTTP/1.1
Content-Type: application/json
X-Requested-With: TradeMon
Cookie: JSESSIONID=...

{"projectRequestId": 5, "jobTitle": "Bathroom floor tile", "description": "Retile the floor.",
 "price": 1250.00, "estimatedDays": 2, "hours": 14, "startDate": "2027-01-11"}
```

```http
HTTP/1.1 201 Created
Location: http://localhost:8080/api/quotes/15
Content-Type: application/json

{"id": 15, "status": "sent", "jobTitle": "Bathroom floor tile", ...}
```
