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
    @PostMapping
    public ResponseEntity<?> submitRating(@RequestBody Rating body, HttpServletRequest request) {
        var session = request.getSession(false);
        Long userId = session == null ? null : (Long) session.getAttribute("userId");
        Rating saved = ratingService.submit(userId, body.getContractorId(), body.getStars(), body.getComment());
        return ResponseEntity.ok(saved);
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
