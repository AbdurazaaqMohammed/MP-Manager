package io.github.abdurazaaqmohammed.domain.editor.text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pure Java filtering, matching, and export-path resolution for
 * {@link TranslationEntriesCodec}.
 */
public final class TranslationEntriesMatcher {

    public static final class ImportOptions {
        public final boolean overwriteExisting;
        public final boolean skipEmptyValues;

        public ImportOptions(boolean overwriteExisting, boolean skipEmptyValues) {
            this.overwriteExisting = overwriteExisting;
            this.skipEmptyValues = skipEmptyValues;
        }
    }

    public static final class ImportResult {
        public final Map<String, String> updates;
        public final int matchedCount;
        public final int updatedCount;
        public final int skippedCount;

        public ImportResult(Map<String, String> updates, int matchedCount, int skippedCount) {
            this.updates = updates;
            this.matchedCount = matchedCount;
            this.updatedCount = updates.size();
            this.skippedCount = skippedCount;
        }
    }

    private TranslationEntriesMatcher() {
    }

    /**
     * Resolves user-typed or pasted export paths, stripping surrounding quotes,
     * completing folder-only or relative inputs with {@code defaultDir}/{@code defaultBaseName},
     * and swapping or appending the active format extension.
     */
    public static String resolveExportPath(
            String rawInput,
            String defaultDir,
            String defaultBaseName,
            TranslationEntriesCodec.Format format,
            boolean isExistingDirectory) {
        TranslationEntriesCodec.Format fmt = format != null ? format : TranslationEntriesCodec.Format.MTD;
        String baseDir = trimTrailingSlashes(stripQuotes(defaultDir));
        String baseName = stripQuotes(defaultBaseName);
        if (baseName.isEmpty()) baseName = "translations";
        String defaultFile = baseName + fmt.extension;

        String cleaned = stripQuotes(rawInput);
        if (cleaned.isEmpty()) {
            return joinPath(baseDir, defaultFile);
        }
        if (cleaned.endsWith("/") || isExistingDirectory) {
            return joinPath(trimTrailingSlashes(cleaned), defaultFile);
        }
        int lastSlash = cleaned.lastIndexOf('/');
        String dirPart;
        String namePart;
        if (lastSlash >= 0) {
            dirPart = lastSlash == 0 ? "/" : cleaned.substring(0, lastSlash);
            namePart = cleaned.substring(lastSlash + 1).trim();
        } else {
            dirPart = baseDir;
            namePart = cleaned;
        }
        if (namePart.isEmpty()) {
            return joinPath(dirPart, defaultFile);
        }
        String lower = namePart.toLowerCase(Locale.ROOT);
        for (TranslationEntriesCodec.Format known : TranslationEntriesCodec.Format.values()) {
            if (lower.endsWith(known.extension)) {
                namePart = namePart.substring(0, namePart.length() - known.extension.length())
                        + fmt.extension;
                return joinPath(dirPart, namePart);
            }
        }
        return joinPath(dirPart, namePart + fmt.extension);
    }

    static String stripQuotes(String s) {
        if (s == null) return "";
        String t = s.trim();
        while (t.length() >= 2
                && ((t.startsWith("\"") && t.endsWith("\""))
                || (t.startsWith("'") && t.endsWith("'")))) {
            t = t.substring(1, t.length() - 1).trim();
        }
        return t;
    }

    private static String trimTrailingSlashes(String s) {
        if (s == null || s.isEmpty()) return "";
        int end = s.length();
        while (end > 1 && s.charAt(end - 1) == '/') end--;
        return s.substring(0, end);
    }

    private static String joinPath(String dir, String fileName) {
        if (dir == null || dir.isEmpty()) return fileName;
        if ("/".equals(dir)) return "/" + fileName;
        return dir + "/" + fileName;
    }

    /** Filters entries according to the Export Translation dialog checkboxes. */
    public static List<TranslationEntriesCodec.Entry> filterForExport(
            List<TranslationEntriesCodec.Entry> entries,
            boolean includeUntranslated,
            boolean onlyUntranslated) {
        List<TranslationEntriesCodec.Entry> out = new ArrayList<>();
        if (entries == null || entries.isEmpty()) return out;
        for (TranslationEntriesCodec.Entry entry : entries) {
            if (entry == null) continue;
            boolean empty = entry.translation.isEmpty()
                    && !TranslationEntriesCodec.STATUS_MODIFIED.equals(entry.status)
                    && !TranslationEntriesCodec.STATUS_TRANSLATED.equals(entry.status);
            if (onlyUntranslated) {
                if (empty) out.add(entry);
            } else if (includeUntranslated || !empty) {
                out.add(entry);
            }
        }
        return out;
    }

    /**
     * Matches imported entries back to {@code originals}, checking {@code key} first
     * (when {@code source} is empty or matches that index) and falling back to exact
     * {@code source} matching. Empty translations and unchanged values are skipped.
     */
    public static Map<String, String> matchEntries(
            List<String> originals,
            Map<String, String> existingValues,
            List<TranslationEntriesCodec.Entry> imported) {
        return matchEntriesWithStats(
                originals, existingValues, imported, new ImportOptions(true, true)).updates;
    }

    /** Same matching logic as {@link #matchEntries} with dialog options and summary counts. */
    public static ImportResult matchEntriesWithStats(
            List<String> originals,
            Map<String, String> existingValues,
            List<TranslationEntriesCodec.Entry> imported,
            ImportOptions options) {
        Map<String, String> updates = new LinkedHashMap<>();
        int matchedCount = 0;
        int skippedCount = 0;
        if (originals == null || originals.isEmpty() || imported == null || imported.isEmpty()) {
            return new ImportResult(updates, 0, imported == null ? 0 : imported.size());
        }
        ImportOptions opts = options != null ? options : new ImportOptions(false, true);
        Map<String, String> keyToOriginal = new HashMap<>(originals.size() * 2);
        Set<String> originalSet = new HashSet<>(originals.size() * 2);
        for (int i = 0; i < originals.size(); i++) {
            String src = originals.get(i);
            if (src == null) continue;
            keyToOriginal.put(String.valueOf(i + 1), src);
            originalSet.add(src);
        }
        for (TranslationEntriesCodec.Entry entry : imported) {
            if (entry == null) {
                skippedCount++;
                continue;
            }
            if (entry.translation.isEmpty() && opts.skipEmptyValues) {
                skippedCount++;
                continue;
            }
            String target = null;
            if (!entry.key.isEmpty()) {
                String byKey = keyToOriginal.get(entry.key);
                if (byKey != null && (entry.source.isEmpty() || entry.source.equals(byKey))) {
                    target = byKey;
                }
            }
            if (target == null && !entry.source.isEmpty() && originalSet.contains(entry.source)) {
                target = entry.source;
            }
            if (target == null) {
                skippedCount++;
                continue;
            }
            matchedCount++;
            String rawCurrent = existingValues == null ? null : existingValues.get(target);
            String current = rawCurrent == null ? "" : rawCurrent;
            if (!opts.overwriteExisting && !current.isEmpty()) {
                skippedCount++;
                continue;
            }
            if (entry.translation.equals(current)) {
                skippedCount++;
                continue;
            }
            updates.put(target, entry.translation);
        }
        return new ImportResult(updates, matchedCount, skippedCount);
    }
}
