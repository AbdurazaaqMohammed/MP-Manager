package io.github.abdurazaaqmohammed.domain.files;

import com.apk.axml.ResourceTableParser;
import com.apk.axml.serializableItems.ResEntry;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.domain.files.XmlSearchOptions.XmlSearchType;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

/**
 * Pure file-search logic extracted from MainActivity.
 * Directory listing is injected so callers can fall back to
 * elevated (root/Shizuku) listings on unreadable folders.
 */
public final class FileSearch {

    /** Max hits/content size guards, kept from the original implementation. */
    public static final int MAX_HITS = 500;
    public static final long MAX_CONTENT_BYTES = 2097152;
    public static final long MAX_SEARCH_CONTENT_BYTES = 10485760L;
    public static final int NATIVE_MAX_QUERY_BYTES = 1024;
    public static final int NATIVE_MAX_TEXT_BYTES = 2048;
    public static final int CASE_INSENSITIVE_UNICODE = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    public static final int MAX_LINES_PER_FILE = 20000;
    public static final int SNIPPET_LEN = 140;

    private FileSearch() {
    }

    public interface SearchCallback {
        void onFolderEntered(File folder);
        void onFileChecking(File file);
        void onFileFound(File file, int totalFound);
        boolean isCancelled();
        default void onLimitReached() {}
    }

    /** Custom stream opener so Java fallback can still read Root/Shizuku-protected files. */
    public interface ContentOpener {
        InputStream open(File file) throws IOException;
    }

    /** Six MT Manager file-name matching modes. */
    public enum NameMatchMode {
        CONTAINS("contains"),
        PREFIX("prefix"),
        SUFFIX("suffix"),
        EXACT("exact"),
        WILDCARD("wildcard"),
        REGEX("regex");

        public final String key;

        NameMatchMode(String key) {
            this.key = key;
        }

        public static NameMatchMode fromKey(String key) {
            if (key != null) {
                for (NameMatchMode mode : values()) {
                    if (mode.key.equals(key)) return mode;
                }
            }
            return CONTAINS;
        }
    }

    /** Preset file-size filters matching MT Manager (`EnumC19949`). */
    public enum SizePreset {
        ANY("any", -1L, -1L, false),
        ZERO("zero", 0L, 1L, true),
        ZERO_TO_10KB("0_10kb", 0L, 10L * 1024L, true),
        TEN_KB_TO_1MB("10kb_1mb", 10L * 1024L, 1024L * 1024L, true),
        ONE_TO_10MB("1mb_10mb", 1024L * 1024L, 10L * 1024L * 1024L, true),
        TEN_TO_100MB("10mb_100mb", 10L * 1024L * 1024L, 100L * 1024L * 1024L, true),
        HUNDRED_MB_TO_1GB("100mb_1gb", 100L * 1024L * 1024L, 1024L * 1024L * 1024L, true),
        AT_LEAST_1GB("ge_1gb", 1024L * 1024L * 1024L, -1L, false),
        CUSTOM("custom", -1L, -1L, false);

        public final String key;
        public final long minBytes;
        public final long maxBytes;
        public final boolean maxExclusive;

        SizePreset(String key, long minBytes, long maxBytes, boolean maxExclusive) {
            this.key = key;
            this.minBytes = minBytes;
            this.maxBytes = maxBytes;
            this.maxExclusive = maxExclusive;
        }

        public static SizePreset fromKey(String key) {
            if (key != null) {
                for (SizePreset preset : values()) {
                    if (preset.key.equals(key)) return preset;
                }
            }
            return ANY;
        }
    }

    /** Modification-time preset filters matching MT Manager. */
    public enum TimePreset {
        ANY("any"),
        TODAY("today"),
        YESTERDAY("yesterday"),
        THIS_WEEK("this_week"),
        LAST_WEEK("last_week"),
        THIS_MONTH("this_month"),
        LAST_MONTH("last_month"),
        THIS_YEAR("this_year"),
        CUSTOM("custom");

        public final String key;

        TimePreset(String key) {
            this.key = key;
        }

        public static TimePreset fromKey(String key) {
            if (key != null) {
                for (TimePreset preset : values()) {
                    if (preset.key.equals(key)) return preset;
                }
            }
            return ANY;
        }
    }

    /** Immutable search criteria shared across UI, local Java, Root/Shizuku, and ZIP search. */
    public static final class SearchCriteria {
        public final String nameQuery;
        public final NameMatchMode matchMode;
        public final boolean subfolders;
        public final boolean matchCase;
        public final String textInside;
        public final boolean contentRegex;
        public final long minSize;
        public final long maxSize;
        public final boolean maxSizeExclusive;
        public final long minMtimeMs;
        public final long maxMtimeMs;
        public final boolean maxMtimeExclusive;
        public final int maxHits;

        public SearchCriteria(String nameQuery, NameMatchMode matchMode, boolean subfolders,
                boolean matchCase, String textInside, boolean contentRegex,
                long minSize, long maxSize, boolean maxSizeExclusive,
                long minMtimeMs, long maxMtimeMs, boolean maxMtimeExclusive, int maxHits) {
            this.nameQuery = nameQuery == null ? "" : nameQuery;
            this.matchMode = matchMode == null ? NameMatchMode.CONTAINS : matchMode;
            this.subfolders = subfolders;
            this.matchCase = matchCase;
            this.textInside = textInside == null ? "" : textInside;
            this.contentRegex = contentRegex;
            this.minSize = minSize;
            this.maxSize = maxSize;
            this.maxSizeExclusive = maxSizeExclusive;
            this.minMtimeMs = minMtimeMs;
            this.maxMtimeMs = maxMtimeMs;
            this.maxMtimeExclusive = maxMtimeExclusive;
            this.maxHits = maxHits;
        }

        public boolean hasNameQuery() {
            return !nameQuery.isEmpty();
        }

        public boolean hasSizeFilter() {
            return minSize != -1L || maxSize != -1L;
        }

        public boolean hasTimeFilter() {
            return minMtimeMs != -1L || maxMtimeMs != -1L;
        }

        public boolean hasContentFilter() {
            return !textInside.isEmpty();
        }

        public boolean hasAnyCriteria() {
            return hasNameQuery() || hasSizeFilter() || hasTimeFilter() || hasContentFilter();
        }

        public boolean matchesSize(long length) {
            if (!hasSizeFilter()) return true;
            if (length < 0L) return false;
            if (minSize != -1L && length < minSize) return false;
            if (maxSize != -1L) {
                return maxSizeExclusive ? length < maxSize : length <= maxSize;
            }
            return true;
        }

        public boolean matchesTime(long mtimeMs) {
            if (!hasTimeFilter()) return true;
            if (mtimeMs <= 0L) return false;
            if (minMtimeMs != -1L && mtimeMs < minMtimeMs) return false;
            if (maxMtimeMs != -1L) {
                return maxMtimeExclusive ? mtimeMs < maxMtimeMs : mtimeMs <= maxMtimeMs;
            }
            return true;
        }
    }

