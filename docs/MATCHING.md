# How Trade-Mon matching works

Matching is the core of Trade-Mon: it decides which contractors a customer sees first.
This document walks through the whole process, with a worked example.

Code: `MatchingService` (the process), `MatchScorer` (the scoring rules), `MatchWeights`
(how much each part counts), `ZipLocator` (distance), `SkillMatcher` (skills),
`MatchReportService` (saved history), `MatchController` (the HTTP endpoints).

## The process

A customer picks a trade and a ZIP code, and can add a job description, a search radius,
a sort order and their own weights. The backend then:

1. **Validates** every input (`MatchQuery.validated`): the trade must be one of the five
   supported trades, the ZIP must be 5 digits, the description is capped at 1,000
   characters with control characters removed, the radius is 1 to 500 miles, and the
   weights must be numbers from 0 to 100 that do not all equal zero.
2. **Finds candidates:** every contractor in the trade (`UserRepository.findByRoleAndTrade`).
3. **Measures distance** from the customer's ZIP to each contractor's service-area ZIP
   (`ZipLocator.milesBetween`, haversine great-circle distance).
4. **Applies the radius**, if one was set, and removes contractors outside it.
5. **Scores each contractor** on five criteria, each from 0 to 100 (table below).
6. **Applies the weights** and adds up the points (`MatchScorer.combine`).
7. **Ranks** the contractors and writes a plain-English reason for each rank.
8. **Saves the run** (when the customer is logged in) to the match history files.

Every step is written into the response (`MatchRun.steps`) and shown on screen in
"How this ranking was made".

## The five criteria

| Criterion | Score (0 to 100) | Default weight |
|---|---|---|
| Distance | 100 at 0 miles, falling in a straight line to 0 at 50 miles or more | 30% |
| Skills | 70 points for the first skill that matches the job description, +15 for each extra skill, plus up to 30 for words shared with the contractor's bio (capped at 100) | 20% |
| Experience | years of experience, with 20 years or more = 100 | 20% |
| Reviews | smoothed average stars (below) as a share of 5 | 20% |
| Track record | quotes accepted on Trade-Mon, with 10 or more = 100 | 10% |

**Smoothed rating.** A contractor starts at 3.0 stars with the weight of 3 reviews, and real
reviews move it from there: `(3.0 × 3 + sum of stars) / (3 + number of reviews)`. One 5-star
review is worth less than twenty 4.8-star reviews, and a contractor with no reviews is
neutral (60 out of 100) rather than penalized or boosted.

**Skills only count with a description.** With no job description there is nothing to match, so
the skills share is spread over the other four criteria in the same proportions.

**Credentials are shown but never scored.** License, insurance and registration are
self-reported and unverified, so they appear as labels and do not change the score.

## Weights

The weights are percentages. Whatever the customer sets is scaled to add up to exactly 100
(`MatchWeights.normalized`). Each criterion's **points** are `score × weight / 100`, and the
points add up to the overall score. The Matches page shows this per contractor in
"How this score was made".

Moving a slider re-ranks instantly in the browser (`frontend/src/js/matchMath.js` repeats the
same arithmetic using the scores the server sent). Pressing **Find matches** runs it on the
server again and saves it.

## Ranking and ties

Results are sorted by overall score. Ties are broken by rating score, then years of
experience, then username, so the order never changes between runs. The customer can also
sort by closest, highest rated or most experienced.

## Worked example

Sample data. A customer at ZIP 16001 asks for a Plumbing contractor and writes
"Kitchen sink is leaking under the cabinet". Default weights.

| Contractor | Distance | Skills | Experience | Reviews | Track | Score |
|---|---|---|---|---|---|---|
| dave_plumbing (16057, 12 yrs, 4 reviews averaging 4.75, skill "Leak repair") | 16.1 mi → 67.8 | 80 | 60 | 80 | 0 | 64.3 |
| metro_rooter (15237, 20 yrs, no reviews) | 21.6 mi → 56.9 | 0 | 100 | 60 | 0 | 49.1 |
| bergen_pipes (16127, 4 yrs, one 5-star review) | 22.6 mi → 54.9 | 0 | 20 | 70 | 0 | 34.5 |

dave_plumbing: `67.8×0.30 + 80×0.20 + 60×0.20 + 80×0.20 + 0×0.10 = 20.3 + 16.0 + 12.0 + 16.0 + 0 = 64.3`.

The Matches page explains it in words: "Ranked #1 with 64.3 out of 100: 16.1 miles away; matches
Leak repair; 12 years of experience; 4.8 stars from 4 reviews. Strongest on skills, weakest on
track record." Note that bergen_pipes' single 5-star review (70) is worth less than
dave_plumbing's four reviews (80).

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
`report-<runId>.txt`. The **Match history** page lists a customer's runs and can show the
report or download the CSV. Files only ever return the logged-in user's own runs.

## API

| Endpoint | Purpose |
|---|---|
| `GET /api/match/run?trade&zip&description&radius&sort&wDistance&wSkills&wExperience&wRating&wTrack` | Full run: steps, weights, ranked results |
| `GET /api/match?trade&zip` | Plain ranked list (older pages) |
| `GET /api/match/weights` | Default weights and what each criterion means |
| `GET /api/match/history` | The logged-in user's saved runs |
| `GET /api/match/history/{runId}/export` | One run as CSV |
| `GET /api/match/history/{runId}/report` | One run as a text report |
| `GET /api/project-requests/{id}/matches` | Matching for a saved project |

## Tests

`MatchScorerTest`, `MatchWeightsTest`, `ZipLocatorTest`, `MatchingServiceTest`,
`MatchRateLimiterTest`, `MatchReportServiceTest`, `SkillMatcherTest`. Run `.\mvnw.cmd test` in `backend`.
