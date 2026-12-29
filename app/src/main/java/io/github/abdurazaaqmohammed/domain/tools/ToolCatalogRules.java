package io.github.abdurazaaqmohammed.domain.tools;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Pure catalog rules for the tools hub screen.
 * Holds the search filter and the external plugin dedup rule.
 * This class imports no Android, UI, or feature types.
 * ToolsHubActivity delegates its rule methods to this class.
 */
public final class ToolCatalogRules {

    private ToolCatalogRules() {
    }

    /**
     * Returns true when the query is empty after trim and lower-case
     * conversion. Otherwise returns true when any value contains the
     * query, ignoring case. Null values never match.
     */
    public static boolean matchesQuery(String query, String... values) {
        String normalized = query.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) return true;
        for (String value : values) {
            if (value != null && value.toLowerCase(Locale.ROOT).contains(normalized)) return true;
        }
        return false;
    }

    /**
     * Appends the item when no existing entry shares its key.
     * Compares each existing key with the new key and stops at the
     * first duplicate. Keeps the first entry for a duplicate key.
     */
    public static <T> void addIfAbsent(List<T> list, T item, Function<T, String> keyOf) {
        for (T existing : list) {
            if (keyOf.apply(existing).equals(keyOf.apply(item))) return;
        }
        list.add(item);
    }
}