    /** Formats a binary byte count into compact MT-style units (`0B`, `10KB`, `1MB`, `1GB`, `1.5MB`). */
    public static String formatSizeBytes(long bytes) {
        if (bytes <= 0L) return "0B";
        if (bytes < 1024L) return bytes + "B";
        if (bytes % (1024L * 1024L * 1024L) == 0L) return (bytes >> 30) + "GB";
        if (bytes % (1024L * 1024L) == 0L) return (bytes >> 20) + "MB";
        if (bytes % 1024L == 0L) return (bytes >> 10) + "KB";
        double val = bytes;
        String[] units = {"B", "KB", "MB", "GB", "TB"};
        int idx = 0;
        while (val >= 1024.0 && idx < units.length - 1) {
            val /= 1024.0;
            idx++;
        }
        return String.format(Locale.US, val >= 100.0 ? "%.0f%s" : (val >= 10.0 ? "%.1f%s" : "%.2f%s"),
                val, units[idx]);
    }

    /** Human-readable summary of a size filter range matching MT Manager labels. */
    public static String formatSizeRange(long minBytes, long maxBytes, boolean maxExclusive, String anyLabel) {
        if (minBytes == -1L && maxBytes == -1L) return anyLabel;
        if (minBytes == 0L && maxExclusive && maxBytes == 1L) return "0B";
        for (SizePreset preset : SizePreset.values()) {
            if (preset == SizePreset.ANY || preset == SizePreset.CUSTOM) continue;
            if (preset.minBytes == minBytes && preset.maxBytes == maxBytes && preset.maxExclusive == maxExclusive) {
                if (preset == SizePreset.ZERO_TO_10KB) return "0 - 10KB";
                if (preset == SizePreset.AT_LEAST_1GB) return "≥ 1GB";
                return formatSizeBytes(minBytes) + " - " + formatSizeBytes(maxBytes);
            }
        }
        if (minBytes == -1L) {
            return (maxExclusive ? "< " : "≤ ") + formatSizeBytes(maxBytes);
        }
        if (maxBytes == -1L) {
            return "≥ " + formatSizeBytes(minBytes);
        }
        String minLabel = minBytes == 0L ? "0" : formatSizeBytes(minBytes);
        return minLabel + " - " + formatSizeBytes(maxBytes);
    }

    /**
     * Computes deterministic `[minInclusiveMs, maxExclusiveMs)` calendar bounds for MT time presets.
     * Returns `{-1L, -1L}` for {@link TimePreset#ANY} and {@link TimePreset#CUSTOM}.
     */
    public static long[] computeTimeRange(TimePreset preset, long nowMs, TimeZone tz, Locale locale) {
        if (preset == null || preset == TimePreset.ANY || preset == TimePreset.CUSTOM) {
            return new long[]{-1L, -1L};
        }
        TimeZone zone = tz != null ? tz : TimeZone.getDefault();
        Locale loc = locale != null ? locale : Locale.getDefault();
        Calendar cal = Calendar.getInstance(zone, loc);
        cal.setTimeInMillis(nowMs);
        truncateToDayStart(cal);
        long todayStart = cal.getTimeInMillis();

        switch (preset) {
            case TODAY: {
                cal.add(Calendar.DAY_OF_YEAR, 1);
                return new long[]{todayStart, cal.getTimeInMillis()};
            }
            case YESTERDAY: {
                cal.add(Calendar.DAY_OF_YEAR, -1);
                return new long[]{cal.getTimeInMillis(), todayStart};
            }
            case THIS_WEEK:
            case LAST_WEEK: {
                int firstDow = cal.getFirstDayOfWeek();
                cal.set(Calendar.DAY_OF_WEEK, firstDow);
                if (cal.getTimeInMillis() > todayStart) {
                    cal.add(Calendar.DAY_OF_YEAR, -7);
                }
                long thisWeekStart = cal.getTimeInMillis();
                if (preset == TimePreset.THIS_WEEK) {
                    cal.add(Calendar.DAY_OF_YEAR, 7);
                    return new long[]{thisWeekStart, cal.getTimeInMillis()};
                }
                cal.add(Calendar.DAY_OF_YEAR, -7);
                return new long[]{cal.getTimeInMillis(), thisWeekStart};
            }
            case THIS_MONTH:
            case LAST_MONTH: {
                cal.set(Calendar.DAY_OF_MONTH, 1);
                long thisMonthStart = cal.getTimeInMillis();
                if (preset == TimePreset.THIS_MONTH) {
                    cal.add(Calendar.MONTH, 1);
                    return new long[]{thisMonthStart, cal.getTimeInMillis()};
                }
                cal.add(Calendar.MONTH, -1);
                return new long[]{cal.getTimeInMillis(), thisMonthStart};
            }
            case THIS_YEAR: {
                cal.set(Calendar.DAY_OF_YEAR, 1);
                long yearStart = cal.getTimeInMillis();
                cal.add(Calendar.YEAR, 1);
                return new long[]{yearStart, cal.getTimeInMillis()};
            }
            default:
                return new long[]{-1L, -1L};
        }
    }

    private static void truncateToDayStart(Calendar cal) {
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
    }

    public static Pattern compilePattern(String query, boolean matchCase, boolean regex) {
        if (query == null || query.isEmpty()) return null;
        int flags = matchCase ? 0 : CASE_INSENSITIVE_UNICODE;
        if (regex) {
            return Pattern.compile(query, flags);
        }
        if (query.contains("*") || query.contains("?")) {
            // Wildcard smart pattern
            StringBuilder sb = new StringBuilder();
            String[] parts = query.split("(?<=[*?])|(?=[*?])");
            for (String part : parts) {
                if ("*".equals(part)) {
                    sb.append(".*");
                } else if ("?".equals(part)) {
                    sb.append(".");
                } else {
                    sb.append(Pattern.quote(part));
                }
            }
            return Pattern.compile(sb.toString(), flags);
        }
        return null;
    }

    public static Pattern compileNamePattern(String query, NameMatchMode mode, boolean matchCase) {
        if (query == null || query.isEmpty() || mode == null) return null;
        int flags = matchCase ? 0 : CASE_INSENSITIVE_UNICODE;
        if (mode == NameMatchMode.REGEX) {
            return Pattern.compile(query, flags);
        }
        if (mode == NameMatchMode.WILDCARD) {
            StringBuilder sb = new StringBuilder("^");
            String[] parts = query.split("(?<=[*?])|(?=[*?])");
            for (String part : parts) {
                if ("*".equals(part)) {
                    sb.append(".*");
                } else if ("?".equals(part)) {
                    sb.append(".");
                } else {
                    sb.append(Pattern.quote(part));
                }
            }
            sb.append("$");
            return Pattern.compile(sb.toString(), flags | Pattern.DOTALL);
        }
        return null;
    }

    /** True when the native {@code mpio} backend can execute {@code criteria} with exact parity. */
    public static boolean canUseNativeSearch(SearchCriteria criteria) {
        if (criteria == null || criteria.hasTimeFilter() || criteria.contentRegex) {
            return false;
        }
        if (usesJavaOnlyRegex(criteria)) {
            return false;
        }
        // mpio uses ASCII-only tolower() for case-insensitive matching.
        if (!criteria.matchCase && (!isAscii(criteria.nameQuery) || !isAscii(criteria.textInside))) {
            return false;
        }
        if (buildNativeQuery(criteria).getBytes(StandardCharsets.UTF_8).length >= NATIVE_MAX_QUERY_BYTES) {
            return false;
        }
        return criteria.textInside.getBytes(StandardCharsets.UTF_8).length < NATIVE_MAX_TEXT_BYTES;
    }

