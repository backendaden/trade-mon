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

@CrossOrigin(origins = "http://localhost:5173")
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

    @CrossOrigin(origins = "http://localhost:5173", allowCredentials = "true")
    @PostMapping(value = "/{id}/photos/import", consumes = "application/json", headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> importPhotos(@PathVariable Long id, @RequestBody java.util.List<String> photos,
                                         jakarta.servlet.http.HttpServletRequest request) {
        var session = request.getSession(false);
        Long userId = session == null ? null : (Long) session.getAttribute("userId");
        try { return ResponseEntity.ok(projectRequestService.importPhotos(id, userId, photos)); }
        catch (IllegalArgumentException e) { return ResponseEntity.badRequest().body(Map.of("message", e.getMessage())); }
    }

    @PostMapping
    public ResponseEntity<?> open(@RequestBody ProjectRequestRequest request) {
        try {
            return ResponseEntity.ok(projectRequestService.open(request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestParam(required = false) Long customerId,
                                  @RequestParam(required = false) Long openForContractorId) {
        try {
            if (customerId != null) {
                return ResponseEntity.ok(projectRequestService.findForCustomer(customerId));
            }
            if (openForContractorId != null) {
                return ResponseEntity.ok(projectRequestService.findOpenForContractor(openForContractorId));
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

    @GetMapping("/{id}/quotes")
    public ResponseEntity<?> quotes(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(quoteService.findForProject(id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
