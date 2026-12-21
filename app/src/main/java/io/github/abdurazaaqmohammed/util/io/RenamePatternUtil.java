package io.github.abdurazaaqmohammed.util.io;

import org.apache.commons.io.FilenameUtils;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Shared batch-rename pattern engine. This is the single source of truth used
 * by both the file manager's multi-rename dialog (RenameUtil) and the file
 * organizer's RENAME action, so a preview can never disagree with execution.
 *
 * Tokens understood by both callers:
 *   {P}    base name without extension
 *   {S}    extension including the leading dot (empty when none)
 *   {0}    number starting at 0 — any integer N means (N + index)
 *   {z0}   zero-padded number
 *
 * Legacy organizer tokens (only expanded when allowLegacy = true, i.e. via
 * {@link #forOrganizer}), kept so rules saved with the old {name}/{ext}/
 * {index}/{date} syntax keep working:
 *   {name} base name, {ext} extension WITHOUT dot,
 *   {index} 1-based number, {date} today's date as yyyyMMdd.
 *
 * A template with no '{' at all is treated by the organizer as a plain new
 * name: "Photo" -> "Photo_1.jpg", "Photo_2.jpg", ... (extension preserved).
 */
public final class RenamePatternUtil {
    private RenamePatternUtil() {}

    /** Number used as the total when a caller does not know the batch size;
     *  only affects the zero-padding width of {zN}. */
    private static final int ASSUMED_TOTAL = 1000;

    /**
     * Apply a pattern using ONLY the file-manager tokens. The default path —
     * identical to the pre-existing RenameUtil.applyRenameTemplate behaviour.
     */
    public static String apply(String pattern, String name, int index, int startNumber, int total) {
        return apply(pattern, name, index, startNumber, total, false);
    }

    private static String apply(String pattern, String name, int index, int startNumber,
                                int total, boolean allowLegacy) {
        if (pattern == null || pattern.isEmpty()) return name;
        String prefix = FilenameUtils.getBaseName(name);
        String ext = FilenameUtils.getExtension(name);
        String suffix = ext.isEmpty() ? "" : "." + ext;
        String date = new SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(new Date());

        StringBuilder sb = new StringBuilder();
        int i = 0, len = pattern.length();
        while (i < len) {
            char c = pattern.charAt(i);
            if (c == '{') {
                int close = pattern.indexOf('}', i + 1);
                if (close > i) {
                    String token = pattern.substring(i + 1, close);
                    boolean handled = true;
                    if (token.equals("P")) {
                        sb.append(prefix);
                    } else if (token.equals("S")) {
                        sb.append(suffix);
                    } else if (allowLegacy && token.equals("name")) {
                        sb.append(prefix);
                    } else if (allowLegacy && token.equals("ext")) {
                        sb.append(ext);
                    } else if (allowLegacy && token.equals("index")) {
                        sb.append(index);
                    } else if (allowLegacy && token.equals("date")) {
                        sb.append(date);
                    } else if (token.startsWith("z") && token.length() > 1
                            && isDigits(token.substring(1))) {
                        int start = Integer.parseInt(token.substring(1));
                        int num = start + index;
                        int width = Math.max(2, String.valueOf(start + total - 1).length());
                        sb.append(String.format(Locale.US, "%0" + width + "d", num));
                    } else if (isDigits(token)) {
                        sb.append(Integer.parseInt(token) + index);
                    } else {
                        handled = false;
                    }
                    if (handled) {
                        i = close + 1;
                        continue;
                    }
                }
            }
            sb.append(c);
            i++;
        }
        return sb.toString();
    }

    /**
     * Resolve a renamed name for the organizer. Accepts the shared APP token
     * syntax, the legacy organizer syntax, and a plain fixed name.
     *
     * The index is 1-based here (the organizer's first file is 1), so {0}
     * yields 1 for the first file and {index} likewise yields 1 — matching
     * what users see in the live preview.
     */
    public static String forOrganizer(String template, String name, int index) {
        String t = template == null ? "" : template.trim();
        if (t.isEmpty()) t = "{name}_{index}.{ext}";

        if (t.indexOf('{') < 0) {
            // Plain fixed name: drop an extension the user may have typed,
            // then append an auto index and the source file's extension.
            String fixed = sanitize(t);
            int dot = fixed.lastIndexOf('.');
            if (dot > 0 && dot < fixed.length() - 1
                    && fixed.substring(dot + 1).matches("[A-Za-z0-9]{1,5}")) {
                fixed = fixed.substring(0, dot);
            }
            if (fixed.isEmpty()) fixed = FilenameUtils.getBaseName(name);
            String suffix = buildSuffix(name);
            String pattern = fixed + "_{0}{S}";
            return apply(pattern, name, Math.max(1, index), 0, ASSUMED_TOTAL, true);
        }

        return apply(t, name, Math.max(1, index), extractStartNumber(t), ASSUMED_TOTAL, true);
    }

    /** Extension including the leading dot, or empty. */
    private static String buildSuffix(String name) {
        String ext = FilenameUtils.getExtension(name);
        return ext.isEmpty() ? "" : "." + ext;
    }

    /** Remove characters that are illegal in a file name on common filesystems. */
    private static String sanitize(String s) {
        if (s == null) return "";
        return s.replaceAll("[\\\\/:*?\"<>|\r\n\t]", "_").trim();
    }

    public static int extractStartNumber(String pattern) {
        if (pattern == null) return 0;
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile("\\{(z?)(\\d+)\\}").matcher(pattern);
        return m.find() ? Integer.parseInt(m.group(2)) : 0;
    }

    public static boolean isDigits(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }
}