    public static String buildNativeQuery(SearchCriteria criteria) {
        if (criteria == null) return "";
        String q = criteria.nameQuery;
        if (q.isEmpty()) return "";
        return switch (criteria.matchMode) {
            case PREFIX -> "^" + escapePosixEre(q);
            case SUFFIX -> escapePosixEre(q) + "$";
            case EXACT -> "^" + escapePosixEre(q) + "$";
            default -> q;
        };
    }

    public static String escapePosixEre(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ("\\^$.|?*+()[]{}".indexOf(c) >= 0) {
                sb.append('\\');
            }
            sb.append(c);
        }
        return sb.toString();
    }

    public static boolean usesJavaOnlyRegex(SearchCriteria criteria) {
        if (criteria == null || criteria.matchMode != NameMatchMode.REGEX || !criteria.hasNameQuery()) {
            return false;
        }
        String q = criteria.nameQuery;
        if (q.contains("(?")) return true;
        for (int i = 0; i < q.length() - 1; i++) {
            if (q.charAt(i) == '\\') {
                char next = q.charAt(i + 1);
                if ("dDwWsSbBQE".indexOf(next) >= 0) return true;
                i++;
            }
        }
        return false;
    }

    public static int buildNativeFlags(SearchCriteria criteria) {
        if (criteria == null) return 0;
        int flags = criteria.subfolders ? 1 : 0;
        if (criteria.matchCase) flags |= 2;
        if (criteria.hasNameQuery()) {
            switch (criteria.matchMode) {
                case REGEX, PREFIX, SUFFIX, EXACT -> flags |= 4;
                case WILDCARD -> flags |= 8;
                case CONTAINS -> {
                    // Literal substring match in native backend.
                }
            }
        }
        return flags;
    }

    private static boolean isAscii(String s) {
        if (s == null) return true;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 0x7F) return false;
        }
        return true;
    }

    public static boolean isMultilineContentRegex(String textInside) {
        return textInside != null
                && (textInside.contains("\\n")
                    || textInside.contains("\\r")
                    || textInside.contains("(?s")
                    || textInside.contains("(?m"));
    }

    public static boolean matchesFileName(String fileName, String normQuery,
            NameMatchMode mode, boolean matchCase, Pattern namePattern) {
        if (normQuery == null || normQuery.isEmpty()) return true;
        if (fileName == null) return false;
        NameMatchMode m = mode == null ? NameMatchMode.CONTAINS : mode;
        switch (m) {
            case PREFIX:
                return matchCase
                        ? fileName.startsWith(normQuery)
                        : fileName.toLowerCase(Locale.ROOT).startsWith(normQuery);
            case SUFFIX:
                return matchCase
                        ? fileName.endsWith(normQuery)
                        : fileName.toLowerCase(Locale.ROOT).endsWith(normQuery);
            case EXACT:
                return matchCase
                        ? fileName.equals(normQuery)
                        : fileName.toLowerCase(Locale.ROOT).equals(normQuery);
            case WILDCARD:
                return namePattern != null && namePattern.matcher(fileName).matches();
            case REGEX:
                return namePattern != null && namePattern.matcher(fileName).find();
            case CONTAINS:
            default:
                return matchCase
                        ? fileName.contains(normQuery)
                        : fileName.toLowerCase(Locale.ROOT).contains(normQuery);
        }
    }

    public static List<File> searchByName(File dir, String query, boolean subfolders,
            boolean matchCase, boolean regex, String textInside,
            long minSize, long maxSize, Function<File, File[]> lister) {
        return searchByName(dir, query, subfolders, matchCase, regex, textInside, minSize, maxSize, lister, null);
    }

    public static List<File> searchByName(File dir, String query, boolean subfolders,
            boolean matchCase, boolean regex, String textInside,
            long minSize, long maxSize, Function<File, File[]> lister, SearchCallback callback) {
        NameMatchMode mode = regex ? NameMatchMode.REGEX
                : (query != null && (query.contains("*") || query.contains("?"))
                   ? NameMatchMode.WILDCARD : NameMatchMode.CONTAINS);
        SearchCriteria criteria = new SearchCriteria(
                query, mode, subfolders, matchCase, textInside, regex,
                minSize, maxSize, false, -1L, -1L, true, MAX_HITS);
        return searchByName(dir, criteria, lister, null, callback);
    }

    public static List<File> searchByName(File dir, SearchCriteria criteria,
            Function<File, File[]> lister, ContentOpener contentOpener, SearchCallback callback) {
        return searchByName(dir == null ? null : Collections.singletonList(dir), criteria,
                Collections.emptyList(), lister, contentOpener, callback);
    }

    /**
     * Backward-compatible path-set overload: skips every excluded path and its
     * descendants, delegating to the multi-root search implementation.
     */
    public static List<File> searchByName(File dir, SearchCriteria criteria,
            Function<File, File[]> lister, ContentOpener contentOpener, SearchCallback callback,
            Set<String> excludedPaths) {
        List<File> excluded = new ArrayList<>();
        if (excludedPaths != null) {
            for (String path : excludedPaths) {
                if (path != null && !path.isEmpty()) excluded.add(new File(path));
            }
        }
        return searchByName(dir == null ? null : Collections.singletonList(dir), criteria,
                excluded, lister, contentOpener, callback);
    }

    /**
     * Searches each root directory or file and skips every excluded path.
     * A selected folder is a root for its contents; a selected file is a candidate.
     */
    public static List<File> searchByName(List<File> roots, SearchCriteria criteria,
            Collection<File> excluded, Function<File, File[]> lister,
            ContentOpener contentOpener, SearchCallback callback) {
        List<File> results = new ArrayList<>();
        if (roots == null || roots.isEmpty() || criteria == null) return results;
        Pattern namePattern;
        Pattern contentPattern = null;
        try {
            namePattern = compileNamePattern(criteria.nameQuery, criteria.matchMode, criteria.matchCase);
            if (criteria.contentRegex && criteria.hasContentFilter()) {
                contentPattern = Pattern.compile(criteria.textInside,
                        criteria.matchCase ? 0 : CASE_INSENSITIVE_UNICODE);
            }
        } catch (PatternSyntaxException e) {
            return results;
        }
        boolean multilineContent = contentPattern != null && isMultilineContentRegex(criteria.textInside);
        String normQuery = criteria.matchCase
                ? criteria.nameQuery
                : criteria.nameQuery.toLowerCase(Locale.ROOT);
        String normText = criteria.matchCase
                ? criteria.textInside
                : criteria.textInside.toLowerCase(Locale.ROOT);
        Set<String> excludedKeys = new HashSet<>();
        if (excluded != null) {
            for (File f : excluded) {
                if (f != null) excludedKeys.add(pathKey(f));
            }
        }
        boolean[] limitHit = {false};
        for (File root : roots) {
            if (root == null) continue;
            if (callback != null && callback.isCancelled()) break;
            if (criteria.maxHits > 0 && results.size() >= criteria.maxHits) {
                limitHit[0] = true;
                break;
            }
            if (!excludedKeys.isEmpty() && excludedKeys.contains(pathKey(root))) continue;
            if (root.isFile()) {
                processFileEntry(root, false, results, criteria, normQuery, namePattern, normText,
                        contentPattern, multilineContent, contentOpener, callback, limitHit);
            } else {
                // A protected directory can report neither file nor directory.
                // Listing through the injected lister keeps the old search path.
                searchRecursive(root, results, criteria, normQuery, namePattern, normText,
                        contentPattern, multilineContent, excludedKeys, lister, contentOpener,
                        callback, limitHit);
            }
            if (limitHit[0]) break;
        }
        if (limitHit[0] && callback != null) {
            callback.onLimitReached();
        }
        return results;
    }

    private static void searchRecursive(File dir, List<File> results, SearchCriteria criteria,
            String normQuery, Pattern namePattern, String normText, Pattern contentPattern,
            boolean multilineContent, Set<String> excludedKeys, Function<File, File[]> lister,
            ContentOpener contentOpener, SearchCallback callback, boolean[] limitHit) {
        if (callback != null && callback.isCancelled()) return;
        if (criteria.maxHits > 0 && results.size() >= criteria.maxHits) {
            limitHit[0] = true;
            return;
        }
        if (callback != null) callback.onFolderEntered(dir);
        File[] files = dir.listFiles();
        if (files == null && lister != null) {
            try {
                files = lister.apply(dir);
            } catch (Exception ignored) {
            }
        }
        if (files == null) return;
        for (File f : files) {
            if (callback != null && callback.isCancelled()) return;
            if (criteria.maxHits > 0 && results.size() >= criteria.maxHits) {
                limitHit[0] = true;
                return;
            }
            if (!excludedKeys.isEmpty() && excludedKeys.contains(pathKey(f))) continue;
            boolean isDir = f.isDirectory();
            processFileEntry(f, isDir, results, criteria, normQuery, namePattern, normText,
                    contentPattern, multilineContent, contentOpener, callback, limitHit);
            if (limitHit[0]) return;
            if (criteria.subfolders && isDir) {
                searchRecursive(f, results, criteria, normQuery, namePattern, normText,
                        contentPattern, multilineContent, excludedKeys, lister, contentOpener,
                        callback, limitHit);
            }
        }
    }

    private static void processFileEntry(File f, boolean isDir, List<File> results,
            SearchCriteria criteria, String normQuery, Pattern namePattern, String normText,
            Pattern contentPattern, boolean multilineContent, ContentOpener contentOpener,
            SearchCallback callback, boolean[] limitHit) {
        if (callback != null) callback.onFileChecking(f);
        boolean needFileOnly = criteria.hasSizeFilter() || criteria.hasContentFilter();
        boolean isFile = !isDir && f.isFile();
        boolean matchCandidate = !needFileOnly || isFile;
        if (matchCandidate) {
            matchCandidate = matchesFileName(f.getName(), normQuery,
                    criteria.matchMode, criteria.matchCase, namePattern);
        }
        if (matchCandidate && criteria.hasSizeFilter()) {
            matchCandidate = isFile && criteria.matchesSize(f.length());
        }
        if (matchCandidate && criteria.hasTimeFilter()) {
            matchCandidate = criteria.matchesTime(f.lastModified());
        }
        if (matchCandidate && criteria.hasContentFilter()) {
            matchCandidate = isFile && fileMatchesContent(f, normText, criteria.matchCase,
                    contentPattern, multilineContent, contentOpener, callback);
        }

        if (matchCandidate) {
            results.add(f);
            if (callback != null) callback.onFileFound(f, results.size());
            if (criteria.maxHits > 0 && results.size() >= criteria.maxHits) {
                limitHit[0] = true;
            }
        }
    }

    private static String pathKey(File file) {
        if (file == null) return "";
        String path;
        try {
            path = file.getCanonicalPath();
        } catch (IOException | SecurityException e) {
            path = file.getAbsolutePath();
        }
        path = path.replace('\\', '/');
        while (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return path;
    }

    private static boolean fileMatchesContent(File f, String normText, boolean matchCase,
            Pattern contentPattern, boolean multilineContent, ContentOpener contentOpener,
            SearchCallback callback) {
        long len = f.length();
        if (len > MAX_SEARCH_CONTENT_BYTES) return false;
        if (multilineContent && len > MAX_CONTENT_BYTES) return false;
        try (InputStream raw = openContentStream(f, contentOpener)) {
            if (raw == null) return false;
            return streamMatchesContent(raw, normText, matchCase, contentPattern, multilineContent, callback);
        } catch (Exception ignored) {
        }
        return false;
    }

    private static InputStream openContentStream(File f, ContentOpener contentOpener) throws IOException {
        if (contentOpener != null) {
            return contentOpener.open(f);
        }
        return new FileInputStream(f);
    }

    private static BufferedReader openDecodedReader(InputStream raw) throws IOException {
        BufferedInputStream bin = new BufferedInputStream(raw, 8192);
        bin.mark(4);
        int b0 = bin.read();
        int b1 = bin.read();
        int b2 = bin.read();
        Charset charset = StandardCharsets.UTF_8;
        int skipBytes = 0;
        if (b0 == 0xFF && b1 == 0xFE) {
            charset = StandardCharsets.UTF_16LE;
            skipBytes = 2;
        } else if (b0 == 0xFE && b1 == 0xFF) {
            charset = StandardCharsets.UTF_16BE;
            skipBytes = 2;
        } else if (b0 == 0xEF && b1 == 0xBB && b2 == 0xBF) {
            charset = StandardCharsets.UTF_8;
            skipBytes = 3;
        }
        bin.reset();
        while (skipBytes > 0) {
            long skipped = bin.skip(skipBytes);
            if (skipped <= 0) {
                if (bin.read() < 0) break;
                skipped = 1;
            }
            skipBytes -= (int) skipped;
        }
        return new BufferedReader(new InputStreamReader(bin, charset));
    }

    private static boolean streamMatchesContent(InputStream raw, String normText, boolean matchCase,
            Pattern contentPattern, boolean multilineContent, SearchCallback callback) throws IOException {
        try (BufferedReader br = openDecodedReader(raw)) {
            if (multilineContent && contentPattern != null) {
                StringBuilder sb = new StringBuilder();
                char[] buf = new char[4096];
                int n;
                while ((n = br.read(buf)) != -1) {
                    if (callback != null && callback.isCancelled()) return false;
                    if (sb.length() + n > MAX_CONTENT_BYTES) return false;
                    sb.append(buf, 0, n);
                }
                return contentPattern.matcher(sb).find();
            }
            String line;
            int lineCount = 0;
            while ((line = br.readLine()) != null) {
                if ((++lineCount & 255) == 0 && callback != null && callback.isCancelled()) {
                    return false;
                }
                if (contentPattern != null) {
                    if (contentPattern.matcher(line).find()) return true;
                } else if (matchCase) {
                    if (line.contains(normText)) return true;
                } else if (line.toLowerCase(Locale.ROOT).contains(normText)) {
                    return true;
                }
            }
        }
        return false;
    }

    public static List<ContentHit> findInFiles(File dir, String needle,
            boolean subfolders, boolean matchCase, boolean regex, Progress progress) {
        List<ContentHit> hits = new ArrayList<>();
        Pattern pattern;
        try {
            pattern = compilePattern(needle, matchCase, regex);
        } catch (Exception e) {
            return hits;
        }
        String normNeedle = matchCase ? needle : needle.toLowerCase();
        int[] scanned = {0};
        if (dir.isFile() && (dir.getName().toLowerCase().endsWith(".zip") || dir.getName().toLowerCase().endsWith(".apk") || dir.getName().toLowerCase().endsWith(".jar"))) {
            findInArchiveFiles(dir, normNeedle, subfolders, matchCase, regex, pattern, hits, scanned, progress);
        } else {
            findRecursive(dir, normNeedle, subfolders, matchCase, regex, pattern, hits, scanned, progress);
        }
        return hits;
    }

    public static List<ContentHit> findInFiles(File dir, String needle,
            boolean matchCase, boolean regex, Progress progress) {
        return findInFiles(dir, needle, true, matchCase, regex, progress);
    }

    private static void findRecursive(File dir, String needle, boolean subfolders, boolean matchCase,
            boolean regex, Pattern pattern, List<ContentHit> hits, int[] scanned,
            Progress progress) {
        if (Thread.currentThread().isInterrupted() || (progress != null && progress.isCancelled())) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (hits.size() >= MAX_HITS || Thread.currentThread().isInterrupted()
                    || (progress != null && progress.isCancelled())) return;
            if (f.isDirectory()) {
                if (subfolders) {
                    findRecursive(f, needle, subfolders, matchCase, regex, pattern, hits, scanned, progress);
                }
            } else if (f.isFile() && f.length() < MAX_CONTENT_BYTES) {
                scanned[0]++;
                if (scanned[0] % 50 == 0 && progress != null) progress.onProgress(scanned[0]);
                try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                    String line;
                    int lineNo = 0;
                    while ((line = br.readLine()) != null) {
                        if (Thread.currentThread().isInterrupted() || (progress != null && progress.isCancelled())) return;
                        lineNo++;
                        if (lineNo == 1 && line.indexOf('\0') >= 0) break;
                        boolean hit;
                        if (pattern != null) hit = pattern.matcher(line).find();
                        else hit = matchCase ? line.contains(needle) : line.toLowerCase().contains(needle);
                        if (hit) {
                            String snippet = line.trim();
                            if (snippet.length() > SNIPPET_LEN)
                                snippet = snippet.substring(0, SNIPPET_LEN) + "\u2026";
                            hits.add(new ContentHit(f, lineNo, snippet));
                            if (hits.size() >= MAX_HITS) return;
                        }
                        if (lineNo > MAX_LINES_PER_FILE) break;
                    }
                } catch (Exception ignored) {
                }
            } else if (f.isFile() && (f.getName().toLowerCase().endsWith(".zip") || f.getName().toLowerCase().endsWith(".apk") || f.getName().toLowerCase().endsWith(".jar"))) {
                if (subfolders) {
                    findInArchiveFiles(f, needle, subfolders, matchCase, regex, pattern, hits, scanned, progress);
                }
            }
        }
    }

    /**
     * Content search inside zip-family archives. Iterates the per-entry
     * charset-aware headers and streams each entry through
     * {@link ZipCompat#openEntry}: java.util.zip decodes names on Android at
     * open time and fails outright on legacy GBK entries, so it must not be
     * touched here.
     */
    static void findInArchiveFiles(File archive, String needle, boolean searchSubfolders, boolean matchCase,
                                   boolean regex, Pattern pattern, List<ContentHit> hits, int[] scanned, Progress progress) {
        List<net.lingala.zip4j.model.FileHeader> headers;
        try {
            headers = ZipCompat.listHeaders(archive);
        } catch (Exception ignored) {
            return;
        }
        try (ZipCompat.ArchiveReader reader = ZipCompat.openReader(archive)) {
            for (net.lingala.zip4j.model.FileHeader fh : headers) {
                if (hits.size() >= MAX_HITS || Thread.currentThread().isInterrupted()
                        || (progress != null && progress.isCancelled())) return;
                String name = fh.getFileName().replace('\\', '/');
                if (fh.isDirectory() || fh.getUncompressedSize() > MAX_CONTENT_BYTES) continue;
                if (!searchSubfolders && name.contains("/")) continue;

                // Check text file extensions
                String lowerName = name.toLowerCase(Locale.ROOT);
                if (lowerName.endsWith(".png") || lowerName.endsWith(".jpg") || lowerName.endsWith(".webp")
                        || lowerName.endsWith(".so") || lowerName.endsWith(".dex") || lowerName.endsWith(".arsc")
                        || lowerName.endsWith(".pdf") || lowerName.endsWith(".gif") || lowerName.endsWith(".mp3")
                        || lowerName.endsWith(".mp4") || lowerName.endsWith(".ogg") || lowerName.endsWith(".wav")) {
                    continue;
                }

                scanned[0]++;
                if (scanned[0] % 50 == 0 && progress != null) progress.onProgress(scanned[0]);

                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(reader.openEntry(name), StandardCharsets.UTF_8))) {
                    String line;
                    int lineNo = 0;
                    while ((line = br.readLine()) != null) {
                        if (Thread.currentThread().isInterrupted() || (progress != null && progress.isCancelled())) return;
                        lineNo++;
                        if (lineNo == 1 && line.indexOf('\0') >= 0) break; // binary check
                        boolean hit;
                        if (pattern != null) hit = pattern.matcher(line).find();
                        else hit = matchCase ? line.contains(needle) : line.toLowerCase().contains(needle);
                        if (hit) {
                            String snippet = line.trim();
                            if (snippet.length() > SNIPPET_LEN)
                                snippet = snippet.substring(0, SNIPPET_LEN) + "\u2026";
                            hits.add(new ContentHit(archive, lineNo, snippet, name));
                            if (hits.size() >= MAX_HITS) return;
                        }
                        if (lineNo > MAX_LINES_PER_FILE) break;
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (IOException ignored) {
        }
    }

    /** Called from worker threads; the caller marshals to the UI thread. */
    public interface Progress {
        void onProgress(int scannedFiles);
        default void onTotalKnown(int totalFiles) {}
        default boolean isCancelled() { return false; }
        default void checkpoint() {}
    }

    /**
     * True when a result's name or parent path matches the query. Uses the same
     * wildcard/regex rules as the main search so the secondary search behaves
     * exactly like the first one.
     */
    public static boolean nameOrPathMatches(File file, String query, boolean matchCase, boolean regex) {
        if (file == null) return false;
        if (query == null || query.trim().isEmpty()) return true;
        Pattern pattern;
        try {
            pattern = compilePattern(query, matchCase, regex);
        } catch (Exception e) {
            return false;
        }
        String parent = file.getParent();
        if (pattern != null) {
            return pattern.matcher(file.getName()).find()
                    || (parent != null && pattern.matcher(parent).find());
        }
        String needle = matchCase ? query : query.toLowerCase(Locale.ROOT);
        String name = matchCase ? file.getName() : file.getName().toLowerCase(Locale.ROOT);
        if (name.contains(needle)) return true;
        return parent != null && (matchCase
                ? parent.contains(query)
                : parent.toLowerCase(Locale.ROOT).contains(needle));
    }

    /**
     * Scans each result and returns file -> first matching line snippet for the
     * ones whose content matches. Bounded by the same size and line caps as the
     * main find-in-files so one huge log cannot lock the UI.
     */
    public static Map<File, String> refineByContent(List<File> base, String query,
            boolean matchCase, boolean regex, Progress progress) {
        Map<File, String> matches = new LinkedHashMap<>();
        if (query == null || query.isEmpty()) return matches;
        Pattern pattern;
        try {
            pattern = compilePattern(query, matchCase, regex);
        } catch (Exception e) {
            return matches;
        }
        String normNeedle = matchCase ? query : query.toLowerCase(Locale.ROOT);
        int scanned = 0;
        for (File f : base) {
            if (progress != null) {
                try {
                    progress.checkpoint();
                } catch (RuntimeException cancelled) {
                    // TransferControl.checkpoint() throws on cancel; the
                    // partial matches collected so far are the result, like
                    // the isCancelled() return below.
                    return matches;
                }
                if (progress.isCancelled()) return matches;
            }
            if (f == null || f.isDirectory()) continue;
            scanned++;
            if (progress != null) progress.onProgress(scanned);
            String snippet = firstContentMatch(f, query, normNeedle, matchCase, pattern);
            if (snippet != null) matches.put(f, snippet);
        }
        return matches;
    }

    /**
     * First matching line of a text file, trimmed and capped to
     * {@link #SNIPPET_LEN}, or null when the file is binary, too large or does
     * not match.
     */
    public static String firstContentMatch(File file, String needle, boolean matchCase, boolean regex) {
        if (needle == null || needle.isEmpty()) return null;
        if (file == null || !file.isFile() || file.length() >= MAX_CONTENT_BYTES) return null;
        Pattern pattern;
        try {
            pattern = compilePattern(needle, matchCase, regex);
        } catch (Exception e) {
            return null;
        }
        String normNeedle = matchCase ? needle : needle.toLowerCase(Locale.ROOT);
        return firstContentMatch(file, needle, normNeedle, matchCase, pattern);
    }

    private static String firstContentMatch(File file, String needle, String normNeedle,
            boolean matchCase, Pattern pattern) {
        if (file.length() >= MAX_CONTENT_BYTES) return null;
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line;
            int lineNo = 0;
            while ((line = br.readLine()) != null) {
                lineNo++;
                if (lineNo == 1 && line.indexOf('\0') >= 0) return null;
                boolean hit = pattern != null
                        ? pattern.matcher(line).find()
                        : matchCase ? line.contains(needle)
                        : line.toLowerCase(Locale.ROOT).contains(normNeedle);
                if (hit) {
                    String snippet = line.trim();
                    return snippet.length() > SNIPPET_LEN
                            ? snippet.substring(0, SNIPPET_LEN) + "\u2026"
                            : snippet;
                }
                if (lineNo > MAX_LINES_PER_FILE) break;
            }
        } catch (Exception ignored) {
        }
        return null;
    }


    public static List<ContentHit> searchInXmlFiles(File root, String query,
            boolean searchSubfolders, boolean matchCase, boolean regex, Progress progress) {
        return searchInXmlFiles(root, query,
                XmlSearchOptions.defaults(searchSubfolders, matchCase, regex), progress);
    }

    public static List<ContentHit> searchInXmlFiles(File root, String query,
            XmlSearchOptions options, Progress progress) {
        List<ContentHit> hits = new ArrayList<>();
        XmlSearchOptions opts = options != null ? options : XmlSearchOptions.defaults(true, false, false);
        Pattern pattern;
        try {
            pattern = compilePattern(query, opts.matchCase, opts.regex);
        } catch (Exception e) {
            return hits;
        }
        String normQuery = opts.matchCase ? query : query.toLowerCase(Locale.ROOT);
        int[] scanned = {0};

        try {
            if (root.isFile() && (root.getName().toLowerCase(Locale.ROOT).endsWith(".apk")
                    || root.getName().toLowerCase(Locale.ROOT).endsWith(".zip"))) {
                searchInArchiveXml(root, normQuery, opts, pattern, hits, scanned, progress);
            } else {
                searchInDirectoryXml(root, normQuery, opts, pattern, hits, scanned, progress);
            }
        } catch (TransferCancelledException ignored) {
        }
        return hits;
    }

    public static List<ContentHit> searchInXmlFiles(File root, String query, boolean matchCase, boolean regex, Progress progress) {
        return searchInXmlFiles(root, query, true, matchCase, regex, progress);
    }

    private static void searchInDirectoryXml(File dir, String query, XmlSearchOptions options,
            Pattern pattern, List<ContentHit> hits, int[] scanned, Progress progress) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (progress != null) {
                progress.checkpoint();
                if (progress.isCancelled()) return;
            }
            if (hits.size() >= MAX_HITS) return;
            if (f.isDirectory()) {
                if (options.searchSubfolders) {
                    searchInDirectoryXml(f, query, options, pattern, hits, scanned, progress);
                }
            } else if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".xml")
                    && f.length() < MAX_CONTENT_BYTES) {
                scanned[0]++;
                if (progress != null) progress.onProgress(scanned[0]);
                searchSingleXmlFile(f, f.getName(), query, options, pattern, hits);
            }
        }
    }

    private static void searchSingleXmlFile(File file, String displayName, String query,
            XmlSearchOptions options, Pattern pattern, List<ContentHit> hits) {
        try (InputStream is = new FileInputStream(file)) {
            byte[] bytes = readBoundedBytes(is, (int) MAX_CONTENT_BYTES);
            if (PlainXmlSearchScanner.isBinaryXml(bytes)) {
                if (BinaryXmlSearchScanner.searchBinaryXml(bytes, file, displayName, query, options,
                        pattern, null, hits, MAX_HITS)) {
                    return;
                }
            }
            PlainXmlSearchScanner.searchPlainXml(new String(bytes, StandardCharsets.UTF_8),
                    file, displayName, query, options, pattern, hits, MAX_HITS);
        } catch (Exception ignored) {
        }
    }

    /** XML content search inside zip-family archives, per-entry charset aware. */
    static void searchInArchiveXml(File archive, String query, boolean searchSubfolders, boolean matchCase, boolean regex,
            Pattern pattern, List<ContentHit> hits, int[] scanned, Progress progress) {
        searchInArchiveXml(archive, query, XmlSearchOptions.defaults(searchSubfolders, matchCase, regex),
                pattern, hits, scanned, progress);
    }

    private static void searchInArchiveXml(File archive, String query, XmlSearchOptions options,
            Pattern pattern, List<ContentHit> hits, int[] scanned, Progress progress) {
        List<net.lingala.zip4j.model.FileHeader> headers;
        try {
            headers = ZipCompat.listHeaders(archive);
        } catch (Exception ignored) {
            return;
        }
        List<net.lingala.zip4j.model.FileHeader> xmlHeaders = new ArrayList<>();
        boolean hasResourcesArsc = false;
        for (net.lingala.zip4j.model.FileHeader fh : headers) {
            String name = fh.getFileName().replace('\\', '/');
            if ("resources.arsc".equals(name)) {
                hasResourcesArsc = true;
            }
            if (!fh.isDirectory() && name.toLowerCase(Locale.ROOT).endsWith(".xml")
                    && fh.getUncompressedSize() < MAX_CONTENT_BYTES) {
                if (!options.searchSubfolders && name.contains("/")) {
                    // Skip subfolder entries if not searching subfolders
                    continue;
                }
                xmlHeaders.add(fh);
            }
        }
        if (progress != null) progress.onTotalKnown(xmlHeaders.size());
        try (ZipCompat.ArchiveReader reader = ZipCompat.openReader(archive)) {
            Map<Integer, ResEntry> resById = null;
            if (hasResourcesArsc && options.id2Name
                    && (options.type == XmlSearchType.XML || options.type == XmlSearchType.RESOURCE_ID)) {
                try (InputStream ris = reader.openEntry("resources.arsc")) {
                    resById = BinaryXmlSearchScanner.indexResources(new ResourceTableParser(ris).parse());
                } catch (Exception ignored) {
                }
            }
            for (net.lingala.zip4j.model.FileHeader fh : xmlHeaders) {
                if (progress != null) {
                    progress.checkpoint();
                    if (progress.isCancelled()) return;
                }
                if (hits.size() >= MAX_HITS) return;
                String name = fh.getFileName().replace('\\', '/');
                scanned[0]++;
                if (progress != null) progress.onProgress(scanned[0]);
                try (InputStream is = reader.openEntry(name)) {
                    byte[] bytes = readBoundedBytes(is, (int) MAX_CONTENT_BYTES);
                    boolean handled = false;
                    if (PlainXmlSearchScanner.isBinaryXml(bytes)) {
                        handled = BinaryXmlSearchScanner.searchBinaryXml(bytes, archive, name, query, options,
                                pattern, resById, hits, MAX_HITS);
                    }
                    if (!handled) {
                        PlainXmlSearchScanner.searchPlainXml(new String(bytes, StandardCharsets.UTF_8),
                                archive, name, query, options, pattern, hits, MAX_HITS);
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (IOException ignored) {
        }
    }

    static byte[] readBoundedBytes(InputStream is, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int remaining = maxBytes;
        while (remaining > 0) {
            int n = is.read(buf, 0, Math.min(buf.length, remaining));
            if (n < 0) break;
            out.write(buf, 0, n);
            remaining -= n;
        }
        return out.toByteArray();
    }

    /**
     * Name/size/content search inside zip-family archives. Iterates the
     * per-entry charset-aware headers directly and streams matched entries
     * through {@link ZipCompat#openEntry}: java.util.zip decodes names on
     * Android at open time and fails outright on legacy GBK entries, so it
     * must not be touched here. Results carry the decoded full paths, so they
     * feed straight back into the browser and per-entry extraction.
     */
    public static List<ZipEntryInfo> searchZipEntries(File zipFile, String currentSubPath, String query,
            boolean subfolders, boolean matchCase, boolean regex, String textInside,
            long minSize, long maxSize, SearchCallback callback) {
        NameMatchMode mode = regex ? NameMatchMode.REGEX
                : (query != null && (query.contains("*") || query.contains("?"))
                   ? NameMatchMode.WILDCARD : NameMatchMode.CONTAINS);
        SearchCriteria criteria = new SearchCriteria(
                query, mode, subfolders, matchCase, textInside, regex,
                minSize, maxSize, false, -1L, -1L, true, MAX_HITS);
        return searchZipEntries(zipFile, currentSubPath, criteria, callback);
    }

    public static List<ZipEntryInfo> searchZipEntries(File zipFile, String currentSubPath,
            SearchCriteria criteria, SearchCallback callback) {
        return searchZipEntries(zipFile, currentSubPath, criteria,
                Collections.emptyList(), callback);
    }

    /**
     * Current-path archive search: searches below {@code currentSubPath} while
     * skipping every excluded entry and everything inside excluded folders.
     */
    public static List<ZipEntryInfo> searchZipEntries(File zipFile, String currentSubPath,
            SearchCriteria criteria, Collection<ZipEntryInfo> excludedEntries,
            SearchCallback callback) {
        Set<String> excludedFiles = new HashSet<>();
        Set<String> excludedDirs = new HashSet<>();
        if (excludedEntries != null) {
            for (ZipEntryInfo entry : excludedEntries) {
                if (entry == null || entry.getFullPath() == null || entry.getFullPath().isEmpty()) {
                    continue;
                }
                String path = normalizeZipPath(entry.getFullPath());
                if (entry.isDirectory()) {
                    String dir = stripTrailingSlashes(path);
                    if (!dir.isEmpty()) excludedDirs.add(dir);
                } else if (!path.isEmpty()) {
                    excludedFiles.add(path);
                }
            }
        }
        String prefix = normalizeZipCurrentPath(currentSubPath);
        return searchZipEntriesInternal(zipFile, criteria, callback, prefix, false,
                Collections.emptySet(), Collections.emptySet(), excludedFiles, excludedDirs);
    }

    /**
     * Selected-items archive search: searches inside selected folders and
     * checks selected files themselves; every other archive entry is ignored.
     */
    public static List<ZipEntryInfo> searchZipEntriesInSelection(File zipFile,
            Collection<ZipEntryInfo> selectedEntries, SearchCriteria criteria,
            SearchCallback callback) {
        Set<String> fileRoots = new HashSet<>();
        Set<String> dirRoots = new HashSet<>();
        if (selectedEntries != null) {
            for (ZipEntryInfo entry : selectedEntries) {
                if (entry == null || entry.getFullPath() == null || entry.getFullPath().isEmpty()) {
                    continue;
                }
                String path = normalizeZipPath(entry.getFullPath());
                if (entry.isDirectory()) {
                    String dir = ensureTrailingSlash(path);
                    if (!dir.isEmpty()) dirRoots.add(dir);
                } else if (!path.isEmpty()) {
                    fileRoots.add(path);
                }
            }
        }
        return searchZipEntriesInternal(zipFile, criteria, callback, "", true,
                fileRoots, dirRoots, Collections.emptySet(), Collections.emptySet());
    }

    private static List<ZipEntryInfo> searchZipEntriesInternal(File zipFile,
            SearchCriteria criteria, SearchCallback callback, String currentPrefix,
            boolean selectionMode, Set<String> selectedFileRoots, Set<String> selectedDirRoots,
            Set<String> excludedFiles, Set<String> excludedDirs) {
        List<ZipEntryInfo> results = new ArrayList<>();
        if (zipFile == null || criteria == null) return results;
        if (selectionMode && selectedFileRoots.isEmpty() && selectedDirRoots.isEmpty()) {
            return results;
        }
        Pattern namePattern = null;
        Pattern contentPattern = null;
        try {
            namePattern = compileNamePattern(criteria.nameQuery, criteria.matchMode, criteria.matchCase);
            if (criteria.contentRegex && criteria.hasContentFilter()) {
                contentPattern = Pattern.compile(criteria.textInside,
                        criteria.matchCase ? 0 : CASE_INSENSITIVE_UNICODE);
            }
        } catch (PatternSyntaxException ignored) {
            return results;
        }
        boolean multilineContent = contentPattern != null && isMultilineContentRegex(criteria.textInside);

        String normQuery = criteria.matchCase
                ? criteria.nameQuery
                : criteria.nameQuery.toLowerCase(Locale.ROOT);
        String normText = criteria.matchCase
                ? criteria.textInside
                : criteria.textInside.toLowerCase(Locale.ROOT);

        List<net.lingala.zip4j.model.FileHeader> headers;
        try {
            headers = ZipCompat.listHeaders(zipFile);
        } catch (Exception ignored) {
            return results;
        }
        // One handle for the text scan; archives this cannot stream cleanly
        // still go through ArchiveReader's per-entry raw fallback.
        ZipCompat.ArchiveReader textReader = null;
        if (criteria.hasContentFilter()) {
            try {
                textReader = ZipCompat.openReader(zipFile);
            } catch (IOException ignored) {
                // per-entry opens below stay correct
            }
        }
        boolean needFileOnly = criteria.hasSizeFilter() || criteria.hasContentFilter();
        boolean limitHit = false;
        try {
            for (net.lingala.zip4j.model.FileHeader fh : headers) {
                if (callback != null && callback.isCancelled()) break;
                if (criteria.maxHits > 0 && results.size() >= criteria.maxHits) {
                    limitHit = true;
                    break;
                }
                String rawName = normalizeZipPath(fh.getFileName());
                if (isExcludedZipPath(rawName, excludedFiles, excludedDirs)) continue;

                boolean exactSelectedFile = false;
                String relPath;
                if (selectionMode) {
                    if (selectedFileRoots.contains(rawName)) {
                        exactSelectedFile = true;
                        relPath = rawName;
                    } else {
                        String root = longestSelectedZipDirRoot(rawName, selectedDirRoots);
                        if (root == null) continue;
                        relPath = rawName.substring(root.length());
                    }
                } else if (currentPrefix.isEmpty()) {
                    relPath = rawName;
                } else if (rawName.startsWith(currentPrefix)
                        && rawName.length() > currentPrefix.length()) {
                    relPath = rawName.substring(currentPrefix.length());
                } else {
                    continue;
                }
                if (!exactSelectedFile) {
                    String trimmedRel = stripTrailingSlashes(relPath);
                    if (trimmedRel.isEmpty() || (!criteria.subfolders && trimmedRel.contains("/"))) {
                        continue;
                    }
                }

                boolean isDir = fh.isDirectory() || rawName.endsWith("/");
                String cleaned = isDir ? rawName.replaceAll("/+$", "") : rawName;
                String fileName = cleaned.isEmpty() ? "/" : cleaned.substring(cleaned.lastIndexOf('/') + 1);

                if (callback != null) {
                    if (isDir) callback.onFolderEntered(new File(rawName));
                    else callback.onFileChecking(new File(rawName));
                }

                boolean matchCandidate = !needFileOnly || !isDir;
                if (matchCandidate) {
                    matchCandidate = matchesFileName(fileName, normQuery,
                            criteria.matchMode, criteria.matchCase, namePattern);
                }

                long len = fh.getUncompressedSize();
                if (matchCandidate && criteria.hasSizeFilter()) {
                    matchCandidate = !isDir && criteria.matchesSize(len);
                }

                long mtime = fh.getLastModifiedTime();
                if (matchCandidate && criteria.hasTimeFilter()) {
                    matchCandidate = criteria.matchesTime(mtime);
                }

                if (matchCandidate && criteria.hasContentFilter()) {
                    matchCandidate = !isDir && zipEntryMatchesContent(zipFile, textReader, rawName,
                            len, normText, criteria.matchCase, contentPattern, multilineContent, callback);
                }

                if (matchCandidate) {
                    long size = len < 0 ? 0L : len;
                    // ZipCompat's headers always carry epoch millis in the
                    // lastModifiedTime field (converted from DOS for zip4j-native
                    // headers), matching the epoch value java.util.zip's
                    // ZipEntry.getTime() used to provide here.
                    results.add(new ZipEntryInfo(fileName, rawName, isDir, size, mtime >= 0 ? mtime : 0L, zipFile));
                    if (callback != null) callback.onFileFound(new File(rawName), results.size());
                    if (criteria.maxHits > 0 && results.size() >= criteria.maxHits) {
                        limitHit = true;
                        break;
                    }
                }
            }
        } finally {
            if (textReader != null) textReader.close();
        }
        if (limitHit && callback != null) {
            callback.onLimitReached();
        }
        return results;
    }

    private static String normalizeZipPath(String path) {
        return path == null ? "" : path.replace('\\', '/');
    }

    private static String normalizeZipCurrentPath(String currentSubPath) {
        String prefix = normalizeZipPath(currentSubPath);
        if (prefix.startsWith("/")) prefix = prefix.substring(1);
        if (!prefix.isEmpty() && !prefix.endsWith("/")) prefix += "/";
        return prefix;
    }

    private static String ensureTrailingSlash(String path) {
        if (path == null || path.isEmpty()) return "";
        return path.endsWith("/") ? path : path + "/";
    }

    private static String stripTrailingSlashes(String path) {
        if (path == null) return "";
        int end = path.length();
        while (end > 0 && path.charAt(end - 1) == '/') end--;
        return path.substring(0, end);
    }

    private static boolean isExcludedZipPath(String rawName, Set<String> excludedFiles,
            Set<String> excludedDirs) {
        if (!excludedFiles.isEmpty() && excludedFiles.contains(rawName)) return true;
        if (excludedDirs.isEmpty()) return false;
        String trimmed = stripTrailingSlashes(rawName);
        if (excludedDirs.contains(trimmed)) return true;
        int slash = trimmed.indexOf('/');
        while (slash >= 0) {
            if (excludedDirs.contains(trimmed.substring(0, slash))) return true;
            slash = trimmed.indexOf('/', slash + 1);
        }
        return false;
    }

    private static String longestSelectedZipDirRoot(String rawName, Set<String> dirRoots) {
        if (dirRoots.isEmpty()) return null;
        String best = null;
        int slash = rawName.indexOf('/');
        while (slash >= 0) {
            String prefix = rawName.substring(0, slash + 1);
            if (prefix.length() < rawName.length() && dirRoots.contains(prefix)
                    && (best == null || prefix.length() > best.length())) {
                best = prefix;
            }
            slash = rawName.indexOf('/', slash + 1);
        }
        return best;
    }

    private static boolean zipEntryMatchesContent(File zipFile, ZipCompat.ArchiveReader textReader,
            String rawName, long len, String normText, boolean matchCase,
            Pattern contentPattern, boolean multilineContent, SearchCallback callback) {
        if (len < 0L || len > MAX_SEARCH_CONTENT_BYTES) return false;
        if (multilineContent && len > MAX_CONTENT_BYTES) return false;
        try (InputStream raw = textReader != null
                ? textReader.openEntry(rawName)
                : ZipCompat.openEntry(zipFile, rawName)) {
            if (raw == null) return false;
            return streamMatchesContent(raw, normText, matchCase, contentPattern, multilineContent, callback);
        } catch (Exception ignored) {
        }
        return false;
    }
}

