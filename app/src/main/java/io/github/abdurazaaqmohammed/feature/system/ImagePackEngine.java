package io.github.abdurazaaqmohammed.feature.system;

import android.content.Context;
import android.content.pm.ApplicationInfo;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.feature.boot.BootImageEngine;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

/**
 * Packs a directory into an Android filesystem or boot {@code .img} file using
 * zero-APK-overhead tools ({@code afsr}, {@code mkfs.erofs}, {@code mke2fs},
 * {@code make_ext4fs}, {@code magiskboot}) plus optional sparse output.
 */
public final class ImagePackEngine {

    public enum Format { EROFS, EXT4, BOOT }

    public enum Method {
        AUTO("Auto"),
        AFSR("afsr"),
        MKFS_EROFS("mkfs.erofs"),
        MKE2FS("mke2fs"),
        MAKE_EXT4FS("make_ext4fs"),
        MAGISKBOOT("magiskboot");

        public final String displayName;

        Method(String displayName) {
            this.displayName = displayName;
        }
    }

    public enum Compression {
        NONE("None", ""),
        LZ4HC("lz4hc", "lz4hc"),
        LZ4("lz4", "lz4"),
        LZMA("lzma", "lzma"),
        ZSTD("zstd", "zstd"),
        DEFLATE("deflate", "deflate");

        public final String label;
        public final String cliArg;

        Compression(String label, String cliArg) {
            this.label = label;
            this.cliArg = cliArg;
        }
    }

    public enum Layout { RAW, SPARSE }

    public static final class PackOptions {
        public final File sourceDir;
        public final File outputFile;
        public final Format format;
        public final Method method;
        public final Compression compression;
        public final int compressionLevel;
        public final int clusterSize;
        public final int blockSize;
        public final long sizeMb;
        public final String volumeLabel;
        public final Layout layout;

        public PackOptions(File sourceDir, File outputFile, Format format, Method method,
                           Compression compression, int compressionLevel, int clusterSize,
                           int blockSize, long sizeMb, String volumeLabel, Layout layout) {
            this.sourceDir = sourceDir;
            this.outputFile = outputFile;
            this.format = format;
            this.method = method;
            this.compression = compression;
            this.compressionLevel = compressionLevel;
            this.clusterSize = clusterSize;
            this.blockSize = blockSize;
            this.sizeMb = sizeMb;
            this.volumeLabel = volumeLabel == null ? "" : volumeLabel.trim();
            this.layout = layout;
        }
    }

    public static final class ResolvedBackend {
        public final Method method;
        public final File binary;

        public ResolvedBackend(Method method, File binary) {
            this.method = method;
            this.binary = binary;
        }
    }

    public interface StatusCallback {
        void onStatus(String message);
    }

    private static final int MAX_TAIL_LINES = 8;

    private ImagePackEngine() {
    }

    public static boolean isBootWorkspace(File dir) {
        return dir != null && new File(dir, "magiskboot_state.json").isFile();
    }

    public static boolean isAfsrWorkspace(File dir) {
        return dir != null
                && new File(dir, "fs_metadata.toml").isFile()
                && new File(dir, "fs_tree").isDirectory();
    }

