package com.homeimprove.backend.service;

import com.homeimprove.backend.model.WorkPhoto;
import com.homeimprove.backend.repository.WorkPhotoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Photos of a contractor's past work.
 *
 * Uploads are untrusted: the file name and the browser-reported content type
 * are ignored. The type is decided from the file's first bytes, the file is
 * saved under a random server-generated name, and only JPEG, PNG and WebP
 * are accepted.
 */
@Service
public class WorkPhotoService {

    private static final Logger log = LoggerFactory.getLogger(WorkPhotoService.class);

    public static final int MAX_PHOTOS = 5;
    public static final long MAX_BYTES = 5L * 1024 * 1024;

    private final WorkPhotoRepository workPhotoRepository;
    private final Path uploadDir;
    private final ApplicationEventPublisher events;

    /** Published after a contractor's photo set changes, so their workmanship can be scored again. */
    public record PhotosChanged(Long contractorId) {}

    @Autowired
    public WorkPhotoService(WorkPhotoRepository workPhotoRepository,
                            @Value("${app.uploads.dir:uploads/work-photos}") String uploadDir,
                            ApplicationEventPublisher events) {
        this.workPhotoRepository = workPhotoRepository;
        this.uploadDir = Path.of(uploadDir).toAbsolutePath().normalize();
        this.events = events;
    }

    /** For tests: no one listens for photo changes. */
    public WorkPhotoService(WorkPhotoRepository workPhotoRepository, String uploadDir) {
        this(workPhotoRepository, uploadDir, event -> { });
    }

    /** A checked upload, ready to write once the account exists. */
    public record CheckedPhoto(MultipartFile file, String contentType, String extension) {}

    /** Checks every photo before anything is saved, so a bad file stops the whole signup. */
    public List<CheckedPhoto> check(List<MultipartFile> photos) {
        List<CheckedPhoto> checked = new ArrayList<>();
        if (photos == null) {
            return checked;
        }
        List<MultipartFile> real = photos.stream().filter(p -> p != null && !p.isEmpty()).toList();
        if (real.size() > MAX_PHOTOS) {
            throw new IllegalArgumentException("Add up to " + MAX_PHOTOS + " photos of your work. Remove "
                    + (real.size() - MAX_PHOTOS) + " and try again.");
        }
        for (MultipartFile photo : real) {
            if (photo.getSize() > MAX_BYTES) {
                throw new IllegalArgumentException("Each photo must be 5 MB or smaller. Pick a smaller photo or resize it.");
            }
            String[] type = detectType(photo);
            if (type == null) {
                throw new IllegalArgumentException("Photos must be JPEG, PNG or WebP images. One of the files is not.");
            }
            checked.add(new CheckedPhoto(photo, type[0], type[1]));
        }
        return checked;
    }

    /** Writes checked photos to disk and records them, adding each file to {@code written} so a caller can clean up. */
    public void store(Long contractorId, List<CheckedPhoto> photos, List<Path> written) throws IOException {
        if (photos.isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) deleteQuietly(written);
                }
            });
        }
        Files.createDirectories(uploadDir);
        for (CheckedPhoto photo : photos) {
            String fileName = UUID.randomUUID() + "." + photo.extension();
            Path target = uploadDir.resolve(fileName).normalize();
            if (!target.startsWith(uploadDir)) {
                throw new IOException("Refusing to write outside the upload folder.");
            }
            written.add(target);
            try (InputStream in = photo.file().getInputStream()) {
                Files.copy(in, target);
            }
            WorkPhoto row = new WorkPhoto();
            row.setContractorId(contractorId);
            row.setFileName(fileName);
            row.setContentType(photo.contentType());
            workPhotoRepository.save(row);
        }
        events.publishEvent(new PhotosChanged(contractorId));
    }

    public List<Long> idsFor(Long contractorId) {
        return workPhotoRepository.findByContractorIdOrderByIdAsc(contractorId).stream()
                .map(WorkPhoto::getId)
                .toList();
    }

    /**
     * Adds photos to a contractor's existing set, keeping the total at or below
     * {@link #MAX_PHOTOS}. Validates every file first; on a write failure the
     * files written so far are removed. Returns the contractor's full id list.
     */
    @Transactional
    public List<Long> add(Long contractorId, List<MultipartFile> photos) {
        workPhotoRepository.lockOwner(contractorId);
        List<CheckedPhoto> checked = check(photos);
        if (checked.isEmpty()) {
            throw new IllegalArgumentException("Choose at least one photo to add.");
        }
        int existing = workPhotoRepository.findByContractorIdOrderByIdAsc(contractorId).size();
        if (existing + checked.size() > MAX_PHOTOS) {
            throw new IllegalArgumentException("You can have at most " + MAX_PHOTOS + " work photos. You already have "
                    + existing + ", so you can add " + (MAX_PHOTOS - existing) + " more.");
        }
        List<Path> written = new ArrayList<>();
        try {
            store(contractorId, checked, written);
        } catch (IOException | RuntimeException e) {
            deleteQuietly(written);
            throw new IllegalStateException("The photos could not be saved. Please try again.");
        }
        return idsFor(contractorId);
    }

    /**
     * Removes one of a contractor's photos (file and record). Only the owner may
     * remove it. Returns the contractor's remaining id list.
     */
    @Transactional
    public List<Long> delete(Long contractorId, Long photoId) {
        workPhotoRepository.lockOwner(contractorId);
        WorkPhoto photo = workPhotoRepository.findById(photoId)
                .orElseThrow(() -> new IllegalArgumentException("That photo no longer exists."));
        if (!photo.getContractorId().equals(contractorId)) {
            throw new SecurityException("You can only remove your own photos.");
        }
        fileFor(photo).ifPresent(file -> {
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override public void afterCommit() { deleteQuietly(List.of(file)); }
                });
            } else {
                deleteQuietly(List.of(file));
            }
        });
        workPhotoRepository.delete(photo);
        events.publishEvent(new PhotosChanged(contractorId));
        return idsFor(contractorId);
    }

    public Optional<WorkPhoto> find(Long id) {
        return workPhotoRepository.findById(id);
    }

    /** Resolves a stored photo to its file, refusing anything that would land outside the upload folder. */
    public Optional<Path> fileFor(WorkPhoto photo) {
        Path file = uploadDir.resolve(photo.getFileName()).normalize();
        if (!file.startsWith(uploadDir) || !Files.isRegularFile(file)) {
            return Optional.empty();
        }
        return Optional.of(file);
    }

    public void deleteQuietly(List<Path> files) {
        for (Path file : files) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException error) {
                // Best effort: an orphaned file is harmless, it is never linked to an account.
                log.warn("Work photo cleanup failed; an unreferenced file may remain", error);
            }
        }
    }

    /** Returns {contentType, extension} from the file's magic bytes, or null if it is not an allowed image. */
    private String[] detectType(MultipartFile photo) {
        byte[] head = new byte[12];
        int read;
        try (InputStream in = photo.getInputStream()) {
            read = in.readNBytes(head, 0, head.length);
        } catch (IOException e) {
            return null;
        }
        if (read >= 3 && (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF) {
            return new String[] {"image/jpeg", "jpg"};
        }
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        if (read >= 8 && Arrays.equals(Arrays.copyOf(head, 8), png)) {
            return new String[] {"image/png", "png"};
        }
        if (read >= 12 && head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
                && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P') {
            return new String[] {"image/webp", "webp"};
        }
        return null;
    }
}
