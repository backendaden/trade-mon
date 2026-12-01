package com.homeimprove.backend.controller;

import com.homeimprove.backend.service.JobStatusService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/**
 * REST endpoints for job status (/api/job-status).
 * <ul>
 *   <li>GET: a contractor's assigned jobs</li>
 *   <li>GET /view: a customer's or contractor's jobs, each with its full status history</li>
 *   <li>PUT /{id}: the contractor posts a new status (scheduled, in progress, on hold, completed)</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/job-status")
@CrossOrigin(origins = "http://localhost:5173", allowCredentials = "true")
public class JobStatusController {
    private static final Logger log = LoggerFactory.getLogger(JobStatusController.class);
    private final JobStatusService service;

    public JobStatusController(JobStatusService service) { this.service = service; }

    private Long userId(HttpServletRequest request) {
        var session = request.getSession(false);
        return session == null ? null : (Long) session.getAttribute("userId");
    }

    @GetMapping
    public ResponseEntity<List<JobStatusService.Job>> list(HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.list(userId(request)));
    }

    @GetMapping("/view")
    public ResponseEntity<JobStatusService.View> view(HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.view(userId(request)));
    }

    @PutMapping(value = "/{id}", consumes = "application/json")
    public ResponseEntity<?> update(@PathVariable long id, @RequestBody JobStatusService.Change change,
                                    @RequestHeader(value = "X-Requested-With", defaultValue = "") String client,
                                    HttpServletRequest request) {
        if (!"TradeMon".equals(client)) {
            return ResponseEntity.status(403).body(Map.of("message", "Use the Trade-mon job status form."));
        }
        return ResponseEntity.ok(service.update(userId(request), id, change));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> denied(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", e.getReason()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<?> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<?> malformed() {
        return ResponseEntity.badRequest().body(Map.of("message", "Invalid job status request. Check the submitted fields."));
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    ResponseEntity<?> databaseError(RuntimeException e) {
        log.error("Job status database operation failed", e);
        return ResponseEntity.internalServerError().body(Map.of("message", "Could not save or load the job status. Please try again."));
    }
}
