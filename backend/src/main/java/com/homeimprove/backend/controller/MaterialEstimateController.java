package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.MaterialEstimateRequest;
import com.homeimprove.backend.service.MaterialEstimateService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

/**
 * REST endpoints for material estimates (/api/material-estimates).
 * <ul>
 *   <li>GET: the estimates the logged-in user may see</li>
 *   <li>GET /projects: open projects a contractor can estimate</li>
 *   <li>POST: a contractor saves an itemized estimate (the server works out the total)</li>
 *   <li>DELETE /{id}: a contractor deletes their own estimate while the project is open</li>
 * </ul>
 * Writes require the X-Requested-With: TradeMon header, which a cross-site form cannot send.
 */
@RestController
@RequestMapping("/api/material-estimates")
@CrossOrigin(origins = "${app.cors.allowed-origin:http://localhost:5173}", allowCredentials = "true")
public class MaterialEstimateController {
    private static final Logger log = LoggerFactory.getLogger(MaterialEstimateController.class);
    private final MaterialEstimateService service;
    public MaterialEstimateController(MaterialEstimateService service) { this.service = service; }

    @GetMapping
    public ResponseEntity<?> view(HttpServletRequest request) {
        if (!request.getParameterMap().isEmpty()) {
            throw new IllegalArgumentException("The estimates list does not accept query parameters.");
        }
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(service.visibleEstimates(SessionAuthentication.userId(request)));
    }

    /** One estimate, if the logged-in user may see it (its contractor, or the project's customer). */
    @GetMapping("/{id}")
    public ResponseEntity<?> one(@PathVariable Long id, HttpServletRequest request) {
        return service.visibleEstimates(SessionAuthentication.userId(request)).stream()
                .filter(estimate -> estimate.id().equals(id))
                .findFirst()
                .<ResponseEntity<?>>map(estimate -> ResponseEntity.ok()
                        .cacheControl(org.springframework.http.CacheControl.noStore()).body(estimate))
                .orElseGet(() -> ResponseEntity.status(404).body(Map.of("message", "That estimate was not found.")));
    }

    @GetMapping("/projects")
    public ResponseEntity<?> projects(HttpServletRequest request) {
        return ResponseEntity.ok(service.availableProjects(SessionAuthentication.userId(request)));
    }

    // JSON plus a required custom header prevents cross-site form submissions.
    @PostMapping(consumes = "application/json")
    public ResponseEntity<?> submit(@RequestBody MaterialEstimateRequest body,
                                   @RequestHeader(value = "X-Requested-With", defaultValue = "") String client,
                                   HttpServletRequest request) {
        if (!"TradeMon".equals(client)) {
            return ResponseEntity.status(403).body(Map.of("message", "Submit estimates using the Trade-mon form."));
        }
        var saved = service.submit(SessionAuthentication.userId(request), body);
        return Created.at("/api/material-estimates/{id}", saved.getId(), Map.of("id", saved.getId(), "totalCost", saved.getTotalCost(),
                "projectRequestId", saved.getProjectRequestId(), "message", "Material estimate submitted successfully."));
    }

    @PutMapping(value = "/{id}", consumes = "application/json")
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody MaterialEstimateRequest body,
            @RequestHeader(value = "X-Requested-With", defaultValue = "") String client,
            HttpServletRequest request) {
        if (!"TradeMon".equals(client)) return ResponseEntity.status(403).build();
        var saved = service.update(SessionAuthentication.userId(request), id, body);
        return ResponseEntity.ok(Map.of("id", saved.getId(), "totalCost", saved.getTotalCost(),
                "projectRequestId", saved.getProjectRequestId()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable Long id,
                                    @RequestHeader(value = "X-Requested-With", defaultValue = "") String client,
                                    HttpServletRequest request) {
        if (!"TradeMon".equals(client)) {
            return ResponseEntity.status(403).body(Map.of("message", "Delete estimates using the Trade-mon pages."));
        }
        service.delete(SessionAuthentication.userId(request), id);
        return ResponseEntity.ok(Map.of("message", "Material estimate deleted."));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> invalid(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("message", error.getMessage()));
    }
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> denied(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", error.getReason()));
    }
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<?> malformed() {
        return ResponseEntity.badRequest().body(Map.of("message", "Invalid estimate data. Check the project and numeric values."));
    }
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<?> databaseError(DataAccessException error) {
        log.error("Material estimate database operation failed", error);
        return ResponseEntity.internalServerError().body(Map.of("message", "Could not save or load the estimate data. Please try again later."));
    }
}
