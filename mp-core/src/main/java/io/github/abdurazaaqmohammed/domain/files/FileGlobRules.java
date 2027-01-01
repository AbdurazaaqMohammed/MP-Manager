package io.github.abdurazaaqmohammed.domain.files;

import java.util.Locale;

/**
 * Pure name-matching rules for file search dialogs.
 * Each method mirrors one condition group from FileSearchController.
 * Source: app/src/main/java/io/github/abdurazaaqmohammed/ui/files/FileSearchController.java
 */
public final class FileGlobRules {

    public static final FileGlobRules defaultInstance = new FileGlobRules();

    private FileGlobRules() {
    }

    /**
     * Normalizes a search query. A null text becomes an empty string.
     * Other texts are trimmed and lowercased with the root locale.
     * Original lines: 1625, 2347, 2963.
     */
    public String normalizeQuery(String text) {
        if (text == null) return "";
        return text.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * True when the query holds a wildcard character: star or question mark.
     * A null query is not a wildcard.
     * Original lines: 1043, 2993.
     */
    public boolean isWildcardQuery(String query) {
        return query != null && (query.contains("*") || query.contains("?"));
    }

    /**
     * True when the query is empty or any candidate contains the query,
     * case-insensitive. Candidates are compared in lower case.
     * Null candidates are skipped. The query is normalized first.
     * Original lines: 1631-1632, 2350-2351, 2966-2967.
     */
    public boolean matchesAny(String q, String[] candidates) {
        String needle = normalizeQuery(q);
        if (needle.isEmpty()) return true;
        if (candidates == null) return false;
        for (String candidate : candidates) {
            if (candidate != null && candidate.toLowerCase(Locale.ROOT).contains(needle)) return true;
        }
        return false;
    }

    /**
     * True when the file name ends with .apk or .zip, ignoring case.
     * The original code lowercased the name with the default locale.
     * Original lines: 3004-3005.
     */
    public boolean isArchiveFileName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase();
        return lower.endsWith(".apk") || lower.endsWith(".zip");
    }

    /**
     * True when the entry path is non-null, non-empty, and differs from the
     * file name. The path comparison is case-sensitive.
     * Original line: 3006.
     */
    public boolean isDistinctEntryPath(String entryPath, String name) {
        return entryPath != null && !entryPath.isEmpty() && !entryPath.equals(name);
    }
}
