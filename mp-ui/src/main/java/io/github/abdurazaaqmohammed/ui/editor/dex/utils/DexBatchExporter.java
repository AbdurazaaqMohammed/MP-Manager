package io.github.abdurazaaqmohammed.ui.editor.dex.utils;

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

import io.github.abdurazaaqmohammed.re.api.DexDecompiler;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexTreePort;
import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;

public final class DexBatchExporter {
    public static final int FORMAT_SMALI = 0;
    public static final int FORMAT_DEX = 1;
    public static final int FORMAT_JAR = 2;

    public interface ProgressCallback {
        void onProgress(int done, int total);
    }

    private DexBatchExporter() {
    }

    public static List<String> resolveTypes(DexTreePort tree, List<TreeNode> nodes) {
        Set<String> types = new LinkedHashSet<>();
        if (tree == null || tree.getClassMap() == null || nodes == null) return new ArrayList<>(types);
        for (TreeNode node : nodes) {
            if (node == null) continue;
            String full = node.getFullName();
            if (full == null) continue;
            if (node.isDirectory()) {
                String prefix = full.endsWith("/") ? full : full + "/";
                for (String key : tree.getClassMap().keySet()) {
                    if (key != null && key.startsWith(prefix)) types.add(key);
                }
            } else {
                types.add(full);
            }
        }
        return new ArrayList<>(types);
    }

    public static Map<String, ClassDef> resolveDefs(DexTreePort tree, List<String> types, int dexVersion) throws Exception {
        return resolveDefs(tree, types, dexVersion, null, null);
    }

    public static Map<String, ClassDef> resolveDefs(DexTreePort tree, List<String> types, int dexVersion,
                                                    TransferControl control, ProgressCallback progress) throws Exception {
        Map<String, ClassDef> out = new LinkedHashMap<>();
        Map<String, String> pending = tree.getPendingSmaliMap();
        int total = types.size();
        int done = 0;
        for (String type : types) {
            if (control != null) control.checkpoint();
            String smali = pending != null ? pending.get(type) : null;
            ClassDef def;
            if (smali != null) {
                try {
                    def = Smali.assemble(smali, SharedSmaliUtils.ASSEMBLE_OPTIONS, dexVersion);
                } catch (Exception e) {
                    throw new Exception(type + ": " + e.getMessage(), e);
                }
            } else {
                def = tree.getClassMap().get(type);
                if (def == null) throw new Exception("Class not found: " + type);
            }
            out.put(type, def);
            done++;
            if (progress != null) progress.onProgress(done, total);
        }
        return out;
    }

    public static int exportSmali(DexTreePort tree, Map<String, ClassDef> defs, File destDir) throws Exception {
        return exportSmali(tree, defs, destDir, null, null);
    }

    public static int exportSmali(DexTreePort tree, Map<String, ClassDef> defs, File destDir,
                                  TransferControl control, ProgressCallback progress) throws Exception {
        Map<String, String> pending = tree.getPendingSmaliMap();
        int total = defs.size();
        int n = 0;
        for (Map.Entry<String, ClassDef> e : defs.entrySet()) {
            if (control != null) control.checkpoint();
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
            if (progress != null) progress.onProgress(n, total);
        }
        return n;
    }

    public static File exportDex(Map<String, ClassDef> defs, int dexVersion, File destDir, String baseName) throws Exception {
        return exportDex(defs, dexVersion, destDir, baseName, null, null);
    }

    public static File exportDex(Map<String, ClassDef> defs, int dexVersion, File destDir, String baseName,
                                 TransferControl control, ProgressCallback progress) throws Exception {
        DexBuilder builder = new DexBuilder(Opcodes.forDexVersion(dexVersion));
        builder.setIgnoreMethodAndFieldError(true);
        int total = defs.size();
        int done = 0;
        for (ClassDef def : defs.values()) {
            if (control != null) control.checkpoint();
            builder.internClassDef(def);
            done++;
            if (progress != null) progress.onProgress(done, total);
        }
        if (control != null) control.checkpoint();
        MemoryDataStore store = new MemoryDataStore(Math.max(1 << 16, defs.size() * 1024));
        builder.writeTo(store);
        if (control != null) control.checkpoint();
        File out = unusedFile(destDir, baseName + ".dex");
        boolean ok = false;
        try {
            try (OutputStream os = new FileOutputStream(out)) {
                os.write(store.getBuffer(), 0, store.getSize());
            }
            ok = true;
            return out;
        } finally {
            if (!ok && out.exists()) {
                //noinspection ResultOfMethodCallIgnored
                out.delete();
            }
        }
    }

    public static File exportJar(Map<String, ClassDef> defs, int dexVersion, File cacheDir, File destDir, String baseName) throws Exception {
        return exportJar(defs, dexVersion, cacheDir, destDir, baseName, null, null);
    }

    public static File exportJar(Map<String, ClassDef> defs, int dexVersion, File cacheDir, File destDir, String baseName,
                                 TransferControl control, ProgressCallback progress) throws Exception {
        File tmpDex = File.createTempFile("export", ".dex", cacheDir);
        try {
            DexBuilder builder = new DexBuilder(Opcodes.forDexVersion(dexVersion));
            builder.setIgnoreMethodAndFieldError(true);
            for (ClassDef def : defs.values()) {
                if (control != null) control.checkpoint();
                builder.internClassDef(def);
            }
            if (control != null) control.checkpoint();
            builder.writeTo(new FileDataStore(tmpDex));
            if (control != null) control.checkpoint();
            File out = unusedFile(destDir, baseName + "-sources.jar");
            Set<String> seenEntries = new HashSet<>();
            DexDecompiler.BatchResult result;
            boolean ok = false;
            try {
                try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(out))) {
                    ZipEntry man = new ZipEntry("META-INF/MANIFEST.MF");
                    zos.putNextEntry(man);
                    zos.write("Manifest-Version: 1.0\nCreated-By: MP Manager\n".getBytes(StandardCharsets.UTF_8));
                    zos.closeEntry();
                    result = ReGatewayHolder.gateway().dexDecompiler().decompileAll(Collections.singletonList(tmpDex), (entryName, code, completed, total) -> {
                        if (seenEntries.add(entryName)) {
                            ZipEntry ze = new ZipEntry(entryName);
                            zos.putNextEntry(ze);
                            zos.write(code.getBytes(StandardCharsets.UTF_8));
                            zos.closeEntry();
                        }
                        if (progress != null) progress.onProgress(completed, total);
                    }, () -> control != null && control.isCancelled(), control != null ? control::checkpoint : null);
                }
                if (result.cancelled || (control != null && control.isCancelled())) {
                    throw new TransferCancelledException("JAR export cancelled");
                }
                if (result.totalClasses == 0 || result.exportedCount == 0) {
                    throw new IllegalStateException("No classes decompiled into JAR (failed: " + result.failedCount + ")");
                }
                ok = true;
                return out;
            } finally {
                if (!ok && out.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    out.delete();
                }
            }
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
