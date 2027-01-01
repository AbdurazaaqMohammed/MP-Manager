package io.github.abdurazaaqmohammed.re.translation;

import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.container.SpecTypePair;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ResConfig;
import com.reandroid.arsc.value.ValueType;
import com.reandroid.xml.StyleDocument;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.re.apk.ArscData;
import io.github.abdurazaaqmohammed.domain.translation.SavedDictionaryHelper;

/**
 * Pure Java engine for MT-Manager-style {@code resources.arsc} translation mode:
 * lists language configs, aligns config strings against {@code [DEFAULT]}, applies
 * translated edits back to {@link TypeBlock}s, and generates {@code .mtd}/{@code .json}
 * dictionaries from selected configs.
 */
public final class ArscTranslationEngine {

    public static final String DEFAULT_LABEL = "[DEFAULT]";
    public static final String FORMAT_MTD = "mtd";
    public static final String FORMAT_JSON = "json";

    private ArscTranslationEngine() {
    }

    /** Represents one {@code string} resource configuration in {@code resources.arsc}. */
    public static final class ConfigEntry {
        public final String packageName;
        /** Raw REAndroid qualifiers (e.g. {@code ""}, {@code "-ar"}, {@code "-ar-rSA"}). */
        public final String qualifiers;
        /** MT-style label (e.g. {@code "[DEFAULT]"}, {@code "ar"}, {@code "ar-rSA"}). */
        public final String displayLabel;
        /** Display label with package prefix only when multiple packages define strings. */
        public final String listTitle;
        public final int translatedCount;
        public final int totalDefaultCount;

        public ConfigEntry(String packageName, String qualifiers, String displayLabel,
                    String listTitle, int translatedCount, int totalDefaultCount) {
            this.packageName = packageName;
            this.qualifiers = qualifiers;
            this.displayLabel = displayLabel;
            this.listTitle = listTitle;
            this.translatedCount = translatedCount;
            this.totalDefaultCount = totalDefaultCount;
        }
    }

    /** Aligned dataset for two-column translation of a single {@code string} config. */
    public static final class ConfigStrings {
        public final List<String> sources;
        public final Map<String, String> existingTranslations;

        ConfigStrings(List<String> sources, Map<String, String> existingTranslations) {
            this.sources = sources;
            this.existingTranslations = existingTranslations;
        }
    }

    /** Result of creating/finding a language config block. */
    public static final class AddConfigResult {
        public final boolean success;
        public final boolean alreadyExisted;
        public final String qualifiers;
        public final String displayLabel;
        public final String errorMessage;

        private AddConfigResult(boolean success, boolean alreadyExisted,
                                String qualifiers, String displayLabel, String errorMessage) {
            this.success = success;
            this.alreadyExisted = alreadyExisted;
            this.qualifiers = qualifiers;
            this.displayLabel = displayLabel;
            this.errorMessage = errorMessage;
        }

        static AddConfigResult ok(boolean existed, String qualifiers) {
            return new AddConfigResult(true, existed, qualifiers, formatConfigName(qualifiers), null);
        }

        static AddConfigResult error(String message) {
            return new AddConfigResult(false, false, "", "", message);
        }
    }

    /** Formats REAndroid qualifiers like {@code "-ar-rSA"} or {@code ""} into {@code "ar-rSA"} / {@code "[DEFAULT]"}. */
    public static String formatConfigName(String qualifiers) {
        if (qualifiers == null || qualifiers.trim().isEmpty()) return DEFAULT_LABEL;
        String trimmed = qualifiers.trim();
        return trimmed.startsWith("-") ? trimmed.substring(1) : trimmed;
    }

