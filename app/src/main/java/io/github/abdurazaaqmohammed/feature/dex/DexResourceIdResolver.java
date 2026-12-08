package io.github.abdurazaaqmohammed.feature.dex;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.container.SpecTypePair;
import com.reandroid.arsc.value.Entry;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Resolves Android {@code 0x7f......} resource IDs inside Smali/DEX source into
 * human-readable {@code @type/name} annotations using {@code resources.arsc}.
 */
public final class DexResourceIdResolver {

    private static final Pattern HEX_RES_ID_PATTERN =
            Pattern.compile("\\b0x(7[0-9a-fA-F]{7})\\b");

    private DexResourceIdResolver() {
    }

    @NonNull
    public static Map<Integer, String> loadResourceMapFromFile(@Nullable File apkOrArsc) throws IOException {
        if (apkOrArsc == null || !apkOrArsc.isFile()) {
            return new LinkedHashMap<>();
        }
        String lower = apkOrArsc.getName().toLowerCase(Locale.ROOT);
        if (lower.endsWith(".arsc")) {
            try (InputStream is = new FileInputStream(apkOrArsc)) {
                return loadResourceMap(TableBlock.load(is));
            }
        }
        try (ZipFile zf = new ZipFile(apkOrArsc)) {
            ZipEntry entry = zf.getEntry("resources.arsc");
            if (entry == null) {
                return new LinkedHashMap<>();
            }
            try (InputStream is = zf.getInputStream(entry)) {
                return loadResourceMap(TableBlock.load(is));
            }
        }
    }

    @NonNull
    public static Map<Integer, String> loadResourceMap(@Nullable TableBlock table) {
        Map<Integer, String> map = new LinkedHashMap<>();
        if (table == null) return map;
        for (PackageBlock pkg : table.listPackages()) {
            for (SpecTypePair spec : pkg.listSpecTypePairs()) {
                String typeName = spec.getTypeName();
                if (typeName == null || typeName.isEmpty()) continue;
                Iterator<TypeBlock> blocks = spec.getTypeBlocks();
                while (blocks.hasNext()) {
                    TypeBlock tb = blocks.next();
                    for (Entry e : tb.listEntries(true)) {
                        if (e == null || e.isNull()) continue;
                        try {
                            int id = e.getResourceId();
                            String name = e.getResourceEntry().getName();
                            if (name != null && !name.isEmpty()) {
                                map.putIfAbsent(id, "@" + typeName + "/" + name);
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        }
        return map;
    }

    @NonNull
    public static Set<Integer> extractUniqueResourceIds(@Nullable String smaliText) {
        Set<Integer> ids = new LinkedHashSet<>();
        if (smaliText == null || smaliText.isEmpty()) return ids;
        Matcher m = HEX_RES_ID_PATTERN.matcher(smaliText);
        while (m.find()) {
            try {
                long parsed = Long.parseLong(m.group(1), 16);
                ids.add((int) parsed);
            } catch (NumberFormatException ignored) {
            }
        }
        return ids;
    }

    /**
     * Annotates lines containing {@code 0x7f......} constants with inline Smali comments
     * {@code # @type/name} (idempotent when an annotation comment is already present).
     */
    @NonNull
    public static String annotateSmaliResourceIds(@Nullable String smaliText,
                                                  @Nullable Map<Integer, String> resourceMap) {
        if (smaliText == null || smaliText.isEmpty() || resourceMap == null || resourceMap.isEmpty()) {
            return smaliText == null ? "" : smaliText;
        }
        String[] lines = smaliText.split("\n", -1);
        StringBuilder out = new StringBuilder(smaliText.length() + 256);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (i > 0) out.append('\n');
            if (line.contains("# @")) {
                out.append(line);
                continue;
            }
            Matcher m = HEX_RES_ID_PATTERN.matcher(line);
            String resolved = null;
            while (m.find()) {
                try {
                    int id = (int) Long.parseLong(m.group(1), 16);
                    String name = resourceMap.get(id);
                    if (name != null) {
                        resolved = name;
                        break;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            if (resolved != null) {
                out.append(line).append(" # ").append(resolved);
            } else {
                out.append(line);
            }
        }
        return out.toString();
    }

    @Nullable
    public static File findCandidateArscOrApk(@Nullable List<String> dexPaths,
                                              @Nullable String explicitApkPath) {
        if (explicitApkPath != null && !explicitApkPath.isEmpty()) {
            File f = new File(explicitApkPath);
            if (f.isFile()) return f;
        }
        if (dexPaths != null) {
            for (String p : dexPaths) {
                if (p == null) continue;
                File parent = new File(p).getParentFile();
                if (parent != null) {
                    File siblingArsc = new File(parent, "resources.arsc");
                    if (siblingArsc.isFile()) return siblingArsc;
                }
            }
        }
        return null;
    }
}
