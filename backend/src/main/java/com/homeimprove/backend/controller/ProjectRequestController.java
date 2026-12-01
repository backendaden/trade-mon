package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.ProjectRequestRequest;
import com.homeimprove.backend.model.ProjectRequestResponse;
import com.homeimprove.backend.service.MatchingService;
import com.homeimprove.backend.service.ProjectRequestService;
import com.homeimprove.backend.service.QuoteService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

/**
 * REST endpoints for project requests (/api/project-requests).
 * <ul>
 *   <li>POST: a customer posts a project</li>
 *   <li>GET ?customerId= / ?openForContractorId=: my projects, or open projects in my trade</li>
 *   <li>GET /{id}: one project</li>
 *   <li>PUT /{id} and DELETE /{id}: the owner edits or deletes an open project</li>
 *   <li>GET /{id}/matches: matching for this project</li>
 *   <li>GET /{id}/quotes: the project's quotes, owner only</li>
 *   <li>POST /{id}/photos/import: move photos saved in the browser onto the project</li>
 * </ul>
 */
@CrossOrigin(origins = "http://localhost:5173", allowCredentials = "true")
@RestController
@RequestMapping("/api/project-requests")
public class ProjectRequestController {

    private final ProjectRequestService projectRequestService;
    private final MatchingService matchingService;
    private final QuoteService quoteService;

    public ProjectRequestController(ProjectRequestService projectRequestService,
                                    MatchingService matchingService,
                                    QuoteService quoteService) {
        this.projectRequestService = projectRequestService;
        this.matchingService = matchingService;
        this.quoteService = quoteService;
    }

    private static Long sessionUserId(jakarta.servlet.http.HttpServletRequest request) {
        var session = request.getSession(false);
        return session == null ? null : (Long) session.getAttribute("userId");
    }

    @CrossOrigin(origins = "http://localhost:5173", allowCredentials = "true")
    @PostMapping(value = "/{id}/photos/import", consumes = "application/json", headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> importPhotos(@PathVariable Long id, @RequestBody java.util.List<String> photos,
                                         jakarta.servlet.http.HttpServletRequest request) {
        var session = request.getSession(false);
        Long userId = session == null ? null : (Long) session.getAttribute("userId");
        try { return ResponseEntity.ok(projectRequestService.importPhotos(id, userId, photos)); }
        catch (IllegalArgumentException e) { return ResponseEntity.badRequest().body(Map.of("message", e.getMessage())); }
    }

    @PostMapping(headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> open(@RequestBody ProjectRequestRequest request,
                                  jakarta.servlet.http.HttpServletRequest httpRequest) {
        Long customerId = sessionUserId(httpRequest);
        if (customerId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in to post a project."));
        }
        // The owner is whoever is logged in, never an id from the request body.
        request.setCustomerId(customerId);
        try {
            return ResponseEntity.ok(projectRequestService.open(request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    /**
     * The customerId/openForContractorId parameter selects which list (my
     * projects vs open projects I can quote); the id used is always the
     * session's, so nobody can list another account's projects.
     */
    @GetMapping
    public ResponseEntity<?> list(@RequestParam(required = false) Long customerId,
                                  @RequestParam(required = false) Long openForContractorId,
                                  jakarta.servlet.http.HttpServletRequest request) {
        Long userId = sessionUserId(request);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in to see your projects."));
        }
        try {
            if (customerId != null) {
                return ResponseEntity.ok(projectRequestService.findForCustomer(userId));
            }
            if (openForContractorId != null) {
                return ResponseEntity.ok(projectRequestService.findOpenForContractor(userId));
            }
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Pass either customerId or openForContractorId."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> findOne(@PathVariable Long id) {
        Optional<ProjectRequestResponse> project = projectRequestService.findById(id);
        if (project.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("message", "That project request no longer exists."));
        }
        return ResponseEntity.ok(project.get());
    }

    /** Matching runs against the saved request, not a search box. */
    @GetMapping("/{id}/matches")
    public ResponseEntity<?> matches(@PathVariable Long id) {
        Optional<ProjectRequestResponse> project = projectRequestService.findById(id);
        if (project.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("message", "That project request no longer exists."));
        }
        try {
            return ResponseEntity.ok(matchingService.findMatches(
                    project.get().getTrade(), project.get().getLocation(), project.get().getDescription()));
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Matching could not run for that project."));
        }
    }

    /** The owner edits an open project (description, ZIP code, and trade while there are no quotes). */
    @PutMapping(value = "/{id}", headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody ProjectRequestRequest body,
                                    jakarta.servlet.http.HttpServletRequest request) {
        try {
            return ResponseEntity.ok(projectRequestService.update(id, sessionUserId(request), body));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (org.springframework.web.server.ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", e.getReason()));
        }
    }

    /** The owner deletes an open project and the quotes and estimates sent for it. */
    @DeleteMapping(value = "/{id}", headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> delete(@PathVariable Long id, jakarta.servlet.http.HttpServletRequest request) {
        try {
            projectRequestService.delete(id, sessionUserId(request));
            return ResponseEntity.ok(Map.of("message", "Your project request was deleted."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (org.springframework.web.server.ResponseStatusException e) {
            return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", e.getReason()));
        }
    }

    /** A project's quotes: only for its owner and the contractors who quoted it. */
    @GetMapping("/{id}/quotes")
    public ResponseEntity<?> quotes(@PathVariable Long id, jakarta.servlet.http.HttpServletRequest request) {
        if (!projectRequestService.canSeeQuotes(id, sessionUserId(request))) {
            return ResponseEntity.status(403).body(Map.of("message", "Only the project owner can see its quotes."));
        }
        try {
            return ResponseEntity.ok(quoteService.findForProject(id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
