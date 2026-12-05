package io.github.abdurazaaqmohammed.feature.apk;

import java.util.List;

/**
 * Pure qualifier normalization helpers for ARSC config copy/rename/delete operations.
 */
public final class ArscConfigNames {

    private ArscConfigNames() {
    }

    /**
     * Normalizes user-entered ARSC config text (e.g. {@code "string-fr"}, {@code "-fr"},
     * {@code "fr"}, or {@code "default"}) into either {@code ""} (default) or a leading-dash
     * qualifier string ({@code "-fr"}), or returns {@code null} if malformed.
     */
    public static String normalizeQualifiers(String typeName, String rawInput) {
        if (rawInput == null) return "";
        String t = rawInput.trim();
        if (t.isEmpty() || "default".equalsIgnoreCase(t)) return "";
        if (typeName != null && !typeName.isEmpty()) {
            if (t.equals(typeName) || t.equalsIgnoreCase(typeName + "-default")) {
                return "";
            }
            String prefix = typeName + "-";
            if (t.startsWith(prefix)) {
                t = t.substring(prefix.length());
            }
        }
        if (t.isEmpty()) return "";
        for (int i = 0; i < t.length(); i++) {
            if (Character.isWhitespace(t.charAt(i))) return null;
        }
        while (t.startsWith("-")) {
            t = t.substring(1);
        }
        if (t.isEmpty() || "default".equalsIgnoreCase(t)) {
            return rawInput.trim().startsWith("-") ? null : "";
        }
        if (t.endsWith("-") || t.contains("--")) return null;
        return "-" + t;
    }

    /** Formats a resource config display label such as {@code "string"} or {@code "string-ca"}. */
    public static String formatDisplayLabel(String typeName, String qualifiers) {
        String base = typeName == null ? "" : typeName;
        String q = qualifiers == null ? "" : qualifiers;
        if (q.isEmpty()) return base;
        return q.startsWith("-") ? base + q : base + "-" + q;
    }

    /** Joins non-empty error strings for display without relying on framework {@code TextUtils}. */
    public static String joinErrors(List<String> errors) {
        if (errors == null || errors.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < errors.size(); i++) {
            String err = errors.get(i);
            if (err == null || err.isEmpty()) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(err);
        }
        return sb.toString();
    }
}
