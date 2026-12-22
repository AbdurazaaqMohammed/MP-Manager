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
    public enum Category { ALL, IMAGE, VIDEO, AUDIO, DOCUMENT, ARCHIVE, APK }

    /** Stable id, generated when the rule is created. */
    public String id;
    public String name;
    public String sourceDir;

    /** Wildcard filter such as "*.apk,*.zip" or a plain extension "apk". Empty = all files. */
    public String pattern;
    /**
     * Plain-text filter on the file name: comma or space separated words, all
     * of which must appear (case-insensitive). Empty = no keyword filter.
     */
    public String keyword;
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
    /**
     * Name words that disqualify a file. Any single hit skips it, the mirror of
     * keyword (where every word has to hit). Kept separate from the pattern
     * field because a glob cannot express "anything except these".
     */
    public String excludeKeyword;
    /**
     * DELETE only: move matches into a ".trash" folder next to them instead of
     * erasing them, so an accidental run can still be undone.
     */
    public boolean trashOnDelete;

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
        r.keyword = keyword;
        r.excludeKeyword = excludeKeyword;
        r.category = category;
        r.minSizeBytes = minSizeBytes;
        r.modifiedWithinDays = modifiedWithinDays;
        r.recursive = recursive;
        r.action = action;
        r.targetDir = targetDir;
        r.renameTemplate = renameTemplate;
        r.conflict = conflict;
        r.trashOnDelete = trashOnDelete;
        return r;
    }

    /** True when the rule needs a destination folder to be meaningful. */
    public boolean needsTargetDir() {
        return action == Action.MOVE || action == Action.COPY;
    }

    /** True when the action writes into a destination folder. */
    public boolean showsTargetDir() {
        return action == Action.MOVE || action == Action.COPY;
    }

    /** DELETE writes nothing, so skip / overwrite / auto-rename never applies. */
    public boolean usesConflict() {
        return action != Action.DELETE;
    }

    /** Only RENAME names files through the template. */
    public boolean usesNameTemplate() {
        return action == Action.RENAME;
    }

    /**
     * Pattern tokens, normalized to lowercase. Each token is either a plain
     * extension ("apk", "*.apk", ".apk") or a wildcard name glob ("IMG*",
     * "report?.txt"). Empty list = no pattern filter.
     *
     * Separators are comma OR whitespace, identical to keywords(): typing
     * "*.jpg *.png" used to survive as one literal token that matched nothing,
     * and the empty result looked like a broken rule instead of a typo.
     */
    public List<String> patterns() {
        return splitWords(pattern);
    }

    /**
     * Keyword tokens, lowercase. Words may be separated by commas or spaces so
     * "vacation 2024" and "vacation,2024" mean the same thing.
     */
    public List<String> keywords() {
        return splitWords(keyword);
    }

    /** Same parsing as keywords(), for the words that disqualify a file. */
    public List<String> excludeKeywords() {
        return splitWords(excludeKeyword);
    }

    private static List<String> splitWords(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) return out;
        for (String token : raw.split("[,\\s]+")) {
            String t = token.trim().toLowerCase();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    /**
     * True when EVERY keyword occurs in the file name. AND rather than OR,
     * because the field reads "the name contains these words" - adding a word
     * is expected to narrow the result, not widen it.
     */
    public boolean matchesKeyword(String fileName) {
        List<String> tokens = keywords();
        if (tokens.isEmpty()) return true;
        if (fileName == null) return false;
        String lower = fileName.toLowerCase();
        for (String token : tokens) {
            if (!lower.contains(token)) return false;
        }
        return true;
    }

    /**
     * True when the file name contains ANY excluded word. Exclusion is OR by
     * design: one blocked word is enough to keep the file out.
     */
    public boolean matchesExcludeKeyword(String fileName) {
        List<String> tokens = excludeKeywords();
        if (tokens.isEmpty() || fileName == null) return false;
        String lower = fileName.toLowerCase();
        for (String token : tokens) {
            if (lower.contains(token)) return true;
        }
        return false;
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
            case APK:
                return set("apk", "xapk", "apks");
            default:
                return java.util.Collections.emptySet();
        }
    }

    /**
     * Ready-made wildcard pattern ("*.jpg,*.png,...") for a broad category,
     * built from the SAME extension table {@link #matchesCategory} uses. The
     * editor's one-tap chips call this so the visible pattern and the actual
     * category filter can never disagree. ALL -> empty pattern (no filter).
     */
    public static String patternForCategory(Category c) {
        if (c == null || c == Category.ALL) return "";
        java.util.Set<String> exts = extensionsOf(c);
        java.util.List<String> sorted = new java.util.ArrayList<>(exts);
        java.util.Collections.sort(sorted);
        StringBuilder sb = new StringBuilder();
        for (String e : sorted) {
            if (sb.length() > 0) sb.append(',');
            sb.append("*.").append(e);
        }
        return sb.toString();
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
        // Accept both single-letter (1K) and the UI-documented two-letter
        // form (1KB / 10MB / 1.5GB). Strip an optional trailing 'b'.
        int unitLen = 0;
        char last = s.charAt(s.length() - 1);
        if (!Character.isDigit(last) && last != '.') {
            char unit = last;
            unitLen = 1;
            if (last == 'b' && s.length() >= 2) {
                unit = s.charAt(s.length() - 2);
                unitLen = 2;
            }
            if (unit == 'k') factor = 1024L;
            else if (unit == 'm') factor = 1024L * 1024L;
            else if (unit == 'g') factor = 1024L * 1024L * 1024L;
            else if (unit == 't') factor = 1024L * 1024L * 1024L * 1024L;
            else return 0;
            s = s.substring(0, s.length() - unitLen);
        }
        try {
            double value = Double.parseDouble(s);
            if (value <= 0) return 0;
            return (long) (value * factor);
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Resolve the final file name for a RENAME action by expanding the template.
     * The editor's live preview and the executor both call this method so they
     * always agree. Supported variables: {name} (original base name), {ext}
     * (extension), {index} (sequence number), {date} (yyyyMMdd). An empty
     * template falls back to {name}_{index}.{ext}.
     */
    public static String renameFor(String fileName, String template, int index) {
        String name = fileName == null ? "" : fileName;
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 && dot < name.length() - 1 ? name.substring(dot + 1) : "";

        String t = template == null ? "" : template.trim();
        if (t.isEmpty()) t = "{name}_{index}.{ext}";

        String date = new java.text.SimpleDateFormat("yyyyMMdd",
                java.util.Locale.getDefault()).format(new java.util.Date());
        return t.replace("{name}", base)
                .replace("{ext}", ext)
                .replace("{index}", String.valueOf(index))
                .replace("{date}", date);
    }
}