    /** Maps Android ARSC qualifiers like {@code "-ar-rSA"} or {@code "-zh-rCN"} to ISO translation codes. */
    public static String toTranslationLanguageCode(String qualifiers) {
        String label = formatConfigName(qualifiers);
        if (DEFAULT_LABEL.equals(label) || label.isEmpty()) return "en";
        if (label.startsWith("b+")) {
            String[] parts = label.substring(2).split("\\+");
            if (parts.length > 0 && !parts[0].isEmpty()) {
                String lang = parts[0].toLowerCase(Locale.ROOT);
                if ("zh".equals(lang) && parts.length > 1) {
                    if ("Hant".equalsIgnoreCase(parts[1]) || "TW".equalsIgnoreCase(parts[1])
                            || "HK".equalsIgnoreCase(parts[1])) {
                        return "zh-TW";
                    }
                    return "zh-CN";
                }
                return lang;
            }
        }
        String[] segments = label.split("-");
        String lang = segments.length > 0 ? segments[0].toLowerCase(Locale.ROOT) : "en";
        if (lang.length() < 2 || lang.length() > 3 || !Character.isLetter(lang.charAt(0))) {
            return "en";
        }
        if ("zh".equals(lang) && segments.length > 1 && segments[1].startsWith("r")) {
            String region = segments[1].substring(1).toUpperCase(Locale.ROOT);
            if ("TW".equals(region) || "HK".equals(region) || "MO".equals(region)) {
                return "zh-TW";
            }
            return "zh-CN";
        }
        return lang;
    }

    /** Normalizes qualifier comparison so {@code "-ar"} and {@code "ar"} match safely. */
    public static String normalizeRawQualifiers(String qualifiers) {
        if (qualifiers == null || qualifiers.trim().isEmpty()
                || DEFAULT_LABEL.equals(qualifiers.trim())) {
            return "";
        }
        String trimmed = qualifiers.trim();
        return trimmed.startsWith("-") ? trimmed : ("-" + trimmed);
    }

    /** Lists all {@code string} configs across packages in {@code table}, `[DEFAULT]` first then sorted. */
    public static List<ConfigEntry> listStringConfigs(TableBlock table) {
        List<ConfigEntry> out = new ArrayList<>();
        if (table == null) return out;
        List<PackageBlock> stringPackages = new ArrayList<>();
        for (PackageBlock pkg : table.listPackages()) {
            if (pkg != null && pkg.getSpecTypePair("string") != null) {
                stringPackages.add(pkg);
            }
        }
        boolean multiPackage = stringPackages.size() > 1;
        for (PackageBlock pkg : stringPackages) {
            SpecTypePair spec = pkg.getSpecTypePair("string");
            if (spec == null) continue;
            TypeBlock defaultBlock = findDefaultTypeBlock(spec);
            Map<Integer, StringEntryRecord> defaultEntries = readStringEntriesById(defaultBlock);
            int totalDefault = defaultEntries.size();

            List<TypeBlock> blocks = collectTypeBlocks(spec);
            Collections.sort(blocks, (a, b) -> {
                String qa = safeQualifiers(a);
                String qb = safeQualifiers(b);
                if (qa.isEmpty() && qb.isEmpty()) return 0;
                if (qa.isEmpty()) return -1;
                if (qb.isEmpty()) return 1;
                return formatConfigName(qa).compareToIgnoreCase(formatConfigName(qb));
            });

            for (TypeBlock tb : blocks) {
                String q = safeQualifiers(tb);
                String label = formatConfigName(q);
                String listTitle = multiPackage ? ("[" + pkg.getName() + "] " + label) : label;
                int count = countStringEntries(tb);
                int denominator = totalDefault > 0 ? totalDefault : count;
                out.add(new ConfigEntry(pkg.getName(), q, label, listTitle, count, denominator));
            }
        }
        return out;
    }

