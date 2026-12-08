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
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * AndResGuard-style offline {@code resources.arsc} and {@code res/} path obfuscator and
 * reverse de-obfuscator with custom naming prefixes and reversible {@code mapping.txt} export.
 */
public final class ResGuardObfuscator {

    private static final String ALPHABET = "abcdefghijklmnopqrstuvwxyz";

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

    public static final class ParsedMapping {
        @NonNull public final Map<String, String> pathReverseMap = new LinkedHashMap<>();
        @NonNull public final Map<Integer, String> entryIdToOriginalName = new LinkedHashMap<>();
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

    @NonNull
    public static ObfuscationReport obfuscate(@NonNull ApkModule module, @Nullable Options opts) {
        Options options = opts != null ? opts : new Options();
        TableBlock table = module.getTableBlock();
        if (table == null) {
            return new ObfuscationReport(0, 0, "");
        }

        String root = normalizePrefix(options.resRootPrefix, "r");
        Map<String, String> oldToNewPath = new LinkedHashMap<>();
        StringBuilder mapping = new StringBuilder();
        mapping.append("# MP Manager AndResGuard-style Resource Mapping\n");

        int renamedEntries = 0;
        int typeIndex = 0;

        for (PackageBlock pkg : table.listPackages()) {
            for (SpecTypePair spec : pkg.listSpecTypePairs()) {
                String typeName = spec.getTypeName();
                if (typeName == null || typeName.isEmpty()) continue;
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
                        if (origName == null || options.keepEntryNames.contains(origName)) continue;

                        int resId = e.getResourceId();
                        String shortEntryName = shortNamesById.get(resId);
                        if (shortEntryName == null) {
                            // Every configuration of one resource shares the same
                            // short name; only the qualifier directory changes.
                            shortEntryName = options.customEntryPrefix + encodeShortName(entryCounter++);
                            shortNamesById.put(resId, shortEntryName);
                            resEntry.setName(shortEntryName);
                            renamedEntries++;
                            mapping.append("ENTRY 0x")
                                    .append(Integer.toHexString(resId))
                                    .append(' ')
                                    .append(typeName).append('/').append(origName)
                                    .append(" -> ")
                                    .append(shortEntryName)
                                    .append('\n');
                        }

                        if (e.getResValue() != null && e.getResValue().getValueType() == ValueType.STRING) {
                            String oldPath = e.getValueAsString();
                            if (oldPath != null && oldPath.startsWith("res/")) {
                                String ext = extractExtension(oldPath);
                                String newPath = oldToNewPath.get(oldPath);
                                if (newPath == null) {
                                    newPath = root + "/" + typeDir + "/" + shortEntryName + ext;
                                    oldToNewPath.put(oldPath, newPath);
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

    public static int deobfuscate(@NonNull ApkModule module, @NonNull String mappingText) {
        ParsedMapping parsed = parseMapping(mappingText);
        TableBlock table = module.getTableBlock();
        if (table == null) return 0;

        int restored = 0;
        for (PackageBlock pkg : table.listPackages()) {
            for (SpecTypePair spec : pkg.listSpecTypePairs()) {
                Iterator<TypeBlock> blocks = spec.getTypeBlocks();
                while (blocks.hasNext()) {
                    TypeBlock tb = blocks.next();
                    for (Entry e : tb.listEntries(true)) {
                        if (e == null || e.isNull()) continue;
                        int resId = e.getResourceId();
                        String origName = parsed.entryIdToOriginalName.get(resId);
                        if (origName != null && e.getResourceEntry() != null) {
                            e.getResourceEntry().setName(origName);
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

    @NonNull
    public static ParsedMapping parseMapping(@Nullable String mappingText) {
        ParsedMapping pm = new ParsedMapping();
        if (mappingText == null || mappingText.isEmpty()) return pm;
        for (String raw : mappingText.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("PATH ")) {
                String rest = line.substring(5);
                String[] parts = rest.split(" -> ", 2);
                if (parts.length == 2) {
                    pm.pathReverseMap.put(parts[1].trim(), parts[0].trim());
                }
            } else if (line.startsWith("ENTRY 0x")) {
                String[] tokens = line.substring(8).split(" ", 2);
                if (tokens.length == 2) {
                    try {
                        int resId = (int) Long.parseLong(tokens[0].trim(), 16);
                        String[] mapParts = tokens[1].split(" -> ", 2);
                        if (mapParts.length == 2) {
                            String typeAndOrig = mapParts[0].trim();
                            int slash = typeAndOrig.indexOf('/');
                            String origName = slash >= 0 ? typeAndOrig.substring(slash + 1) : typeAndOrig;
                            pm.entryIdToOriginalName.put(resId, origName);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return pm;
    }

    private static int renameModuleEntries(@NonNull ApkModule module, @NonNull Map<String, String> renameMap) {
        if (renameMap.isEmpty()) return 0;
        List<InputSource> sources = new ArrayList<>();
        Iterator<InputSource> it = module.getZipEntryMap().iterator();
        while (it.hasNext()) {
            sources.add(it.next());
        }
        int count = 0;
        for (InputSource src : sources) {
            if (src == null) continue;
            String newName = renameMap.get(src.getName());
            if (newName != null && !newName.equals(src.getName())) {
                module.getZipEntryMap().remove(src.getName());
                module.getZipEntryMap().add(new com.reandroid.archive.RenamedInputSource<>(newName, src));
                count++;
            }
        }
        return count;
    }

    @NonNull
    private static String normalizePrefix(@Nullable String prefix, @NonNull String fallback) {
        if (prefix == null) return fallback;
        String clean = prefix.trim().replace('\\', '/');
        while (clean.startsWith("/")) clean = clean.substring(1);
        while (clean.endsWith("/")) clean = clean.substring(0, clean.length() - 1);
        return clean.isEmpty() ? fallback : clean;
    }

    @NonNull
    private static String extractExtension(@NonNull String path) {
        int slash = path.lastIndexOf('/');
        int dot = path.lastIndexOf('.');
        return (dot > slash) ? path.substring(dot) : "";
    }
}
