package io.github.abdurazaaqmohammed.feature.boot;

import android.content.Context;
import android.content.pm.ApplicationInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Executes the bundled statically linked {@code libmagiskboot.so} binary
 * (arm64-v8a / armeabi-v7a / x86 / x86_64) from {@code nativeLibraryDir}.
 *
 * <p>On unpack, each extracted CPIO archive stays beside its unpacked directory
 * so repack applies only added, modified, and deleted entries back into the
 * original CPIO via {@link MagiskCpioSync}.
 */
public final class MagiskBootRunner {

    static final String LIB_NAME = "libmagiskboot.so";
    static final String STATE_FILE_NAME = "magiskboot_state.json";
    static final int EXIT_VALID = 0;
    private static final int EXIT_VENDOR_BOOT = 3;
    private static final int MAX_LOG_LINES = 200;

    private MagiskBootRunner() {
    }

    /** Returns true when {@code libmagiskboot.so} is present and executable. */
    public static boolean isAvailable(Context context) {
        File bin = findBinary(context);
        return bin != null && bin.isFile() && bin.canExecute();
    }

    private static File findBinary(Context context) {
        if (context == null) return null;
        ApplicationInfo info = context.getApplicationInfo();
        if (info == null || info.nativeLibraryDir == null || info.nativeLibraryDir.isEmpty()) {
            return null;
        }
        return new File(info.nativeLibraryDir, LIB_NAME);
    }

    private static File requireBinary(Context context) throws IOException {
        File bin = findBinary(context);
        if (bin == null || !bin.isFile() || !bin.canExecute()) {
            throw new IOException("magiskboot is not bundled for this device ABI "
                    + "(supported: arm64-v8a, armeabi-v7a, x86, x86_64)");
        }
        return bin;
    }

    /** Unpacks a boot-family image into {@code outputDir} using {@code libmagiskboot.so}. */
    static JSONObject unpack(Context context, File imageFile, File outputDir,
                             boolean preserveSymlinks, BootImageEngine.EngineCallback cb) throws Exception {
        if (imageFile == null || !imageFile.isFile()) {
            throw new IOException("Boot image does not exist: " + imageFile);
        }
        File magiskboot = requireBinary(context);
        if (!outputDir.exists() && !outputDir.mkdirs()) {
            throw new IOException("Cannot create output directory: " + outputDir);
        }
        String[] existing = outputDir.list();
        if (existing == null || existing.length != 0) {
            throw new IOException("Expected an empty output directory: " + outputDir);
        }

        report(cb, "Unpacking boot image with magiskboot...", 10);
        ExecResult unpackRes = run(magiskboot, outputDir,
                List.of(magiskboot.getAbsolutePath(), "unpack", "-h", imageFile.getAbsolutePath()),
                cb);
        if (unpackRes.exitCode != EXIT_VALID && unpackRes.exitCode != EXIT_VENDOR_BOOT) {
            throw new IOException("magiskboot unpack failed (exit " + unpackRes.exitCode + "): "
                    + unpackRes.summary());
        }

        boolean isVendorBoot = unpackRes.exitCode == EXIT_VENDOR_BOOT;
        JSONObject meta = parseLogMetadata(unpackRes.output);
        parseHeaderFile(new File(outputDir, "header"), meta);
        meta.put("is_vendor_boot", isVendorBoot);
        meta.put("exit_code", unpackRes.exitCode);
        meta.put("original_file_name", imageFile.getName());
        meta.put("original_image_path", imageFile.getAbsolutePath());
        meta.put("original_image_size", imageFile.length());
        meta.put("preserve_symlinks", preserveSymlinks);
        meta.put("engine", "magiskboot");

        List<File> cpioFiles = findCpioArchives(outputDir);
        JSONArray targetsJson = new JSONArray();
        File ramdiskRoot = new File(outputDir, "ramdisk");

        for (int i = 0; i < cpioFiles.size(); i++) {
            checkInterrupted();
            File cpioFile = cpioFiles.get(i);
            String cpioRel = relativePath(outputDir, cpioFile);
            File extractDir = resolveExtractDir(outputDir, ramdiskRoot, cpioFiles.size(), cpioFile);
            String extractRel = relativePath(outputDir, extractDir);
            if (!extractDir.exists() && !extractDir.mkdirs()) {
                throw new IOException("Cannot create ramdisk directory: " + extractDir);
            }

            int pct = 35 + ((i * 55) / Math.max(1, cpioFiles.size()));
            report(cb, "Extracting " + cpioRel + "...", pct);

            Map<String, Integer> modes = MagiskCpioSync.readCpioModes(cpioFile);
            ExecResult cpioRes = run(magiskboot, extractDir,
                    List.of(magiskboot.getAbsolutePath(), "cpio", cpioFile.getAbsolutePath(), "extract"),
                    cb);
            if (cpioRes.exitCode != EXIT_VALID) {
                throw new IOException("magiskboot cpio extract failed for " + cpioRel
                        + " (exit " + cpioRes.exitCode + "): " + cpioRes.summary());
            }
            // Capture the full snapshot first, then drop symlink files from disk when opted out
            // so original archive symlinks stay untouched during repack.
            Map<String, MagiskCpioSync.NodeSnapshot> baseline = MagiskCpioSync.scanDirectory(extractDir);
            if (!preserveSymlinks) {
                MagiskCpioSync.stripExtractedSymlinks(extractDir, baseline);
            }

            JSONObject targetObj = new JSONObject();
            targetObj.put("cpio_rel", cpioRel);
            targetObj.put("extract_rel", extractRel);
            targetObj.put("modes", MagiskCpioSync.modesToJson(modes));
            targetObj.put("entries", MagiskCpioSync.snapshotToJson(baseline));
            targetsJson.put(targetObj);
        }

        JSONObject state = new JSONObject();
        state.put("version", 1);
        state.put("metadata", meta);
        state.put("cpio_targets", targetsJson);
        writeUtf8(new File(outputDir, STATE_FILE_NAME), state.toString(2));

        report(cb, "Unpack finished", 100);
        JSONObject result = new JSONObject();
        result.put("status", "success");
        result.put("output_dir", outputDir.getAbsolutePath());
        result.put("metadata", meta);
        return result;
    }

