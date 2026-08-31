package com.helpdesk.support.lib;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic text-normalization helpers shared by {@code DeterministicEmailSummaryService}
 * (email cleaning) and {@code TicketCorrelationService} (same-issue matching), so both operate
 * on identical "what counts as a word" / "what counts as a business identifier" rules instead of
 * drifting apart over time.
 */
public final class EmailContentNormalizer {

    private EmailContentNormalizer() {
    }

    // Alphanumeric segments joined by / or - containing at least one digit - invoice/order/
    // use-case/transaction numbers etc (e.g. "BILL/2026-27/08/01821", "ORDER-12345"). Broad by
    // design: this fallback has to work for any customer's own numbering scheme, not one format.
    private static final Pattern IDENTIFIER_PATTERN =
            Pattern.compile("\\b[A-Za-z0-9]{2,15}(?:[/-][A-Za-z0-9]{1,15}){1,6}\\b");

    private static final Set<String> STOPWORDS = Set.of(
            "the", "a", "an", "is", "are", "was", "were", "to", "for", "of", "in", "on", "and", "or",
            "we", "you", "i", "it", "this", "that", "please", "hi", "hello", "dear", "team", "support",
            "regards", "thanks", "thank", "re", "fwd", "fw", "from", "with", "have", "has", "been",
            "be", "will", "can", "could", "would", "our", "your", "us", "not", "but", "so", "as", "at",
            "by", "if", "when", "then", "also", "getting", "get", "got", "while", "there", "here", "just"
    );

    /** Words carrying strong same-incident signal on their own (failure vocabulary + error codes). */
    private static final Set<String> STRONG_SIGNAL_WORDS = Set.of(
            "error", "fail", "crash", "timeout", "exception", "down", "outage", "unavailable",
            "broken", "denied", "unauthorized", "reject", "corrupt"
    );

    /** Lowercases, strips a leading Re:/Fwd:/Fw: prefix, strips punctuation, collapses whitespace. */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String s = text.toLowerCase(Locale.ROOT);
        s = s.replaceAll("^(re|fwd|fw)\\s*:\\s*", "");
        s = s.replaceAll("[^a-z0-9/_-]+", " ");
        s = s.replaceAll("\\s+", " ").trim();
        return s;
    }

    /** Word-level token set: stopwords removed (checked before AND after light stemming). */
    public static Set<String> tokenize(String text) {
        Set<String> tokens = new LinkedHashSet<>();
        for (String word : normalize(text).split(" ")) {
            String raw = word.replaceAll("[/_-]", "");
            if (raw.isBlank() || STOPWORDS.contains(raw)) {
                continue;
            }
            String stemmed = stem(raw);
            if (stemmed.length() > 2 && !STOPWORDS.contains(stemmed)) {
                tokens.add(stemmed);
            }
        }
        return tokens;
    }

    /** Jaccard similarity between two token sets - 0.0 if either (or both) is empty. */
    public static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0.0;
        }
        Set<String> intersection = new LinkedHashSet<>(a);
        intersection.retainAll(b);
        Set<String> union = new LinkedHashSet<>(a);
        union.addAll(b);
        return union.isEmpty() ? 0.0 : (double) intersection.size() / union.size();
    }

    /**
     * Extracts likely business/tracking identifiers (invoice/order/use-case numbers etc) from
     * free text. Compared case-insensitively by callers.
     */
    public static Set<String> extractIdentifiers(String text) {
        Set<String> ids = new LinkedHashSet<>();
        if (text == null) {
            return ids;
        }
        Matcher m = IDENTIFIER_PATTERN.matcher(text);
        while (m.find()) {
            String candidate = m.group();
            if (candidate.chars().anyMatch(Character::isDigit)) {
                ids.add(candidate.toLowerCase(Locale.ROOT));
            }
        }
        return ids;
    }

    /** True for a token that is itself strong same-incident evidence (an error code or failure word). */
    public static boolean isStrongSignal(String token) {
        if (token.length() >= 3 && token.chars().allMatch(Character::isDigit)) {
            return true;
        }
        return STRONG_SIGNAL_WORDS.contains(token);
    }

    // Deliberately crude (suffix-stripping only, no dictionary) - just enough to fold common
    // plural/gerund variants ("invoices"/"invoice", "uploading"/"upload", "failing"/"fail")
    // together for matching purposes without pulling in a real NLP/stemming dependency. The
    // xes/ses/zes/ches/shes check MUST come before the generic trailing-"s" rule and must NOT
    // be a bare "ends with es" check: a genuine "-es" plural (boxes->box, catches->catch) drops
    // two characters, but a word that merely ENDS in "e" before its plural "s" (invoices,
    // prices, voices) must only drop the "s" (invoices->invoice) - collapsing it to "invoic"
    // would silently break every same-issue match keyed on that word.
    private static String stem(String w) {
        if (w.length() > 6 && w.endsWith("ing")) {
            return w.substring(0, w.length() - 3);
        }
        if (w.length() > 5 && w.endsWith("ed")) {
            return w.substring(0, w.length() - 2);
        }
        if (w.length() > 4 && (w.endsWith("xes") || w.endsWith("ses") || w.endsWith("zes")
                || w.endsWith("ches") || w.endsWith("shes"))) {
            return w.substring(0, w.length() - 2);
        }
        if (w.length() > 4 && w.endsWith("s") && !w.endsWith("ss")) {
            return w.substring(0, w.length() - 1);
        }
        return w;
    }
}