    /** Loads two-column rows aligned to {@code [DEFAULT]} (or the config itself if `[DEFAULT]` is absent). */
    public static ConfigStrings loadStringsForConfig(
            TableBlock table,
            String packageName,
            String rawQualifiers) {
        if (table == null) {
            return new ConfigStrings(new ArrayList<>(), new LinkedHashMap<>());
        }
        PackageBlock pkg = resolvePackage(table, packageName);
        if (pkg == null) {
            return new ConfigStrings(new ArrayList<>(), new LinkedHashMap<>());
        }
        SpecTypePair spec = pkg.getSpecTypePair("string");
        if (spec == null) {
            return new ConfigStrings(new ArrayList<>(), new LinkedHashMap<>());
        }
        String normTarget = normalizeRawQualifiers(rawQualifiers);
        TypeBlock targetBlock = findTypeBlock(spec, normTarget);
        TypeBlock defaultBlock = findDefaultTypeBlock(spec);
        if (defaultBlock == null) defaultBlock = targetBlock;

        Map<Integer, StringEntryRecord> baselineEntries = readStringEntriesById(defaultBlock);
        boolean editingDefault = normTarget.isEmpty() || (targetBlock != null && targetBlock == defaultBlock);
        Map<Integer, StringEntryRecord> targetEntries = editingDefault
                ? Collections.emptyMap()
                : readStringEntriesById(targetBlock);

        // Match strictly by resource entryId (O(1) and safe against duplicate/obfuscated names),
        // then deduplicate identical source text for StringAdapter.
        Set<String> uniqueSources = new LinkedHashSet<>();
        Map<String, String> resolvedTargets = new LinkedHashMap<>();
        Set<String> incompleteSources = new LinkedHashSet<>();

        for (StringEntryRecord defEntry : baselineEntries.values()) {
            String srcText = defEntry.value;
            if (srcText == null || srcText.isEmpty()) continue;
            uniqueSources.add(srcText);
            if (!editingDefault) {
                StringEntryRecord targetRec = targetEntries.get(defEntry.entryId);
                String tr = targetRec == null ? null : targetRec.value;
                if (tr == null || tr.isEmpty()) {
                    incompleteSources.add(srcText);
                    resolvedTargets.remove(srcText);
                } else if (!incompleteSources.contains(srcText) && !resolvedTargets.containsKey(srcText)) {
                    resolvedTargets.put(srcText, tr);
                }
            }
        }

        return new ConfigStrings(new ArrayList<>(uniqueSources), resolvedTargets);
    }

    /**
     * Applies user-edited translations for {@code (packageName, rawQualifiers)} back to {@code table}.
     * Missing entries in a non-default target {@link TypeBlock} are created cleanly by entryId while
     * preserving SpecString references; clearing a non-default entry nulls that override.
     *
     * @return number of string entries updated, created, or cleared.
     */
    public static int applyTranslations(
            TableBlock table,
            String packageName,
            String rawQualifiers,
            Map<String, String> changes) {
        if (table == null || changes == null || changes.isEmpty()) return 0;
        PackageBlock pkg = resolvePackage(table, packageName);
        if (pkg == null) return 0;
        SpecTypePair spec = pkg.getSpecTypePair("string");
        if (spec == null) return 0;

        String normTarget = normalizeRawQualifiers(rawQualifiers);
        TypeBlock defaultBlock = findDefaultTypeBlock(spec);
        TypeBlock targetBlock = findTypeBlock(spec, normTarget);
        boolean editingDefault = normTarget.isEmpty() || (targetBlock != null && targetBlock == defaultBlock);
        if (targetBlock == null && !normTarget.isEmpty()) {
            AddConfigResult created = createConfig(table, packageName, normTarget);
            if (created.success) {
                targetBlock = findTypeBlock(spec, normTarget);
            }
        }
        if (targetBlock == null) return 0;
        if (defaultBlock == null) defaultBlock = targetBlock;

        Map<Integer, StringEntryRecord> baselineEntries = readStringEntriesById(defaultBlock);
        int applied = 0;
        for (StringEntryRecord def : baselineEntries.values()) {
            String srcText = def.value;
            if (srcText == null || !changes.containsKey(srcText)) continue;
            String translated = changes.get(srcText);
            if (translated == null) continue;
            if (editingDefault && translated.equals(srcText)) continue;

            Entry entry = safeGetEntry(targetBlock, def.entryId);
            if (translated.isEmpty() && !editingDefault) {
                if (entry != null && !entry.isNull()) {
                    try {
                        if (!entry.isComplex() && entry.getValueType() == ValueType.STRING) {
                            entry.setNull(true);
                            applied++;
                        }
                    } catch (Exception ignored) {
                    }
                }
                continue;
            }
            boolean createdNew = false;
            if (entry == null || entry.isNull()) {
                try {
                    entry = targetBlock.getOrCreateEntry(def.entryId);
                    createdNew = entry != null;
                } catch (Exception ignored) {
                    entry = null;
                }
            }
            if (entry == null) continue;
            if (!createdNew) {
                try {
                    if (entry.isComplex() || entry.getValueType() != ValueType.STRING) continue;
                } catch (Exception ignored) {
                    continue;
                }
            }
            if (writeStringEntry(entry, translated)) {
                if (createdNew && def.specRef >= 0 && entry.getSpecReference() < 0) {
                    try {
                        entry.setSpecReference(def.specRef);
                    } catch (Exception ignored) {
                    }
                }
                applied++;
            } else if (createdNew) {
                try {
                    entry.setNull(true);
                } catch (Exception ignored) {
                }
            }
        }
        return applied;
    }

