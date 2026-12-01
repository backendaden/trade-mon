package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.Rating;
import com.homeimprove.backend.service.RatingService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * REST endpoints for ratings (/api/ratings).
 * <ul>
 *   <li>POST: rate a contractor (only after they completed a job for you; a new rating replaces the old)</li>
 *   <li>GET /mine: your finished jobs and the rating you gave each</li>
 *   <li>GET ?contractorId=: a contractor's public reviews</li>
 *   <li>DELETE /{id}: delete your own rating</li>
 * </ul>
 * Error handlers below turn each failure into a JSON message with the right status.
 */
@CrossOrigin(origins = "http://localhost:5173", allowCredentials = "true")
@RestController
@RequestMapping("/api/ratings")
public class RatingController {

    private static final Logger log = LoggerFactory.getLogger(RatingController.class);

    private final RatingService ratingService;

    public RatingController(RatingService ratingService) {
        this.ratingService = ratingService;
    }

    /** The rating belongs to the logged-in customer. A customerId in the body is ignored. */
    @PostMapping(headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> submitRating(@RequestBody Rating body, HttpServletRequest request) {
        var session = request.getSession(false);
        Long userId = session == null ? null : (Long) session.getAttribute("userId");
        Rating saved = ratingService.submit(userId, body.getContractorId(), body.getStars(), body.getComment());
        return ResponseEntity.ok(saved);
    }

    /** The logged-in customer's finished jobs and the rating given for each. */
    @GetMapping("/mine")
    public ResponseEntity<?> mine(HttpServletRequest request) {
        return ResponseEntity.ok(ratingService.rateableJobs(userId(request)));
    }

    /** Public reviews of one contractor. */
    @GetMapping
    public ResponseEntity<?> reviews(@RequestParam Long contractorId) {
        return ResponseEntity.ok(ratingService.reviewsOf(contractorId));
    }

    @DeleteMapping(value = "/{id}", headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> delete(@PathVariable Long id, HttpServletRequest request) {
        ratingService.delete(userId(request), id);
        return ResponseEntity.ok(Map.of("message", "Your rating was deleted."));
    }

    private static Long userId(HttpServletRequest request) {
        var session = request.getSession(false);
        return session == null ? null : (Long) session.getAttribute("userId");
    }

    @ExceptionHandler(SecurityException.class)
    ResponseEntity<?> denied(SecurityException e) {
        return ResponseEntity.status(401).body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<?> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<?> databaseError(DataAccessException e) {
        log.error("Could not save rating", e);
        return ResponseEntity.internalServerError().body(Map.of("message", "Your rating could not be saved. Please try again."));
    }
}