    /** Syncs edited ramdisk entries back into each CPIO archive and repacks the image. */
    static JSONObject repack(Context context, File inputDir, File outputImageFile,
                             BootImageEngine.EngineCallback cb) throws Exception {
        if (inputDir == null || !inputDir.isDirectory()) {
            throw new IOException("Input directory does not exist: " + inputDir);
        }
        File magiskboot = requireBinary(context);
        File stateFile = new File(inputDir, STATE_FILE_NAME);
        if (!stateFile.isFile()) {
            throw new IOException("Missing " + STATE_FILE_NAME + " in " + inputDir.getAbsolutePath());
        }

        JSONObject state = new JSONObject(readUtf8(stateFile));
        JSONObject meta = state.getJSONObject("metadata");
        String origPath = meta.optString("original_image_path", "");
        File origImage = origPath.isEmpty() ? null : new File(origPath);
        if (origImage == null || !origImage.isFile()) {
            throw new IOException("Original boot image not found: " + origPath);
        }

        boolean preserveSymlinks = meta.optBoolean("preserve_symlinks", true);
        if (outputImageFile.exists()) throw new IOException("Output already exists: " + outputImageFile);
        JSONArray targets = state.getJSONArray("cpio_targets");
        List<Map<String, MagiskCpioSync.NodeSnapshot>> scans = new ArrayList<>();
        // Finish every scan before changing any archive.
        for (int i = 0; i < targets.length(); i++) {
            checkInterrupted();
            JSONObject target = targets.getJSONObject(i);
            File cpioFile = workspaceFile(inputDir, target.getString("cpio_rel"));
            File extractDir = workspaceFile(inputDir, target.getString("extract_rel"));
            String relative = target.getString("cpio_rel");
            if (!cpioFile.isFile() || !(relative.equals("ramdisk.cpio")
                    || relative.matches("vendor_ramdisk/[^/]+\\.cpio"))) {
                throw new IOException("Invalid ramdisk archive: " + cpioFile);
            }
            File root = inputDir.getCanonicalFile();
            if (!extractDir.equals(resolveExtractDir(root, new File(root, "ramdisk"), targets.length(), cpioFile))) {
                throw new IOException("Unexpected ramdisk directory: " + extractDir);
            }
            JSONObject entries = target.getJSONObject("entries");
            target.getJSONObject("modes");
            Map<String, MagiskCpioSync.NodeSnapshot> scan = MagiskCpioSync.scanDirectory(extractDir);
            if (!preserveSymlinks) {
                MagiskCpioSync.retainHiddenLinks(MagiskCpioSync.jsonToSnapshot(entries), scan);
            }
            scans.add(scan);
        }
        for (int i = 0; i < targets.length(); i++) {
            JSONObject target = targets.getJSONObject(i);
            String cpioRel = target.getString("cpio_rel");
            report(cb, "Updating " + cpioRel + "...", 15 + i * 50 / targets.length());
            MagiskCpioSync.syncDiff(magiskboot, inputDir, new File(inputDir, cpioRel),
                    new File(inputDir, target.getString("extract_rel")),
                    MagiskCpioSync.jsonToSnapshot(target.getJSONObject("entries")), scans.get(i),
                    MagiskCpioSync.jsonToModes(target.getJSONObject("modes")), preserveSymlinks, cb);
            // Record only the submitted snapshot. Later edits must stay dirty.
            target.put("entries", MagiskCpioSync.snapshotToJson(scans.get(i)));
            writeUtf8(stateFile, state.toString(2));
        }

        File parent = outputImageFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();

        report(cb, "Repacking boot image with magiskboot...", 75);
        if (!outputImageFile.createNewFile()) throw new IOException("Cannot create " + outputImageFile);
        try {
            ExecResult repackRes = run(magiskboot, inputDir,
                    List.of(magiskboot.getAbsolutePath(), "repack",
                            origImage.getAbsolutePath(), outputImageFile.getAbsolutePath()),
                    cb);
            if (repackRes.exitCode != EXIT_VALID || !outputImageFile.isFile() || outputImageFile.length() == 0) {
                throw new IOException("magiskboot repack failed (exit " + repackRes.exitCode + "): "
                        + repackRes.summary());
            }
        } catch (IOException | RuntimeException e) {
            outputImageFile.delete();
            throw e;
        }

        report(cb, "Repack finished", 100);
        JSONObject result = new JSONObject();
        result.put("status", "success");
        result.put("output_image", outputImageFile.getAbsolutePath());
        result.put("image_size", outputImageFile.length());
        return result;
    }