    public static ResolvedBackend resolveBackend(Context context, File sourceDir,
                                                 Format format, Method preferred) {
        if (context == null || format == null) return null;
        if (format == Format.BOOT || preferred == Method.MAGISKBOOT) {
            if (!BootImageEngine.isMagiskBootAvailable(context) || !isBootWorkspace(sourceDir)) {
                return null;
            }
            File dummy = new File(context.getApplicationInfo().nativeLibraryDir, "libmagiskboot.so");
            return new ResolvedBackend(Method.MAGISKBOOT, dummy);
        }
        if (preferred == Method.AFSR) {
            return find(context, Method.AFSR, "libafsr.so", "afsr");
        }
        if (preferred == Method.MKFS_EROFS) {
            return find(context, Method.MKFS_EROFS, "libmkfs_erofs.so", "mkfs.erofs");
        }
        if (preferred == Method.MKE2FS) {
            return find(context, Method.MKE2FS, "libmke2fs.so", "mke2fs");
        }
        if (preferred == Method.MAKE_EXT4FS) {
            return find(context, Method.MAKE_EXT4FS, "libmake_ext4fs.so", "make_ext4fs");
        }
        if (isAfsrWorkspace(sourceDir)) {
            ResolvedBackend afsr = find(context, Method.AFSR, "libafsr.so", "afsr");
            if (afsr != null) return afsr;
        }
        if (format == Format.EROFS) {
            return find(context, Method.MKFS_EROFS, "libmkfs_erofs.so", "mkfs.erofs");
        }
        ResolvedBackend mke2fs = find(context, Method.MKE2FS, "libmke2fs.so", "mke2fs");
        if (mke2fs != null) return mke2fs;
        return find(context, Method.MAKE_EXT4FS, "libmake_ext4fs.so", "make_ext4fs");
    }

    public static ResolvedBackend pack(Context context, PackOptions opts,
                                       StatusCallback cb, TransferControl control) throws Exception {
        if (opts == null || opts.sourceDir == null || opts.outputFile == null) {
            throw new IOException("Invalid pack arguments");
        }
        ResolvedBackend backend = resolveBackend(context, opts.sourceDir, opts.format, opts.method);
        if (backend == null) {
            throw new IOException("No packing tool available for " + opts.format
                    + " (" + opts.method.displayName + ")");
        }

        File outParent = opts.outputFile.getParentFile();
        if (outParent == null) {
            throw new IOException("Output file has no parent directory: " + opts.outputFile);
        }

        boolean needsRoot = !canReadDirDirectly(opts.sourceDir) || !canWriteDirDirectly(outParent);
        File tempRaw = new File(outParent, ".mp_pack_raw_" + System.currentTimeMillis() + ".img.tmp");
        File tempFinal = opts.layout == Layout.SPARSE
                ? new File(outParent, ".mp_pack_sparse_" + System.currentTimeMillis() + ".img.tmp")
                : tempRaw;

        try {
            if (backend.method == Method.MAGISKBOOT) {
                report(cb, "Repacking boot image with magiskboot...");
                BootImageEngine.repack(context, opts.sourceDir, tempFinal, new BootImageEngine.EngineCallback() {
                    @Override
                    public void onProgress(String status, int percent) {
                        if (control != null) control.checkpoint();
                        report(cb, status);
                    }

                    @Override
                    public void onLog(String log) {
                        if (control != null) control.checkpoint();
                    }
                });
            } else {
                long targetBytes = 0L;
                if (opts.format == Format.EXT4 && backend.method != Method.AFSR) {
                    targetBytes = resolveExt4Bytes(context, opts, needsRoot);
                }
                List<String> cmd = buildCommand(backend, opts, tempRaw, targetBytes);
                if (needsRoot) {
                    runWithRoot(context, cmd, opts.sourceDir, cb, control);
                } else {
                    runDirect(cmd, opts.sourceDir, cb, control);
                }

                if (opts.layout == Layout.SPARSE) {
                    if (control != null) control.checkpoint();
                    convertToSparse(context, tempRaw, tempFinal, opts.blockSize, needsRoot, cb, control);
                    deleteFileSafe(context, tempRaw, needsRoot);
                }
            }

            if (control != null) control.checkpoint();
            commitOutput(context, tempFinal, opts.outputFile, needsRoot);
            return backend;
        } catch (Exception e) {
            deleteFileSafe(context, tempRaw, needsRoot);
            if (!tempFinal.equals(tempRaw)) {
                deleteFileSafe(context, tempFinal, needsRoot);
            }
            throw e;
        }
    }

