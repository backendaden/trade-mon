package com.homeimprove.backend.controller;

import com.homeimprove.backend.model.WorkPhoto;
import com.homeimprove.backend.service.WorkPhotoService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;

/**
 * Serves contractors' work photos. They are meant to be seen by customers
 * browsing matches, so no login is needed, but files are only ever found by
 * their database id, never by a path or name from the request.
 */
@CrossOrigin(origins = "http://localhost:5173")
@RestController
@RequestMapping("/api/work-photos")
public class WorkPhotoController {

    private final WorkPhotoService workPhotoService;

    public WorkPhotoController(WorkPhotoService workPhotoService) {
        this.workPhotoService = workPhotoService;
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
}
