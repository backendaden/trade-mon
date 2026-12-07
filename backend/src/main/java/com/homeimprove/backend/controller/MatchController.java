package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.MatchQuery;
import com.homeimprove.backend.model.MatchResult;
import com.homeimprove.backend.model.MatchRun;
import com.homeimprove.backend.service.MatchRateLimiter;
import com.homeimprove.backend.service.MatchReportService;
import com.homeimprove.backend.service.MatchScorer;
import com.homeimprove.backend.service.MatchWeights;
import com.homeimprove.backend.service.MatchingService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Matching endpoints.
 *
 *   GET /api/match                         plain ranked list (kept for older pages)
 *   GET /api/match/run                     full run: pipeline steps, weights and ranked results
 *                                          (wDistance..wWorkmanship 0-100, or importance=d,s,e,r,t,a,w 0-5; start=yyyy-MM-dd)
 *   GET /api/match/weights                 the default weights and what each criterion means
 *   GET /api/match/history                 the logged-in user's past runs
 *   GET /api/match/history/{id}/export     one run as a CSV download
 *   GET /api/match/history/{id}/report     one run as a printable text report
 *
 * Running a match is open to anyone (the Matches page works before an account
 * exists) but is rate limited. History and exports need a login and only ever
 * return the logged-in user's own runs.
 */
@CrossOrigin(origins = "${app.cors.allowed-origin:http://localhost:5173}", allowCredentials = "true")
@RestController
@RequestMapping("/api/match")
public class MatchController {

    private static final Logger log = LoggerFactory.getLogger(MatchController.class);

    private final MatchingService matchingService;
    private final MatchReportService reportService;
    private final MatchRateLimiter rateLimiter;

    public MatchController(MatchingService matchingService, MatchReportService reportService,
                           MatchRateLimiter rateLimiter) {
        this.matchingService = matchingService;
        this.reportService = reportService;
        this.rateLimiter = rateLimiter;
    }

    @GetMapping
    public List<MatchResult> getMatches(@RequestParam String trade, @RequestParam String zip,
                                        @RequestParam(required = false) String description,
                                        HttpServletRequest request) {
        throttle(request);
        return matchingService.findMatches(trade, zip, description);
    }

