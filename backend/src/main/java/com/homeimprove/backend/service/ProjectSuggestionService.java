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
import com.homeimprove.backend.model.ProjectRequest;
import com.homeimprove.backend.repository.ProjectRequestRepository;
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
 * Also builds the rough AI materials list and cost range for a saved project
 * ({@link #estimateMaterials}). The key comes from the
 * ANTHROPIC_API_KEY environment variable and never reaches the browser.
 * With no key, the free rule-based versions in {@link RuleEstimator} answer instead
 * (from the trade and description; photos are only read by the AI).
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
    private final ProjectRequestRepository projects;
    private final MatchRateLimiter limiter = new MatchRateLimiter(10, 60_000);

    public ProjectSuggestionService(@Value("${anthropic.api-key:${ANTHROPIC_API_KEY:}}") String apiKey, UserRepository users,
                                    ProjectRequestRepository projects) {
        String key = apiKey == null ? "" : apiKey.trim();
        this.client = key.isEmpty() ? null : AnthropicOkHttpClient.builder().apiKey(key).build();
        this.users = users;
        this.projects = projects;
    }

    /** One line of the AI materials list. Costs are the total for that line, in US dollars. */
    public record MaterialItem(
            @JsonPropertyDescription("Material name, for example \"Porcelain floor tile 12x24\".") String name,
            @JsonPropertyDescription("Amount with unit, for example \"60 sq ft\" or \"2 tubes\".") String quantity,
            @JsonPropertyDescription("Low end of the cost for this whole line, in US dollars.") double lowCost,
            @JsonPropertyDescription("High end of the cost for this whole line, in US dollars.") double highCost) {
    }

    /** What Claude returns for a materials estimate. */
    public record MaterialsDraft(
            List<MaterialItem> items,
            @JsonPropertyDescription("One or two sentences: what the estimate assumes and what could change it.") String notes) {
    }

    /** What is stored on the project and shown: totals are added up here, not taken from the model. */
    public record MaterialsEstimate(List<MaterialItem> items, double lowTotal, double highTotal, String notes,
                                    String createdAt) {
    }

    private static final String MATERIALS_INSTRUCTIONS = """
            You estimate materials for a home-improvement job posted by a homeowner, before any contractor
            has quoted. From the trade, the description and the photos (the space now, and how they want it
            to look), list the materials a small contractor would buy, with quantities you can justify from
            what is visible, and a realistic low-to-high cost for each line at typical US home-improvement
            store prices. Materials only: no labor, tools, permits or delivery. Keep it to the main items
            (at most 20 lines). If the photos do not show enough to size the job, say what you assumed.""";

    /**
     * The project owner asks Claude for a rough materials list and cost range. The result is saved on
     * the project, so the customer and contractors in the trade can see it without another call.
     *
     * @throws IllegalArgumentException the project does not exist
     * @throws SecurityException        not the project's owner
     * @throws IllegalStateException    feature off, too many requests, or the AI call failed
     */
    public MaterialsEstimate estimateMaterials(Long projectId, Long userId) {
        ProjectRequest project = projects.findById(projectId)
                .orElseThrow(() -> new IllegalArgumentException("That project no longer exists."));
        if (userId == null || !project.getCustomerId().equals(userId)) {
            throw new SecurityException("Only the project's owner can ask for a materials estimate.");
        }
        if (!isConfigured()) {
            // Free rule-based list (RuleEstimator) when no AI key is set.
            MaterialsEstimate estimate = cleaned(RuleEstimator.materials(project.getTrade(), project.getDescription()),
                    java.time.Instant.now().toString());
            projects.saveAiMaterials(projectId, JSON.writeValueAsString(estimate));
            return estimate;
        }
        List<ContentBlockParam> content = new ArrayList<>();
        content.add(label("Trade: " + project.getTrade() + "\nDescription: " + project.getDescription()));
        if (!project.getPhotos().isEmpty()) {
            content.add(label("Photos of the space as it is now:"));
            content.addAll(toImageBlocks(project.getPhotos()));
        }
        if (!project.getInspirationPhotos().isEmpty()) {
            content.add(label("Photos of how the homeowner wants it to look:"));
            content.addAll(toImageBlocks(project.getInspirationPhotos()));
        }
        if (!limiter.tryAcquire("customer:" + userId)) {
            throw new IllegalStateException("Too many AI requests in a minute. Wait a moment and try again.");
        }
        var params = MessageCreateParams.builder()
                .model(MODEL)
                .maxTokens(8000L)
                .system(MATERIALS_INSTRUCTIONS)
                .outputConfig(MaterialsDraft.class)
                .addUserMessageOfContentBlockParams(content)
                .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
                .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                .build();
        try {
            StructuredMessage<MaterialsDraft> message = client.messages().create(params);
            if (message.stopReason().filter(StopReason.REFUSAL::equals).isPresent()) {
                throw new IllegalStateException("No estimate could be made for this project.");
            }
            MaterialsDraft draft = message.content().stream().flatMap(block -> block.text().stream())
                    .map(text -> text.text()).findFirst()
                    .orElseThrow(() -> new IllegalStateException("No estimate came back. Try again."));
            MaterialsEstimate estimate = cleaned(draft, java.time.Instant.now().toString());
            projects.saveAiMaterials(projectId, JSON.writeValueAsString(estimate));
            return estimate;
        } catch (AnthropicServiceException e) {
            throw new IllegalStateException("The AI estimate service is unavailable right now. Try again later.", e);
        } catch (AnthropicException e) {
            throw new IllegalStateException("Could not reach the AI estimate service. Try again later.", e);
        }
    }

    private static final tools.jackson.databind.json.JsonMapper JSON = tools.jackson.databind.json.JsonMapper.builder().build();

    /** Drops empty lines, fixes negative or swapped costs, rounds to cents and adds up the totals. */
    static MaterialsEstimate cleaned(MaterialsDraft draft, String createdAt) {
        List<MaterialItem> items = new ArrayList<>();
        double low = 0;
        double high = 0;
        for (MaterialItem item : draft.items() == null ? List.<MaterialItem>of() : draft.items()) {
            if (item == null || item.name() == null || item.name().isBlank() || items.size() == 20) continue;
            double a = cents(item.lowCost());
            double b = cents(item.highCost());
            MaterialItem clean = new MaterialItem(clip(item.name(), 80), clip(item.quantity(), 40), Math.min(a, b), Math.max(a, b));
            items.add(clean);
            low += clean.lowCost();
            high += clean.highCost();
        }
        return new MaterialsEstimate(items, cents(low), cents(high), clip(draft.notes(), 500), createdAt);
    }

    private static double cents(double dollars) {
        if (Double.isNaN(dollars) || dollars < 0) return 0;
        return Math.round(Math.min(dollars, 1_000_000) * 100) / 100.0;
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
            // Free rule-based suggestion (RuleEstimator) from the description; photos need the AI.
            if (!SkillMatcher.hasMatchableWords(description)) {
                throw new IllegalArgumentException("Describe the job in a few words first, for example \"leaking kitchen faucet\".");
            }
            return cleaned(RuleEstimator.suggest(clip(description, MAX_DESCRIPTION)));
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
