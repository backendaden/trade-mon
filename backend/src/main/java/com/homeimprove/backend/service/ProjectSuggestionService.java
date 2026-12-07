package com.homeimprove.backend.service;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.ImageBlockParam;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.StructuredMessage;
import com.anthropic.models.messages.TextBlockParam;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads a customer's project photos with Claude and suggests the trade, the
 * kind of project and its scope, so the New project form can be pre-filled.
 * The customer always confirms or corrects the suggestion before saving.
 *
 * The only class that talks to the Claude API. The key comes from the
 * ANTHROPIC_API_KEY environment variable and never reaches the browser.
 * With no key the feature is simply off and the form works as before.
 */
@Service
public class ProjectSuggestionService {

    public static final List<String> TRADES =
            List.of("General Carpentry", "Electrical", "Plumbing", "HVAC", "Tiling/Flooring");
    static final int MAX_PHOTOS = 4;
    // Photos arrive already shrunk to 900 px JPEGs; this bounds anything else sent to the endpoint.
    static final int MAX_PHOTO_CHARS = 2_000_000;
    private static final int MAX_DESCRIPTION = 1000;
    private static final String MODEL = "claude-opus-5-5";

    /** What Claude returns. The JSON schema sent to the API is derived from this record. */
    public record Suggestion(
            @JsonPropertyDescription("Exactly one of: General Carpentry, Electrical, Plumbing, HVAC, Tiling/Flooring. "
                    + "Use \"None\" if the work fits none of them.")
            String trade,
            @JsonPropertyDescription("Short name of the project, for example \"Bathroom floor retiling\".")
            String projectType,
            @JsonPropertyDescription("Size of the job: \"Small\", \"Medium\" or \"Large\".")
            String scope,
            @JsonPropertyDescription("Two or three plain sentences a contractor can quote from: what is there now, "
                    + "what needs doing, and anything visible that affects the work.")
            String summary) {
    }

    private static final String INSTRUCTIONS = """
            You help a homeowner post a home-improvement job on a marketplace for small contractors.
            Look at the photos of the space now and of how they want it to look (either set may be missing),
            and the homeowner's note if any, and say which trade the job needs,
            what kind of project it is, how big it is, and summarize the work for contractors.
            The trades on offer are General Carpentry, Electrical, Plumbing, HVAC and Tiling/Flooring.
            Describe only what the photos show; if they are unclear, say so in the summary.
            The homeowner will check and correct your answer, so give your best single guess.""";

    private final AnthropicClient client;
    private final UserRepository users;
    private final MatchRateLimiter limiter = new MatchRateLimiter(10, 60_000);

    public ProjectSuggestionService(@Value("${anthropic.api-key:${ANTHROPIC_API_KEY:}}") String apiKey, UserRepository users) {
        String key = apiKey == null ? "" : apiKey.trim();
        this.client = key.isEmpty() ? null : AnthropicOkHttpClient.builder().apiKey(key).build();
        this.users = users;
    }

    public boolean isConfigured() {
        return client != null;
    }