    static List<String> buildCommand(ResolvedBackend backend, PackOptions opts,
                                     File rawOut, long ext4Bytes) throws IOException {
        String bin = backend.binary.getAbsolutePath();
        String src = opts.sourceDir.getAbsolutePath();
        String out = rawOut.getAbsolutePath();
        switch (backend.method) {
            case AFSR:
                File tree = isAfsrWorkspace(opts.sourceDir)
                        ? new File(opts.sourceDir, "fs_tree") : opts.sourceDir;
                File meta = new File(opts.sourceDir, "fs_metadata.toml");
                if (!meta.isFile()) {
                    throw new IOException("afsr pack requires fs_metadata.toml inside " + src);
                }
                return List.of(bin, "pack",
                        "--input-tree", tree.getAbsolutePath(),
                        "--input-metadata", meta.getAbsolutePath(),
                        "--output", out);
            case MKFS_EROFS:
                List<String> cmd = new ArrayList<>();
                cmd.add(bin);
                cmd.add("-b");
                cmd.add(Integer.toString(opts.blockSize));
                if (opts.compression != null && opts.compression != Compression.NONE) {
                    String zArg = opts.compression.cliArg
                            + (opts.compressionLevel >= 0 ? ("," + opts.compressionLevel) : "");
                    cmd.add("-z" + zArg);
                    if (opts.clusterSize > opts.blockSize) {
                        cmd.add("-C");
                        cmd.add(Integer.toString(opts.clusterSize));
                    }
                }
                cmd.add("-T");
                cmd.add("0");
                cmd.add(out);
                cmd.add(src);
                return cmd;
            case MKE2FS:
                long blocks = Math.max(4096L, ext4Bytes / opts.blockSize);
                List<String> mk = new ArrayList<>();
                mk.add(bin);
                mk.add("-t");
                mk.add("ext4");
                mk.add("-b");
                mk.add(Integer.toString(opts.blockSize));
                if (!opts.volumeLabel.isEmpty()) {
                    mk.add("-L");
                    mk.add(opts.volumeLabel);
                }
                mk.add("-d");
                mk.add(src);
                mk.add(out);
                mk.add(Long.toString(blocks));
                return mk;
            case MAKE_EXT4FS:
                List<String> me = new ArrayList<>();
                me.add(bin);
                me.add("-l");
                me.add(Long.toString(ext4Bytes));
                me.add("-b");
                me.add(Integer.toString(opts.blockSize));
                if (!opts.volumeLabel.isEmpty()) {
                    me.add("-L");
                    me.add(opts.volumeLabel);
                }
                me.add(out);
                me.add(src);
                return me;
            default:
                throw new IOException("Unsupported packing method: " + backend.method);
        }
    }

    private static void convertToSparse(Context context, File rawIn, File sparseOut, int blockSize,
                                        boolean needsRoot, StatusCallback cb,
                                        TransferControl control) throws IOException {
        File img2simg = findBinary(context, "libimg2simg.so", "img2simg");
        if (img2simg != null) {
            report(cb, "Converting raw image to sparse with img2simg...");
            List<String> cmd = List.of(img2simg.getAbsolutePath(),
                    rawIn.getAbsolutePath(), sparseOut.getAbsolutePath());
            if (needsRoot) {
                runWithRoot(context, cmd, rawIn.getParentFile(), cb, control);
            } else {
                runDirect(cmd, rawIn.getParentFile(), cb, control);
            }
            return;
        }
        if (needsRoot) {
            throw new IOException("img2simg is required to convert protected root images to sparse");
        }
        report(cb, "Converting raw image to sparse format...");
        SparseEncoder.rawToSparse(rawIn, sparseOut, blockSize, (done, total) -> {
            int pct = total > 0 ? (int) ((done * 100L) / total) : 0;
            report(cb, "Sparsing: " + pct + "%");
        }, control);
    }

