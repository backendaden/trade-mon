package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.User;
import com.homeimprove.backend.repository.UserRepository;
import com.homeimprove.backend.service.ProjectRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@CrossOrigin(origins = "http://localhost:5173")
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserRepository userRepository;

    public UserController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @GetMapping
    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    @PostMapping("/signup")
    public User signup(@RequestBody User newUser) {
        return userRepository.save(newUser);
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody User loginRequest) {
        Optional<User> match = userRepository.findByUsernameAndPassword(
            loginRequest.getUsername(),
            loginRequest.getPassword()
        );

        if (match.isPresent()) {
            return ResponseEntity.ok(match.get());
        } else {
            return ResponseEntity.status(401).body("Invalid username or password");
        }
    }

    /**
     * Profile edits. Everyone can change their ZIP code; contractors can also
     * change their trade and years of experience. Username, password and role
     * are never changed here.
     */
    @PutMapping("/{id}")
    public ResponseEntity<?> updateProfile(@PathVariable Long id, @RequestBody User changes) {
        Optional<User> found = userRepository.findById(id);
        if (found.isEmpty()) {
            return ResponseEntity.status(404)
                    .body(Map.of("message", "That account no longer exists. Log in again."));
        }
        User user = found.get();

        String zip = changes.getServiceArea() == null ? "" : changes.getServiceArea().trim();
        if (!zip.matches("\\d{5}")) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Enter a 5 digit ZIP code, for example 16057."));
        }

        if ("contractor".equalsIgnoreCase(user.getRole())) {
            Integer years = changes.getExperienceYears();
            if (changes.getTrade() == null || !ProjectRequestService.TRADES.contains(changes.getTrade())) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message", "Choose one of the five supported trades."));
            }
            if (years == null || years < 0 || years > 60) {
                return ResponseEntity.badRequest()
                        .body(Map.of("message", "Enter years of experience from 0 to 60."));
            }
            user.setTrade(changes.getTrade());
            user.setExperienceYears(years);
        }

        user.setServiceArea(zip);
        return ResponseEntity.ok(userRepository.save(user));
    }
}
