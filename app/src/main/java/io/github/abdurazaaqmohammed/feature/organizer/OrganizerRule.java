package io.github.abdurazaaqmohammed.feature.organizer;

import java.util.ArrayList;
import java.util.List;

/**
 * One file-organization rule: pick files from a source folder by simple
 * conditions, then apply one action. Plain POJO so Gson can persist it as-is.
 */
public final class OrganizerRule {

    public enum Action { MOVE, COPY, RENAME, DELETE }

    public enum Conflict { SKIP, OVERWRITE, AUTO_RENAME }

    /** Broad, user-friendly file category filter. NULL/ALL = no category filter. */
    public enum Category { ALL, IMAGE, VIDEO, AUDIO, DOCUMENT, ARCHIVE }

    /** Stable id, generated when the rule is created. */
    public String id;
    public String name;
    public String sourceDir;

    /** Wildcard filter such as "*.apk,*.zip" or a plain extension "apk". Empty = all files. */
    public String pattern;
    /** Broad category filter, combined (AND) with pattern. ALL = no category filter. */
    public Category category = Category.ALL;
    /** Only files at least this big, in bytes. 0 = no minimum. */
    public long minSizeBytes;
    /** Only files modified within the last N days. 0 = no limit. */
    public int modifiedWithinDays;
    /** Include subfolders when scanning the source directory. */
    public boolean recursive;

    public Action action = Action.MOVE;
    /** Destination folder for MOVE / COPY. */
    public String targetDir;
    /** Filename template for RENAME, supports {name}, {ext}, {index}, {date}. */
    public String renameTemplate;
    public Conflict conflict = Conflict.SKIP;

    public OrganizerRule() {}

    public OrganizerRule(String id, String name, String sourceDir) {
        this.id = id;
        this.name = name;
        this.sourceDir = sourceDir;
    }

    /** Returns a fresh copy so the editor can cancel without mutating the stored rule. */
    public OrganizerRule copy() {
        OrganizerRule r = new OrganizerRule(id, name, sourceDir);
        r.pattern = pattern;
        r.category = category;
        r.minSizeBytes = minSizeBytes;
        r.modifiedWithinDays = modifiedWithinDays;
        r.recursive = recursive;
        r.action = action;
        r.targetDir = targetDir;
        r.renameTemplate = renameTemplate;
        r.conflict = conflict;
        return r;
    }

    /** True when the rule needs a destination folder to be meaningful. */
    public boolean needsTargetDir() {
        return action == Action.MOVE || action == Action.COPY;
    }