    /** Creates a new empty {@code string} config {@link TypeBlock} if valid and not yet present. */
    public static AddConfigResult createConfig(
            TableBlock table,
            String packageName,
            String rawQualifiers) {
        if (table == null) return AddConfigResult.error("ARSC table is not loaded");
        PackageBlock pkg = resolvePackage(table, packageName);
        if (pkg == null) return AddConfigResult.error("No package found");
        String cleaned = rawQualifiers == null ? "" : rawQualifiers.trim();
        if (cleaned.startsWith("string-")) cleaned = cleaned.substring("string-".length());
        else if (cleaned.startsWith("values-")) cleaned = cleaned.substring("values-".length());

        List<String> errors = new ArrayList<>();
        ResConfig cfg = ArscData.parseConfigQualifiers("string", cleaned, errors);
        if (cfg == null) {
            return AddConfigResult.error(errors.isEmpty() ? "Invalid qualifiers" : String.join("; ", errors));
        }
        SpecTypePair spec = pkg.getSpecTypePair("string");
        if (spec == null) return AddConfigResult.error("No string resources found");
        TypeBlock existing = spec.getTypeBlock(cfg);
        if (existing != null) {
            return AddConfigResult.ok(true, safeQualifiers(existing));
        }
        TypeBlock created = spec.getOrCreateTypeBlock(cfg);
        if (created == null) return AddConfigResult.error("Could not create config block");
        TypeBlock defaultBlock = findDefaultTypeBlock(spec);
        if (defaultBlock != null) {
            if (!defaultBlock.isSparse()) {
                created.getHeaderBlock().setOffsetType(defaultBlock.getHeaderBlock().getOffsetType());
            }
            int targetCount = Math.max(defaultBlock.getEntryArray().size(), spec.getHighestEntryId() + 1);
            if (targetCount > created.getEntryArray().size()) {
                created.ensureEntriesCount(targetCount);
            }
        }
        created.setTypeName("string");
        spec.sortTypes();
        return AddConfigResult.ok(false, safeQualifiers(created));
    }

