package io.github.abdurazaaqmohammed.feature.editor;

import java.util.Locale;

/**
 * Pure decision behind the editor File menu's XML translation mode entry.
 * Kept free of Android/editor classes so it stays covered by JVM unit tests.
 *
 * <p>Shows Translation mode only for Android resource XML documents whose root
 * element is {@code <resources>}, skipping {@code AndroidManifest.xml}, layouts,
 * drawables, smali, and binary AXML previews so technical attribute values are
 * never exposed as translatable strings.
 */
public final class XmlEditorModePolicy {

    private static final int SNIFF_LIMIT = 16384;

    private XmlEditorModePolicy() {
    }

    public static boolean isTranslatableXml(boolean smali, boolean axml, String requestedScope,
                                            String fileName, String title, CharSequence head) {
        if (smali || axml) return false;
        if (isManifestName(fileName) || isManifestName(title)) return false;
        if (!hasXmlExtension(fileName) && !hasXmlExtension(title)
                && !"text.xml".equals(requestedScope) && !looksLikeResourcesXml(head)) {
            return false;
        }
        return looksLikeResourcesXml(head);
    }

    /** True for {@code .xml} names (case-insensitive), ignoring trailing "(root)" and query parts. */
    public static boolean hasXmlExtension(String name) {
        String lower = cleanName(name);
        return lower.endsWith(".xml");
    }

    private static boolean isManifestName(String name) {
        String lower = cleanName(name);
        int slash = Math.max(lower.lastIndexOf('/'), lower.lastIndexOf('\\'));
        String base = slash >= 0 ? lower.substring(slash + 1) : lower;
        return "androidmanifest.xml".equals(base);
    }

    private static String cleanName(String name) {
        if (name == null) return "";
        String lower = name.trim().toLowerCase(Locale.ROOT);
        while (lower.endsWith(")") && lower.contains("(")) {
            int open = lower.lastIndexOf('(');
            lower = lower.substring(0, open).trim();
        }
        int q = lower.indexOf('?');
        if (q >= 0) lower = lower.substring(0, q);
        return lower;
    }

    /**
     * Skips optional BOM, whitespace, XML declarations, processing instructions,
     * and comments, then checks whether the root opening tag is {@code <resources}.
     */
    public static boolean looksLikeResourcesXml(CharSequence text) {
        if (text == null || text.length() == 0) return false;
        int limit = Math.min(text.length(), SNIFF_LIMIT);
        int i = 0;
        if (text.charAt(0) == '\uFEFF') i = 1;
        while (i < limit) {
            while (i < limit && isWs(text.charAt(i))) i++;
            if (i >= limit || text.charAt(i) != '<') return false;
            if (startsWith(text, i, "<?", limit)) {
                int end = indexOf(text, "?>", i + 2, limit);
                if (end < 0) return false;
                i = end + 2;
                continue;
            }
            if (startsWith(text, i, "<!--", limit)) {
                int end = indexOf(text, "-->", i + 4, limit);
                if (end < 0) return false;
                i = end + 3;
                continue;
            }
            if (startsWith(text, i, "<!", limit)) {
                int end = indexOf(text, ">", i + 2, limit);
                if (end < 0) return false;
                i = end + 1;
                continue;
            }
            int nameStart = i + 1;
            int targetLen = "resources".length();
            if (nameStart + targetLen > limit) return false;
            for (int k = 0; k < targetLen; k++) {
                if (text.charAt(nameStart + k) != "resources".charAt(k)) return false;
            }
            if (nameStart + targetLen == limit) return true;
            char after = text.charAt(nameStart + targetLen);
            return isWs(after) || after == '>' || after == '/';
        }
        return false;
    }

    private static boolean isWs(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r';
    }

    private static boolean startsWith(CharSequence text, int offset, String prefix, int limit) {
        if (offset + prefix.length() > limit) return false;
        for (int k = 0; k < prefix.length(); k++) {
            if (text.charAt(offset + k) != prefix.charAt(k)) return false;
        }
        return true;
    }

    private static int indexOf(CharSequence text, String needle, int from, int limit) {
        int max = limit - needle.length();
        for (int i = from; i <= max; i++) {
            boolean match = true;
            for (int k = 0; k < needle.length(); k++) {
                if (text.charAt(i + k) != needle.charAt(k)) {
                    match = false;
                    break;
                }
            }
            if (match) return i;
        }
        return -1;
    }
}
