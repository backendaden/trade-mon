package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.User;
import com.homeimprove.backend.model.WorkPhoto;
import com.homeimprove.backend.repository.UserRepository;
import com.homeimprove.backend.service.WorkPhotoService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Serves contractors' work photos, and lets a signed-in contractor add and
 * remove their own. Reading a photo needs no login (customers see them while
 * browsing matches); adding and removing are tied to the login session, so a
 * contractor can only change their own photos. Files are only ever found by
 * their database id, never by a path or name from the request.
 */
@CrossOrigin(origins = "http://localhost:5173", allowCredentials = "true")
@RestController
@RequestMapping("/api/work-photos")
public class WorkPhotoController {

    private final WorkPhotoService workPhotoService;
    private final UserRepository userRepository;

    public WorkPhotoController(WorkPhotoService workPhotoService, UserRepository userRepository) {
        this.workPhotoService = workPhotoService;
        this.userRepository = userRepository;
    }

    private static Long sessionUserId(HttpServletRequest request) {
        var session = request.getSession(false);
        return session == null ? null : (Long) session.getAttribute("userId");
    }

    @GetMapping("/{id}")
    public ResponseEntity<FileSystemResource> get(@PathVariable Long id) {
        Optional<WorkPhoto> photo = workPhotoService.find(id);
        Optional<Path> file = photo.flatMap(workPhotoService::fileFor);
        if (file.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.get().getContentType()))
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)))
                .body(new FileSystemResource(file.get()));
    }

    /** A signed-in contractor adds photos of their own past work (up to five in total). */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE, headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> add(@RequestPart("photos") List<MultipartFile> photos, HttpServletRequest request) {
        Long userId = sessionUserId(request);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in to add photos of your work."));
        }
        Optional<User> user = userRepository.findById(userId);
        if (user.isEmpty() || !"contractor".equalsIgnoreCase(user.get().getRole())) {
            return ResponseEntity.status(403).body(Map.of("message", "Only contractor accounts can add work photos."));
        }
        try {
            return ResponseEntity.ok(Map.of("workPhotoIds", workPhotoService.add(userId, photos)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.internalServerError().body(Map.of("message", e.getMessage()));
        }
    }

    /** A signed-in contractor removes one of their own photos. */
    @DeleteMapping(value = "/{id}", headers = "X-Requested-With=TradeMon")
    public ResponseEntity<?> remove(@PathVariable Long id, HttpServletRequest request) {
        Long userId = sessionUserId(request);
        if (userId == null) {
            return ResponseEntity.status(401).body(Map.of("message", "Log in to remove a photo."));
        }
        try {
            return ResponseEntity.ok(Map.of("workPhotoIds", workPhotoService.delete(userId, id)));
        } catch (SecurityException e) {
            return ResponseEntity.status(403).body(Map.of("message", e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }
}