    @GetMapping("/run")
    public ResponseEntity<MatchRun> run(
            @RequestParam String trade,
            @RequestParam String zip,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) Integer radius,
            @RequestParam(required = false, defaultValue = "score") String sort,
            @RequestParam(required = false) Double wDistance,
            @RequestParam(required = false) Double wSkills,
            @RequestParam(required = false) Double wExperience,
            @RequestParam(required = false) Double wRating,
            @RequestParam(required = false) Double wTrack,
            @RequestParam(required = false) Double wAvailability,
            @RequestParam(required = false) Double wWorkmanship,
            @RequestParam(required = false) String importance,
            @RequestParam(required = false) java.time.LocalDate start,
            @RequestParam(required = false) String days,
            HttpServletRequest request) {
        throttle(request);
        // Either 0-100 weights (the sliders) or 0-5 importance ratings, e.g. importance=5,3,3,4,1,2,2
        MatchWeights weights = importance != null
                ? parseImportance(importance)
                : MatchWeights.fromOptional(wDistance, wSkills, wExperience, wRating, wTrack, wAvailability, wWorkmanship);
        MatchRun run = matchingService.run(new MatchQuery(trade, zip, description, weights, radius, sort, start,
                MatchQuery.parseDays(days)));

        Long userId = SessionAuthentication.userId(request);
        if (userId != null) {
            try {
                reportService.save(run, userId);
                run = run.withSaved(true);
            } catch (UncheckedIOException e) {
                // The ranking still works if the report file cannot be written.
                log.error("Could not save match run {}", run.runId(), e);
            }
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(run);
    }

    @GetMapping("/weights")
    public Map<String, Object> weights() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("weights", MatchWeights.defaults().normalized().asMap());
        Map<String, String> meaning = new LinkedHashMap<>();
        meaning.put("distance", "100 points at 0 miles, falling to 0 at " + (int) MatchScorer.SCORING_MILES + " miles.");
        meaning.put("skills", "How well the contractor's skills and bio fit the words in the project description.");
        meaning.put("experience", "Years of experience (" + MatchScorer.EXPERIENCE_CAP_YEARS + " or more = 70 points) plus 10 each "
                + "for a license, insurance and a business registration (self-reported, not verified).");
        meaning.put("rating", "Average stars, pulled toward 3.0 until a contractor has several reviews.");
        meaning.put("trackRecord", "Quotes accepted on TRADE-MON; " + MatchScorer.TRACK_RECORD_CAP_JOBS + " or more is full marks.");
        meaning.put("availability", "Free working days in the two weeks from your start date; "
                + MatchScorer.AVAILABILITY_CAP_DAYS + " or more is full marks. Fully scheduled contractors are left out.");
        meaning.put("workmanship", "How good the finished work is: an AI review of their work photos when AI is on, otherwise what "
                + "customers' reviews say about the work (neat, level, clean vs. sloppy, crooked) plus credit for "
                + "posting work photos; unrated contractors count as " + (int) MatchScorer.UNRATED_WORKMANSHIP + ".");
        body.put("meaning", meaning);
        body.put("importance", MatchWeights.defaults().importanceMap());
        body.put("pointsPerImportance", MatchWeights.POINTS_PER_IMPORTANCE);
        return body;
    }

    @GetMapping("/history")
    public ResponseEntity<?> history(@RequestParam(defaultValue = "20") int limit, HttpServletRequest request) {
        Long userId = SessionAuthentication.userId(request);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in to see your match history."));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(reportService.history(userId, Math.min(Math.max(limit, 1), 100)));
    }

    @GetMapping("/history/{runId}/export")
    public ResponseEntity<?> export(@PathVariable String runId, HttpServletRequest request) {
        Long userId = SessionAuthentication.userId(request);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in to export a match run."));
        }
        String csv = reportService.exportCsv(userId, runId);
        if (csv == null) {
            return ResponseEntity.status(404).body(Map.of("message", "That match run was not found."));
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"match-run-" + runId + ".csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }

    @GetMapping("/history/{runId}/report")
    public ResponseEntity<?> report(@PathVariable String runId, HttpServletRequest request) {
        Long userId = SessionAuthentication.userId(request);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in to read a match report."));
        }
        String text = reportService.readReport(userId, runId);
        if (text == null) {
            return ResponseEntity.status(404).body(Map.of("message", "That match report was not found."));
        }
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/plain; charset=UTF-8")).body(text);
    }

    /**
     * "5,3,3,4,1,2,2" in the order distance, skills, experience, rating, track record, availability,
     * workmanship. Six ratings (from before workmanship) are still accepted.
     */
    static MatchWeights parseImportance(String text) {
        String[] parts = text.split(",");
        if (parts.length != MatchWeights.KEYS.size() && parts.length != MatchWeights.KEYS.size() - 1) {
            throw new IllegalArgumentException("Give seven importance ratings from 0 to 5, separated by commas.");
        }
        int[] levels = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                levels[i] = Integer.parseInt(parts[i].trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Give seven importance ratings from 0 to 5, separated by commas.");
            }
        }
        return levels.length == 6
                ? MatchWeights.fromImportance(levels[0], levels[1], levels[2], levels[3], levels[4], levels[5])
                : MatchWeights.fromImportance(levels[0], levels[1], levels[2], levels[3], levels[4], levels[5], levels[6]);
    }

    private void throttle(HttpServletRequest request) {
        if (!rateLimiter.tryAcquire(request.getRemoteAddr())) {
            throw new TooManyMatchRequests();
        }
    }

    /** Thrown when a client runs matching too often. */
    static class TooManyMatchRequests extends RuntimeException {
    }

    /** Keep malformed numeric inputs out of the generic runtime-error handler. */
    @ExceptionHandler(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
    ResponseEntity<?> malformed() {
        return ResponseEntity.badRequest().body(Map.of("message", "Invalid search value. Check the radius, start date and weights."));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<?> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(TooManyMatchRequests.class)
    ResponseEntity<?> tooMany() {
        return ResponseEntity.status(429).body(Map.of("message", "Too many searches in a short time. Wait a minute and try again."));
    }

    @ExceptionHandler(UncheckedIOException.class)
    ResponseEntity<?> fileProblem(UncheckedIOException e) {
        log.error("Match report file problem", e);
        return ResponseEntity.internalServerError().body(Map.of("message", "The match history could not be read right now. Please try again."));
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<?> unexpected(RuntimeException e) {
        log.error("Matching failed", e);
        return ResponseEntity.internalServerError().body(Map.of("message", "Matching could not run right now. Please try again."));
    }
}
