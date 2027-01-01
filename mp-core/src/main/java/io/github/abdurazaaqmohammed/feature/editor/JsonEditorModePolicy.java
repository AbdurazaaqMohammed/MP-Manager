package io.github.abdurazaaqmohammed.feature.editor;

import java.util.Locale;

/**
 * Pure decision behind the editor File menu's JSON translation mode entry.
 * Kept free of Android/editor classes so it stays covered by JVM unit tests.
 *
 * <p>The entry must not vanish just because highlighting fell back to plain
 * text: large or single-line JSON files are opened without a TextMate scope
 * (requested scope null), and files opened through a content provider often
 * have no {@code .json} name at all. Content sniffing (first significant
 * character is {@code &#123;} or {@code [} with a quoted string nearby) covers
 * both cases.
 */
public final class JsonEditorModePolicy {

    private JsonEditorModePolicy() {
    }

    public static boolean isJson(boolean smali, boolean axml, String requestedScope,
                                 String fileName, String title, CharSequence head) {
        if (smali || axml) return false;
        if ("source.json".equals(requestedScope)) return true;
        if (hasJsonExtension(fileName) || hasJsonExtension(title)) return true;
        return looksLikeJson(head);
    }

    /** True for {@code .json} / {@code .geojson} / {@code .har} names, ignoring a trailing "(root)" marker. */
    public static boolean hasJsonExtension(String name) {
        if (name == null) return false;
        String lower = name.trim().toLowerCase(Locale.ROOT);
        while (lower.endsWith(")") && lower.contains("(")) {
            int open = lower.lastIndexOf('(');
            lower = lower.substring(0, open).trim();
        }
        int q = lower.indexOf('?');
        if (q >= 0) lower = lower.substring(0, q);
        return lower.endsWith(".json") || lower.endsWith(".geojson") || lower.endsWith(".har");
    }

    /**
     * Sniffs a document head: after BOM/whitespace the first character must be
     * {@code &#123;} or {@code [}, and a double quote must appear within the
     * scanned window (translation mode operates on JSON string values). At
     * most the first 8192 characters are read, so large documents stay cheap.
     */
    public static boolean looksLikeJson(CharSequence text) {
        if (text == null || text.length() == 0) return false;
        int limit = Math.min(text.length(), 8192);
        int i = 0;
        while (i < limit) {
            char c = text.charAt(i);
            if (c == '\uFEFF' || c == ' ' || c == '\n' || c == '\r' || c == '\t') {
                i++;
                continue;
            }
            break;
        }
        if (i >= limit) return false;
        char first = text.charAt(i);
        if (first != '{' && first != '[') return false;
        for (int j = i + 1; j < limit; j++) {
            if (text.charAt(j) == '"') return true;
        }
        return false;
    }
}
