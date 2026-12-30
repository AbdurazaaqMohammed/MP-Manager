package io.github.abdurazaaqmohammed.feature.system;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

/**
 * Rootless userspace unpacker bridge for large Android filesystem images
 * ({@code ext2/ext3/ext4} and {@code erofs}) that {@code magiskboot} cannot unpack.
 *
 * <p>Resolves zero-APK-overhead native tools in priority order:
 * <ol>
 *   <li>{@code afsr} ({@code https://github.com/chenxiaolong/afsr}) for {@code ext2/3/4} and {@code erofs}</li>
 *   <li>{@code extract.erofs} or {@code fsck.erofs} for {@code erofs}</li>
 *   <li>{@code debugfs} for {@code ext2/3/4}</li>
 * </ol>
 * No remote download URLs or unpinned binaries are hardcoded.
 */
public final class FilesystemUnpackEngine {

    public enum Backend {
        AFSR("afsr"),
        EXTRACT_EROFS("extract.erofs"),
        FSCK_EROFS("fsck.erofs"),
        DEBUGFS("debugfs");

        public final String displayName;

        Backend(String displayName) {
            this.displayName = displayName;
        }
    }

    public static final class ResolvedTool {
        public final Backend backend;
        public final File binary;

        public ResolvedTool(Backend backend, File binary) {
            this.backend = backend;
            this.binary = binary;
        }
    }

    public interface LogCallback {
        void onLine(String line);
    }

    private static final int MAX_TAIL_LINES = 8;

    private FilesystemUnpackEngine() {
    }

    /** Returns true when {@code typeKey} is handled by userspace filesystem unpackers. */
    public static boolean isSupportedType(String typeKey) {
        if (typeKey == null) return false;
        String t = typeKey.toLowerCase(Locale.ROOT);
        return "ext4".equals(t) || "ext3".equals(t) || "ext2".equals(t) || "erofs".equals(t);
    }

    /** Finds the fastest available unpacker binary for {@code typeKey}, or {@code null}. */
    public static ResolvedTool resolveTool(Context context, String typeKey) {
        if (context == null || typeKey == null) return null;
        String t = typeKey.toLowerCase(Locale.ROOT);
        boolean isExt = "ext4".equals(t) || "ext3".equals(t) || "ext2".equals(t);
        boolean isErofs = "erofs".equals(t);
        if (!isExt && !isErofs) return null;

        File afsr = findExecutable(context, "libafsr.so", "afsr");
        if (afsr != null) return new ResolvedTool(Backend.AFSR, afsr);

        if (isErofs) {
            File extractErofs = findExecutable(context, "libextract_erofs.so", "extract.erofs");
            if (extractErofs != null) return new ResolvedTool(Backend.EXTRACT_EROFS, extractErofs);

            File fsckErofs = findExecutable(context, "libfsck_erofs.so", "fsck.erofs");
            if (fsckErofs != null) return new ResolvedTool(Backend.FSCK_EROFS, fsckErofs);
        }

        if (isExt) {
            File debugfs = findExecutable(context, "libdebugfs.so", "debugfs");
            if (debugfs != null) return new ResolvedTool(Backend.DEBUGFS, debugfs);
        }
        return null;
    }

    public static ResolvedTool unpack(Context context, File imageFile, String typeKey,
                                      File outputDir, LogCallback cb,
                                      TransferControl control) throws IOException {
        return unpack(context, imageFile, typeKey, outputDir, true, cb, control);
    }

    /**
     * Unpacks {@code imageFile} into {@code outputDir} using the resolved native tool.
     * Uses {@link PrivilegeManager.Root} when {@code imageFile} or {@code outputDir}
     * requires elevated access.
     */
    public static ResolvedTool unpack(Context context, File imageFile, String typeKey,
                                      File outputDir, boolean preserveSymlinks, LogCallback cb,
                                      TransferControl control) throws IOException {
        if (imageFile == null) {
            throw new IOException("Image file does not exist: null");
        }
        ResolvedTool tool = resolveTool(context, typeKey);
        if (tool == null) {
            throw new IOException("No userspace unpacker installed for " + typeKey
                    + ". Install afsr (or erofs-utils for EROFS), or use Browse Files (root mount).");
        }

        boolean directImage = imageFile.isFile() && imageFile.canRead();
        boolean directOut = canCreateDirDirectly(outputDir);
        if (directImage && directOut) {
            return unpackDirect(tool, imageFile, outputDir, preserveSymlinks, cb, control);
        }
        return unpackWithRoot(context, tool, imageFile, outputDir, preserveSymlinks, cb, control);
    }

