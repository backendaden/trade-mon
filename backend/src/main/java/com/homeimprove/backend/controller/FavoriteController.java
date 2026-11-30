package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.FavoriteRequest;
import com.homeimprove.backend.service.FavoriteService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * A customer's saved contractors. Who is asking comes from the login session,
 * never from a customerId in the request, so nobody can read or change someone
 * else's saved list by sending a different id.
 */
@CrossOrigin(origins = "http://localhost:5173", allowCredentials = "true")
@RestController
@RequestMapping("/api/favorites")
public class FavoriteController {

    private final FavoriteService favoriteService;

    public FavoriteController(FavoriteService favoriteService) {
        this.favoriteService = favoriteService;
    }

    private static Long sessionUserId(HttpServletRequest request) {
        var session = request.getSession(false);
        return session == null ? null : (Long) session.getAttribute("userId");
    }

    @GetMapping
    public ResponseEntity<?> list(HttpServletRequest request) {
        Long customerId = sessionUserId(request);
        if (customerId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in to see your saved contractors."));
        }
        try {
            return ResponseEntity.ok(favoriteService.findForCustomer(customerId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping(headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> save(@RequestBody FavoriteRequest request, HttpServletRequest httpRequest) {
        Long customerId = sessionUserId(httpRequest);
        if (customerId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in to save a contractor."));
        }
        request.setCustomerId(customerId);
        try {
            return ResponseEntity.ok(favoriteService.save(request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @DeleteMapping(headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> remove(@RequestBody FavoriteRequest request, HttpServletRequest httpRequest) {
        Long customerId = sessionUserId(httpRequest);
        if (customerId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in to change your saved list."));
        }
        request.setCustomerId(customerId);
        try {
            favoriteService.remove(request);
            return ResponseEntity.ok(Map.of("message", "Contractor removed from your saved list."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
