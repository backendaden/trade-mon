package com.homeimprove.backend.service;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.ImageBlockParam;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.StructuredMessage;
import com.anthropic.models.messages.TextBlockParam;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.homeimprove.backend.model.WorkPhoto;
import com.homeimprove.backend.repository.UserRepository;
import com.homeimprove.backend.repository.WorkPhotoRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Scores a contractor's workmanship (0 to 100) from their work photos, using
 * Claude with a fixed rubric: clean paint edges, tile alignment, gaps and seams,
 * level and straight lines, and finish quality. Matching uses the score as its
 * "workmanship" criterion.
 *
 * Runs in the background after a contractor's photo set changes (sign-up, add,
 * delete), so uploads never wait on it, and one at a time, so the last change
 * wins. With no ANTHROPIC_API_KEY nothing is scored and matching treats every
 * contractor as unrated.
 */
@Service
public class WorkmanshipService {

    private static final Logger log = LoggerFactory.getLogger(WorkmanshipService.class);
    private static final String MODEL = "claude-opus-5-5";
    /** Claude's recommended longest edge; larger images are scaled down before sending. */
    private static final int MAX_EDGE = 1568;
    /** Raw bytes that stay under the API's 5 MB per-image limit once base64-encoded. */
    private static final long MAX_RAW_BYTES = 3_700_000;
    /** About a 60-megapixel photo; anything larger in a 5 MB file is not a normal photo. */
    private static final long MAX_PIXELS = 60_000_000;

    public record Review(
            @JsonPropertyDescription("False if the photos do not show finished trade work (for example a logo, a selfie or a blank wall).")
            boolean showsFinishedWork,
            @JsonPropertyDescription("Workmanship from 0 to 100 using the rubric. Use 0 when showsFinishedWork is false.")
            int score,
            @JsonPropertyDescription("One or two plain sentences a homeowner can read: what looks well done and what does not.")
            String notes) {
    }

    private static final String RUBRIC = """
            You review photos of a contractor's finished work for a home-improvement marketplace.
            Judge only what is visible, using this fixed rubric, each worth up to 20 points:
            1. Edges: clean, straight paint and caulk lines; no overpaint or ragged cuts.
            2. Alignment: tiles, boards, trim and fixtures aligned, level and evenly spaced.
            3. Gaps and seams: tight, even joints and grout lines; no open seams or structural gaps.
            4. Finish: smooth, even surfaces with no visible defects, drips, cracks or damage.
            5. Neatness: tidy, complete-looking work with exposed wiring, pipes and fasteners finished properly.
            Add the five parts for a score from 0 to 100. Photo quality is not workmanship: if a part
            cannot be seen, score it from the parts you can see rather than marking it down.""";

