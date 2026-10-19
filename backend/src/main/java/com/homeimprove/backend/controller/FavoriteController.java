package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.FavoriteRequest;
import com.homeimprove.backend.service.FavoriteService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@CrossOrigin(origins = "http://localhost:5173")
@RestController
@RequestMapping("/api/favorites")
public class FavoriteController {

    private final FavoriteService favoriteService;

    public FavoriteController(FavoriteService favoriteService) {
        this.favoriteService = favoriteService;
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestParam(required = false) Long customerId) {
        try {
            return ResponseEntity.ok(favoriteService.findForCustomer(customerId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping
    public ResponseEntity<?> save(@RequestBody FavoriteRequest request) {
        try {
            return ResponseEntity.ok(favoriteService.save(request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @DeleteMapping
    public ResponseEntity<?> remove(@RequestBody FavoriteRequest request) {
        try {
            favoriteService.remove(request);
            return ResponseEntity.ok(Map.of("message", "Contractor removed from your saved list."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
