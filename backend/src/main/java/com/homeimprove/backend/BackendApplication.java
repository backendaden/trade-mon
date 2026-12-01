package com.homeimprove.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Starts the TRADE-MON REST API (Spring Boot, port 8080).
 *
 * The nested {@link ApiErrors} class is the application-wide error handler: any
 * exception a controller does not handle itself is turned into a JSON
 * {"message": ...} body with a fitting HTTP status (400 bad input, 401/403 not
 * allowed, 404 not found, 503 database unavailable, 500 anything else), and the
 * details are logged instead of being sent to the browser.
 */
@SpringBootApplication
public class BackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(BackendApplication.class, args);
	}

    /** Fallback for failures not already handled by an individual controller. */
    @RestControllerAdvice
    public static class ApiErrors extends ResponseEntityExceptionHandler {
        private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);

        /** Preserve Spring's HTTP status while using the JSON shape expected by the GUI. */
        @Override
        protected ResponseEntity<Object> handleExceptionInternal(Exception error, Object body,
                HttpHeaders headers, HttpStatusCode status, WebRequest request) {
            String message = status.is5xxServerError()
                    ? "The request could not be completed. Please try again."
                    : "Invalid request. Check the submitted fields and try again.";
            return super.handleExceptionInternal(error, Map.of("message", message), headers, status, request);
        }

        /**
         * Surface the specific, developer-written reason on an intentional status
         * (e.g. "Only the project owner can import its photos."), which the generic
         * fallback above would otherwise hide. Falls back to the safe generic text
         * when no reason was given (as framework-thrown ones often are).
         */
        @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
        public ResponseEntity<?> status(org.springframework.web.server.ResponseStatusException error) {
            String reason = error.getReason();
            String message = (reason != null && !reason.isBlank())
                    ? reason
                    : (error.getStatusCode().is5xxServerError()
                        ? "The request could not be completed. Please try again."
                        : "Invalid request. Check the submitted fields and try again.");
            return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", message));
        }

        /** Reject invalid or conflicting data without exposing SQL or database details. */
        @ExceptionHandler({IllegalArgumentException.class, DataIntegrityViolationException.class})
        public ResponseEntity<?> invalid(RuntimeException error) {
            return ResponseEntity.badRequest().body(Map.of("message",
                    "Invalid or conflicting data. Check the submitted fields and try again."));
        }

        /** Missing records are a recoverable response, not an unhandled runtime failure. */
        @ExceptionHandler(NoSuchElementException.class)
        public ResponseEntity<?> missing() {
            return ResponseEntity.status(404).body(Map.of("message", "That record no longer exists."));
        }

        /** A failed connection or transaction leaves the server available for later requests. */
        @ExceptionHandler({DataAccessException.class, TransactionException.class})
        public ResponseEntity<?> database(RuntimeException error) {
            log.error("Database request failed", error);
            return ResponseEntity.status(503).body(Map.of("message",
                    "The database is unavailable right now. Please try again later."));
        }

        /** Log unexpected failures server-side and return a safe message to the GUI. */
        @ExceptionHandler(Exception.class)
        public ResponseEntity<?> unexpected(Exception error) {
            log.error("Request failed", error);
            return ResponseEntity.internalServerError().body(Map.of("message",
                    "The request could not be completed. Please try again."));
        }
    }

}
