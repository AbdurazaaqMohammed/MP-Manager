package io.github.abdurazaaqmohammed.re.impl.apktools.misc;

import android.content.Context;

import io.github.abdurazaaqmohammed.domain.apk.tools.ApkNativeLibTools;
import io.github.abdurazaaqmohammed.re.apk.FastDexPatch;
import io.github.abdurazaaqmohammed.re.apk.NativeLibPatcher;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Bridge to native library inspection and offset patching workflows. */
public final class ApkNativeLibToolsBridge implements ApkNativeLibTools {

    private final Context context;

    public ApkNativeLibToolsBridge() {
        this(null);
    }

    public ApkNativeLibToolsBridge(Context context) {
        this.context = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public boolean hasNativeLibs(File apk) {
        return apk != null && NativeLibPatcher.hasNativeLibs(apk);
    }

    @Override
    public List<String> listNativeLibs(File apk) throws IOException {
        if (apk == null) return List.of();
        List<String> libs = NativeLibPatcher.listNativeLibs(apk);
        return libs == null ? List.of() : List.copyOf(libs);
    }

    @Override
    public Map<String, String> nativeLibArchives(File apk) {
        Map<String, String> map = apk != null ? NativeLibPatcher.nativeLibArchives(apk) : Map.<String, String>of();
        return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(map));
    }

    @Override
    public String detectArch(byte[] soHeader) {
        return NativeLibPatcher.detectArch(soHeader);
    }

    @Override
    public Map<String, List<Long>> parseOffsets(Map<String, String> rawOffsets) throws IOException {
        if (rawOffsets == null || rawOffsets.isEmpty()) return Map.of();
        return NativeLibPatcher.parseOffsets(rawOffsets);
    }

    @Override
    public byte[] patchLibraryBytes(byte[] so, String entryName,
                                   Map<String, List<Long>> offsets) throws IOException {
        if (so == null) throw new IOException("Library bytes are required");
        byte[] copy = so.clone();
        return NativeLibPatcher.patch(copy, entryName != null ? entryName : "lib.so", offsets);
    }

    @Override
    public File patchNativeLibInApk(File inputApk, String entryName,
                                   Map<String, List<Long>> offsets) throws Exception {
        if (inputApk == null || entryName == null || entryName.isEmpty()) {
            throw new IllegalArgumentException("Input APK and library entry are required");
        }
        File workDir = new File(context != null ? context.getCacheDir() : inputApk.getParentFile(),
                "libpatch_" + System.currentTimeMillis());
        if (!workDir.isDirectory() && !workDir.mkdirs()) {
            throw new IOException("Cannot create temp workspace: " + workDir);
        }
        try {
            byte[] so = FastDexPatch.readDexBytes(inputApk, entryName);
            byte[] patched = NativeLibPatcher.patch(so, entryName, offsets);
            File patchedSo = new File(workDir, new File(entryName).getName());
            try (OutputStream os = new FileOutputStream(patchedSo)) {
                os.write(patched);
                os.flush();
            }
            Map<String, File> replacements = new LinkedHashMap<>();
            replacements.put(entryName, patchedSo);
            String base = FilenameUtils.getBaseName(inputApk.getName());
            File out = FileUtils.getUnusedFile(new File(inputApk.getParentFile(), base + "_libpatched.apk"));
            ApkZipAlignUtil.rebuildApk(inputApk, out, replacements, null, null, null);
            return out;
        } finally {
            File[] children = workDir.listFiles();
            if (children != null) {
                for (File child : children) {
                    if (child != null) child.delete();
                }
            }
            workDir.delete();
        }
    }
}