    /**
     * Builds a {@code source -> target} translation dictionary from one or more selected ARSC configs.
     *
     * <ul>
     *   <li>Single {@code [DEFAULT]} selection exports {@code source -> ""} template blocks.</li>
     *   <li>Single non-default selection pairs {@code [DEFAULT] -> selected}.</li>
     *   <li>Two non-default selections pair {@code sourceQualifiersOverride -> target} (or first -> second).</li>
     *   <li>Selection containing {@code [DEFAULT]} + target(s) pairs {@code [DEFAULT] -> merged targets}.</li>
     * </ul>
     */
    public static Map<String, String> buildDictionaryEntries(
            TableBlock table,
            String packageName,
            List<String> selectedRawQualifiers,
            String sourceQualifiersOverride) {
        Map<String, String> out = new LinkedHashMap<>();
        if (table == null || selectedRawQualifiers == null || selectedRawQualifiers.isEmpty()) {
            return out;
        }
        PackageBlock pkg = resolvePackage(table, packageName);
        if (pkg == null) return out;
        SpecTypePair spec = pkg.getSpecTypePair("string");
        if (spec == null) return out;

        List<String> normalized = new ArrayList<>();
        for (String q : selectedRawQualifiers) {
            String n = normalizeRawQualifiers(q);
            if (!normalized.contains(n)) normalized.add(n);
        }

        // Only [DEFAULT] selected -> template entries with empty targets.
        if (normalized.size() == 1 && normalized.get(0).isEmpty()) {
            Map<Integer, StringEntryRecord> defEntries = readStringEntriesById(findDefaultTypeBlock(spec));
            for (StringEntryRecord rec : defEntries.values()) {
                String src = rec.value;
                if (src != null && !src.isEmpty() && !out.containsKey(src)) {
                    out.put(src, "");
                }
            }
            return out;
        }

        String sourceQualifier = "";
        List<String> targetQualifiers = new ArrayList<>();
        if (sourceQualifiersOverride != null && !sourceQualifiersOverride.isEmpty()) {
            String overrideNorm = normalizeRawQualifiers(sourceQualifiersOverride);
            sourceQualifier = overrideNorm;
            for (String q : normalized) {
                if (!q.equals(overrideNorm)) targetQualifiers.add(q);
            }
        } else if (normalized.size() == 2 && !normalized.contains("")) {
            sourceQualifier = normalized.get(0);
            targetQualifiers.add(normalized.get(1));
        } else {
            sourceQualifier = "";
            for (String q : normalized) {
                if (!q.isEmpty()) targetQualifiers.add(q);
            }
        }

        if (targetQualifiers.isEmpty()) return out;

        TypeBlock sourceBlock = sourceQualifier.isEmpty()
                ? findDefaultTypeBlock(spec)
                : findTypeBlock(spec, sourceQualifier);
        if (sourceBlock == null) sourceBlock = findDefaultTypeBlock(spec);
        Map<Integer, StringEntryRecord> sourceEntries = readStringEntriesById(sourceBlock);
        if (sourceEntries.isEmpty()) return out;

        for (String tq : targetQualifiers) {
            TypeBlock tb = tq.isEmpty() ? findDefaultTypeBlock(spec) : findTypeBlock(spec, tq);
            Map<Integer, StringEntryRecord> targetEntries = readStringEntriesById(tb);
            for (StringEntryRecord srcItem : sourceEntries.values()) {
                String srcText = srcItem.value;
                if (srcText == null || srcText.isEmpty()) continue;
                StringEntryRecord dstRec = targetEntries.get(srcItem.entryId);
                String dstText = dstRec == null ? null : dstRec.value;
                if (dstText != null && !dstText.isEmpty()) {
                    out.put(srcText, dstText);
                }
            }
        }
        return out;
    }

    /** Suggests a clean filename inside {@code dir} for the generated dictionary and writes it. */
    public static File generateDictionaryFile(
            TableBlock table,
            String packageName,
            String baseName,
            List<String> selectedRawQualifiers,
            String sourceQualifiersOverride,
            File outputDir,
            String format) throws IOException {
        if (outputDir == null || (!outputDir.isDirectory() && !outputDir.mkdirs())) {
            throw new IOException("Dictionary directory is unavailable");
        }
        Map<String, String> entries = buildDictionaryEntries(
                table, packageName, selectedRawQualifiers, sourceQualifiersOverride);
        if (entries.isEmpty()) {
            throw new IOException("No matching translation strings found for the selected configs");
        }
        String cleanBase = (baseName == null || baseName.trim().isEmpty()) ? "arsc" : baseName.trim();
        String suffix = buildFileTag(selectedRawQualifiers, sourceQualifiersOverride);
        boolean useJson = FORMAT_JSON.equalsIgnoreCase(format);
        String ext = useJson ? ".json" : ".mtd";
        File out = new File(outputDir, cleanBase + "_" + suffix + ext);
        if (useJson) {
            SavedDictionaryHelper.writeJsonMapFile(out, entries);
        } else {
            SavedDictionaryHelper.writeMtdFile(out, entries);
        }
        return out;
    }

    private static String buildFileTag(List<String> selected, String sourceOverride) {
        if (selected == null || selected.isEmpty()) return "dict";
        List<String> tags = new ArrayList<>();
        if (sourceOverride != null && !sourceOverride.isEmpty()) {
            tags.add(sanitizeTag(formatConfigName(sourceOverride)));
        }
        for (String q : selected) {
            String n = normalizeRawQualifiers(q);
            String label = n.isEmpty() ? "default" : formatConfigName(n);
            String safe = sanitizeTag(label);
            if (!tags.contains(safe)) tags.add(safe);
        }
        return String.join("_", tags);
    }

