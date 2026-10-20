package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.QuoteRequest;
import com.homeimprove.backend.model.QuoteResponse;
import com.homeimprove.backend.service.QuoteService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@CrossOrigin(origins = "http://localhost:5173")
@RestController
@RequestMapping("/api/quotes")
public class QuoteController {

    private final QuoteService quoteService;

    public QuoteController(QuoteService quoteService) {
        this.quoteService = quoteService;
    }

    @PostMapping
    public ResponseEntity<?> submit(@RequestBody QuoteRequest request) {
        try {
            return ResponseEntity.ok(quoteService.submit(request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestParam(required = false) Long customerId,
                                  @RequestParam(required = false) Long contractorId) {
        try {
            if (customerId != null) {
                return ResponseEntity.ok(quoteService.findForCustomer(customerId));
            }
            if (contractorId != null) {
                return ResponseEntity.ok(quoteService.findForContractor(contractorId));
            }
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Pass either customerId or contractorId."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    /** A contractor editing a quote they already sent. */
    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody QuoteRequest request) {
        try {
            return ResponseEntity.ok(quoteService.update(id, request));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    /** The customer accepts this quote; the rest on that project are declined. */
    @PostMapping("/{id}/accept")
    public ResponseEntity<?> accept(@PathVariable Long id, @RequestBody Map<String, Long> body) {
        try {
            return ResponseEntity.ok(quoteService.accept(id, body.get("customerId")));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> findOne(@PathVariable Long id) {
        Optional<QuoteResponse> quote = quoteService.findById(id);
        if (quote.isEmpty()) {
            return ResponseEntity.status(404).body(Map.of("message", "That quote no longer exists."));
        }
        return ResponseEntity.ok(quote.get());
    }
}