    private static long resolveExt4Bytes(Context context, PackOptions opts, boolean needsRoot) throws IOException {
        long requested = opts.sizeMb > 0L ? opts.sizeMb * 1024L * 1024L : 0L;
        if (requested > 0L) {
            return alignUp(requested, opts.blockSize);
        }
        long usedBytes = needsRoot
                ? measureRootDirBytes(context, opts.sourceDir)
                : measureLocalDirBytes(opts.sourceDir);
        // Leave headroom for EXT4 inode tables, superblocks, and journal metadata.
        long withHeadroom = Math.max(16L * 1024L * 1024L,
                usedBytes + (usedBytes / 5L) + (16L * 1024L * 1024L));
        return alignUp(withHeadroom, opts.blockSize);
    }

    private static long measureRootDirBytes(Context context, File dir) {
        String cmd = "du -sk " + ShellQuote.quoteForSh(dir.getAbsolutePath());
        ShellSession.ShellResult res = PrivilegeManager.Root.executeFs(context, cmd, 120);
        if (res.isSuccess() && res.output() != null && !res.output().trim().isEmpty()) {
            String firstToken = res.output().trim().split("\\s+")[0];
            try {
                return Long.parseLong(firstToken) * 1024L;
            } catch (NumberFormatException ignored) {
            }
        }
        return 64L * 1024L * 1024L;
    }

    private static long measureLocalDirBytes(File dir) {
        long total = 0L;
        File[] list = dir.listFiles();
        if (list == null) return 0L;
        for (File f : list) {
            if (f.isDirectory()) total += measureLocalDirBytes(f);
            else total += f.length();
        }
        return total;
    }

    private static void commitOutput(Context context, File tempFile, File target,
                                     boolean needsRoot) throws IOException {
        File parent = target.getParentFile();
        File bakFile = parent != null ? new File(parent, target.getName() + ".bak") : null;
        if (needsRoot) {
            StringBuilder cmd = new StringBuilder();
            if (bakFile != null) {
                cmd.append("if [ -e ").append(ShellQuote.quoteForSh(target.getAbsolutePath()))
                        .append(" ] && [ ! -e ").append(ShellQuote.quoteForSh(bakFile.getAbsolutePath()))
                        .append(" ]; then cp -pf ").append(ShellQuote.quoteForSh(target.getAbsolutePath()))
                        .append(' ').append(ShellQuote.quoteForSh(bakFile.getAbsolutePath()))
                        .append("; fi && ");
            }
            cmd.append("mv -f ").append(ShellQuote.quoteForSh(tempFile.getAbsolutePath()))
                    .append(' ').append(ShellQuote.quoteForSh(target.getAbsolutePath()));
            ShellSession.ShellResult res = PrivilegeManager.Root.executeFs(context, cmd.toString(), 300);
            if (!res.isSuccess()) {
                throw new IOException("Failed to finalize image: " + tailText(res.error(), res.output()));
            }
            if (parent != null) {
                PrivilegeManager.Root.invalidatePath(context, parent.getAbsolutePath());
            }
            return;
        }
        if (bakFile != null && target.exists() && !bakFile.exists()) {
            long mtime = target.lastModified();
            if (!target.renameTo(bakFile)) {
                FileUtils.copyFile(target, bakFile);
                //noinspection ResultOfMethodCallIgnored
                bakFile.setLastModified(mtime);
            }
        }
        if (!tempFile.renameTo(target)) {
            FileUtils.copyFile(tempFile, target);
            //noinspection ResultOfMethodCallIgnored
            tempFile.delete();
        }
    }

