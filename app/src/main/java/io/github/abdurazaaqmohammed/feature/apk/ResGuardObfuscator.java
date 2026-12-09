package io.github.abdurazaaqmohammed.feature.apk;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.reandroid.apk.ApkModule;
import com.reandroid.archive.InputSource;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.container.SpecTypePair;
import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ValueType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * AndResGuard-style offline {@code resources.arsc} and {@code res/} path obfuscator and
 * reverse de-obfuscator with custom naming prefixes and reversible {@code mapping.txt} export.
 *
 * <p>Mapping format v2 records, per entry, the package name, type name, original name and
 * the expected obfuscated (current) name. Restore therefore refuses a mapping whose
 * package/type/expected-current-name do not match the APK being restored, instead of
 * blindly renaming whatever happens to share a resource id in an unrelated APK. That is
 * the strongest identity available from {@code resources.arsc} alone: it is not a
 * whole-APK fingerprint, and a legacy (v1) mapping without package provenance can only
 * be checked by type name and expected current name.</p>
 */
public final class ResGuardObfuscator {

    private static final String ALPHABET = "abcdefghijklmnopqrstuvwxyz";
    private static final String MAPPING_FORMAT_V2 = "mp-resguard-mapping-v2";
    private static final int MAX_ZIP_PATH_LENGTH = 4096;
    private static final int MAX_PREFIX_LENGTH = 255;

    public static final class Options {
        @NonNull public String resRootPrefix = "r";
        @NonNull public String customEntryPrefix = "";
        @NonNull public Set<String> keepEntryNames = Collections.emptySet();
    }

    public static final class ObfuscationReport {
        public final int renamedEntries;
        public final int renamedPaths;
        @NonNull public final String mappingText;

        public ObfuscationReport(int renamedEntries, int renamedPaths, @NonNull String mappingText) {
            this.renamedEntries = renamedEntries;
            this.renamedPaths = renamedPaths;
            this.mappingText = mappingText;
        }
    }

    /** One {@code ENTRY} record: identity + original name + expected obfuscated name. */
    public static final class EntryMapping {
        public final int resourceId;
        @Nullable public final String packageName;
        @Nullable public final String typeName;
        @NonNull public final String originalName;
        @Nullable public final String obfuscatedName;

        public EntryMapping(int resourceId, @Nullable String packageName, @Nullable String typeName,
                            @NonNull String originalName, @Nullable String obfuscatedName) {
            this.resourceId = resourceId;
            this.packageName = packageName;
            this.typeName = typeName;
            this.originalName = originalName;
            this.obfuscatedName = obfuscatedName;
        }

        boolean sameRecord(@NonNull EntryMapping other) {
            return resourceId == other.resourceId
                    && Objects.equals(packageName, other.packageName)
                    && Objects.equals(typeName, other.typeName)
                    && Objects.equals(originalName, other.originalName)
                    && Objects.equals(obfuscatedName, other.obfuscatedName);
        }
    }

    public static final class ParsedMapping {
        @NonNull public final Map<String, String> pathReverseMap = new LinkedHashMap<>();
        @NonNull public final Map<Integer, String> entryIdToOriginalName = new LinkedHashMap<>();
        @NonNull public final Map<Integer, EntryMapping> entriesById = new LinkedHashMap<>();
        /** Package names declared by {@code # package:} provenance lines (v2 headers). */
        @NonNull public final Set<String> provenancePackageNames = new LinkedHashSet<>();
        @Nullable public String format;
    }

    private ResGuardObfuscator() {
    }

    @NonNull
    public static String encodeShortName(int index) {
        if (index < 0) index = 0;
        StringBuilder sb = new StringBuilder();
        int n = index;
        do {
            sb.append(ALPHABET.charAt(n % ALPHABET.length()));
            n = (n / ALPHABET.length()) - 1;
        } while (n >= 0);
        return sb.reverse().toString();
    }

