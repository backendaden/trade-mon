# How Trade-Mon matching works

Matching is the core of Trade-Mon: it decides which contractors a customer sees first.
This document walks through the whole process, with a worked example from the sample data.

Code: `MatchingService` (the process), `MatchScorer` (the scoring rules), `MatchWeights`
(how much each part counts), `AvailabilityService` (free days), `ZipLocator` (distance),
`SkillMatcher` (skills), `MatchReportService` (saved history), `MatchController` (the HTTP
endpoints). Frontend: `MatchControls.jsx` (the settings), `matchMath.js` (instant re-ranking).

## The process

A customer picks a trade and a ZIP code, and can add a job description, a search radius,
an earliest start date, a sort order and how important each part of the match is. The
backend then:

1. **Validates** every input (`MatchQuery.validated`): the trade must be one of the five
   supported trades, the ZIP must be 5 digits, the description is capped at 1,000
   characters with control characters removed, the radius is 1 to 500 miles, the start
   date is today to 365 days ahead, and the weights must be numbers from 0 to 100 that do
   not all equal zero.
2. **Finds candidates:** every contractor in the trade (`UserRepository.findByRoleAndTrade`).
3. **Measures distance** from the customer's ZIP to each contractor's service-area ZIP
   (`ZipLocator.milesBetween`, haversine great-circle distance).
4. **Applies the radius**, if one was set, and removes contractors outside it.
5. **Filters by availability** (`AvailabilityService.windowFor`): contractors with no free
   working day in the 14 days from the start date are removed before scoring.
6. **Scores each contractor** on seven criteria, each from 0 to 100 (table below).
7. **Applies the weights** and adds up the points (`MatchScorer.combine`).
8. **Ranks** the contractors and writes a plain-English reason for each rank.
9. **Saves the run** (when the customer is logged in) to the match history files.

Every step is written into the response (`MatchRun.steps`) and shown on screen in
"How this ranking was made", with a count of contractors kept at each stage:
in this trade, within your radius, free in your 2 weeks, ranked.

## Availability

`AvailabilityService` reads what contractors already keep on the Availability and Schedule
pages:

| Source | Table | Effect |
|---|---|---|
| Weekly working days | `contractor_availability` | Only days marked available count |
| Days off / vacations | `contractor_time_off` | Those dates are not free |
| Scheduled jobs | `scheduled_jobs` | Every date a job covers is not free |

It looks at the 14 days from the customer's start date (today if none is given). A day is
**free** when it is a working day, is not a day off and has no scheduled job. A contractor who
never set weekly hours is treated as working Monday to Friday, and both the result card and
the steps say so.

