package com.homeimprove.backend.service;

import com.homeimprove.backend.model.ProjectRequest;
import com.homeimprove.backend.repository.ProjectRequestRepository;
import com.homeimprove.backend.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Helps a customer describe a project, using the fixed rules in {@link RuleEstimator}:
 * <ul>
 *   <li>{@link #suggest}: from the job description, suggests the trade, the kind of project and
 *       its size, so the New project form can be pre-filled. The customer always confirms or
 *       corrects it before saving.</li>
 *   <li>{@link #estimateMaterials}: a rough materials list and low-to-high cost range for a saved
 *       project, stored on the project so contractors in the trade can see it too.</li>
 * </ul>
 * Both are keyword and table rules, so the same input always gives the same answer and every
 * number can be explained. Nothing leaves the server.
 */
@Service
public class ProjectSuggestionService {

    public static final List<String> TRADES =
            List.of("General Carpentry", "Electrical", "Plumbing", "HVAC", "Tiling/Flooring");
    private static final int MAX_DESCRIPTION = 1000;

    /** A suggestion for the New project form: trade (null = let the customer choose), project type, size and summary. */
    public record Suggestion(String trade, String projectType, String scope, String summary) {
    }

    /** One line of a rough materials list. Costs are the total for that line, in US dollars. */
    public record MaterialItem(String name, String quantity, double lowCost, double highCost) {
    }

    /** A materials list before it is checked and totalled. */
    public record MaterialsDraft(List<MaterialItem> items, String notes) {
    }

    /** What is stored on the project and shown: the totals are added up here. */
    public record MaterialsEstimate(List<MaterialItem> items, double lowTotal, double highTotal, String notes,
                                    String createdAt) {
    }

    private final UserRepository users;
    private final ProjectRequestRepository projects;

    public ProjectSuggestionService(UserRepository users, ProjectRequestRepository projects) {
        this.users = users;
        this.projects = projects;
    }

    /**
     * The project owner asks for a rough materials list and cost range. The result is saved on
     * the project, so the customer and contractors in the trade can see it.
     *
     * @throws IllegalArgumentException the project does not exist
     * @throws SecurityException        not the project's owner
     */
    public MaterialsEstimate estimateMaterials(Long projectId, Long userId) {
        ProjectRequest project = projects.findById(projectId)
                .orElseThrow(() -> new IllegalArgumentException("That project no longer exists."));
        if (userId == null || !project.getCustomerId().equals(userId)) {
            throw new SecurityException("Only the project's owner can ask for a materials estimate.");
        }
        MaterialsEstimate estimate = cleaned(RuleEstimator.materials(project.getTrade(), project.getDescription()),
                java.time.Instant.now().toString());
        projects.saveRoughMaterials(projectId, JSON.writeValueAsString(estimate));
        return estimate;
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

    /**
     * Suggests the trade, kind of project and size from the customer's description.
     *
     * @throws IllegalArgumentException no usable description (shown to the customer)
     * @throws SecurityException        not a customer
     */
    public Suggestion suggest(Long customerId, String description) {
        boolean isCustomer = customerId != null
                && users.findById(customerId).map(u -> "customer".equals(u.getRole())).orElse(false);
        if (!isCustomer) throw new SecurityException("Only customers can get project suggestions.");
        if (!SkillMatcher.hasMatchableWords(description)) {
            throw new IllegalArgumentException("Describe the job in a few words first, for example \"leaking kitchen faucet\".");
        }
        return cleaned(RuleEstimator.suggest(clip(description, MAX_DESCRIPTION)));
    }

    /** Keeps only a trade the app supports (null means "let the customer choose") and trims the text fields. */
    static Suggestion cleaned(Suggestion raw) {
        String trade = raw.trade() == null ? null : TRADES.stream()
                .filter(t -> t.equalsIgnoreCase(raw.trade().strip())).findFirst().orElse(null);
        return new Suggestion(trade, clip(raw.projectType(), 80), clip(raw.scope(), 20), clip(raw.summary(), MAX_DESCRIPTION));
    }

    private static String clip(String text, int max) {
        if (text == null) return "";
        String t = text.strip();
        return t.length() > max ? t.substring(0, max) : t;
    }
}