    private static File workspaceFile(File root, String relative) throws IOException {
        File file = new File(root.getCanonicalFile(), relative);
        if (relative.isEmpty() || relative.startsWith("/") || !file.equals(file.getCanonicalFile())) {
            throw new IOException("Invalid ramdisk path: " + relative);
        }
        return file;
    }

    static ExecResult run(File binary, File workDir, List<String> cmd,
                          BootImageEngine.EngineCallback cb) throws IOException {
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(workDir);
        pb.redirectErrorStream(true);
        Process process = pb.start();
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (Thread.currentThread().isInterrupted()) {
                    process.destroyForcibly();
                    throw new IOException("Cancelled");
                }
                if (lines.size() < MAX_LOG_LINES) lines.add(line);
                if (cb != null) cb.onLog(line);
            }
        } catch (IOException | RuntimeException e) {
            process.destroyForcibly();
            throw e;
        }
        int exit;
        try {
            exit = process.waitFor();
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Cancelled", e);
        }
        return new ExecResult(exit, lines);
    }

    private static List<File> findCpioArchives(File outputDir) throws IOException {
        List<File> archives = new ArrayList<>();
        File main = new File(outputDir, "ramdisk.cpio");
        if (main.isFile()) archives.add(main);
        File vendorDir = new File(outputDir, "vendor_ramdisk");
        if (vendorDir.isDirectory()) {
            File[] children = vendorDir.listFiles();
            if (children == null) throw new IOException("Cannot list " + vendorDir);
            List<File> vendorCpios = new ArrayList<>();
            for (File child : children) {
                if (child.isFile() && child.getName().endsWith(".cpio")) vendorCpios.add(child);
            }
            vendorCpios.sort(Comparator.comparing(File::getName));
            archives.addAll(vendorCpios);
        }
        return archives;
    }

    private static File resolveExtractDir(File outputDir, File ramdiskRoot, int total, File cpioFile) {
        if ("ramdisk.cpio".equals(cpioFile.getName()) && cpioFile.getParentFile().equals(outputDir)) {
            return ramdiskRoot;
        }
        if (total == 1) return ramdiskRoot;
        String name = cpioFile.getName();
        String base = name.endsWith(".cpio") ? name.substring(0, name.length() - 5) : name;
        return new File(ramdiskRoot, base);
    }

    private static JSONObject parseLogMetadata(List<String> lines) {
        JSONObject meta = new JSONObject();
        for (String line : lines) {
            if (line.startsWith("HEADER_VER") || line.startsWith("KERNEL_SZ")
                    || line.startsWith("RAMDISK_SZ") || line.startsWith("PAGESIZE")
                    || line.startsWith("OS_VERSION") || line.startsWith("OS_PATCH_LEVEL")
                    || line.startsWith("KERNEL_FMT") || line.startsWith("RAMDISK_FMT")
                    || line.startsWith("BOOTCONFIG_SZ")) {
                int sep = line.indexOf('[');
                int end = line.indexOf(']', sep + 1);
                if (sep > 0 && end > sep) {
                    try {
                        meta.put(line.substring(0, sep).trim().toLowerCase(Locale.ROOT),
                                line.substring(sep + 1, end).trim());
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        return meta;
    }

    private static void parseHeaderFile(File headerFile, JSONObject meta) {
        if (!headerFile.isFile()) return;
        try {
            for (String line : readUtf8(headerFile).split("\n")) {
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                String k = line.substring(0, eq).trim();
                String v = line.substring(eq + 1).trim();
                if (!k.isEmpty()) meta.put("hdr_" + k, v);
            }
        } catch (Exception ignored) {
        }
    }

    private static String relativePath(File root, File child) {
        String base = root.getAbsolutePath();
        String path = child.getAbsolutePath();
        if (path.startsWith(base + File.separator)) {
            return path.substring(base.length() + 1).replace('\\', '/');
        }
        return child.getName();
    }

    static int readFully(InputStream in, byte[] buf, int off, int len) throws IOException {
        int total = 0;
        while (total < len) {
            int r = in.read(buf, off + total, len - total);
            if (r == -1) break;
            total += r;
        }
        return total;
    }

    private static String readUtf8(File file) throws IOException {
        byte[] bytes = new byte[(int) file.length()];
        try (FileInputStream fis = new FileInputStream(file)) {
            return new String(bytes, 0, readFully(fis, bytes, 0, bytes.length), StandardCharsets.UTF_8);
        }
    }

    private static void writeUtf8(File file, String text) throws IOException {
        File temp = File.createTempFile("boot-state-", ".tmp", file.getParentFile());
        try {
            try (FileOutputStream fos = new FileOutputStream(temp)) {
                fos.write(text.getBytes(StandardCharsets.UTF_8));
            }
            if (!temp.renameTo(file)) throw new IOException("Cannot update " + file);
        } finally {
            temp.delete();
        }
    }

    static void checkInterrupted() throws IOException {
        if (Thread.currentThread().isInterrupted()) throw new IOException("Cancelled");
    }

    private static void report(BootImageEngine.EngineCallback cb, String msg, int pct) {
        if (cb != null) cb.onProgress(msg, pct);
    }

    static final class ExecResult {
        final int exitCode;
        final List<String> output;

        ExecResult(int exitCode, List<String> output) {
            this.exitCode = exitCode;
            this.output = output;
        }

        String summary() {
            if (output.isEmpty()) return "no output";
            int start = Math.max(0, output.size() - 5);
            StringBuilder sb = new StringBuilder();
            for (int i = start; i < output.size(); i++) {
                if (sb.length() > 0) sb.append(" | ");
                sb.append(output.get(i));
            }
            return sb.toString();
        }
    }
}