- **Filter:** 0 free days means the contractor is left out (the milestone's "filter by trade
  and availability before scoring").
- **Score:** free days with 10 or more = 100 (`MatchScorer.availabilityScore`).
- **Card:** "8 free days in 2 weeks, first Mon, Nov 30".
- **Sort:** "Soonest available" orders by the first free day, then by most free days.

A scheduled job blocks its whole day, even when it only takes part of it. That keeps the rule
simple and errs on the side of not promising time the contractor may not have.

## The seven criteria

| Criterion | Score (0 to 100) | Default importance |
|---|---|---|
| Distance | 100 at 0 miles, falling in a straight line to 0 at 50 miles or more | 3 |
| Skills | 70 points for the first skill that matches the job description, +15 for each extra skill, plus up to 30 for words shared with the contractor's bio (capped at 100) | 2 |
| Experience & credentials | years of experience (20 years or more = 70) plus 10 each for a license, insurance and a business registration on the profile | 2 |
| Reviews | smoothed average stars (below) as a share of 5 | 2 |
| Track record | quotes accepted on Trade-Mon, with 10 or more = 100 | 1 |
| Availability | free working days in the two weeks from the start date, with 10 or more = 100 | 2 |
| Workmanship | With `ANTHROPIC_API_KEY`: Claude's review of the contractor's work photos against a fixed rubric (paint and caulk edges, alignment of tiles and trim, gaps and seams, finish, neatness; 20 points each). Without a key (free): starts at 50, +8 for each quality word in a review (neat, level, clean, straight...), −12 for each problem word (sloppy, crooked, cracked...), +2.5 per work photo up to 4; kept between 0 and 100 (`RuleEstimator`). Contractors with neither count as a neutral 50 | 2 |

**Workmanship scoring.** `WorkmanshipService` re-scores a contractor in the background whenever
their work photos change (sign-up, add, delete), after the change is committed, and stores the
score and a one-line note in `users.workmanship_score` / `workmanship_notes`. Photos are scaled
down to 1,568 px before sending. If the photos do not show finished work, the score stays empty
(neutral 50). A failed call keeps the previous score.

**Smoothed rating.** A contractor starts at 3.0 stars with the weight of 3 reviews, and real
reviews move it from there: `(3.0 × 3 + sum of stars) / (3 + number of reviews)`. One 5-star
review is worth less than twenty 4.8-star reviews, and a contractor with no reviews is
neutral (60 out of 100) rather than penalized or boosted. Reviews can only come from
customers whose job with that contractor was marked **completed** (see `RatingService`).

**Skills only count with a description.** With no job description there is nothing to match, so
the skills share is spread over the other five criteria in the same proportions.

**Credentials are shown but never scored.** License, insurance and registration are
self-reported and unverified, so they appear as labels and do not change the score.

## Importance (1 to 5) and the sliders

Each criterion has two controls that set the **same** number:

- **Importance buttons, Off and 1 to 5.** Importance `n` is a weight of `n × 20`
  (`MatchWeights.fromImportance`), so 5 = 100 and Off = 0.
- **A slider from 0 to 100** for finer control. The number next to it is that criterion's own
  setting, and the importance button that matches it lights up.

**Moving one setting never changes another.** Earlier versions showed each slider as a share
of 100, so raising one made every other number drop. Now each criterion keeps exactly the value
the customer gave it; the run echoes them back unchanged (`MatchRun.requestedWeights`, and
`MatchRun.importance` for the 1 to 5 ratings).

Only the final score turns the settings into shares: each criterion's share is its setting
divided by the total of all seven (`MatchWeights.normalized`). That makes the score a weighted
average out of 100, so a criterion rated 5 counts five times as much as one rated 1. The
shares are shown once, after the run, as "Share of the final score" in the pipeline panel.

Each criterion's **points** are `score × share / 100`, and the points add up to the overall
score. The Matches page shows this per contractor in "How this score was made".

Changing a setting re-ranks instantly in the browser (`frontend/src/js/matchMath.js` repeats the
same arithmetic using the scores the server sent). Pressing **Find matches** runs it on the
server again and saves it.

## Ranking and ties

Results are sorted by overall score. Ties are broken by rating score, then years of
experience, then username, so the order never changes between runs. The customer can also
sort by closest, highest rated, most experienced or soonest available.

## Worked example

Sample data (`database/sample_data.sql`). A customer at ZIP 16001 asks for a Plumbing
contractor and writes "Kitchen sink is leaking under the cabinet". Default importance
(3, 2, 2, 2, 1, 2, 2), which gives shares of 21.4% for distance, 14.3% each for skills,
experience, reviews, availability and workmanship, and 7.1% for track record.

1. Two Plumbing contractors: dave_plumbing and bergen_pipes.
2. bergen_pipes has a three-week repipe scheduled from two days ago, so they have no free day in
   the next 14 days and are **removed by the availability filter**.
3. dave_plumbing works Monday to Friday and has two days off this week: 8 free days.

| Criterion | What was measured | Score | Share | Points |
|---|---|---|---|---|
| Distance | 16.1 miles | 67.8 | 21.4% | 14.5 |
| Skills | matches "Leak repair" | 80 | 14.3% | 11.4 |
| Experience & credentials | 12 years + license, insurance, registration | 72 | 14.3% | 10.3 |
| Reviews | one 5-star review → smoothed 3.5 stars | 70 | 14.3% | 10.0 |
| Track record | 1 accepted job | 10 | 7.1% | 0.7 |
| Availability | 8 free days | 80 | 14.3% | 11.4 |
| Workmanship | no AI key; review says "tidy", no work photos: 50 + 8 | 58 | 14.3% | 8.3 |
| **Total** | | | | **66.7** |

The Matches page explains it in words: "Ranked #1 with 66.7 out of 100: 16.1 miles away;
matches Leak repair; 12 years of experience; 5.0 stars from 1 review; 1 accepted job; 8 free
days in the next two weeks, first on ...; workmanship 58/100. Strongest on skills, weakest on track record."

Raising Availability to 5 changes only Availability's setting (40 → 100). The others stay at
60, 40, 40, 40 and 20; the shares are recalculated from the new total.

## ZIP codes and distance

`src/main/resources/zip-centroids.csv` lists `zip,lat,lon` rows, loaded into a `HashMap` when the
server starts. It ships with the demo area (Butler and Pittsburgh, PA). A ZIP that is not in the
file has no known location, so that contractor's distance is **estimated** from how close the
ZIP numbers are (the older rule), the result says `distanceEstimated`, and the radius filter
does not remove them. To cover more of the country, replace the file with a full ZIP list in
the same format (for example the free US Census ZCTA gazetteer).

## Match history and reports

Every run by a logged-in customer is saved under `uploads/match-reports/` (folder set by
`app.matches.dir`): one row per contractor appended to `match-history.csv`, and a printable
`report-<runId>.txt` that includes the start date and importance ratings. The **Match history**
page lists a customer's runs and can show the report or download the CSV. Files only ever
return the logged-in user's own runs. Rows saved before availability was added are still read
(their availability columns are blank).

## API

| Endpoint | Purpose |
|---|---|
| `GET /api/match/run?trade&zip&description&radius&sort&start&wDistance&wSkills&wExperience&wRating&wTrack&wAvailability&wWorkmanship&days` | Full run with 0 to 100 weights |
| `GET /api/match/run?trade&zip&importance=3,2,2,2,1,2,2` | Full run with 0 to 5 importance ratings, in the order distance, skills, experience, rating, track record, availability, workmanship (six ratings still work; workmanship then uses its default) |
| `GET /api/match?trade&zip` | Plain ranked list (older pages) |
| `GET /api/match/weights` | Default weights, default importance and what each criterion means |
| `GET /api/match/history` | The logged-in user's saved runs |
| `GET /api/match/history/{runId}/export` | One run as CSV |
| `GET /api/match/history/{runId}/report` | One run as a text report |
| `GET /api/project-requests/{id}/matches` | Matching for a saved project |

`sort` is one of `score`, `distance`, `rating`, `experience`, `availability`. `start` is a date
such as `2026-12-07`. `days` is the customer's own days, such as `mon,sat`: only those days count
as free (blank means any day). The Matches page sets it from the "Days that suit you" checkboxes.

## Tests

`MatchScorerTest`, `MatchWeightsTest`, `AvailabilityServiceTest`, `ZipLocatorTest`,
`MatchingServiceTest`, `MatchRateLimiterTest`, `MatchReportServiceTest`, `SkillMatcherTest`
(backend, `.\mvnw.cmd test` in `backend`), and `frontend/tests/match-controls.test.jsx`
(`npm test` in `frontend`), which checks that moving one setting leaves the others unchanged.
