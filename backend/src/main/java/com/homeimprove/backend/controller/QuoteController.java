package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.QuoteRequest;
import com.homeimprove.backend.model.QuoteResponse;
import com.homeimprove.backend.service.QuoteService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * REST endpoints for quotes (/api/quotes).
 * <ul>
 *   <li>POST /api/quotes: a contractor sends a quote</li>
 *   <li>GET /api/quotes?customerId= or ?contractorId=: the logged-in user's received or sent quotes</li>
 *   <li>GET /api/quotes/{id}: one quote, only for its two parties</li>
 *   <li>PUT /api/quotes/{id}: the contractor edits an unanswered quote</li>
 *   <li>POST /api/quotes/{id}/accept: the customer accepts (the others on that project are declined)</li>
 *   <li>POST /api/quotes/{id}/decline: the customer declines one quote</li>
 *   <li>DELETE /api/quotes/{id}: the contractor withdraws an unanswered quote</li>
 * </ul>
 * The acting user always comes from the login session, never from the request body.
 */
@CrossOrigin(origins = "http://localhost:5173", allowCredentials = "true")
@RestController
@RequestMapping("/api/quotes")
public class QuoteController {

    private final QuoteService quoteService;

    public QuoteController(QuoteService quoteService) {
        this.quoteService = quoteService;
    }

    private static Long sessionUserId(HttpServletRequest request) {
        return SessionUser.idOf(request);
    }

    @CrossOrigin(origins = "http://localhost:5173", allowCredentials = "true")
    @PostMapping(headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> submit(@RequestBody QuoteRequest request, HttpServletRequest httpRequest) {
        Long contractorId = sessionUserId(httpRequest);
        if (contractorId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in as a contractor to send a quote."));
        }
        // The sender is whoever is logged in, never an id from the request body.
        request.setContractorId(contractorId);
        try {
            return ResponseEntity.ok(quoteService.submit(request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    /**
     * The logged-in person's own quotes. The customerId/contractorId parameter
     * only selects which list (sent vs received); the id used is always the
     * session's, so nobody can read another account's quotes.
     */
    @GetMapping
    public ResponseEntity<?> list(@RequestParam(required = false) Long customerId,
                                  @RequestParam(required = false) Long contractorId,
                                  HttpServletRequest request) {
        Long userId = sessionUserId(request);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in to see your quotes."));
        }
        try {
            if (customerId != null) {
                return ResponseEntity.ok(quoteService.findForCustomer(userId));
            }
            if (contractorId != null) {
                return ResponseEntity.ok(quoteService.findForContractor(userId));
            }
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Pass either customerId or contractorId."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    /** A contractor editing a quote they already sent. Only the sender, from the session. */
    @CrossOrigin(origins = "http://localhost:5173", allowCredentials = "true")
    @PutMapping(value = "/{id}", headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody QuoteRequest request,
                                    HttpServletRequest httpRequest) {
        Long contractorId = sessionUserId(httpRequest);
        if (contractorId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in to edit your quote."));
        }
        // Ownership is checked against the logged-in contractor, not a body field.
        request.setContractorId(contractorId);
        try {
            return ResponseEntity.ok(quoteService.update(id, request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    /** The customer accepts this quote; the rest on that project are declined. */
    @CrossOrigin(origins = "http://localhost:5173", allowCredentials = "true")
    @PostMapping(value = "/{id}/accept", consumes = "application/json", headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> accept(@PathVariable Long id, HttpServletRequest request) {
        Long customerId = SessionUser.idOf(request);
        if (customerId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in to accept a quote."));
        }
        try {
            return ResponseEntity.ok(quoteService.accept(id, customerId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            // DocuSeal rejected the contract built from this quote; the acceptance was rolled back.
            return ResponseEntity.status(502).body(Map.of("message", e.getMessage()));
        }
    }

    /** The contractor withdraws (deletes) a quote that has not been answered. */
    @DeleteMapping(value = "/{id}", headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> withdraw(@PathVariable Long id, HttpServletRequest request) {
        try {
            quoteService.withdraw(id, sessionUserId(request));
            return ResponseEntity.ok(Map.of("message", "Your quote was withdrawn."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    /** The customer declines this one quote. */
    @PostMapping(value = "/{id}/decline", headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> decline(@PathVariable Long id, HttpServletRequest request) {
        try {
            return ResponseEntity.ok(quoteService.decline(id, sessionUserId(request)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    /** One quote, visible only to the two parties on it. */
    @GetMapping("/{id}")
    public ResponseEntity<?> findOne(@PathVariable Long id, HttpServletRequest request) {
        Long userId = sessionUserId(request);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in to view this quote."));
        }
        Optional<QuoteResponse> found = quoteService.findById(id);
        if (found.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("message", "That quote no longer exists."));
        }
        QuoteResponse quote = found.get();
        if (!userId.equals(quote.getCustomerId()) && !userId.equals(quote.getContractorId())) {
            return ResponseEntity.status(403).body(Map.of("message", "Only the customer and contractor on this quote can view it."));
        }
        return ResponseEntity.ok(quote);
    }
}