    /**
     * @throws IllegalArgumentException bad input (shown to the customer)
     * @throws SecurityException        not a customer
     * @throws IllegalStateException    feature off, too many requests, or the AI call failed
     */
    public Suggestion suggest(Long customerId, List<String> photos, List<String> inspirationPhotos, String description) {
        boolean isCustomer = customerId != null
                && users.findById(customerId).map(u -> "customer".equals(u.getRole())).orElse(false);
        if (!isCustomer) throw new SecurityException("Only customers can get project suggestions.");
        if (!isConfigured()) {
            throw new IllegalStateException("Photo suggestions are turned off on this server. Pick the trade yourself.");
        }
        List<String> now = photos == null ? List.of() : photos;
        List<String> goal = inspirationPhotos == null ? List.of() : inspirationPhotos;
        if (now.isEmpty() && goal.isEmpty()) throw new IllegalArgumentException("Add at least one photo first.");
        List<ContentBlockParam> content = new ArrayList<>();
        if (!now.isEmpty()) {
            content.add(label("Photos of the space as it is now:"));
            content.addAll(toImageBlocks(now));
        }
        if (!goal.isEmpty()) {
            content.add(label("Photos of how the homeowner wants it to look:"));
            content.addAll(toImageBlocks(goal));
        }
        String note = description == null ? "" : description.strip();
        if (note.length() > MAX_DESCRIPTION) note = note.substring(0, MAX_DESCRIPTION);
        content.add(ContentBlockParam.ofText(TextBlockParam.builder()
                .text(note.isEmpty() ? "No note from the homeowner." : "Homeowner's note: " + note)
                .build()));

        if (!limiter.tryAcquire("customer:" + customerId)) {
            throw new IllegalStateException("Too many suggestions in a minute. Wait a moment and try again.");
        }

        var params = MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(4000L)
                .system(INSTRUCTIONS)
                .outputConfig(Suggestion.class)
                .addUserMessageOfContentBlockParams(content)
                // If Claude declines, the API retries on its recommended fallback model.
                .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
                .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                .build();
        try {
            StructuredMessage<Suggestion> message = client.messages().create(params);
            if (message.stopReason().filter(StopReason.REFUSAL::equals).isPresent()) {
                throw new IllegalStateException("No suggestion for these photos. Pick the trade yourself.");
            }
            Suggestion raw = message.content().stream()
                    .flatMap(block -> block.text().stream())
                    .map(text -> text.text())
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("No suggestion came back. Pick the trade yourself."));
            return cleaned(raw);
        } catch (AnthropicServiceException e) {
            throw new IllegalStateException("The suggestion service is unavailable right now. Pick the trade yourself.", e);
        } catch (AnthropicException e) {
            throw new IllegalStateException("Could not reach the suggestion service. Pick the trade yourself.", e);
        }
    }

    /** Keeps only a trade the app supports (null means "let the customer choose") and trims the text fields. */
    static Suggestion cleaned(Suggestion raw) {
        String trade = raw.trade() == null ? null : TRADES.stream()
                .filter(t -> t.equalsIgnoreCase(raw.trade().strip())).findFirst().orElse(null);
        return new Suggestion(trade, clip(raw.projectType(), 80), clip(raw.scope(), 20), clip(raw.summary(), MAX_DESCRIPTION));
    }

    /** Validates the photos (data URLs made by the New project page) and turns them into image blocks. */
    static List<ContentBlockParam> toImageBlocks(List<String> photos) {
        if (photos == null || photos.isEmpty()) throw new IllegalArgumentException("Add at least one photo first.");
        if (photos.size() > MAX_PHOTOS) throw new IllegalArgumentException("Use at most " + MAX_PHOTOS + " photos.");
        List<ContentBlockParam> blocks = new ArrayList<>();
        for (String photo : photos) {
            if (photo == null || photo.length() > MAX_PHOTO_CHARS) {
                throw new IllegalArgumentException("One of the photos is too large.");
            }
            Base64ImageSource.MediaType type;
            if (photo.startsWith("data:image/jpeg;base64,")) type = Base64ImageSource.MediaType.IMAGE_JPEG;
            else if (photo.startsWith("data:image/png;base64,")) type = Base64ImageSource.MediaType.IMAGE_PNG;
            else if (photo.startsWith("data:image/webp;base64,")) type = Base64ImageSource.MediaType.IMAGE_WEBP;
            else throw new IllegalArgumentException("Photos must be JPG, PNG or WebP images.");
            String data = photo.substring(photo.indexOf(',') + 1);
            if (data.isEmpty() || !data.matches("[A-Za-z0-9+/]+={0,2}")) {
                throw new IllegalArgumentException("One of the photos could not be read.");
            }
            blocks.add(ContentBlockParam.ofImage(ImageBlockParam.builder()
                    .source(Base64ImageSource.builder().mediaType(type).data(data).build())
                    .build()));
        }
        return blocks;
    }

    private static ContentBlockParam label(String text) {
        return ContentBlockParam.ofText(TextBlockParam.builder().text(text).build());
    }

    private static String clip(String text, int max) {
        if (text == null) return "";
        String t = text.strip();
        return t.length() > max ? t.substring(0, max) : t;
    }
}
