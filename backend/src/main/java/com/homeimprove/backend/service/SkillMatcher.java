package com.homeimprove.backend.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * How well a contractor's skills fit the words a customer used.
 *
 * Contractors list the kinds of work they are good at ("Roofing", "Gutters",
 * "Deck repair") and can write a short bio. A customer's project description
 * is broken into words, and each skill whose words all appear in it counts as
 * a match. Words the bio shares with the description add a smaller amount.
 *
 * Words are compared after a light trim of endings, so "roof", "roofs" and
 * "roofing" all match each other, as do "leak", "leaks" and "leaking".
 *
 * The same rules are copied in frontend/src/js/demoServer.js for demo mode.
 */
public final class SkillMatcher {

    public static final int MAX_SKILLS = 10;
    public static final int MAX_SKILL_LENGTH = 40;
    public static final int MAX_BIO_LENGTH = 500;

    private static final Pattern SKILL = Pattern.compile("[A-Za-z0-9 &'/-]+");
    private static final Pattern NOT_LETTERS = Pattern.compile("[^a-z0-9]+");

    // Filler words, plus words nearly every job and bio uses, so they never count as a match.
    private static final Set<String> IGNORED = Set.of(
            "the", "and", "for", "with", "our", "your", "you", "are", "was", "were", "has", "have", "had",
            "this", "that", "there", "their", "them", "they", "from", "into", "out", "but", "not", "all",
            "any", "some", "can", "will", "would", "could", "should", "need", "needs", "want", "wants",
            "like", "also", "just", "get", "got", "done", "about", "over", "under", "very", "more", "much",
            "new", "old", "home", "house", "work", "job", "jobs", "project", "fix", "repair", "repairs",
            "replace", "install", "help", "please", "year", "years", "experience", "service", "services");

    private static final double FIRST_SKILL_POINTS = 70;
    private static final double EXTRA_SKILL_POINTS = 15;
    private static final double BIO_WORD_POINTS = 10;
    private static final double BIO_MAX_POINTS = 30;

    private SkillMatcher() {
    }

    /** The result for one contractor: a 0-to-100 score and which of their skills matched. */
    public record Fit(double score, List<String> matchedSkills) {
    }

    /** Scores one contractor's skills and bio against the customer's words. */
    public static Fit fit(String projectText, List<String> skills, String bio) {
        Set<String> projectWords = words(projectText);
        if (projectWords.isEmpty()) {
            return new Fit(0, List.of());
        }

        List<String> matched = new ArrayList<>();
        for (String skill : skills) {
            Set<String> skillWords = words(skill);
            if (!skillWords.isEmpty() && projectWords.containsAll(skillWords)) {
                matched.add(skill);
            }
        }

        Set<String> shared = words(bio);
        shared.retainAll(projectWords);

        double score = matched.isEmpty() ? 0 : FIRST_SKILL_POINTS + EXTRA_SKILL_POINTS * (matched.size() - 1);
        score += Math.min(BIO_MAX_POINTS, BIO_WORD_POINTS * shared.size());
        return new Fit(Math.min(100, score), matched);
    }

    /** True when the text has at least one word that can match a skill. */
    public static boolean hasMatchableWords(String text) {
        return !words(text).isEmpty();
    }

    /**
     * Checks a contractor's skill list and returns it cleaned: trimmed, blanks
     * dropped, duplicates removed ignoring case.
     */
    public static List<String> cleanSkills(List<String> skills) {
        if (skills == null) {
            return List.of();
        }
        Set<String> seen = new LinkedHashSet<>();
        List<String> cleaned = new ArrayList<>();
        for (String raw : skills) {
            String skill = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
            if (skill.isEmpty()) {
                continue;
            }
            if (skill.length() > MAX_SKILL_LENGTH) {
                throw new IllegalArgumentException("\"" + skill + "\" is too long. Keep each kind of work to "
                        + MAX_SKILL_LENGTH + " characters or fewer.");
            }
            if (!SKILL.matcher(skill).matches()) {
                throw new IllegalArgumentException("\"" + skill + "\" can only use letters, numbers, spaces, "
                        + "dashes, slashes, & and apostrophes.");
            }
            if (seen.add(skill.toLowerCase(Locale.ROOT))) {
                cleaned.add(skill);
            }
        }
        if (cleaned.size() > MAX_SKILLS) {
            throw new IllegalArgumentException("List up to " + MAX_SKILLS + " kinds of work. Remove a few and try again.");
        }
        return cleaned;
    }

    /** Trims a bio and checks its length. Blank becomes null. */
    public static String cleanBio(String bio) {
        if (bio == null || bio.isBlank()) {
            return null;
        }
        String trimmed = bio.trim();
        if (trimmed.length() > MAX_BIO_LENGTH) {
            throw new IllegalArgumentException("Keep the description of your work to " + MAX_BIO_LENGTH + " characters or fewer.");
        }
        return trimmed;
    }

    /** Skills are stored in one column, separated by commas. Skills themselves cannot contain commas. */
    public static String joinSkills(List<String> skills) {
        return skills.isEmpty() ? null : String.join(", ", skills);
    }

    public static List<String> splitSkills(String stored) {
        if (stored == null || stored.isBlank()) {
            return List.of();
        }
        return Arrays.stream(stored.split(","))
                .map(String::trim)
                .filter(skill -> !skill.isEmpty())
                .toList();
    }

    static Set<String> words(String text) {
        Set<String> words = new LinkedHashSet<>();
        if (text == null) {
            return words;
        }
        for (String word : NOT_LETTERS.split(text.toLowerCase(Locale.ROOT))) {
            if (word.length() < 3 || IGNORED.contains(word)) {
                continue;
            }
            words.add(stem(word));
        }
        return words;
    }

    /** Trims common endings: roofing, roofs -> roof; leaking -> leak; tiles, tiling -> til. */
    static String stem(String word) {
        String stem = word;
        if (stem.endsWith("ing") && stem.length() > 5) {
            stem = stem.substring(0, stem.length() - 3);
        } else if (stem.endsWith("ed") && stem.length() > 4) {
            stem = stem.substring(0, stem.length() - 2);
        } else if (stem.endsWith("s") && !stem.endsWith("ss") && stem.length() > 3) {
            stem = stem.substring(0, stem.length() - 1);
        }
        if (stem.endsWith("e") && stem.length() > 3) {
            stem = stem.substring(0, stem.length() - 1);
        }
        return stem;
    }
}
