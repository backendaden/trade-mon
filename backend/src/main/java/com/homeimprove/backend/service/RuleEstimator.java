package com.homeimprove.backend.service;

import com.homeimprove.backend.service.ProjectSuggestionService.MaterialItem;
import com.homeimprove.backend.service.ProjectSuggestionService.MaterialsDraft;
import com.homeimprove.backend.service.ProjectSuggestionService.Suggestion;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The free, rule-based versions of the AI features, used when no ANTHROPIC_API_KEY is set.
 * Like the matching algorithm, they are fixed tables and keyword rules, so the same input always
 * gives the same answer and every number can be explained.
 *
 *   suggest      picks the trade whose keywords the description uses most, and the kind of job
 *   materials    a typical materials list for the kinds of job the description mentions
 *   workmanship  what customers' review comments say about the quality of the work, plus
 *                credit for posting work photos
 *
 * Words are compared with SkillMatcher's rules, so "leaking", "leaks" and "leak" all match.
 * Photos are not read: that needs the AI.
 */
public final class RuleEstimator {

    private RuleEstimator() {
    }

    /** One kind of job in a trade: the words that point to it and the materials it usually needs. */
    private record Job(String name, Set<String> words, List<MaterialItem> items) {
    }

    private static Job job(String name, String words, MaterialItem... items) {
        return new Job(name, SkillMatcher.words(words), List.of(items));
    }

    private static MaterialItem item(String name, String quantity, double low, double high) {
        return new MaterialItem(name, quantity, low, high);
    }

