package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.*;
import com.homeimprove.backend.service.ContractorScheduleService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.util.Map;

/**
 * REST endpoints for a contractor's availability (/api/contractor-schedule), full create, read,
 * update and delete for both:
 * <ul>
 *   <li>/availability and /availability/{day}: weekly working days and hours</li>
 *   <li>/time-off and /time-off/{date}: days off and vacations</li>
 * </ul>
 * Changes that would clash with an already scheduled job are refused with 409. Matching
 * reads the same data to filter and score contractors by availability.
 */
@RestController
@RequestMapping("/api/contractor-schedule")
@CrossOrigin(origins = "${app.cors.allowed-origin:http://localhost:5173}", allowCredentials = "true")
public class ContractorScheduleController {
    private static final Logger log = LoggerFactory.getLogger(ContractorScheduleController.class);
    private final ContractorScheduleService service;

    public ContractorScheduleController(ContractorScheduleService service) { this.service = service; }

    private Long userId(HttpServletRequest request) {
        if (!request.getParameterMap().isEmpty())
            throw new IllegalArgumentException("Schedule endpoints do not accept query parameters.");
        return SessionAuthentication.userId(request);
    }

    private Long writer(HttpServletRequest request) {
        if (!SessionAuthentication.isAppRequest(request))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Use the Trade-mon client to change your schedule.");
        return userId(request);
    }

    @GetMapping("/availability")
    public ResponseEntity<?> availability(HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.listAvailability(userId(request)));
    }

    @GetMapping("/availability/{day}")
    public ResponseEntity<?> availabilityDay(@PathVariable String day, HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.getAvailability(userId(request), day));
    }

    @PostMapping(value = "/availability", consumes = "application/json")
    public ResponseEntity<?> createAvailability(@RequestBody ContractorAvailabilityRequest body, HttpServletRequest request) {
        ContractorAvailability created = service.createAvailability(writer(request), body);
        return Created.at("/api/contractor-schedule/availability/{day}", created.dayOfWeek(), created);
    }

    @PutMapping(value = "/availability/{day}", consumes = "application/json")
    public ResponseEntity<?> updateAvailability(@PathVariable String day, @RequestBody ContractorAvailabilityRequest body,
                                               HttpServletRequest request) {
        return ResponseEntity.ok(service.updateAvailability(writer(request), day, body));
    }

    @DeleteMapping("/availability/{day}")
    public ResponseEntity<?> deleteAvailability(@PathVariable String day, HttpServletRequest request) {
        service.deleteAvailability(writer(request), day);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/time-off")
    public ResponseEntity<?> timeOff(HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.listTimeOff(userId(request)));
    }

    @GetMapping("/time-off/{date}")
    public ResponseEntity<?> timeOffDay(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                      HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.getTimeOff(userId(request), date));
    }

    @PostMapping(value = "/time-off", consumes = "application/json")
    public ResponseEntity<?> createTimeOff(@RequestBody ContractorTimeOffRequest body, HttpServletRequest request) {
        ContractorTimeOff created = service.createTimeOff(writer(request), body);
        return Created.at("/api/contractor-schedule/time-off/{date}", created.offDate(), created);
    }

    @PutMapping(value = "/time-off/{date}", consumes = "application/json")
    public ResponseEntity<?> updateTimeOff(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                          @RequestBody ContractorTimeOffRequest body, HttpServletRequest request) {
        return ResponseEntity.ok(service.updateTimeOff(writer(request), date, body));
    }

    @DeleteMapping("/time-off/{date}")
    public ResponseEntity<?> deleteTimeOff(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                          HttpServletRequest request) {
        service.deleteTimeOff(writer(request), date);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> invalid(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("message", error.getMessage()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> denied(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", error.getReason()));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<?> malformed() {
        return ResponseEntity.badRequest().body(Map.of("message", "Invalid schedule data. Use ISO dates and 24-hour working hours."));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<?> databaseError(DataAccessException error) {
        log.error("Contractor schedule database operation failed", error);
        return ResponseEntity.internalServerError().body(Map.of("message", "Could not save or load your schedule. Please try again later."));
    }
}