    private static String sanitizeTag(String s) {
        return s.replaceAll("[^A-Za-z0-9._+-]", "_").toLowerCase(Locale.ROOT);
    }

    static PackageBlock resolvePackage(TableBlock table, String packageName) {
        if (table == null) return null;
        PackageBlock fallback = null;
        PackageBlock firstStringPkg = null;
        for (PackageBlock pkg : table.listPackages()) {
            if (pkg == null) continue;
            if (fallback == null) fallback = pkg;
            if (packageName != null && !packageName.isEmpty() && packageName.equals(pkg.getName())) {
                return pkg;
            }
            if (firstStringPkg == null && pkg.getSpecTypePair("string") != null) {
                firstStringPkg = pkg;
            }
        }
        return firstStringPkg != null ? firstStringPkg : fallback;
    }

    private static List<TypeBlock> collectTypeBlocks(SpecTypePair spec) {
        List<TypeBlock> list = new ArrayList<>();
        try {
            Iterator<TypeBlock> it = spec.getTypeBlocks();
            while (it.hasNext()) {
                try {
                    TypeBlock tb = it.next();
                    if (tb != null) list.add(tb);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private static TypeBlock findDefaultTypeBlock(SpecTypePair spec) {
        return findTypeBlock(spec, "");
    }

    private static TypeBlock findTypeBlock(SpecTypePair spec, String normQualifiers) {
        for (TypeBlock tb : collectTypeBlocks(spec)) {
            if (normQualifiers.equals(normalizeRawQualifiers(safeQualifiers(tb)))) {
                return tb;
            }
        }
        return null;
    }

    private static String safeQualifiers(TypeBlock tb) {
        try {
            return normalizeRawQualifiers(tb.getQualifiers());
        } catch (Exception ignored) {
            return "";
        }
    }

    private static final class StringEntryRecord {
        final int entryId;
        final int specRef;
        final String value;

        StringEntryRecord(int entryId, int specRef, String value) {
            this.entryId = entryId;
            this.specRef = specRef;
            this.value = value;
        }
    }

    private static int countStringEntries(TypeBlock tb) {
        int count = 0;
        if (tb == null) return 0;
        try {
            for (Entry e : tb.listEntries(true)) {
                if (e == null || e.isNull()) continue;
                try {
                    if (!e.isComplex() && e.getValueType() == ValueType.STRING
                            && readEntryString(e) != null) {
                        count++;
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        return count;
    }

    private static Map<Integer, StringEntryRecord> readStringEntriesById(TypeBlock tb) {
        Map<Integer, StringEntryRecord> out = new LinkedHashMap<>();
        if (tb == null) return out;
        try {
            for (Entry e : tb.listEntries(true)) {
                if (e == null || e.isNull()) continue;
                try {
                    if (e.isComplex() || e.getValueType() != ValueType.STRING) continue;
                    String val = readEntryString(e);
                    if (val == null) continue;
                    int entryId = e.getId();
                    out.put(entryId, new StringEntryRecord(entryId, e.getSpecReference(), val));
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static String readEntryString(Entry entry) {
        StyleDocument styleDoc = entry.getValueAsStyleDocument();
        if (styleDoc != null && styleDoc.hasElements()) {
            return styleDoc.getXml(false);
        }
        return entry.getValueAsString();
    }

    private static Entry safeGetEntry(TypeBlock tb, int entryId) {
        try {
            return tb.getEntry(entryId);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static boolean writeStringEntry(Entry entry, String text) {
        try {
            if (text != null && text.indexOf('<') >= 0 && text.indexOf('>') >= 0) {
                try {
                    StyleDocument doc = new StyleDocument();
                    doc.parseString(text);
                    if (doc.hasElements()) {
                        entry.setValueAsString(doc);
                        return true;
                    }
                } catch (Exception ignored) {
                    // Fall back to plain string when text is not valid styled XML.
                }
            }
            entry.setValueAsString(text);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }
}