    /**
     * Validates and normalizes a {@code res/} root prefix (the first path segment(s) that
     * replace {@code res}). A {@code null}/blank prefix falls back to {@code "r"}; every
     * other invalid value (absolute paths, {@code ..}/{@code .} segments, backslashes,
     * empty segments, whitespace, {@code :}) is rejected instead of being silently
     * rewritten into a path the user did not ask for.
     */
    @NonNull
    public static String validateResRootPrefix(@Nullable String prefix) {
        if (prefix == null) return "r";
        String clean = prefix.trim();
        if (clean.isEmpty()) return "r";
        if (clean.length() > MAX_PREFIX_LENGTH) {
            throw new IllegalArgumentException("Resource root prefix is too long: " + clean.length());
        }
        for (String segment : clean.split("/", -1)) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)
                    || segment.endsWith(".") || !isSafePrefixSegment(segment)) {
                throw new IllegalArgumentException("Invalid resource root prefix: " + prefix);
            }
        }
        return clean;
    }

    /**
     * Validates a custom entry-name prefix. The generated entry name is
     * {@code prefix + encodeShortName(n)}, so the prefix must keep it a valid resource
     * entry name: empty, or {@code [a-z][a-z0-9_]*}.
     */
    @NonNull
    public static String validateCustomEntryPrefix(@Nullable String prefix) {
        if (prefix == null || prefix.isEmpty()) return "";
        if (prefix.length() > 64 || !isSafeEntryNamePrefix(prefix)) {
            throw new IllegalArgumentException("Invalid custom entry prefix: " + prefix);
        }
        return prefix;
    }

    @NonNull
    public static ObfuscationReport obfuscate(@NonNull ApkModule module, @Nullable Options opts) {
        Options options = opts != null ? opts : new Options();
        // Validate all user input before mutating the module.
        String root = validateResRootPrefix(options.resRootPrefix);
        String entryPrefix = validateCustomEntryPrefix(options.customEntryPrefix);
        Set<String> keepNames = options.keepEntryNames != null
                ? options.keepEntryNames : Collections.emptySet();
        for (String keep : keepNames) {
            if (!isSafeEntryName(keep)) {
                throw new IllegalArgumentException("Invalid keep-entry name: " + keep);
            }
        }
        TableBlock table = module.getTableBlock();
        if (table == null) {
            return new ObfuscationReport(0, 0, "");
        }

        List<PackageBlock> packages = new ArrayList<>();
        for (PackageBlock pkg : table.listPackages()) {
            if (pkg != null) packages.add(pkg);
        }

        Map<String, String> oldToNewPath = new LinkedHashMap<>();
        Map<String, String> newToOldPath = new HashMap<>();
        StringBuilder mapping = new StringBuilder();
        mapping.append("# MP Manager AndResGuard-style Resource Mapping\n");
        mapping.append("# format: ").append(MAPPING_FORMAT_V2).append('\n');
        if (packages.size() == 1) {
            String onlyPackage = safePackageName(packages.get(0).getName());
            if (onlyPackage != null) {
                mapping.append("# package: ").append(onlyPackage).append('\n');
            }
        }

        int renamedEntries = 0;
        int typeIndex = 0;

        for (PackageBlock pkg : packages) {
            String pkgName = safePackageName(pkg.getName());
            for (SpecTypePair spec : pkg.listSpecTypePairs()) {
                String typeName = spec.getTypeName();
                if (typeName == null || typeName.isEmpty() || !isSafeTypeName(typeName)) continue;
                String shortType = encodeShortName(typeIndex++);
                int entryCounter = 0;
                Map<Integer, String> shortNamesById = new LinkedHashMap<>();

                Iterator<TypeBlock> blocks = spec.getTypeBlocks();
                while (blocks.hasNext()) {
                    TypeBlock tb = blocks.next();
                    String qualifiers = tb.getQualifiers();
                    // ResConfig.getQualifiers() already includes the leading dash
                    // (e.g. "-hdpi"); appending another produced invalid "a--hdpi" paths.
                    String typeDir = (qualifiers == null || qualifiers.isEmpty())
                            ? shortType
                            : shortType + (qualifiers.startsWith("-") ? qualifiers : "-" + qualifiers);

                    for (Entry e : tb.listEntries(true)) {
                        if (e == null || e.isNull()) continue;
                        ResourceEntry resEntry = e.getResourceEntry();
                        if (resEntry == null) continue;
                        String origName = resEntry.getName();
                        // Entries whose names cannot be represented safely in a mapping
                        // are left untouched rather than renamed irreversibly.
                        if (origName == null || !isSafeEntryName(origName)
                                || keepNames.contains(origName)) continue;

                        int resId = e.getResourceId();
                        String shortEntryName = shortNamesById.get(resId);
                        if (shortEntryName == null) {
                            // Every configuration of one resource shares the same
                            // short name; only the qualifier directory changes.
                            shortEntryName = entryPrefix + encodeShortName(entryCounter++);
                            shortNamesById.put(resId, shortEntryName);
                            renamedEntries++;
                            mapping.append("ENTRY 0x")
                                    .append(Integer.toHexString(resId))
                                    .append(' ');
                            if (pkgName != null) {
                                mapping.append(pkgName).append('/');
                            }
                            mapping.append(typeName).append('/').append(origName)
                                    .append(" -> ")
                                    .append(shortEntryName)
                                    .append('\n');
                        }
                        // Apply to every configuration, not only the first one seen:
                        // restore validation requires every config of the resource to
                        // carry the expected obfuscated name.
                        resEntry.setName(shortEntryName);

                        if (e.getResValue() != null && e.getResValue().getValueType() == ValueType.STRING) {
                            String oldPath = e.getValueAsString();
                            if (oldPath != null && oldPath.startsWith("res/") && isSafeZipPath(oldPath)) {
                                String ext = extractExtension(oldPath);
                                String newPath = oldToNewPath.get(oldPath);
                                if (newPath == null) {
                                    newPath = root + "/" + typeDir + "/" + shortEntryName + ext;
                                    if (!isSafeZipPath(newPath) || newToOldPath.containsKey(newPath)) {
                                        continue;
                                    }
                                    oldToNewPath.put(oldPath, newPath);
                                    newToOldPath.put(newPath, oldPath);
                                    mapping.append("PATH ")
                                            .append(oldPath)
                                            .append(" -> ")
                                            .append(newPath)
                                            .append('\n');
                                }
                                e.setValueAsString(newPath);
                            }
                        }
                    }
                }
            }
        }

        int renamedPaths = renameModuleEntries(module, oldToNewPath);
        table.refresh();
        return new ObfuscationReport(renamedEntries, renamedPaths, mapping.toString());
    }

    /**
     * Restores entry names and {@code res/} paths using {@code mappingText}.
     *
     * <p>The whole mapping is validated against the module <em>before</em> anything is
     * mutated: package provenance (v2), type names and the expected obfuscated current
     * name of every mapped resource id must match, every mapped obfuscated path must be
     * present, and no restore target may collide with an unrelated zip entry. Any
     * mismatch throws {@link IllegalArgumentException} and leaves the module unchanged,
     * so a mapping exported from one APK cannot silently rename resources in another
     * APK that merely shares resource ids.</p>
     *
     * @return number of resource entries (counting each configuration) whose name was restored
     */
    public static int deobfuscate(@NonNull ApkModule module, @NonNull String mappingText) {
        ParsedMapping parsed = parseMapping(mappingText);
        if (parsed.entriesById.isEmpty() && parsed.pathReverseMap.isEmpty()) {
            throw new IllegalArgumentException(
                    "Mapping contains no ENTRY or PATH records; refusing to restore from it");
        }
        TableBlock table = module.getTableBlock();
        if (table == null) {
            throw new IllegalArgumentException("APK has no resources.arsc to restore names in");
        }

        validateMappingAgainstModule(module, table, parsed);

        int restored = 0;
        for (PackageBlock pkg : table.listPackages()) {
            for (SpecTypePair spec : pkg.listSpecTypePairs()) {
                Iterator<TypeBlock> blocks = spec.getTypeBlocks();
                while (blocks.hasNext()) {
                    TypeBlock tb = blocks.next();
                    for (Entry e : tb.listEntries(true)) {
                        if (e == null || e.isNull()) continue;
                        EntryMapping entryMapping = parsed.entriesById.get(e.getResourceId());
                        if (entryMapping != null && e.getResourceEntry() != null) {
                            e.getResourceEntry().setName(entryMapping.originalName);
                            restored++;
                        }
                        if (e.getResValue() != null && e.getResValue().getValueType() == ValueType.STRING) {
                            String curPath = e.getValueAsString();
                            String origPath = curPath != null ? parsed.pathReverseMap.get(curPath) : null;
                            if (origPath != null) {
                                e.setValueAsString(origPath);
                            }
                        }
                    }
                }
            }
        }
        renameModuleEntries(module, parsed.pathReverseMap);
        table.refresh();
        return restored;
    }

    /**
     * Parses a mapping strictly. Malformed lines, unsafe zip paths, unsafe resource
     * names and conflicting duplicate records all throw {@link IllegalArgumentException}
     * instead of being silently dropped (which would make a restore quietly incomplete).
     * A {@code null}/empty text parses to an empty mapping; {@link #deobfuscate} rejects
     * empty mappings. Legacy v1 lines ({@code ENTRY 0x.. type/name -> new}) are accepted
     * with {@code packageName == null}.
     */
    @NonNull
    public static ParsedMapping parseMapping(@Nullable String mappingText) {
        ParsedMapping pm = new ParsedMapping();
        if (mappingText == null || mappingText.isEmpty()) return pm;
        Map<String, String> pathOrigToObfuscated = new HashMap<>();
        for (String raw : mappingText.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#")) {
                parseHeaderLine(pm, line);
            } else if (line.startsWith("PATH ")) {
                parsePathLine(pm, pathOrigToObfuscated, line);
            } else if (line.startsWith("ENTRY ")) {
                parseEntryLine(pm, line);
            } else {
                throw new IllegalArgumentException("Unrecognized mapping line: " + abbreviate(line));
            }
        }
        for (EntryMapping em : pm.entriesById.values()) {
            if (em.packageName != null && !pm.provenancePackageNames.isEmpty()
                    && !pm.provenancePackageNames.contains(em.packageName)) {
                throw new IllegalArgumentException("ENTRY package " + em.packageName
                        + " conflicts with mapping header package provenance "
                        + pm.provenancePackageNames);
            }
        }
        return pm;
    }

    private static void parseHeaderLine(@NonNull ParsedMapping pm, @NonNull String line) {
        if (line.startsWith("# format:")) {
            String value = line.substring("# format:".length()).trim();
            if (value.isEmpty() || value.indexOf(' ') >= 0 || value.indexOf('\t') >= 0) {
                throw new IllegalArgumentException("Malformed mapping format header: " + abbreviate(line));
            }
            pm.format = value;
        } else if (line.startsWith("# package:")) {
            String value = line.substring("# package:".length()).trim();
            if (!isSafePackageName(value)) {
                throw new IllegalArgumentException("Invalid package in mapping header: " + abbreviate(line));
            }
            pm.provenancePackageNames.add(value);
        }
        // Any other comment line is informational and ignored.
    }

    private static void parsePathLine(@NonNull ParsedMapping pm,
                                      @NonNull Map<String, String> pathOrigToObfuscated,
                                      @NonNull String line) {
        String[] parts = line.substring("PATH ".length()).split(" -> ", 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("Malformed PATH line: " + abbreviate(line));
        }
        String origPath = parts[0].trim();
        String obfuscatedPath = parts[1].trim();
        if (!isSafeZipPath(origPath) || !origPath.startsWith("res/")) {
            throw new IllegalArgumentException("Unsafe or non-res/ original path in mapping: " + origPath);
        }
        if (!isSafeZipPath(obfuscatedPath)) {
            throw new IllegalArgumentException("Unsafe obfuscated path in mapping: " + obfuscatedPath);
        }
        if (origPath.equals(obfuscatedPath)) {
            throw new IllegalArgumentException("PATH line maps a path onto itself: " + origPath);
        }
        String previousOrig = pm.pathReverseMap.get(obfuscatedPath);
        if (previousOrig != null && !previousOrig.equals(origPath)) {
            throw new IllegalArgumentException(
                    "Conflicting PATH records for obfuscated path " + obfuscatedPath);
        }
        String previousObfuscated = pathOrigToObfuscated.get(origPath);
        if (previousObfuscated != null && !previousObfuscated.equals(obfuscatedPath)) {
            throw new IllegalArgumentException(
                    "Conflicting PATH records for original path " + origPath);
        }
        pm.pathReverseMap.put(obfuscatedPath, origPath);
        pathOrigToObfuscated.put(origPath, obfuscatedPath);
    }

    private static void parseEntryLine(@NonNull ParsedMapping pm, @NonNull String line) {
        String[] tokens = line.substring("ENTRY ".length()).trim().split("\\s+", 2);
        if (tokens.length != 2) {
            throw new IllegalArgumentException("Malformed ENTRY line: " + abbreviate(line));
        }
        String idToken = tokens[0].trim();
        if (!idToken.startsWith("0x") && !idToken.startsWith("0X")) {
            throw new IllegalArgumentException("ENTRY resource id must be hex (0x...): " + abbreviate(line));
        }
        long idValue;
        try {
            idValue = Long.parseLong(idToken.substring(2), 16);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid ENTRY resource id in line: " + abbreviate(line), ex);
        }
        if (idValue <= 0 || idValue > 0x7fffffffL
                || ((idValue >>> 24) & 0xff) == 0 || ((idValue >>> 16) & 0xff) == 0) {
            throw new IllegalArgumentException("ENTRY resource id out of range in line: " + abbreviate(line));
        }
        int resId = (int) idValue;

        String[] mapParts = tokens[1].split(" -> ", 2);
        if (mapParts.length != 2) {
            throw new IllegalArgumentException("Malformed ENTRY mapping in line: " + abbreviate(line));
        }
        String left = mapParts[0].trim();
        String obfuscatedName = mapParts[1].trim();
        if (!isSafeEntryName(obfuscatedName)) {
            throw new IllegalArgumentException("Unsafe obfuscated entry name in line: " + abbreviate(line));
        }
        String[] segments = left.split("/", -1);
        String packageName = null;
        String typeName = null;
        String originalName;
        if (segments.length == 3) {
            packageName = segments[0];
            typeName = segments[1];
            originalName = segments[2];
            if (!isSafePackageName(packageName)) {
                throw new IllegalArgumentException("Invalid package in ENTRY line: " + abbreviate(line));
            }
            if (!isSafeTypeName(typeName)) {
                throw new IllegalArgumentException("Invalid type in ENTRY line: " + abbreviate(line));
            }
        } else if (segments.length == 2) {
            typeName = segments[0];
            originalName = segments[1];
            if (!isSafeTypeName(typeName)) {
                throw new IllegalArgumentException("Invalid type in ENTRY line: " + abbreviate(line));
            }
        } else {
            throw new IllegalArgumentException(
                    "ENTRY must be type/name or package/type/name in line: " + abbreviate(line));
        }
        if (!isSafeEntryName(originalName)) {
            throw new IllegalArgumentException("Unsafe original entry name in line: " + abbreviate(line));
        }

        EntryMapping entryMapping = new EntryMapping(resId, packageName, typeName, originalName, obfuscatedName);
        EntryMapping existing = pm.entriesById.get(resId);
        if (existing != null) {
            if (existing.sameRecord(entryMapping)) return;
            throw new IllegalArgumentException("Conflicting ENTRY records for resource id 0x"
                    + Integer.toHexString(resId));
        }
        pm.entriesById.put(resId, entryMapping);
        pm.entryIdToOriginalName.put(resId, originalName);
    }

    private static final class LocatedEntry {
        @NonNull final Entry entry;
        @Nullable final String packageName;
        @Nullable final String typeName;

        LocatedEntry(@NonNull Entry entry, @Nullable String packageName, @Nullable String typeName) {
            this.entry = entry;
            this.packageName = packageName;
            this.typeName = typeName;
        }
    }

    private static void validateMappingAgainstModule(@NonNull ApkModule module, @NonNull TableBlock table,
                                                     @NonNull ParsedMapping parsed) {
        Map<Integer, List<LocatedEntry>> entriesById = new HashMap<>();
        Set<String> modulePackages = new HashSet<>();
        Set<String> currentPathValues = new HashSet<>();
        for (PackageBlock pkg : table.listPackages()) {
            String pkgName = pkg.getName();
            if (pkgName != null && !pkgName.isEmpty()) modulePackages.add(pkgName);
            for (SpecTypePair spec : pkg.listSpecTypePairs()) {
                String typeName = spec.getTypeName();
                Iterator<TypeBlock> blocks = spec.getTypeBlocks();
                while (blocks.hasNext()) {
                    TypeBlock tb = blocks.next();
                    for (Entry e : tb.listEntries(true)) {
                        if (e == null || e.isNull()) continue;
                        entriesById.computeIfAbsent(e.getResourceId(), k -> new ArrayList<>())
                                .add(new LocatedEntry(e, pkgName, typeName));
                        if (e.getResValue() != null && e.getResValue().getValueType() == ValueType.STRING) {
                            String value = e.getValueAsString();
                            if (value != null) currentPathValues.add(value);
                        }
                    }
                }
            }
        }

        for (String provenancePackage : parsed.provenancePackageNames) {
            if (!modulePackages.contains(provenancePackage)) {
                throw new IllegalArgumentException("Mapping was exported for package "
                        + provenancePackage + " but this APK declares "
                        + (modulePackages.isEmpty() ? "no package" : modulePackages)
                        + "; refusing to restore");
            }
        }

        for (EntryMapping em : parsed.entriesById.values()) {
            List<LocatedEntry> located = entriesById.get(em.resourceId);
            String idText = "resource id 0x" + Integer.toHexString(em.resourceId);
            if (located == null || located.isEmpty()) {
                throw new IllegalArgumentException("Mapping entry for " + idText
                        + " is not present in this APK; the mapping does not apply to it");
            }
            for (LocatedEntry loc : located) {
                if (em.typeName != null && !em.typeName.equals(loc.typeName)) {
                    throw new IllegalArgumentException("Mapping entry for " + idText + " is type "
                            + em.typeName + " but this APK has type " + loc.typeName
                            + " for that id; refusing to restore");
                }
                if (em.packageName != null && !em.packageName.equals(loc.packageName)) {
                    throw new IllegalArgumentException("Mapping entry for " + idText + " is in package "
                            + em.packageName + " but this APK has package " + loc.packageName
                            + " for that id; refusing to restore");
                }
                if (em.obfuscatedName != null) {
                    ResourceEntry resEntry = loc.entry.getResourceEntry();
                    String currentName = resEntry != null ? resEntry.getName() : null;
                    if (!em.obfuscatedName.equals(currentName)) {
                        throw new IllegalArgumentException("Mapping entry for " + idText
                                + " expects current (obfuscated) name '" + em.obfuscatedName
                                + "' but this APK has '" + currentName
                                + "'; the mapping does not apply to this APK");
                    }
                }
            }
        }

        Set<String> zipNames = new HashSet<>();
        Iterator<InputSource> zipIt = module.getZipEntryMap().iterator();
        while (zipIt.hasNext()) {
            InputSource src = zipIt.next();
            if (src != null && src.getName() != null) zipNames.add(src.getName());
        }
        for (Map.Entry<String, String> path : parsed.pathReverseMap.entrySet()) {
            String obfuscatedPath = path.getKey();
            String originalPath = path.getValue();
            if (!zipNames.contains(obfuscatedPath) && !currentPathValues.contains(obfuscatedPath)) {
                throw new IllegalArgumentException("Mapping path '" + obfuscatedPath
                        + "' is not present in this APK; the mapping does not apply to it");
            }
            if (zipNames.contains(originalPath) && !parsed.pathReverseMap.containsKey(originalPath)) {
                throw new IllegalArgumentException("Restoring '" + obfuscatedPath + "' would overwrite "
                        + "existing unrelated entry '" + originalPath + "'; refusing to restore");
            }
        }
    }

    private static int renameModuleEntries(@NonNull ApkModule module, @NonNull Map<String, String> renameMap) {
        if (renameMap.isEmpty()) return 0;
        List<InputSource> sources = new ArrayList<>();
        Iterator<InputSource> it = module.getZipEntryMap().iterator();
        while (it.hasNext()) {
            sources.add(it.next());
        }
        // Plan and validate the whole rename before mutating the zip entry map, so a
        // collision or unsafe target cannot leave a half-renamed archive behind.
        Map<String, String> plan = new LinkedHashMap<>();
        Set<String> existingNames = new HashSet<>();
        for (InputSource src : sources) {
            if (src == null || src.getName() == null) continue;
            existingNames.add(src.getName());
            String newName = renameMap.get(src.getName());
            if (newName != null && !newName.equals(src.getName())) {
                plan.put(src.getName(), newName);
            }
        }
        Set<String> targets = new HashSet<>();
        for (Map.Entry<String, String> rename : plan.entrySet()) {
            String newName = rename.getValue();
            if (!isSafeZipPath(newName)) {
                throw new IllegalArgumentException("Unsafe zip entry name in rename: " + newName);
            }
            if (!targets.add(newName)) {
                throw new IllegalArgumentException("Multiple entries would be renamed to: " + newName);
            }
            if (existingNames.contains(newName) && !plan.containsKey(newName)) {
                throw new IllegalArgumentException("Rename target already exists in APK: " + newName);
            }
        }
        Map<String, InputSource> moving = new LinkedHashMap<>();
        for (InputSource src : sources) {
            if (src != null && plan.containsKey(src.getName())) {
                moving.put(src.getName(), src);
            }
        }
        for (String oldName : moving.keySet()) {
            module.getZipEntryMap().remove(oldName);
        }
        for (Map.Entry<String, InputSource> rename : moving.entrySet()) {
            module.getZipEntryMap().add(new com.reandroid.archive.RenamedInputSource<>(
                    plan.get(rename.getKey()), rename.getValue()));
        }
        return moving.size();
    }

    static boolean isSafeZipPath(@Nullable String path) {
        if (path == null || path.isEmpty() || path.length() > MAX_ZIP_PATH_LENGTH) return false;
        if (path.charAt(0) == '/' || path.charAt(0) == '\\') return false;
        if (path.endsWith("/")) return false;
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (c == '\\' || c == ':' || c < 0x20 || c == 0x7f) return false;
        }
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) return false;
        }
        return true;
    }

    static boolean isSafeEntryName(@Nullable String name) {
        if (name == null || name.isEmpty() || name.length() > 255) return false;
        char first = name.charAt(0);
        if (!Character.isLetter(first) && first != '_') return false;
        for (int i = 1; i < name.length(); i++) {
            char c = name.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '_' && c != '.' && c != '-') return false;
        }
        return !".".equals(name) && !"..".equals(name);
    }

    private static boolean isSafeEntryNamePrefix(@NonNull String prefix) {
        char first = prefix.charAt(0);
        if (first < 'a' || first > 'z') return false;
        for (int i = 1; i < prefix.length(); i++) {
            char c = prefix.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_')) return false;
        }
        return true;
    }

    private static boolean isSafePrefixSegment(@NonNull String segment) {
        char first = segment.charAt(0);
        if (!isAsciiLetterOrDigit(first)) return false;
        for (int i = 1; i < segment.length(); i++) {
            char c = segment.charAt(i);
            if (!isAsciiLetterOrDigit(c) && c != '_' && c != '.' && c != '-') return false;
        }
        return true;
    }

    private static boolean isAsciiLetterOrDigit(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }

    static boolean isSafeTypeName(@Nullable String typeName) {
        if (typeName == null || typeName.isEmpty() || typeName.length() > 255) return false;
        if (!Character.isLetter(typeName.charAt(0))) return false;
        for (int i = 1; i < typeName.length(); i++) {
            char c = typeName.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '_') return false;
        }
        return true;
    }

    @Nullable
    static String safePackageName(@Nullable String packageName) {
        return isSafePackageName(packageName) ? packageName : null;
    }

    static boolean isSafePackageName(@Nullable String packageName) {
        if (packageName == null || packageName.isEmpty() || packageName.length() > 255) return false;
        for (String segment : packageName.split("\\.", -1)) {
            if (segment.isEmpty()) return false;
            char first = segment.charAt(0);
            if (!Character.isLetter(first) && first != '_') return false;
            for (int i = 1; i < segment.length(); i++) {
                char c = segment.charAt(i);
                if (!Character.isLetterOrDigit(c) && c != '_') return false;
            }
        }
        return true;
    }

    @NonNull
    private static String abbreviate(@NonNull String text) {
        return text.length() <= 80 ? text : text.substring(0, 80) + "...";
    }

    @NonNull
    private static String extractExtension(@NonNull String path) {
        int slash = path.lastIndexOf('/');
        int dot = path.lastIndexOf('.');
        return (dot > slash) ? path.substring(dot) : "";
    }
}
