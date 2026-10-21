package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.LoginRequest;
import com.homeimprove.backend.model.SignupRequest;
import com.homeimprove.backend.model.UserResponse;
import com.homeimprove.backend.model.UserSummary;
import com.homeimprove.backend.repository.UserRepository;
import com.homeimprove.backend.service.AccountService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@CrossOrigin(origins = "http://localhost:5173")
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserRepository userRepository;
    private final AccountService accountService;

    public UserController(UserRepository userRepository, AccountService accountService) {
        this.userRepository = userRepository;
        this.accountService = accountService;
    }

    /** Public list: no password, email, phone or credential numbers. */
    @GetMapping
    public List<UserSummary> getAllUsers() {
        return userRepository.findAll().stream().map(UserSummary::from).toList();
    }

    /**
     * Multipart so contractors can send photos of past work with the form:
     * part "account" is the JSON SignupRequest, part "photos" is zero or more images.
     */
    @PostMapping(value = "/signup", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> signup(@RequestPart("account") SignupRequest request,
                                    @RequestPart(value = "photos", required = false) List<MultipartFile> photos) {
        try {
            return ResponseEntity.ok(accountService.signup(request, photos));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.internalServerError().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request) {
        try {
            Optional<UserResponse> user = accountService.login(request);
            if (user.isPresent()) {
                return ResponseEntity.ok(user.get());
            }
            return ResponseEntity.status(401).body(Map.of("message",
                    "That username or email and password don't match. Check them and try again."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
