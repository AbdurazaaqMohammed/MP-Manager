package io.github.abdurazaaqmohammed.feature.boot;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import io.github.abdurazaaqmohammed.util.hash.HashUtil;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;


/**
 * Android boot-family image engine backed by bundled {@code libmagiskboot.so}.
 * Supports boot, init_boot, recovery, vendor_boot (v3/v4), ChromeOS, and DHTB images.
 */
public class BootImageEngine {

    public interface EngineCallback {
        void onProgress(String status, int percent);
        void onLog(String log);
    }

    public static Map<String, String> snapshot(File workspace, File ramdisk) throws Exception {
        Map<String, String> result = new HashMap<>();
        if (ramdisk != null && java.nio.file.Files.exists(ramdisk.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            for (var entry : MagiskCpioSync.scanDirectory(ramdisk).entrySet()) {
                var node = entry.getValue();
                result.put("ramdisk/" + entry.getKey(), node.kind + ":" + node.digest + ":" + node.linkTarget);
            }
        }
        for (String name : new String[]{"kernel", "kernel_dtb", "dtb", "second", "extra", "recovery_dtbo", "bootconfig", "header"}) {
            File file = new File(workspace, name);
            if (java.nio.file.Files.isSymbolicLink(file.toPath())) throw new IOException("Invalid boot component: " + name);
            if (file.isFile()) result.put(name, HashUtil.hashFile(file, "SHA-256"));
        }
        return result;
    }

    public static boolean isMagiskBootAvailable(Context context) {
        return MagiskBootRunner.isAvailable(context);
    }

    public static boolean isBootImage(File file) {
        if (file == null || !file.isFile() || file.length() < 512) return false;
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] magic = new byte[8];
            if (fis.read(magic) < 8) return false;
            String m = new String(magic, StandardCharsets.US_ASCII);
            return "ANDROID!".equals(m)
                    || "VNDRBOOT".equals(m)
                    || "CHROMEOS".equals(m)
                    || m.startsWith("DHTB");
        } catch (Exception ignored) {
            return false;
        }
    }

    public static JSONObject unpack(File imageFile, File outputDir, EngineCallback cb) throws Exception {
        return unpack(io.github.abdurazaaqmohammed.util.misc.AppContextHolder.get(), imageFile, outputDir, true, cb);
    }

    public static JSONObject unpack(Context context, File imageFile, File outputDir,
                                    EngineCallback cb) throws Exception {
        return unpack(context, imageFile, outputDir, true, cb);
    }

    public static JSONObject unpack(Context context, File imageFile, File outputDir,
                                    boolean preserveSymlinks, EngineCallback cb) throws Exception {
        return MagiskBootRunner.unpack(context, imageFile, outputDir, preserveSymlinks, cb);
    }

    public static JSONObject repack(File inputDir, File outputImageFile, EngineCallback cb) throws Exception {
        return repack(io.github.abdurazaaqmohammed.util.misc.AppContextHolder.get(), inputDir, outputImageFile, cb);
    }

    public static JSONObject repack(Context context, File inputDir, File outputImageFile,
                                    EngineCallback cb) throws Exception {
        return MagiskBootRunner.repack(context, inputDir, outputImageFile, cb);
    }
}
