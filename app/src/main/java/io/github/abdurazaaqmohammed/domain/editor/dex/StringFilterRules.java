package io.github.abdurazaaqmohammed.domain.editor.dex;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Pure filter, translation count, and preview rules for dex string lists.
 */
public final class StringFilterRules {

    public static final StringFilterRules defaultInstance = new StringFilterRules();

    private static final int MAX_REGEX_SUBJECT = 1 << 20;

    private StringFilterRules() {
    }

    /**
     * Validate a filter regex pattern. Throws PatternSyntaxException for an invalid pattern.
     */
    public void validateRegexSyntax(String query, boolean matchCase) {
        Pattern.compile(query, matchCase ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    /**
     * Filter strings by whitelist, translation status, and query options.
     * Throws PatternSyntaxException before matching when a regex query is invalid.
     */
    public List<String> filterStrings(List<String> allStrings, boolean hasSpec,
            Set<String> whitelist, int status, String query, boolean matchCase,
            boolean regexEnabled, boolean exact, boolean exclude,
            boolean untranslatedOnly, Predicate<String> translatedLookup) {
        boolean hasQuery = query != null && !query.isEmpty();
        List<String> filtered = new ArrayList<>();
        Pattern regex = null;
        String queryLower = null;
        if (hasSpec && regexEnabled && hasQuery) {
            regex = Pattern.compile(query,
                    matchCase ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        } else if (hasSpec && hasQuery && !matchCase && !exact) {
            queryLower = query.toLowerCase(Locale.ROOT);
        }
        for (String s : allStrings) {
            if (s == null) continue;
            if (hasSpec) {
                if (whitelist != null && !whitelist.contains(s)) continue;
                boolean translated = translatedLookup.test(s);
                if (status == 1 && !translated) continue;
                if (status == 2 && translated) continue;
                boolean match = true;
                if (hasQuery) {
                    if (exact) {
                        match = matchCase ? s.equals(query) : s.equalsIgnoreCase(query);
                    } else if (regex != null) {
                        String subject = s.length() <= MAX_REGEX_SUBJECT
                                ? s : s.substring(0, MAX_REGEX_SUBJECT);
                        match = regex.matcher(subject).find();
                    } else {
                        match = matchCase ? s.contains(query)
                                : s.toLowerCase(Locale.ROOT).contains(queryLower);
                    }
                    if (exclude) match = !match;
                }
                if (!match) continue;
            } else if (untranslatedOnly && translatedLookup.test(s)) {
                continue;
            }
            filtered.add(s);
        }
        return filtered;
    }

    /**
     * Return whether a string has a non-empty translation or an allowed pending value.
     */
    public boolean hasTranslation(String original, Map<String, String> modifiedStrings,
            Map<String, String> baselineTranslations, boolean countEmptyAsTranslated) {
        if (modifiedStrings.containsKey(original)) {
            String v = modifiedStrings.get(original);
            return v != null && (countEmptyAsTranslated || !v.isEmpty());
        }
        String base = baselineTranslations.get(original);
        return base != null && !base.isEmpty();
    }

    /**
     * Count translated strings across the full unfiltered list.
     */
    public int countTranslated(List<String> allStrings, Map<String, String> modifiedStrings,
            Map<String, String> baselineTranslations, boolean countEmptyAsTranslated) {
        if (baselineTranslations.isEmpty() && countEmptyAsTranslated) {
            return modifiedStrings.size();
        }
        int count = 0;
        for (String s : allStrings) {
            if (s != null && hasTranslation(s, modifiedStrings, baselineTranslations, countEmptyAsTranslated)) {
                count++;
            }
        }
        return count;
    }

    /**
     * Truncate long previews, replace control characters, and keep surrogate pairs intact.
     */
    public String formatPreview(String value, int maxChars) {
        if (value == null) return "";
        int len = value.length();
        boolean truncated = len > maxChars;
        int limit = truncated ? maxChars : len;
        if (truncated && Character.isHighSurrogate(value.charAt(limit - 1))) {
            limit--;
        }
        boolean hasControl = false;
        for (int i = 0; i < limit; i++) {
            char c = value.charAt(i);
            if (c == '\n' || c == '\r' || c == '\t' || (c < 0x20)) {
                hasControl = true;
                break;
            }
        }
        if (!truncated && !hasControl) return value;
        StringBuilder sb = new StringBuilder(limit + (truncated ? 1 : 0));
        for (int i = 0; i < limit; i++) {
            char c = value.charAt(i);
            if (c == '\n' || c == '\r' || c == '\t') {
                sb.append(' ');
            } else if (c < 0x20) {
                sb.append('\uFFFD');
            } else {
                sb.append(c);
            }
        }
        if (truncated) sb.append('\u2026');
        return sb.toString();
    }
}