    // Typical US home-improvement store prices for a medium-size job. The first job in each trade is
    // the fallback when the description names none of them.
    private static final Map<String, List<Job>> JOBS = new LinkedHashMap<>();
    static {
        JOBS.put("Plumbing", List.of(
                job("Leak repair", "leak leaking drip dripping pipe pipes burst plumbing",
                        item("Pipe and fittings (PEX or copper)", "10 ft + fittings", 25, 80),
                        item("Shut-off valves", "2", 15, 40),
                        item("Thread tape and pipe sealant", "1 set", 8, 20),
                        item("Pipe insulation", "10 ft", 5, 15)),
                job("Faucet or sink replacement", "faucet sink basin vanity",
                        item("Faucet", "1", 80, 300),
                        item("Braided supply lines", "2", 12, 30),
                        item("Drain assembly and P-trap", "1", 15, 40),
                        item("Silicone caulk", "1 tube", 6, 12)),
                job("Toilet repair or replacement", "toilet flush running",
                        item("Toilet", "1", 150, 450),
                        item("Wax ring and closet bolts", "1 kit", 8, 20),
                        item("Supply line", "1", 8, 18),
                        item("Fill valve and flapper kit", "1", 15, 35)),
                job("Water heater replacement", "heater tank hot",
                        item("Water heater (40 to 50 gallon)", "1", 600, 1400),
                        item("Expansion tank", "1", 40, 80),
                        item("Fittings and flexible connectors", "1 set", 30, 80),
                        item("Vent or electrical connectors", "1 set", 40, 120)),
                job("Drain cleaning", "drain clog clogged slow backed sewer disposal",
                        item("Replacement P-trap", "1", 10, 25),
                        item("Enzyme drain cleaner", "1 bottle", 10, 25),
                        item("Plumber's putty and washers", "1 set", 5, 12))));
        JOBS.put("Electrical", List.of(
                job("Outlet or switch work", "outlet outlets socket switch switches gfci plug dimmer",
                        item("Outlets or switches (GFCI where needed)", "4", 10, 80),
                        item("Cover plates", "4", 4, 16),
                        item("12/2 cable", "25 ft", 25, 50),
                        item("Wire connectors and boxes", "1 set", 10, 30)),
                job("Light fixture or ceiling fan", "light lights lighting fixture fan lamp chandelier recessed",
                        item("Light fixture or ceiling fan", "1", 50, 300),
                        item("Fan-rated ceiling box", "1", 15, 35),
                        item("Wire connectors and mounting hardware", "1 set", 5, 15)),
                job("Panel or circuit upgrade", "panel breaker breakers circuit circuits tripping amp",
                        item("Circuit breakers", "2", 20, 120),
                        item("12/2 or 10/2 cable", "50 ft", 50, 120),
                        item("Load center (only if replacing the panel)", "1", 120, 400)),
                job("Rewiring", "wiring wire wires rewire rewiring electrical power",
                        item("12/2 cable", "250 ft", 120, 300),
                        item("Electrical boxes", "10", 15, 50),
                        item("Outlets and switches", "10", 30, 120),
                        item("Staples, connectors and clamps", "1 set", 15, 40))));
        JOBS.put("HVAC", List.of(
                job("Furnace or AC service", "furnace heat heating air conditioner conditioning cooling hvac filter pump",
                        item("Air filters", "4", 20, 80),
                        item("Capacitor and contactor parts", "1 set", 20, 80),
                        item("Condensate line cleaner and fittings", "1 set", 10, 30)),
                job("Thermostat replacement", "thermostat temperature",
                        item("Programmable or smart thermostat", "1", 30, 250),
                        item("Thermostat wire (18/5)", "25 ft", 10, 25),
                        item("Wall plate", "1", 5, 15)),
                job("Duct and vent work", "duct ducts ductwork vent vents airflow register",
                        item("Duct pipe and elbows", "1 set", 40, 150),
                        item("Foil tape and duct mastic", "1 set", 15, 35),
                        item("Registers and grilles", "4", 30, 100),
                        item("Duct insulation wrap", "1 roll", 20, 60))));
        JOBS.put("Tiling/Flooring", List.of(
                job("Tile install or retile", "tile tiles tiling retile grout backsplash shower",
                        item("Tile", "60 sq ft", 120, 600),
                        item("Thinset mortar", "2 bags", 30, 70),
                        item("Grout", "1 bag", 15, 35),
                        item("Cement backer board", "4 sheets", 50, 90),
                        item("Spacers and grout sealer", "1 set", 15, 35)),
                job("Wood, laminate or vinyl flooring", "floor floors flooring hardwood laminate vinyl plank planks",
                        item("Flooring", "200 sq ft", 400, 1600),
                        item("Underlayment", "200 sq ft", 60, 150),
                        item("Transition strips and trim", "1 set", 30, 100),
                        item("Fasteners or adhesive", "1 set", 25, 80)),
                job("Carpet", "carpet carpeting rug",
                        item("Carpet", "200 sq ft", 300, 1000),
                        item("Carpet pad", "200 sq ft", 80, 200),
                        item("Tack strip and seam tape", "1 set", 25, 60))));
        JOBS.put("General Carpentry", List.of(
                job("Doors, trim and cabinets", "door doors trim cabinet cabinets baseboard molding moulding shelf shelves closet",
                        item("Trim or moulding", "50 ft", 50, 200),
                        item("Door or cabinet hardware", "1 set", 20, 150),
                        item("Wood filler, glue and nails", "1 set", 15, 35),
                        item("Paint or stain", "1 gallon", 25, 60)),
                job("Deck or fence repair", "deck decking fence porch railing rail steps",
                        item("Pressure-treated lumber", "1 lot", 150, 600),
                        item("Deck screws and joist hangers", "1 set", 30, 80),
                        item("Stain or sealer", "1 gallon", 30, 80)),
                job("Framing and drywall", "frame framing wall walls drywall stud studs",
                        item("2x4 studs", "15", 60, 120),
                        item("Drywall sheets", "6", 80, 150),
                        item("Joint compound and tape", "1 set", 25, 45),
                        item("Drywall screws", "1 box", 10, 20))));
    }

    private static final Set<String> SMALL = Set.of("small", "minor", "little", "single", "one", "patch", "drip", "quick");
    private static final Set<String> LARGE = Set.of("whole", "entire", "full", "all", "every", "remodel", "renovate",
            "renovation", "basement", "house");

    private static int hits(Job job, Set<String> words) {
        int count = 0;
        for (String word : job.words()) if (words.contains(word)) count++;
        return count;
    }

    /**
     * The trade whose job words the description uses most (null if none or a tie), the best-fitting
     * kind of job, and a size from words like "small" or "whole". The summary is left empty so the
     * customer's own description stays as written.
     */
    public static Suggestion suggest(String description) {
        Set<String> words = SkillMatcher.words(description);
        String bestTrade = null;
        int best = 0;
        boolean tie = false;
        for (var entry : JOBS.entrySet()) {
            int score = 0;
            for (Job job : entry.getValue()) score += hits(job, words);
            if (score > best) {
                best = score;
                bestTrade = entry.getKey();
                tie = false;
            } else if (score == best && score > 0) {
                tie = true;
            }
        }
        if (bestTrade == null || tie) return new Suggestion(null, null, scope(description), null);
        return new Suggestion(bestTrade, bestJobs(bestTrade, words).get(0).name(), scope(description), null);
    }