    private static void runDirect(List<String> cmd, File workDir,
                                  StatusCallback cb, TransferControl control) throws IOException {
        ProcessBuilder pb = new ProcessBuilder(cmd);
        if (workDir != null && workDir.isDirectory()) pb.directory(workDir);
        pb.redirectErrorStream(true);
        Process process = pb.start();
        List<String> tail = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (control != null) control.checkpoint();
                if (Thread.currentThread().isInterrupted()) {
                    throw new TransferCancelledException("Pack cancelled");
                }
                if (tail.size() == MAX_TAIL_LINES) tail.remove(0);
                tail.add(line);
                report(cb, line);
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
            throw new TransferCancelledException("Pack cancelled");
        }
        if (exit != 0) {
            throw new IOException("Pack command failed (exit " + exit + "): " + String.join(" | ", tail));
        }
    }

    private static void runWithRoot(Context context, List<String> cmd, File workDir,
                                    StatusCallback cb, TransferControl control) throws IOException {
        if (control != null) control.checkpoint();
        if (!PrivilegeManager.Root.isRootAvailable(context)) {
            throw new IOException("Root mode is required to pack this protected folder");
        }
        report(cb, "Packing image with root...");
        StringBuilder shell = new StringBuilder();
        if (workDir != null) {
            shell.append("cd ").append(ShellQuote.quoteForSh(workDir.getAbsolutePath())).append(" && ");
        }
        for (int i = 0; i < cmd.size(); i++) {
            if (i > 0) shell.append(' ');
            shell.append(ShellQuote.quoteForSh(cmd.get(i)));
        }
        ShellSession.ShellResult res = PrivilegeManager.Root.executeFs(context, shell.toString(), 1800);
        if (control != null) control.checkpoint();
        if (!res.isSuccess()) {
            throw new IOException("Pack command failed (exit " + res.exitCode() + "): "
                    + tailText(res.error(), res.output()));
        }
    }

    private static void deleteFileSafe(Context context, File file, boolean needsRoot) {
        if (file == null) return;
        if (needsRoot) {
            PrivilegeManager.Root.executeFs(context, "rm -f " + ShellQuote.quoteForSh(file.getAbsolutePath()), 60);
        } else if (file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    private static ResolvedBackend find(Context context, Method method, String jniName, String toolName) {
        File bin = findBinary(context, jniName, toolName);
        return bin != null ? new ResolvedBackend(method, bin) : null;
    }

    private static File findBinary(Context context, String jniName, String toolName) {
        ApplicationInfo info = context.getApplicationInfo();
        if (info != null && info.nativeLibraryDir != null && !info.nativeLibraryDir.isEmpty()) {
            File bundled = new File(info.nativeLibraryDir, jniName);
            if (isExec(bundled)) return bundled;
        }
        File appTool = new File(new File(context.getFilesDir(), "tools"), toolName);
        if (isExec(appTool)) return appTool;
        String[] dirs = {"/system/bin", "/system/xbin", "/vendor/bin", "/apex/com.android.runtime/bin"};
        for (String dir : dirs) {
            File f = new File(dir, toolName);
            if (isExec(f)) return f;
        }
        String path = System.getenv("PATH");
        if (path != null && !path.isEmpty()) {
            for (String dir : path.split(File.pathSeparator)) {
                if (dir.isEmpty()) continue;
                File f = new File(dir, toolName);
                if (isExec(f)) return f;
            }
        }
        return null;
    }

    private static boolean canReadDirDirectly(File dir) {
        return dir != null && dir.isDirectory() && dir.canRead() && dir.canExecute();
    }

    private static boolean canWriteDirDirectly(File dir) {
        return dir != null && dir.isDirectory() && dir.canWrite() && dir.canExecute();
    }

    private static boolean isExec(File f) {
        return f != null && f.isFile() && f.canExecute();
    }

    private static long alignUp(long value, long alignment) {
        return ((value + alignment - 1L) / alignment) * alignment;
    }

    private static String tailText(String primary, String fallback) {
        String text = (primary != null && !primary.isEmpty()) ? primary : fallback;
        if (text == null || text.isEmpty()) return "no output";
        String[] lines = text.split("\n");
        int start = Math.max(0, lines.length - MAX_TAIL_LINES);
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < lines.length; i++) {
            String trimmed = lines[i].trim();
            if (trimmed.isEmpty()) continue;
            if (sb.length() > 0) sb.append(" | ");
            sb.append(trimmed);
        }
        return sb.length() > 0 ? sb.toString() : "no output";
    }

    private static void report(StatusCallback cb, String msg) {
        if (cb != null && msg != null && !msg.isEmpty()) cb.onStatus(msg);
    }
}
