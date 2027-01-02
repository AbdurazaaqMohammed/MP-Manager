package io.github.abdu.re.apk;

// Extracted from ResGuardObfuscator: strict parse of mapping.txt v2/v1 records.

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.HashMap;
import java.util.Map;

final class ResGuardMappingOps {

    /**
     * Parses a mapping strictly. Malformed lines, unsafe zip paths, unsafe resource
     * names and conflicting duplicate records all throw {@link IllegalArgumentException}
     * instead of being silently dropped (which would make a restore quietly incomplete).
     * A {@code null}/empty text parses to an empty mapping; {@link ResGuardObfuscator#deobfuscate} rejects
     * empty mappings. Legacy v1 lines ({@code ENTRY 0x.. type/name -> new}) are accepted
     * with {@code packageName == null}.
     */
    @NonNull
    static ResGuardObfuscator.ParsedMapping parseMapping(@Nullable String mappingText) {
        ResGuardObfuscator.ParsedMapping pm = new ResGuardObfuscator.ParsedMapping();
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
        for (ResGuardObfuscator.EntryMapping em : pm.entriesById.values()) {
            if (em.packageName != null && !pm.provenancePackageNames.isEmpty()
                    && !pm.provenancePackageNames.contains(em.packageName)) {
                throw new IllegalArgumentException("ENTRY package " + em.packageName
                        + " conflicts with mapping header package provenance "
                        + pm.provenancePackageNames);
            }
        }
        return pm;
    }

    private static void parseHeaderLine(@NonNull ResGuardObfuscator.ParsedMapping pm, @NonNull String line) {
        if (line.startsWith("# format:")) {
            String value = line.substring("# format:".length()).trim();
            if (value.isEmpty() || value.indexOf(' ') >= 0 || value.indexOf('\t') >= 0) {
                throw new IllegalArgumentException("Malformed mapping format header: " + abbreviate(line));
            }
            pm.format = value;
        } else if (line.startsWith("# package:")) {
            String value = line.substring("# package:".length()).trim();
            if (!ResGuardObfuscator.isSafePackageName(value)) {
                throw new IllegalArgumentException("Invalid package in mapping header: " + abbreviate(line));
            }
            pm.provenancePackageNames.add(value);
        }
        // Any other comment line is informational and ignored.
    }

    private static void parsePathLine(@NonNull ResGuardObfuscator.ParsedMapping pm,
                                      @NonNull Map<String, String> pathOrigToObfuscated,
                                      @NonNull String line) {
        String[] parts = line.substring("PATH ".length()).split(" -> ", 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("Malformed PATH line: " + abbreviate(line));
        }
        String origPath = parts[0].trim();
        String obfuscatedPath = parts[1].trim();
        if (!ResGuardObfuscator.isSafeZipPath(origPath) || !origPath.startsWith("res/")) {
            throw new IllegalArgumentException("Unsafe or non-res/ original path in mapping: " + origPath);
        }
        if (!ResGuardObfuscator.isSafeZipPath(obfuscatedPath)) {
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

    private static void parseEntryLine(@NonNull ResGuardObfuscator.ParsedMapping pm, @NonNull String line) {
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
        if (!ResGuardObfuscator.isSafeEntryName(obfuscatedName)) {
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
            if (!ResGuardObfuscator.isSafePackageName(packageName)) {
                throw new IllegalArgumentException("Invalid package in ENTRY line: " + abbreviate(line));
            }
            if (!ResGuardObfuscator.isSafeTypeName(typeName)) {
                throw new IllegalArgumentException("Invalid type in ENTRY line: " + abbreviate(line));
            }
        } else if (segments.length == 2) {
            typeName = segments[0];
            originalName = segments[1];
            if (!ResGuardObfuscator.isSafeTypeName(typeName)) {
                throw new IllegalArgumentException("Invalid type in ENTRY line: " + abbreviate(line));
            }
        } else {
            throw new IllegalArgumentException(
                    "ENTRY must be type/name or package/type/name in line: " + abbreviate(line));
        }
        if (!ResGuardObfuscator.isSafeEntryName(originalName)) {
            throw new IllegalArgumentException("Unsafe original entry name in line: " + abbreviate(line));
        }

        ResGuardObfuscator.EntryMapping entryMapping = new ResGuardObfuscator.EntryMapping(resId, packageName, typeName, originalName, obfuscatedName);
        ResGuardObfuscator.EntryMapping existing = pm.entriesById.get(resId);
        if (existing != null) {
            if (existing.sameRecord(entryMapping)) return;
            throw new IllegalArgumentException("Conflicting ENTRY records for resource id 0x"
                    + Integer.toHexString(resId));
        }
        pm.entriesById.put(resId, entryMapping);
        pm.entryIdToOriginalName.put(resId, originalName);
    }

    @NonNull
    private static String abbreviate(@NonNull String text) {
        return text.length() <= 80 ? text : text.substring(0, 80) + "...";
    }
}