    private static ResolvedTool unpackDirect(ResolvedTool tool, File imageFile, File outputDir,
                                             boolean preserveSymlinks, LogCallback cb,
                                             TransferControl control) throws IOException {
        if (!outputDir.exists() && !outputDir.mkdirs() && !outputDir.isDirectory()) {
            throw new IOException("Cannot create output directory: " + outputDir);
        }

        List<String> cmd = buildCommand(tool, imageFile, outputDir);
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(outputDir);
        pb.redirectErrorStream(true);
        Process process = pb.start();
        List<String> tail = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (control != null) control.checkpoint();
                if (Thread.currentThread().isInterrupted()) {
                    throw new TransferCancelledException("Unpack cancelled");
                }
                if (tail.size() == MAX_TAIL_LINES) tail.remove(0);
                tail.add(line);
                if (cb != null) cb.onLine(line);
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
            throw new TransferCancelledException("Unpack cancelled");
        }
        if (exit != 0) {
            throw new IOException(tool.backend.displayName + " failed (exit " + exit + "): "
                    + String.join(" | ", tail));
        }
        if (!preserveSymlinks) {
            deleteSymlinksDirect(outputDir);
        }
        return tool;
    }

    private static ResolvedTool unpackWithRoot(Context context, ResolvedTool tool, File imageFile,
                                               File outputDir, boolean preserveSymlinks, LogCallback cb,
                                               TransferControl control) throws IOException {
        if (control != null) control.checkpoint();
        if (!PrivilegeManager.Root.isRootAvailable(context)) {
            throw new IOException("Cannot create output directory: " + outputDir
                    + " (enable Root mode to unpack into protected paths)");
        }
        String imgPath = imageFile.getAbsolutePath();
        if (!imageFile.isFile() && !PrivilegeManager.Root.exists(context, imgPath)) {
            throw new IOException("Image file does not exist: " + imgPath);
        }
        if (cb != null) cb.onLine("Running " + tool.backend.displayName + " with root...");

        String outPath = outputDir.getAbsolutePath();
        List<String> cmd = buildCommand(tool, imageFile, outputDir);
        StringBuilder shellCmd = new StringBuilder();
        shellCmd.append("mkdir -p ").append(ShellQuote.quoteForSh(outPath))
                .append(" && cd ").append(ShellQuote.quoteForSh(outPath))
                .append(" && ");
        for (int i = 0; i < cmd.size(); i++) {
            if (i > 0) shellCmd.append(' ');
            shellCmd.append(ShellQuote.quoteForSh(cmd.get(i)));
        }

        ShellSession.ShellResult res = PrivilegeManager.Root.executeFs(context, shellCmd.toString(), 1800);
        if (control != null) control.checkpoint();
        if (!res.isSuccess()) {
            String err = res.error() != null && !res.error().isEmpty() ? res.error() : res.output();
            throw new IOException(tool.backend.displayName + " failed (exit " + res.exitCode() + "): "
                    + tailText(err));
        }
        if (!preserveSymlinks) {
            String pruneCmd = "find " + ShellQuote.quoteForSh(outPath) + " -type l -delete";
            PrivilegeManager.Root.executeFs(context, pruneCmd, 300);
        }
        File parent = outputDir.getParentFile();
        if (parent != null) {
            PrivilegeManager.Root.invalidatePath(context, parent.getAbsolutePath());
        }
        return tool;
    }

    private static void deleteSymlinksDirect(File dir) {
        if (dir == null || !dir.isDirectory()) return;
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            try {
                StructStat st = Os.lstat(f.getAbsolutePath());
                if (OsConstants.S_ISLNK(st.st_mode)) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                } else if (OsConstants.S_ISDIR(st.st_mode)) {
                    deleteSymlinksDirect(f);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static boolean canCreateDirDirectly(File dir) {
        File probe = dir;
        while (probe != null && !probe.exists()) {
            probe = probe.getParentFile();
        }
        return probe != null && probe.isDirectory() && probe.canWrite() && probe.canExecute();
    }

    private static String tailText(String text) {
        if (text == null || text.isEmpty()) return "no output";
        String[] lines = text.split("\n");
        int start = Math.max(0, lines.length - MAX_TAIL_LINES);
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            if (sb.length() > 0) sb.append(" | ");
            sb.append(line);
        }
        return sb.length() > 0 ? sb.toString() : "no output";
    }

    /** Builds the command vector for a resolved tool without invoking a shell. */
    static List<String> buildCommand(ResolvedTool tool, File imageFile, File outputDir) {
        String bin = tool.binary.getAbsolutePath();
        String img = imageFile.getAbsolutePath();
        String out = outputDir.getAbsolutePath();
        switch (tool.backend) {
            case AFSR:
                File treeDir = new File(outputDir, "fs_tree");
                File metadataFile = new File(outputDir, "fs_metadata.toml");
                return List.of(bin, "unpack",
                        "--input", img,
                        "--output-tree", treeDir.getAbsolutePath(),
                        "--output-metadata", metadataFile.getAbsolutePath());
            case EXTRACT_EROFS:
                return List.of(bin, "-i", img, "-x", "-o", out);
            case FSCK_EROFS:
                return List.of(bin, "--extract=" + out, img);
            case DEBUGFS:
                return List.of(bin, "-R", "rdump / " + out, img);
            default:
                throw new IllegalArgumentException("Unsupported backend: " + tool.backend);
        }
    }

    private static File findExecutable(Context context, String jniLibName, String toolName) {
        ApplicationInfo info = context.getApplicationInfo();
        if (info != null && info.nativeLibraryDir != null && !info.nativeLibraryDir.isEmpty()) {
            File bundled = new File(info.nativeLibraryDir, jniLibName);
            if (isExec(bundled)) return bundled;
        }
        File appTool = new File(new File(context.getFilesDir(), "tools"), toolName);
        if (isExec(appTool)) return appTool;

        String[] systemDirs = {
                "/system/bin", "/system/xbin", "/vendor/bin", "/apex/com.android.runtime/bin"
        };
        for (String dir : systemDirs) {
            File f = new File(dir, toolName);
            if (isExec(f)) return f;
        }

        String pathEnv = System.getenv("PATH");
        if (pathEnv != null && !pathEnv.isEmpty()) {
            for (String dir : pathEnv.split(File.pathSeparator)) {
                if (dir.isEmpty()) continue;
                File f = new File(dir, toolName);
                if (isExec(f)) return f;
            }
        }
        return null;
    }

    private static boolean isExec(File file) {
        return file != null && file.isFile() && file.canExecute();
    }
}