    /**
     * Pattern tokens, normalized to lowercase. Each token is either a plain
     * extension ("apk", "*.apk", ".apk") or a wildcard name glob ("IMG*",
     * "report?.txt"). Empty list = no pattern filter.
     */
    public List<String> patterns() {
        List<String> out = new ArrayList<>();
        if (pattern == null) return out;
        for (String token : pattern.split(",")) {
            String t = token.trim().toLowerCase();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    /** True if a file name matches any pattern token (glob with * and ?). */
    public boolean matchesPattern(String fileName) {
        List<String> tokens = patterns();
        if (tokens.isEmpty()) return true;
        if (fileName == null) return false;
        String lower = fileName.toLowerCase();
        for (String token : tokens) {
            // "*.apk" / ".apk" / "apk" all mean "extension == apk".
            String extToken = token;
            if (extToken.startsWith("*.")) extToken = extToken.substring(2);
            else if (extToken.startsWith(".")) extToken = extToken.substring(1);
            boolean looksLikeExt = extToken.indexOf('*') < 0 && extToken.indexOf('?') < 0
                    && extToken.indexOf('/') < 0;
            if (looksLikeExt) {
                int dot = lower.lastIndexOf('.');
                if (dot >= 0 && dot < lower.length() - 1
                        && lower.substring(dot + 1).equals(extToken)) return true;
            } else if (globMatch(token, lower)) {
                return true;
            }
        }
        return false;
    }

    /** Simple glob matcher supporting '*' (any run) and '?' (single char). */
    private static boolean globMatch(String pattern, String value) {
        int p = 0, v = 0, star = -1, mark = 0;
        while (v < value.length()) {
            if (p < pattern.length() && (pattern.charAt(p) == '?' || pattern.charAt(p) == value.charAt(v))) {
                p++;
                v++;
            } else if (p < pattern.length() && pattern.charAt(p) == '*') {
                star = p++;
                mark = v;
            } else if (star >= 0) {
                p = star + 1;
                v = ++mark;
            } else {
                return false;
            }
        }
        while (p < pattern.length() && pattern.charAt(p) == '*') p++;
        return p == pattern.length();
    }

    /** True when the file's extension belongs to the selected broad category. */
    public boolean matchesCategory(String fileName) {
        if (category == null || category == Category.ALL || fileName == null) return true;
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) return false;
        String ext = fileName.substring(dot + 1).toLowerCase();
        return extensionsOf(category).contains(ext);
    }

    private static java.util.Set<String> extensionsOf(Category c) {
        switch (c) {
            case IMAGE:
                return set("jpg", "jpeg", "png", "gif", "webp", "bmp", "svg", "heic", "heif", "avif", "ico", "tif", "tiff");
            case VIDEO:
                return set("mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "m4v", "3gp", "mpg", "mpeg", "ts");
            case AUDIO:
                return set("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma", "aiff", "mid", "midi");
            case DOCUMENT:
                return set("pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "rtf", "csv", "epub", "md");
            case ARCHIVE:
                return set("zip", "7z", "rar", "tar", "gz", "bz2", "xz", "zst", "tgz", "tbz2", "txz", "tzst");
            default:
                return java.util.Collections.emptySet();
        }
    }

    private static java.util.Set<String> set(String... items) {
        return new java.util.HashSet<>(java.util.Arrays.asList(items));
    }

    /** Parse a size string such as "10MB", "1.5GB", "512" (bytes) into bytes. */
    public static long parseSize(String text) {
        if (text == null) return 0;
        String s = text.trim().toLowerCase().replace(" ", "");
        if (s.isEmpty()) return 0;
        long factor = 1;
        char last = s.charAt(s.length() - 1);
        if (!Character.isDigit(last) && last != '.') {
            if (last == 'k') factor = 1024L;
            else if (last == 'm') factor = 1024L * 1024L;
            else if (last == 'g') factor = 1024L * 1024L * 1024L;
            else if (last == 't') factor = 1024L * 1024L * 1024L * 1024L;
            else return 0;
            s = s.substring(0, s.length() - 1);
        }
        try {
            double value = Double.parseDouble(s);
            if (value <= 0) return 0;
            return (long) (value * factor);
        } catch (Exception e) {
            return 0;
        }
    }

    public static String actionLabel(Action action) {
        if (action == null) return "";
        return switch (action) {
            case MOVE -> "MOVE";
            case COPY -> "COPY";
            case RENAME -> "RENAME";
            case DELETE -> "DELETE";
        };
    }

    /**
     * Resolve the final file name for a RENAME action. Two modes share this
     * method so the editor's live preview and the executor always agree:
     *
     * - Simple mode (the template contains no '{'): the user typed a plain new
     *   name. The source file's extension is preserved and an auto index is
     *   appended, e.g. "Photo" on the 2nd file -> "Photo_2.jpg". This is the
     *   default, no template syntax to learn.
     * - Advanced mode (template contains any '{'): classic variable expansion
     *   with {name}, {ext}, {index}, {date}, kept for backwards compatibility
     *   with existing rules and the preset chips.
     */
    public static String renameFor(String fileName, String template, int index) {
        String name = fileName == null ? "" : fileName;
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 && dot < name.length() - 1 ? name.substring(dot + 1) : "";

        String t = template == null ? "" : template.trim();
        if (t.isEmpty()) t = "{name}_{index}.{ext}";

        if (t.indexOf('{') >= 0) {
            String date = new java.text.SimpleDateFormat("yyyyMMdd",
                    java.util.Locale.getDefault()).format(new java.util.Date());
            return t.replace("{name}", base)
                    .replace("{ext}", ext)
                    .replace("{index}", String.valueOf(index))
                    .replace("{date}", date);
        }

        // Simple mode: strip an extension the user may have typed themselves.
        String fixed = sanitizeName(t);
        int userDot = fixed.lastIndexOf('.');
        if (userDot > 0 && userDot < fixed.length() - 1
                && fixed.substring(userDot + 1).matches("[A-Za-z0-9]{1,5}")) {
            fixed = fixed.substring(0, userDot);
        }
        if (fixed.isEmpty()) fixed = base;
        String suffix = ext.isEmpty() ? "" : "." + ext;
        return fixed + "_" + Math.max(1, index) + suffix;
    }

    /** Remove characters that are illegal in a file name on common filesystems. */
    private static String sanitizeName(String s) {
        if (s == null) return "";
        return s.replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]", "_").trim();
    }
}
