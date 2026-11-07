package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.ContractRequest;
import com.homeimprove.backend.service.ContractService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.NoSuchElementException;
import java.util.function.Supplier;

/**
 * Contracts and e-signing. The userId parameter says who is asking; like the
 * rest of this prototype there is no login session yet, so it is trusted as
 * sent. The service still checks that this person is one of the two parties
 * before showing a contract or handing out a signing link.
 */
@CrossOrigin(origins = "http://localhost:5173")
@RestController
@RequestMapping("/api/contracts")
public class ContractController {

    private final ContractService contractService;

    public ContractController(ContractService contractService) {
        this.contractService = contractService;
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody ContractRequest request) {
        return respond(() -> contractService.create(request));
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestParam Long userId) {
        return respond(() -> contractService.listFor(userId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> findOne(@PathVariable Long id, @RequestParam Long userId) {
        return respond(() -> contractService.get(id, userId));
    }

    @GetMapping("/{id}/signing-link")
    public ResponseEntity<?> signingLink(@PathVariable Long id, @RequestParam Long userId) {
        return respond(() -> Map.of("url", contractService.signingUrl(id, userId)));
    }

    @GetMapping("/{id}/signed-files")
    public ResponseEntity<?> signedFiles(@PathVariable Long id, @RequestParam Long userId) {
        return respond(() -> contractService.signedFiles(id, userId));
    }

    private ResponseEntity<?> respond(Supplier<Object> action) {
        try {
            return ResponseEntity.ok(action.get());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (ContractService.NotAPartyException e) {
            return ResponseEntity.status(403).body(Map.of("message", e.getMessage()));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(404).body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(502).body(Map.of("message", e.getMessage()));
        }
    }
}
