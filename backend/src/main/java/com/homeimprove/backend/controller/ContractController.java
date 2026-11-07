package com.homeimprove.backend.controller;

import com.homeimprove.backend.service.ContractService;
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

@RestController
@RequestMapping("/api/contracts")
@CrossOrigin(origins = "http://localhost:5173", allowCredentials = "true")
public class ContractController {
    private static final Logger log = LoggerFactory.getLogger(ContractController.class);
    private final ContractService service;

    public ContractController(ContractService service) { this.service = service; }

    private Long userId(HttpServletRequest request) {
        var session = request.getSession(false);
        return session == null ? null : (Long) session.getAttribute("userId");
    }

    @GetMapping
    public ResponseEntity<List<ContractService.Contract>> list(HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.list(userId(request)));
    }

    @PostMapping(consumes = "application/json", headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> create(@RequestBody ContractService.Draft draft, HttpServletRequest request) {
        return ResponseEntity.status(201).body(Map.of("id", service.create(userId(request), draft)));
    }

    @PostMapping(value = "/{id}/sign", consumes = "application/json", headers = "X-Requested-With=TradeMon")
    public ContractService.Contract sign(@PathVariable long id, @RequestBody ContractService.Signing signing,
                                         HttpServletRequest request) {
        return service.sign(userId(request), id, signing);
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
        return ResponseEntity.badRequest().body(Map.of("message", "Invalid contract request. Check the submitted fields."));
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    ResponseEntity<?> databaseError(RuntimeException e) {
        log.error("Contract database operation failed", e);
        return ResponseEntity.internalServerError().body(Map.of("message", "Could not save or load the contract. Please try again."));
    }
}
