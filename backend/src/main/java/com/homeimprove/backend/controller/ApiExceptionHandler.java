package com.homeimprove.backend.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import java.util.Map;

/** Fallback errors for controllers without a more specific use-case error response. */
@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<?> malformed() {
        return ResponseEntity.badRequest().body(Map.of("message",
                "Some fields have an invalid format. Use numbers for numeric fields and check dates and required values."));
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, MissingServletRequestPartException.class})
    public ResponseEntity<?> missing() {
        return ResponseEntity.badRequest().body(Map.of("message", "Required information is missing. Complete the form and try again."));
    }

    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<?> rejected(org.springframework.web.server.ResponseStatusException error) {
        String message = error.getReason() == null ? "This request could not be completed." : error.getReason();
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", message));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<?> uploadTooLarge() {
        return ResponseEntity.status(413).body(Map.of("message", "The upload is too large. Use photos of 5 MB or smaller and up to 5 work photos."));
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    public ResponseEntity<?> databaseFailure(RuntimeException error) {
        log.error("Database operation failed", error);
        return ResponseEntity.internalServerError().body(Map.of("message", "Could not save or load your information. Please try again."));
    }
}
