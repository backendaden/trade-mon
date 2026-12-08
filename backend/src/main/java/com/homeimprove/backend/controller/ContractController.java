package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.ContractRequest;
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

import java.util.Map;
import java.util.NoSuchElementException;
import java.util.function.Function;

/**
 * Contracts and e-signing. Who is asking comes from the login session that
 * UserController starts, never from an id in the request, so nobody can open
 * or sign someone else's contract by changing a number. The service still
 * checks that this person is one of the two parties and that it is their turn.
 */
@CrossOrigin(origins = "${app.cors.allowed-origin:http://localhost:5173}", allowCredentials = "true")
@RestController
@RequestMapping("/api/contracts")
public class ContractController {

    private static final Logger log = LoggerFactory.getLogger(ContractController.class);

    private final ContractService contractService;

    public ContractController(ContractService contractService) {
        this.contractService = contractService;
    }

    @PostMapping(consumes = "application/json", headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> create(@RequestBody ContractRequest body, HttpServletRequest request) {
        ResponseEntity<?> response = respond(request, userId -> contractService.create(userId, body));
        // A new contract answers 201 Created with its address; errors pass through unchanged.
        if (response.getStatusCode().value() == 200 && response.getBody() instanceof com.homeimprove.backend.model.ContractResponse created) {
            return Created.at("/api/contracts/{id}", created.getId(), created);
        }
        return response;
    }

    @GetMapping
    public ResponseEntity<?> list(HttpServletRequest request) {
        return respond(request, contractService::listFor);
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> findOne(@PathVariable Long id, HttpServletRequest request) {
        return respond(request, userId -> contractService.get(id, userId));
    }

    /** The DocuSeal signing link, only for the party whose turn it is. */
    @GetMapping("/{id}/signing-link")
    public ResponseEntity<?> signingLink(@PathVariable Long id, HttpServletRequest request) {
        return respond(request, userId -> Map.of("url", contractService.signingUrl(id, userId)));
    }

    /** DocuSeal's signed PDF and audit trail, once both have signed. */
    @GetMapping("/{id}/signed-files")
    public ResponseEntity<?> signedFiles(@PathVariable Long id, HttpServletRequest request) {
        return respond(request, userId -> contractService.signedFiles(id, userId));
    }

    public record SigningRequest(String fullName, boolean agreed) {}

    @PostMapping(value = "/{id}/sign", consumes = "application/json", headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> sign(@PathVariable Long id, @RequestBody SigningRequest body, HttpServletRequest request) {
        return respond(request, userId -> contractService.sign(id, userId, body.fullName(), body.agreed()));
    }

    @PostMapping(value = "/{id}/decline", headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> decline(@PathVariable Long id, HttpServletRequest request) {
        return respond(request, userId -> contractService.decline(id, userId));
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

    private ResponseEntity<?> respond(HttpServletRequest request, Function<Long, Object> action) {
        Long userId = SessionAuthentication.userId(request);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("message",
                    "Your login has expired. Log in again to see your contracts."));
        }
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(action.apply(userId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (ContractService.NotAPartyException e) {
            return ResponseEntity.status(403).body(Map.of("message", e.getMessage()));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(404).body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            // DocusealClient turns every DocuSeal failure into one of these, with a message ready to show.
            return ResponseEntity.status(502).body(Map.of("message", e.getMessage()));
        }
    }
}