    private final AnthropicClient client;
    private final WorkPhotoRepository photos;
    private final WorkPhotoService photoFiles;
    private final UserRepository users;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "workmanship-scoring");
        thread.setDaemon(true);
        return thread;
    });

    public WorkmanshipService(@Value("${anthropic.api-key:${ANTHROPIC_API_KEY:}}") String apiKey,
                              WorkPhotoRepository photos, WorkPhotoService photoFiles, UserRepository users) {
        String key = apiKey == null ? "" : apiKey.trim();
        this.client = key.isEmpty() ? null : AnthropicOkHttpClient.builder().apiKey(key).build();
        this.photos = photos;
        this.photoFiles = photoFiles;
        this.users = users;
    }

    /** Runs once the photo change is committed (or right away outside a transaction). */
    @TransactionalEventListener(fallbackExecution = true)
    public void onPhotosChanged(WorkPhotoService.PhotosChanged event) {
        if (client != null) worker.submit(() -> rescore(event.contractorId()));
    }

    @PreDestroy
    void stop() {
        worker.shutdownNow();
    }

    void rescore(Long contractorId) {
        try {
            List<WorkPhoto> set = photos.findByContractorIdOrderByIdAsc(contractorId);
            List<ContentBlockParam> content = new ArrayList<>();
            for (WorkPhoto photo : set) {
                photoFiles.fileFor(photo).flatMap(WorkmanshipService::imageBlock).ifPresent(content::add);
            }
            if (content.isEmpty()) {
                users.saveWorkmanship(contractorId, null, null);
                return;
            }
            content.add(ContentBlockParam.ofText(TextBlockParam.builder()
                    .text("Score the workmanship shown in these " + content.size() + " photos.").build()));

            var params = MessageCreateParams.builder()
                    .model(MODEL)
                    .maxTokens(4000L)
                    .system(RUBRIC)
                    .outputConfig(Review.class)
                    .addUserMessageOfContentBlockParams(content)
                    .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
                    .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                    .build();
            StructuredMessage<Review> message = client.messages().create(params);
            if (message.stopReason().filter(StopReason.REFUSAL::equals).isPresent()) {
                log.warn("Workmanship review declined for contractor {}", contractorId);
                return;
            }
            message.content().stream().flatMap(block -> block.text().stream()).findFirst()
                    .ifPresent(text -> save(contractorId, text.text()));
        } catch (AnthropicException e) {
            // The previous score stays; the next photo change tries again.
            log.warn("Workmanship scoring failed for contractor {}: {}", contractorId, e.getMessage());
        } catch (RuntimeException e) {
            log.error("Workmanship scoring failed for contractor {}", contractorId, e);
        }
    }

    void save(Long contractorId, Review review) {
        String notes = review.notes() == null ? "" : review.notes().strip();
        if (notes.length() > 500) notes = notes.substring(0, 500);
        Integer score = review.showsFinishedWork() ? Math.max(0, Math.min(100, review.score())) : null;
        users.saveWorkmanship(contractorId, score, notes.isEmpty() ? null : notes);
    }

    /** A stored photo as an image block, scaled down if needed; empty if it cannot be read or is too big. */
    static Optional<ContentBlockParam> imageBlock(Path file) {
        try {
            byte[] bytes;
            Base64ImageSource.MediaType type;
            BufferedImage image = safeToDecode(file) ? ImageIO.read(file.toFile()) : null;
            if (image != null) {
                bytes = asJpeg(image);
                type = Base64ImageSource.MediaType.IMAGE_JPEG;
            } else if (file.toString().endsWith(".webp") && Files.size(file) <= MAX_RAW_BYTES) {
                // shortcut: Java cannot decode WebP, so it is sent as-is when small enough; large WebP photos are skipped.
                bytes = Files.readAllBytes(file);
                type = Base64ImageSource.MediaType.IMAGE_WEBP;
            } else {
                return Optional.empty();
            }
            if (bytes.length > MAX_RAW_BYTES) return Optional.empty();
            return Optional.of(ContentBlockParam.ofImage(ImageBlockParam.builder()
                    .source(Base64ImageSource.builder().mediaType(type).data(Base64.getEncoder().encodeToString(bytes)).build())
                    .build()));
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /** Reads only the header: refuses images whose pixel count would exhaust memory when decoded. */
    static boolean safeToDecode(Path file) throws IOException {
        try (var in = ImageIO.createImageInputStream(file.toFile())) {
            var readers = in == null ? null : ImageIO.getImageReaders(in);
            if (readers == null || !readers.hasNext()) return false;
            var reader = readers.next();
            try {
                reader.setInput(in, true, true);
                return (long) reader.getWidth(0) * reader.getHeight(0) <= MAX_PIXELS;
            } finally {
                reader.dispose();
            }
        }
    }

    /** Scales to at most MAX_EDGE on the longest side and encodes as JPEG (transparent areas become white). */
    static byte[] asJpeg(BufferedImage source) throws IOException {
        double scale = Math.min(1.0, (double) MAX_EDGE / Math.max(source.getWidth(), source.getHeight()));
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = target.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, width, height);
        g.drawImage(source, 0, 0, width, height, null);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(target, "jpg", out);
        return out.toByteArray();
    }
}
