package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.*;
import com.homeimprove.backend.service.ScheduledJobService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;

/**
 * REST endpoints for job scheduling (/api/scheduled-jobs).
 * <ul>
 *   <li>GET: the logged-in customer's or contractor's accepted jobs and when they are scheduled</li>
 *   <li>PUT /{quoteId}: the contractor schedules or moves a job (checked against working hours, days off and other jobs)</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/scheduled-jobs")
@CrossOrigin(origins = "http://localhost:5173", allowCredentials = "true")
public class ScheduledJobController {
    private static final Logger log = LoggerFactory.getLogger(ScheduledJobController.class);
    private final ScheduledJobService service;

    public ScheduledJobController(ScheduledJobService service) { this.service = service; }

    private Long userId(HttpServletRequest request) {
        if (!request.getParameterMap().isEmpty())
            throw new IllegalArgumentException("Schedule endpoints do not accept query parameters.");
        var session = request.getSession(false);
        return session == null ? null : (Long) session.getAttribute("userId");
    }

    private Long writer(HttpServletRequest request) {
        if (!"TradeMon".equals(request.getHeader("X-Requested-With")))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Use the Trade-mon client to change your schedule.");
        return userId(request);
    }

    @GetMapping
    public ResponseEntity<?> list(HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.list(userId(request)));
    }

    @PutMapping(value = "/{quoteId}", consumes = "application/json")
    public ResponseEntity<?> save(@PathVariable long quoteId, @RequestBody ScheduleJobRequest body,
                                   HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.save(writer(request), quoteId, body));
    }

    // Keep the previous route as an alias for clients already using it.
    public record CancelScheduleRequest(Long version) {}

    @PostMapping(value = {"/{quoteId}/cancel-schedule", "/{quoteId}/cancel"}, consumes = "application/json")
    public ResponseEntity<?> cancelScheduledJob(@PathVariable long quoteId, @RequestBody CancelScheduleRequest body,
                                    HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(service.cancelScheduledJob(writer(request), quoteId, body.version()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> invalid(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("message", error.getMessage()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> denied(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", error.getReason()));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<?> malformed() {
        return ResponseEntity.badRequest().body(Map.of("message", "Invalid schedule data. Use ISO dates and 24-hour working hours."));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<?> databaseError(DataAccessException error) {
        log.error("Contractor schedule database operation failed", error);
        return ResponseEntity.internalServerError().body(Map.of("message", "Could not save or load your schedule. Please try again later."));
    }
}