    static String scope(String description) {
        Set<String> raw = new LinkedHashSet<>(List.of(
                (description == null ? "" : description).toLowerCase(Locale.ROOT).split("[^a-z]+")));
        if (raw.stream().anyMatch(LARGE::contains)) return "Large";
        if (raw.stream().anyMatch(SMALL::contains)) return "Small";
        return "Medium";
    }

    /** The jobs the description mentions, most words first; the trade's first job if it names none. */
    private static List<Job> bestJobs(String trade, Set<String> words) {
        List<Job> jobs = JOBS.getOrDefault(trade, List.of());
        List<Job> mentioned = new ArrayList<>(jobs.stream().filter(job -> hits(job, words) > 0).toList());
        mentioned.sort((a, b) -> hits(b, words) - hits(a, words));
        return mentioned.isEmpty() ? jobs.stream().limit(1).toList() : mentioned;
    }

    /** A typical materials list for the project's trade and the jobs its description mentions (at most two). */
    public static MaterialsDraft materials(String trade, String description) {
        List<Job> jobs = bestJobs(trade, SkillMatcher.words(description)).stream().limit(2).toList();
        if (jobs.isEmpty()) {
            return new MaterialsDraft(List.of(), "No standard materials list for this trade yet.");
        }
        List<MaterialItem> items = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Job job : jobs) for (MaterialItem item : job.items()) if (seen.add(item.name())) items.add(item);
        String kinds = String.join(" and ", jobs.stream().map(Job::name).toList());
        return new MaterialsDraft(items, "Standard list for " + kinds.toLowerCase(Locale.ROOT)
                + ", sized for a typical " + scope(description).toLowerCase(Locale.ROOT)
                + " job at common store prices. Built from the trade and description; photos are not read.");
    }

    /** A rule-based workmanship score and the note that explains it. */
    public record Workmanship(int score, String notes) {
    }

    private static final Set<String> GOOD = SkillMatcher.words("clean cleanly neat neatly tidy careful carefully "
            + "professional perfect perfectly solid straight level flawless detail detailed quality craftsmanship "
            + "beautiful excellent spotless precise sturdy seamless");
    private static final Set<String> BAD = SkillMatcher.words("sloppy messy mess crooked uneven careless damage damaged "
            + "broke broken crack cracked poor poorly redo shoddy rushed botched gaps unfinished wobbly");
    static final double NEUTRAL = MatchScorer.UNRATED_WORKMANSHIP;
    static final double PER_GOOD_WORD = 8;
    static final double PER_BAD_WORD = 12;
    static final double PER_PHOTO = 2.5;
    static final int PHOTOS_COUNTED = 4;

    /**
     * Starts at the neutral 50, adds 8 for each quality word in a review ("neat", "level", "clean")
     * and takes 12 for each problem word ("sloppy", "crooked", "cracked"), each word counted once per
     * review, plus 2.5 per work photo up to 4 (10 points) for showing their work. Kept between 0 and 100.
     * Null (unrated, counts as 50) when no review talks about the work and there are no photos.
     * shortcut: no negation handling ("not clean" counts as clean), upgrade to the AI review when a key is set.
     */
    public static Workmanship workmanship(List<String> reviewComments, int photoCount) {
        int good = 0;
        int bad = 0;
        for (String comment : reviewComments) {
            Set<String> words = SkillMatcher.words(comment);
            for (String word : words) {
                if (GOOD.contains(word)) good++;
                if (BAD.contains(word)) bad++;
            }
        }
        int photos = Math.max(0, Math.min(PHOTOS_COUNTED, photoCount));
        if (good + bad == 0 && photos == 0) return null;
        double score = NEUTRAL + PER_GOOD_WORD * good - PER_BAD_WORD * bad + PER_PHOTO * photos;
        int rounded = (int) Math.round(Math.max(0, Math.min(100, score)));
        return new Workmanship(rounded, "From reviews: " + good + " mention" + (good == 1 ? "" : "s")
                + " of quality work, " + bad + " of problems; " + photos + " work photo" + (photos == 1 ? "" : "s") + " posted.");
    }
}
