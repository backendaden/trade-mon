package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.LoginRequest;
import com.homeimprove.backend.model.ProfileUpdateRequest;
import com.homeimprove.backend.model.SignupRequest;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.model.UserResponse;
import com.homeimprove.backend.model.UserSummary;
import com.homeimprove.backend.repository.UserRepository;
import com.homeimprove.backend.service.AccountService;
import com.homeimprove.backend.service.ProjectRequestService;
import com.homeimprove.backend.service.SkillMatcher;
import com.homeimprove.backend.service.WorkPhotoService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * REST endpoints for accounts (/api/users): sign up (with work photos), log in, log out, view and
 * edit a profile, and delete an account.
 *
 * Logging in starts a server session (30 minute timeout) that the other
 * controllers read the user from. A user can only change or delete their own
 * account: the id in the URL must match the session.
 */
@CrossOrigin(origins = "http://localhost:5173", allowCredentials = "true")
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserRepository userRepository;
    private final AccountService accountService;
    private final WorkPhotoService workPhotoService;

    public UserController(UserRepository userRepository,
                          AccountService accountService,
                          WorkPhotoService workPhotoService) {
        this.userRepository = userRepository;
        this.accountService = accountService;
        this.workPhotoService = workPhotoService;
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
                                    @RequestPart(value = "photos", required = false) List<MultipartFile> photos,
                                    HttpServletRequest httpRequest) {
        try {
            UserResponse user = accountService.signup(request, photos);
            startSession(httpRequest, user.getId());
            return ResponseEntity.ok(user);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.internalServerError().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        if ("TradeMon".equals(httpRequest.getHeader("X-Requested-With")) && httpRequest.getSession(false) != null)
            httpRequest.getSession(false).invalidate();
        try {
            Optional<UserResponse> user = accountService.login(request);
            if (user.isPresent()) {
                startSession(httpRequest, user.get().getId());
                return ResponseEntity.ok(user.get());
            }
            return ResponseEntity.status(401).body(Map.of("message",
                    "That username or email and password don't match. Check them and try again."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    private void startSession(HttpServletRequest request, Long userId) {
        // Only the real browser client opts in; preserve existing API responses.
        if (!"TradeMon".equals(request.getHeader("X-Requested-With"))) return;
        if (request.getSession(false) != null) request.getSession(false).invalidate();
        var session = request.getSession(true);
        session.setAttribute("userId", userId);
        session.setMaxInactiveInterval(30 * 60);
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletRequest request,
                                   @RequestHeader(value = "X-Requested-With", defaultValue = "") String client) {
        if (!"TradeMon".equals(client)) return ResponseEntity.status(403).build();
        if (request.getSession(false) != null) request.getSession(false).invalidate();
        return ResponseEntity.noContent().build();
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.homeimprove.backend.service.AccountDeletionService accountDeletion;

    /**
     * Deletes the logged-in user's own account. The body is {"password": "..."}:
     * the password is typed again to confirm. Refused (409) while the account has
     * accepted jobs, schedules or contracts, because those belong to both people.
     * On success the session ends and the work photo files are removed from disk.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteAccount(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body,
                                           HttpServletRequest httpRequest) {
        if (!"TradeMon".equals(httpRequest.getHeader("X-Requested-With"))) {
            return ResponseEntity.status(403).body(Map.of("message", "This request could not be verified. Reload the page and try again."));
        }
        var session = httpRequest.getSession(false);
        Long sessionUserId = session == null ? null : (Long) session.getAttribute("userId");
        String password = body == null ? null : body.get("password");
        var files = accountDeletion.delete(sessionUserId, id, password);
        workPhotoService.deleteQuietly(files);
        if (session != null) session.invalidate();
        return ResponseEntity.ok(Map.of("message", "Your account was deleted."));
    }

    /**
     * Profile edits. Everyone can change their ZIP code; contractors can also
     * change their trade, years of experience, the kinds of work they are good
     * at, and their bio. Username, password, email
     * and role are never changed here. Returns the same safe UserResponse that
     * login does, so the password hash never leaves the server.
     */
    @PutMapping("/{id}")
    public ResponseEntity<?> updateProfile(@PathVariable Long id, @RequestBody ProfileUpdateRequest changes,
                                           HttpServletRequest httpRequest) {
        // Only the signed-in owner may edit a profile, and only the real browser
        // client (which sends this header), so a stray id in the URL changes nothing.
        if (!"TradeMon".equals(httpRequest.getHeader("X-Requested-With"))) {
            return ResponseEntity.status(403).body(Map.of("message", "This request could not be verified. Reload the page and try again."));
        }
        var session = httpRequest.getSession(false);
        Long sessionUserId = session == null ? null : (Long) session.getAttribute("userId");
        if (sessionUserId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Your login has expired. Log in again to edit your profile."));
        }
        if (!sessionUserId.equals(id)) {
            return ResponseEntity.status(403).body(Map.of("message", "You can only edit your own profile."));
        }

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
            try {
                user.setSkills(SkillMatcher.joinSkills(SkillMatcher.cleanSkills(changes.getSkills())));
                user.setBio(SkillMatcher.cleanBio(changes.getBio()));
            } catch (IllegalArgumentException e) {
                return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
            }
            user.setTrade(changes.getTrade());
            user.setExperienceYears(years);
        }

        try {
            if (changes.getBio() != null) user.setBio(SkillMatcher.cleanBio(changes.getBio()));
            // Preserve existing contact details; older accounts can fill missing fields.
            if ((user.getEmail() == null || user.getEmail().isBlank()) && changes.getEmail() != null && !changes.getEmail().isBlank()) {
                String email = changes.getEmail().trim().toLowerCase(java.util.Locale.ROOT);
                if (email.length() > 254 || !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))
                    throw new IllegalArgumentException("Enter a valid email address.");
                user.setEmail(email);
            }
            if ((user.getPhone() == null || user.getPhone().isBlank()) && changes.getPhone() != null && !changes.getPhone().isBlank()) {
                String phone = changes.getPhone().replaceAll("\\D", "");
                if (phone.length() != 10) throw new IllegalArgumentException("Enter a 10 digit phone number.");
                user.setPhone(phone);
            }
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
        user.setServiceArea(zip);
        User saved = userRepository.save(user);
        return ResponseEntity.ok(UserResponse.from(saved, workPhotoService.idsFor(saved.getId())));
    }
}
