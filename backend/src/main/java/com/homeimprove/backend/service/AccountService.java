package com.homeimprove.backend.service;

import com.homeimprove.backend.model.LoginRequest;
import com.homeimprove.backend.model.SignupRequest;
import com.homeimprove.backend.model.User;
import com.homeimprove.backend.model.UserResponse;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Creating accounts and logging in.
 *
 * Passwords are hashed with BCrypt. Accounts created before hashing still hold
 * plaintext; the first successful login with one compares it directly and
 * replaces it with a hash, so existing users keep working and the plaintext
 * disappears as people log in.
 *
 * Bad input is rejected with IllegalArgumentException; the controller turns
 * that into a 400 whose message the React form shows as-is.
 */
@Service
public class AccountService {

    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._-]{3,50}");
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");
    private static final Pattern ZIP = Pattern.compile("\\d{5}");
    private static final Pattern CONTROL_CHARS = Pattern.compile("\\p{Cntrl}");

    private final UserRepository userRepository;
    private final WorkPhotoService workPhotoService;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public AccountService(UserRepository userRepository, WorkPhotoService workPhotoService) {
        this.userRepository = userRepository;
        this.workPhotoService = workPhotoService;
    }

    @Transactional
    public UserResponse signup(SignupRequest request, List<MultipartFile> photos) {
        if (request == null) {
            throw new IllegalArgumentException("Fill in the form to create an account.");
        }
        String role = trim(request.getRole());
        if (!"customer".equals(role) && !"contractor".equals(role)) {
            throw new IllegalArgumentException("Choose whether you are signing up as a customer or a contractor.");
        }
        boolean contractor = "contractor".equals(role);

        User user = new User();
        user.setRole(role);
        user.setFullName(requireFullName(request.getFirstName(), request.getLastName()));
        user.setUsername(requireUsername(request.getUsername()));
        user.setEmail(requireEmail(request.getEmail()));
        user.setPhone(requirePhone(request.getPhone()));
        user.setPassword(encoder.encode(requirePassword(request.getPassword())));
        user.setServiceArea(requireZip(request.getServiceArea()));

        List<WorkPhotoService.CheckedPhoto> checkedPhotos = List.of();
        if (contractor) {
            populateContractorProfile(user, request);
            checkedPhotos = workPhotoService.check(photos);
        } else if (photos != null && photos.stream().anyMatch(p -> p != null && !p.isEmpty())) {
            throw new IllegalArgumentException("Only contractor accounts can add photos of past work.");
        }

        if (userRepository.existsByUsernameIgnoreCase(user.getUsername())) {
            throw new IllegalArgumentException("That username is already taken. Try a different one.");
        }
        if (userRepository.existsByEmailIgnoreCase(user.getEmail())) {
            throw new IllegalArgumentException("That email already has an account. Log in instead, or use a different email.");
        }

        User saved;
        try {
            saved = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Two signups raced for the same username or email.
            throw new IllegalArgumentException("That username or email was just taken. Try a different one.");
        }

        storeSignupPhotos(saved.getId(), checkedPhotos);
        return UserResponse.from(saved, workPhotoService.idsFor(saved.getId()));
    }

    private void populateContractorProfile(User user, SignupRequest request) {
        user.setTrade(requireTrade(request.getTrade()));
        user.setExperienceYears(requireExperience(request.getExperienceYears()));
        user.setLicenseNumber(optionalText(request.getLicenseNumber(), 50, "License number"));
        user.setBusinessRegistration(optionalText(request.getBusinessRegistration(), 50, "Business registration number"));

        String insuranceCompany = optionalText(request.getInsuranceCompany(), 100, "Insurance company");
        String insurancePolicy = optionalText(request.getInsurancePolicy(), 50, "Insurance policy number");
        if ((insuranceCompany == null) != (insurancePolicy == null)) {
            throw new IllegalArgumentException("Add both the insurance company and the policy number, or leave both blank.");
        }
        user.setInsuranceCompany(insuranceCompany);
        user.setInsurancePolicy(insurancePolicy);
        user.setSkills(SkillMatcher.joinSkills(SkillMatcher.cleanSkills(request.getSkills())));
        user.setBio(SkillMatcher.cleanBio(request.getBio()));
    }

    private void storeSignupPhotos(Long userId, List<WorkPhotoService.CheckedPhoto> checkedPhotos) {
        // store() records each file here as it goes, so a failure halfway can clean up what was written.
        List<Path> written = new ArrayList<>();
        try {
            workPhotoService.store(userId, checkedPhotos, written);
        } catch (IOException | RuntimeException e) {
            workPhotoService.deleteQuietly(written);
            throw new IllegalStateException("Your photos could not be saved. Try again, or sign up without them.", e);
        }
    }

    /** Returns the account if the login and password match, otherwise empty. */
    @Transactional
    public Optional<UserResponse> login(LoginRequest request) {
        String login = request == null ? null : trim(request.getLogin());
        String password = request == null ? null : request.getPassword();
        if (login == null || password == null || password.isEmpty()) {
            throw new IllegalArgumentException("Enter your username or email and your password to log in.");
        }

        Optional<User> found = login.contains("@")
                ? userRepository.findByEmailIgnoreCase(login)
                : userRepository.findByUsernameIgnoreCase(login);

        if (found.isEmpty()) {
            return Optional.empty();
        }

        User user = found.get();
        String stored = user.getPassword();
        if (isBcrypt(stored)) {
            if (!encoder.matches(password, stored)) {
                return Optional.empty();
            }
        } else {
            // Account from before hashing: compare once, then upgrade to a hash.
            if (stored == null || !stored.equals(password)) {
                return Optional.empty();
            }
            user.setPassword(encoder.encode(password));
            userRepository.save(user);
        }

        return Optional.of(UserResponse.from(user, workPhotoService.idsFor(user.getId())));
    }

    private static boolean isBcrypt(String stored) {
        return stored != null && (stored.startsWith("$2a$") || stored.startsWith("$2b$") || stored.startsWith("$2y$"));
    }

    private String requireUsername(String value) {
        String username = trim(value);
        if (username == null) {
            throw new IllegalArgumentException("Choose a username.");
        }
        if (!USERNAME.matcher(username).matches()) {
            throw new IllegalArgumentException("Usernames are 3 to 50 characters: letters, numbers, dots, dashes or underscores.");
        }
        return username;
    }

    private String requireEmail(String value) {
        String email = trim(value);
        if (email == null) {
            throw new IllegalArgumentException("Enter your email address.");
        }
        if (email.length() > 254 || !EMAIL.matcher(email).matches()) {
            throw new IllegalArgumentException("That email address doesn't look right. Check it, for example name@example.com.");
        }
        return email.toLowerCase(java.util.Locale.ROOT);
    }

    /** Accepts 412-555-0134, (412) 555 0134, +1 412.555.0134 and so on; stores 412-555-0134. */
    private String requirePhone(String value) {
        String raw = trim(value);
        if (raw == null) {
            throw new IllegalArgumentException("Enter your phone number.");
        }
        if (!raw.matches("[0-9+()\\-.\\s]+")) {
            throw new IllegalArgumentException("Phone numbers can only contain digits, spaces, dashes, dots and brackets.");
        }
        String digits = raw.replaceAll("\\D", "");
        if (digits.length() == 11 && digits.startsWith("1")) {
            digits = digits.substring(1);
        }
        if (digits.length() != 10) {
            throw new IllegalArgumentException("Enter a 10-digit phone number, for example 412-555-0134.");
        }
        return digits.substring(0, 3) + "-" + digits.substring(3, 6) + "-" + digits.substring(6);
    }

    private String requirePassword(String password) {
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException("Choose a password.");
        }
        if (password.length() < 8) {
            throw new IllegalArgumentException("Passwords need at least 8 characters.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Passwords can be at most 72 characters.");
        }
        return password;
    }

    private String requireZip(String value) {
        String zip = trim(value);
        if (zip == null || !ZIP.matcher(zip).matches()) {
            throw new IllegalArgumentException("Enter a 5-digit ZIP code.");
        }
        return zip;
    }

    private String requireTrade(String value) {
        String trade = trim(value);
        if (trade == null || !ProjectRequestService.TRADES.contains(trade)) {
            throw new IllegalArgumentException("Pick your trade from the list.");
        }
        return trade;
    }

    private Integer requireExperience(Integer years) {
        if (years == null) {
            return 0;
        }
        if (years < 0 || years > 60) {
            throw new IllegalArgumentException("Years of experience must be between 0 and 60.");
        }
        return years;
    }

    /**
     * First and last name are both required and stored together as the full
     * name, which contracts use to match a customer. Runs of spaces are
     * collapsed, so a last name like "De La Cruz" is kept as typed.
     */
    private String requireFullName(String firstName, String lastName) {
        String first = requireText(firstName, 1, 50, "Enter your first name.");
        String last = requireText(lastName, 1, 50, "Enter your last name.");
        return (first + " " + last).replaceAll("\\s+", " ");
    }

    private String requireText(String value, int min, int max, String missingMessage) {
        String text = trim(value);
        if (text == null) {
            throw new IllegalArgumentException(missingMessage);
        }
        if (CONTROL_CHARS.matcher(text).find()) {
            throw new IllegalArgumentException("Remove the line breaks or special characters from your name.");
        }
        if (text.length() < min || text.length() > max) {
            throw new IllegalArgumentException("Your name must be " + min + " to " + max + " characters.");
        }
        return text;
    }

    private String optionalText(String value, int max, String label) {
        String text = trim(value);
        if (text == null) {
            return null;
        }
        if (CONTROL_CHARS.matcher(text).find()) {
            throw new IllegalArgumentException(label + " can't contain line breaks or special characters.");
        }
        if (text.length() > max) {
            throw new IllegalArgumentException(label + " can be at most " + max + " characters.");
        }
        return text;
    }

    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
