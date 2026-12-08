package modder.hub.dexeditor.utils;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.writer.builder.DexBuilder;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.smali2.Smali;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.feature.dex.JadxDecompileHelper;
import modder.hub.dexeditor.model.TreeNode;
import modder.hub.dexeditor.smali.SharedSmaliUtils;

public final class DexBatchExporter {
    public static final int FORMAT_SMALI = 0;
    public static final int FORMAT_DEX = 1;
    public static final int FORMAT_JAR = 2;

    private DexBatchExporter() {
    }

    public static List<String> resolveTypes(ClassTree tree, List<TreeNode> nodes) {
        Set<String> types = new LinkedHashSet<>();
        if (tree == null || tree.classMap == null || nodes == null) return new ArrayList<>(types);
        for (TreeNode node : nodes) {
            if (node == null) continue;
            String full = node.getFullName();
            if (full == null) continue;
            if (node.isDirectory()) {
                String prefix = full.endsWith("/") ? full : full + "/";
                for (String key : tree.classMap.keySet()) {
                    if (key != null && key.startsWith(prefix)) types.add(key);
                }
            } else {
                types.add(full);
            }
        }
        return new ArrayList<>(types);
    }

    public static Map<String, ClassDef> resolveDefs(ClassTree tree, List<String> types, int dexVersion) throws Exception {
        Map<String, ClassDef> out = new LinkedHashMap<>();
        Map<String, String> pending = tree.getPendingSmaliMap();
        for (String type : types) {
            String smali = pending != null ? pending.get(type) : null;
            ClassDef def;
            if (smali != null) {
                try {
                    def = Smali.assemble(smali, SharedSmaliUtils.ASSEMBLE_OPTIONS, dexVersion);
                } catch (Exception e) {
                    throw new Exception(type + ": " + e.getMessage(), e);
                }
            } else {
                def = tree.classMap.get(type);
                if (def == null) throw new Exception("Class not found: " + type);
            }
            out.put(type, def);
        }
        return out;
    }

    public static int exportSmali(ClassTree tree, Map<String, ClassDef> defs, File destDir) throws Exception {
        Map<String, String> pending = tree.getPendingSmaliMap();
        int n = 0;
        for (Map.Entry<String, ClassDef> e : defs.entrySet()) {
            String smali = pending != null ? pending.get(e.getKey()) : null;
            if (smali == null) smali = tree.getPureSmaliCached(e.getValue(), e.getKey());
            if (smali == null) throw new Exception("No smali for: " + e.getKey());
            File out = new File(destDir, e.getKey() + ".smali");
            File parent = out.getParentFile();
            if (parent != null) parent.mkdirs();
            try (OutputStream os = new FileOutputStream(out)) {
                os.write(smali.getBytes(StandardCharsets.UTF_8));
            }
            n++;
        }
        return n;
    }

    public static File exportDex(Map<String, ClassDef> defs, int dexVersion, File destDir, String baseName) throws Exception {
        DexBuilder builder = new DexBuilder(Opcodes.forDexVersion(dexVersion));
        builder.setIgnoreMethodAndFieldError(true);
        for (ClassDef def : defs.values()) builder.internClassDef(def);
        MemoryDataStore store = new MemoryDataStore(Math.max(1 << 16, defs.size() * 1024));
        builder.writeTo(store);
        File out = unusedFile(destDir, baseName + ".dex");
        try (OutputStream os = new FileOutputStream(out)) {
            os.write(store.getBuffer(), 0, store.getSize());
        }
        return out;
    }

    public static File exportJar(Map<String, ClassDef> defs, int dexVersion, File cacheDir, File destDir, String baseName) throws Exception {
        File tmpDex = File.createTempFile("export", ".dex", cacheDir);
        try {
            DexBuilder builder = new DexBuilder(Opcodes.forDexVersion(dexVersion));
            builder.setIgnoreMethodAndFieldError(true);
            for (ClassDef def : defs.values()) builder.internClassDef(def);
            builder.writeTo(new FileDataStore(tmpDex));
            File out = unusedFile(destDir, baseName + "-sources.jar");
            Set<String> seenEntries = new HashSet<>();
            JadxDecompileHelper.BatchResult result;
            try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out))) {
                ZipEntry man = new ZipEntry("META-INF/MANIFEST.MF");
                zos.putNextEntry(man);
                zos.write("Manifest-Version: 1.0\nCreated-By: MP Manager\n".getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
                result = JadxDecompileHelper.decompileAllTo(Collections.singletonList(tmpDex), (entryName, code, completed, total) -> {
                    if (seenEntries.add(entryName)) {
                        ZipEntry ze = new ZipEntry(entryName);
                        zos.putNextEntry(ze);
                        zos.write(code.getBytes(StandardCharsets.UTF_8));
                        zos.closeEntry();
                    }
                }, null);
            }
            if (result.totalClasses == 0 || result.exportedCount == 0) {
                //noinspection ResultOfMethodCallIgnored
                out.delete();
                throw new IllegalStateException("No classes decompiled into JAR (failed: " + result.failedCount + ")");
            }
            return out;
        } finally {
            try {
                tmpDex.delete();
            } catch (Exception ignored) {
            }
        }
    }

    private static File unusedFile(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return f;
        String base = name;
        String ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            base = name.substring(0, dot);
            ext = name.substring(dot);
        }
        int i = 1;
        do {
            f = new File(dir, base + " (" + i + ")" + ext);
            i++;
        } while (f.exists());
        return f;
    }
}
