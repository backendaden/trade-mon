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
@CrossOrigin(origins = "${app.cors.allowed-origin:http://localhost:5173}", allowCredentials = "true")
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
     * The logged-in user's own full profile (the same safe UserResponse login returns). Anyone
     * else's id gets 403: the public list above is the only view of other accounts.
     */
    @GetMapping("/{id}")
    public ResponseEntity<?> getOwnProfile(@PathVariable Long id, HttpServletRequest httpRequest) {
        Long userId = SessionAuthentication.userId(httpRequest);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in to see your profile."));
        }
        if (!userId.equals(id)) {
            return ResponseEntity.status(403).body(Map.of("message", "You can only view your own full profile."));
        }
        return userRepository.findById(id)
                .<ResponseEntity<?>>map(user -> ResponseEntity.ok()
                        .cacheControl(org.springframework.http.CacheControl.noStore())
                        .body(UserResponse.from(user, workPhotoService.idsFor(user.getId()))))
                .orElseGet(() -> ResponseEntity.status(404).body(Map.of("message", "That account no longer exists.")));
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
            SessionAuthentication.start(httpRequest, user.getId());
            return Created.at("/api/users/{id}", user.getId(), user);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.internalServerError().body(Map.of("message", e.getMessage()));
        }
    }

    @org.springframework.beans.factory.annotation.Autowired
    private com.homeimprove.backend.service.LoginAttemptGuard loginGuard;

    /**
     * Logs in with a username or email and password, and starts the session. Repeated wrong
     * passwords lock that account (and a guessing address) for a while: 429 Too Many Requests
     * with a Retry-After header (see LoginAttemptGuard).
     */
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        if (SessionAuthentication.isAppRequest(httpRequest)) SessionAuthentication.end(httpRequest);
        String login = request == null ? null : request.getLogin();
        String address = httpRequest.getRemoteAddr();
        long wait = loginGuard.secondsLocked(login, address);
        if (wait > 0) {
            long minutes = Math.max(1, (wait + 59) / 60);
            return ResponseEntity.status(429).header("Retry-After", String.valueOf(wait))
                    .body(Map.of("message", "Too many failed login attempts. Try again in " + minutes
                            + " minute" + (minutes == 1 ? "" : "s") + "."));
        }
        try {
            Optional<UserResponse> user = accountService.login(request);
            if (user.isPresent()) {
                loginGuard.recordSuccess(login);
                SessionAuthentication.start(httpRequest, user.get().getId());
                return ResponseEntity.ok(user.get());
            }
            loginGuard.recordFailure(login, address);
            return ResponseEntity.status(401).body(Map.of("message",
                    "That username or email and password don't match. Check them and try again."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletRequest request,
                                   @RequestHeader(value = "X-Requested-With", defaultValue = "") String client) {
        if (!"TradeMon".equals(client)) return ResponseEntity.status(403).build();
        SessionAuthentication.end(request);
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
        if (!SessionAuthentication.isAppRequest(httpRequest)) {
            return ResponseEntity.status(403).body(Map.of("message", "This request could not be verified. Reload the page and try again."));
        }
        Long sessionUserId = SessionAuthentication.userId(httpRequest);
        String password = body == null ? null : body.get("password");
        var files = accountDeletion.delete(sessionUserId, id, password);
        workPhotoService.deleteQuietly(files);
        SessionAuthentication.end(httpRequest);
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
        if (!SessionAuthentication.isAppRequest(httpRequest)) {
            return ResponseEntity.status(403).body(Map.of("message", "This request could not be verified. Reload the page and try again."));
        }
        Long sessionUserId = SessionAuthentication.userId(httpRequest);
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
                String rawPhone = changes.getPhone().trim();
                if (!rawPhone.matches("[0-9+()\\-.\\s]+"))
                    throw new IllegalArgumentException("Phone numbers can only contain digits, spaces, dashes, dots and brackets.");
                String phone = rawPhone.replaceAll("\\D", "");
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
