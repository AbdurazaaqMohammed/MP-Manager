package io.github.abdurazaaqmohammed.privilege.internal;

import io.github.abdurazaaqmohammed.privilege.api.AdbAccess;
import io.github.abdurazaaqmohammed.util.io.DocumentReadCache;
import io.github.abdurazaaqmohammed.util.io.DirectoryStats;

import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import androidx.preference.PreferenceManager;

import io.github.abdurazaaqmohammed.privilege.internal.ShizukuFile;
import io.github.abdurazaaqmohammed.privilege.api.NativeCopyException;
import io.github.abdurazaaqmohammed.privilege.api.NativeDeleteException;
import io.github.abdurazaaqmohammed.privilege.internal.NativeRootManager;
import io.github.abdurazaaqmohammed.privilege.internal.RootManager;
import io.github.abdurazaaqmohammed.privilege.internal.RootStaging;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuManager;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuShell;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.data.prefs.PrivilegeChannelPrefs;
import io.github.abdurazaaqmohammed.privilege.api.FileOpsSession.CopyOp;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class AccessManager {

    public enum Backend { NONE, ROOT, SHIZUKU, DHIZUKU }

    private AccessManager() {
    }
    public static Backend active(Context context) {
        if (context == null) return Backend.NONE;
        // Channel switches are authoritative; Root > Dhizuku > Shizuku.
        if (PrivilegeChannelPrefs.enabled(context, PrivilegeChannelPrefs.Channel.ROOT)) {
            RootManager rm = RootManager.getInstance(context);
            if (rm.isRootMode() && rm.isRootAvailable()) return Backend.ROOT;
        }
        if (PrivilegeChannelPrefs.enabled(context, PrivilegeChannelPrefs.Channel.DHIZUKU)
                // Through the backend, not the raw API: Dhizuku's
                // isPermissionGranted throws IllegalStateException
                // ("binder haven't been received") while the server
                // connection is still pending; the backend swallows that
                // and this falls through to the next channel.
                && io.github.abdurazaaqmohammed.privilege.backend.DhizukuBackend.get()
                        .isAuthorized(context)) {
            return Backend.DHIZUKU;
        }
        if (PrivilegeChannelPrefs.enabled(context, PrivilegeChannelPrefs.Channel.SHIZUKU)
                && Build.VERSION.SDK_INT >= 23
                && ShizukuManager.ready() || AdbAccess.connected()) {
            return Backend.SHIZUKU;
        }
        return Backend.NONE;
    }

    public static boolean fileOpsOn(Context context) {
        if (context == null) return false;
        // Per-capability resolution, not the shell-routing champion: the
        // channels coexist, and a Dhizuku champion (device-owner shell,
        // no FileOpsCap) must never shadow the Root/Shizuku file engines.
        if (canUseRoot(context)) return true;
        return canUseShizuku(context);
    }

    /**
     * The file-operations engine to use right now: ROOT when the root
     * channel is on and su is usable, otherwise SHIZUKU when its channel is
     * on with file ops granted, otherwise NONE. Dhizuku never appears here
     * (no FileOpsCap). Unlike the shell-routing {@link #active}, this
     * resolves per capability so coexisting channels never shadow each
     * other's file engines.
     */
    public static Backend fileBackend(Context context) {
        if (context == null) return Backend.NONE;
        if (canUseRoot(context)) return Backend.ROOT;
        if (canUseShizuku(context)) return Backend.SHIZUKU;
        return Backend.NONE;
    }

    public static boolean extractorOn(Context context) {
        if (context == null) return false;
        // Root extractor is a root-channel feature; coexisting channels don't
        // suppress it (it no longer keys off the derived working mode).
        if (!PrivilegeChannelPrefs.enabled(context, PrivilegeChannelPrefs.Channel.ROOT)) return false;
        RootManager rm = RootManager.getInstance(context);
        return rm.isRootMode() && rm.isRootExtractorEnabled();
    }

    /** True when the app uid can fully use the path without an elevated backend. */
    static boolean isDirectlyAccessible(File f) {
        return f != null && f.exists() && f.canRead() && f.canWrite();
    }

    public static boolean needsElevated(Context context, String absPath) {
        if (context == null || absPath == null || absPath.isEmpty()) return false;
        try {
            File f = new File(absPath);
            if (isDirectlyAccessible(f)) return false;
        } catch (Exception ignored) {
        }
        if (!fileOpsOn(context)) return false;
        Backend backend = fileBackend(context);
        if (backend == Backend.ROOT) {
            try {
                return RootManager.getInstance(context).exists(absPath);
            } catch (Exception e) {
                return false;
            }
        }
        if (backend == Backend.SHIZUKU) {
            try {
                return ShizukuManager.exists(context, absPath);
            } catch (Exception e) {
                return false;
            }
        }
        return false;
    }

    public static boolean exists(Context context, String absPath) {
        if (absPath == null) return false;
        try {
            if (new File(absPath).exists()) return true;
        } catch (Exception ignored) {
        }
        Backend backend = fileBackend(context);
        try {
            if (backend == Backend.ROOT) {
                return RootManager.getInstance(context).exists(absPath);
            }
            if (backend == Backend.SHIZUKU) {
                return ShizukuManager.exists(context, absPath);
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /**
     * Existence check through the elevated backend only. Unlike
     * {@link #exists}, it never trusts the app-uid FUSE view: a removal done
     * through /data/media behind FUSE's back can leave a cached dentry that
     * makes {@code File.exists()} still report true for a deleted
     * Android/data path - which showed "delete failed" after a successful
     * elevated delete. Use this to verify the outcome of an elevated delete.
     */
    public static boolean elevatedExists(Context context, String absPath) {
        if (absPath == null) return false;
        Backend backend = fileBackend(context);
        try {
            if (backend == Backend.ROOT) {
                return RootManager.getInstance(context).exists(absPath);
            }
            if (backend == Backend.SHIZUKU) {
                return ShizukuManager.exists(context, absPath);
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static boolean isDirectory(Context context, String absPath) {
        if (absPath == null) return false;
        try {
            File f = new File(absPath);
            if (f.exists() && f.isDirectory()) return true;
        } catch (Exception ignored) {
        }
        Backend backend = fileBackend(context);
        try {
            if (backend == Backend.ROOT) {
                return RootManager.getInstance(context).isDirectory(absPath);
            }
            if (backend == Backend.SHIZUKU) {
                return ShizukuManager.isDirectory(context, absPath);
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static boolean isFile(Context context, String absPath) {
        if (absPath == null) return false;
        try {
            File f = new File(absPath);
            if (f.exists() && f.isFile()) return true;
        } catch (Exception ignored) {
        }
        Backend backend = fileBackend(context);
        try {
            if (backend == Backend.ROOT) {
                return RootManager.getInstance(context).isFile(absPath);
            }
            if (backend == Backend.SHIZUKU) {
                return ShizukuManager.isFile(context, absPath);
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static File[] listWithStat(Context context, String dirPath) {
        Backend backend = fileBackend(context);
        if (backend == Backend.ROOT) {
            return RootManager.getInstance(context).listRootFilesWithStat(dirPath);
        }
        if (backend == Backend.SHIZUKU) {
            return ShizukuManager.listWithStat(context, dirPath);
        }
        return null;
    }

    public static long getSize(Context context, String absPath) {
        Backend backend = fileBackend(context);
        if (backend == Backend.ROOT) {
            return RootManager.getInstance(context).getFileSize(absPath);
        }
        if (backend == Backend.SHIZUKU) {
            return ShizukuManager.getFileSize(context, absPath);
        }
        try {
            return new File(absPath).length();
        } catch (Exception e) {
            return -1;
        }
    }

    public static long getMtime(Context context, String absPath) {
        Backend backend = fileBackend(context);
        if (backend == Backend.ROOT) {
            RootManager.RootEntry e = RootManager.getInstance(context).statEntry(absPath);
            return e != null ? e.lastModified() : 0;
        }
        if (backend == Backend.SHIZUKU) {
            return ShizukuManager.getMtime(context, absPath);
        }
        try {
            return new File(absPath).lastModified();
        } catch (Exception e) {
            return 0;
        }
    }

    public static File stageForRead(Context context, String srcAbsPath) throws IOException {
        if (context == null) throw new IOException("No context");
        if (srcAbsPath == null || !srcAbsPath.startsWith("/")) {
            throw new IOException("Refusing to stage non-absolute path");
        }
        Backend backend = fileBackend(context);
        File dst = newStagingTarget(context, srcAbsPath);
        try {
            stageForRead(context, backend, srcAbsPath, dst);
            RootStaging.registerStaged(srcAbsPath, dst);
            return dst;
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            dst.delete();
            throw e;
        }
    }

    private static File newStagingTarget(Context context, String srcAbsPath) throws IOException {
        File dir = RootStaging.stageDir(context);
        String base = new File(srcAbsPath).getName();
        if (base.isEmpty()) base = "staged_file";
        base = base.replaceAll("[^a-zA-Z0-9_.-]", "_");
        File dst = new File(dir, RootStaging.buildStagedFileName(srcAbsPath, base));
        int dup = 0;
        while (dst.exists() && dup < 100) {
            dst = new File(dir, RootStaging.buildStagedFileName(srcAbsPath, base, dup++));
        }
        return dst;
    }

    private static boolean rootOpsEnabled(Context context) {
        if (context == null) return false;
        RootManager rm = RootManager.getInstance(context);
        // Coexistence: the root file-ops toggle governs the root channel
        // independently of which other channels are on.
        if (!PrivilegeChannelPrefs.enabled(context, PrivilegeChannelPrefs.Channel.ROOT)) return false;
        if (!rm.isRootMode()) return false;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        return prefs.getBoolean("root_file_ops", !prefs.contains("root_file_ops"));
    }

    private static boolean canUseRoot(Context context) {
        try {
            return rootOpsEnabled(context) && RootManager.getInstance(context).isRootAvailable();
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean canUseShizuku(Context context) {
        try {
            if (AdbAccess.connected()) return true;
            RootManager rm = RootManager.getInstance(context);
            // Coexistence: the Shizuku file-ops toggle governs its channel
            // independently of the root channel state.
            if (!PrivilegeChannelPrefs.enabled(context, PrivilegeChannelPrefs.Channel.SHIZUKU)) return false;
            if (!rm.isShizukuMode()) return false;
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
            return prefs.getBoolean("shizuku_file_ops", false) && ShizukuManager.ready();
        } catch (Exception e) {
            return false;
        }
    }

    private static void stageForRead(Context context, Backend backend, String srcAbsPath, File dst) throws IOException {
        if (backend == Backend.ROOT) {
            if (!canUseRoot(context)) {
                throw new IOException("Root file access is disabled or unavailable");
            }
            RootManager rm = RootManager.getInstance(context);
            // No size cap on read staging: the staged copy is a temp file on
            // disk, not an in-memory read, so a big file should simply be
            // copied rather than failing with "File too large for preview".
            try (OutputStream os = new FileOutputStream(dst)) {
                rm.streamFromRoot(srcAbsPath, os, Long.MAX_VALUE);
            } catch (IOException e) {
                //noinspection ResultOfMethodCallIgnored
                dst.delete();
                throw e;
            }
        } else if (backend == Backend.SHIZUKU) {
            if (!canUseShizuku(context)) {
                throw new IOException("Shizuku file access is disabled or unavailable");
            }
            try (OutputStream os = new FileOutputStream(dst)) {
                if (ShizukuManager.isAllowed(srcAbsPath)) {
                    ShizukuManager.streamFrom(context, srcAbsPath, os, Long.MAX_VALUE);
                } else {
                    ShizukuManager.streamFromShell(srcAbsPath, os, Long.MAX_VALUE);
                }
            } catch (IOException e) {
                //noinspection ResultOfMethodCallIgnored
                dst.delete();
                throw e;
            }
        } else {
            throw new IOException("No elevated access enabled");
        }
        if (!dst.isFile() || !dst.canRead()) {
            //noinspection ResultOfMethodCallIgnored
            dst.delete();
            throw new IOException("Staging failed");
        }
    }

    public static void writeBack(Context context, File stagedCopy, String originalAbsPath) throws IOException {
        if (context == null) throw new IOException("No context");
        if (stagedCopy == null || !stagedCopy.isFile()) throw new IOException("Nothing to save");
        if (originalAbsPath == null || !originalAbsPath.startsWith("/")) {
            throw new IOException("Refusing to write non-absolute path");
        }
        Backend backend = fileBackend(context);
        if (backend == Backend.ROOT) {
            if (!canUseRoot(context)) {
                throw new IOException("Root file access is disabled or unavailable");
            }
            RootManager.getInstance(context).streamToRoot(stagedCopy, originalAbsPath);
        } else if (backend == Backend.SHIZUKU) {
            if (!canUseShizuku(context)) {
                throw new IOException("Shizuku file access is disabled or unavailable");
            }
            if (!AdbAccess.connected() && ShizukuManager.isAllowed(originalAbsPath)) {
                ShizukuManager.streamTo(context, stagedCopy, originalAbsPath);
            } else {
                ShizukuManager.streamToShell(stagedCopy, originalAbsPath);
            }
        } else {
            throw new IOException("No elevated access enabled");
        }
    }

    public static void copyFile(Context context, String src, String dest, boolean useElevated) throws IOException {
        if (useElevated) {
            Backend backend = fileBackend(context);
            if (backend == Backend.ROOT) {
                RootManager.getInstance(context).copyFile(src, dest);
                return;
            }
            if (backend == Backend.SHIZUKU) {
                ShizukuManager.copyFile(context, src, dest);
                return;
            }
        }
        FileUtils.copyFile(new File(src), new File(dest));
    }

    public static void copyDir(Context context, String src, String dest, boolean useElevated) throws IOException {
        if (useElevated) {
            Backend backend = fileBackend(context);
            if (backend == Backend.ROOT) {
                RootManager.getInstance(context).copyDir(src, dest);
                return;
            }
            if (backend == Backend.SHIZUKU) {
                ShizukuManager.copyDir(context, src, dest);
                return;
            }
        }
        FileUtils.copyFolder(new File(src), new File(dest));
    }

    /**
     * Moves one path.
     *
     * <p>Uses rename semantics rather than copy+delete: {@code mv} (root and
     * Shizuku) and {@link File#renameTo} are a directory-entry update on the
     * same filesystem, so a 2 GB file moves as fast as a 2 byte one. Only when
     * the two paths are really on different filesystems does this fall back to
     * streaming the bytes.</p>
     */
    public static void move(Context context, String src, String dest, boolean useElevated) throws IOException {
        move(context, src, dest, useElevated, null);
    }

    /**
     * Moves one path, with a pause / cancel token attached.
     *
     * <p>Uses rename semantics rather than copy+delete: {@code mv} (root and
     * Shizuku) and {@link File#renameTo} are a directory-entry update on the
     * same filesystem, so a 2 GB file moves as fast as a 2 byte one. Only when
     * the two paths are really on different filesystems does this fall back to
     * streaming the bytes.</p>
     *
     * @param control optional pause / cancel token; a cancelled {@code mv} is
     *                stopped through the elevated backend that started it
     */
    public static void move(Context context, String src, String dest, boolean useElevated,
                            TransferControl control) throws IOException {
        File from = new File(src);
        File to = new File(dest);
        // Always try the app's own rename first, even in root/Shizuku mode: it
        // is a directory-entry update and needs no shell at all. The elevated
        // backends are the backup for paths this uid cannot touch.
        if (from.renameTo(to)) return;
        if (useElevated) {
            Backend backend = fileBackend(context);
            if (backend == Backend.ROOT) {
                RootManager.getInstance(context).rename(src, dest, control);
                return;
            }
            if (backend == Backend.SHIZUKU) {
                ShizukuManager.rename(context, src, dest);
                return;
            }
        }
        if (control != null) control.checkpoint();
        if (from.isDirectory()) FileUtils.copyFolder(from, to, listenerFor(control));
        else FileUtils.copyFile(from, to, listenerFor(control));
        delete(context, src, false);
    }

    /** Adapts the token to the copy helpers, or null when there is none. */
    private static FileUtils.TransferListener listenerFor(TransferControl control) {
        if (control == null) return null;
        return new FileUtils.TransferListener() {
            @Override public void onFile(File source, File destination) {
            }
            @Override public void onBytes(long count) {
            }
            @Override public void checkpoint() {
                control.checkpoint();
            }
            @Override public TransferControl control() {
                return control;
            }
        };
    }

    /**
     * Moves a whole selection with {@code mv}, one shell round trip per
     * backend. See {@link #move} for why this is not copy+delete.
     */
    public static void moveAll(Context context, List<CopyOp> ops,
                               ShellProgress.Listener progress) throws IOException {
        moveAll(context, ops, progress, null);
    }

    /**
     * Moves a whole selection, with a pause / cancel token attached.
     */
    public static void moveAll(Context context, List<CopyOp> ops,
                               ShellProgress.Listener progress,
                               TransferControl control) throws IOException {
        if (ops == null || ops.isEmpty()) return;
        Backend backend = fileBackend(context);
        if (backend == Backend.ROOT) {
            try {
                boolean ok = NativeRootManager.moveBatch(context, ops,
                        (filesDone, bytesDone, currentItem) -> {
                            if (progress != null) {
                                progress.onProgress((int) Math.min(Integer.MAX_VALUE, filesDone),
                                        bytesDone, currentItem);
                            }
                        }, control);
                if (!ok) throw new NativeCopyException("Native move batch did not complete");
                return;
            } catch (TransferCancelledException | NativeCopyException e) {
                throw e;
            } catch (IOException unavailable) {
                RootManager.getInstance(context).moveAll(ops, progress, control);
            } finally {
                RootManager.getInstance(context).invalidateListCache();
            }
            return;
        }
        if (backend == Backend.SHIZUKU) {
            if (ShizukuShell.isGranted()) {
                try {
                    boolean ok = NativeRootManager.shizukuMoveBatch(context, ops,
                            (filesDone, bytesDone, currentItem) -> {
                                if (progress != null) {
                                    progress.onProgress((int) Math.min(Integer.MAX_VALUE, filesDone),
                                            bytesDone, currentItem);
                                }
                            }, control);
                    if (ok) {
                        for (CopyOp op : ops) {
                            ShizukuListingCache.invalidateTree(op.src);
                            ShizukuListingCache.invalidateTree(op.dest);
                        }
                        return;
                    }
                } catch (TransferCancelledException | NativeCopyException e) {
                    for (CopyOp op : ops) {
                        ShizukuListingCache.invalidateTree(op.src);
                        ShizukuListingCache.invalidateTree(op.dest);
                    }
                    throw e;
                } catch (IOException ignored) {
                }
            }
            ShizukuManager.moveAll(context, ops, progress, control);
            return;
        }
        int files = 0;
        long bytes = 0L;
        for (CopyOp op : ops) {
            move(context, op.src, op.dest, false, control);
            files += Math.max(0, op.files);
            bytes += Math.max(0L, op.bytes);
            if (progress != null) progress.onProgress(files, bytes, op.dest);
        }
    }

    /**
     * Copy that keeps mode, ownership and timestamps. Equivalent to a copy
     * followed by {@link #preserveTime}, but for the root backend it is a single
     * {@code cp -pf} instead of a copy plus a stat plus a {@code touch}, which
     * is what made moving small and empty files feel slow in root mode.
     */
    public static void copyPreserving(Context context, String src, String dest, boolean directory,
                                      boolean useElevated) throws IOException {
        if (useElevated) {
            Backend backend = fileBackend(context);
            if (backend == Backend.ROOT) {
                RootManager rm = RootManager.getInstance(context);
                if (directory) rm.copyDirPreserving(src, dest);
                else rm.copyFilePreserving(src, dest);
                return;
            }
            if (backend == Backend.SHIZUKU) {
                if (directory) ShizukuManager.copyDir(context, src, dest);
                else ShizukuManager.copyFile(context, src, dest);
                preserveTime(context, src, dest);
                return;
            }
        }
        if (directory) FileUtils.copyFolder(new File(src), new File(dest));
        else FileUtils.copyFile(new File(src), new File(dest));
        preserveTime(context, src, dest);
    }

    /**
     * Copy that keeps mode, ownership and timestamps for a whole batch. The
     * backend gets one shell process (root) or one command (shizuku shell
     * paths) for the entire selection instead of one per item.
     */
    public static void copyAllPreserving(Context context, List<CopyOp> ops) throws IOException {
        copyAllPreserving(context, ops, null);
    }

    /**
     * Copy that keeps mode, ownership and timestamps for a whole batch. The
     * backend gets one shell process (root) or one command (shizuku shell
     * paths) for the entire selection instead of one per item.
     *
     * @param progress receives per-item counters streamed out of that process
     */
    public static void copyAllPreserving(Context context, List<CopyOp> ops,
                                         ShellProgress.Listener progress) throws IOException {
        copyAllPreserving(context, ops, progress, null);
    }

    /**
     * Copy that keeps mode, ownership and timestamps for a whole batch, with a
     * pause / cancel token attached.
     *
     * @param progress receives per-item counters streamed out of that process
     */
    public static void copyAllPreserving(Context context, List<CopyOp> ops,
                                         ShellProgress.Listener progress,
                                         TransferControl control) throws IOException {
        if (ops == null || ops.isEmpty()) return;
        Backend backend = fileBackend(context);
        if (backend == Backend.ROOT) {
            // Single-process Native I/O Daemon (mpio copy --list) batch path:
            try {
                boolean success = NativeRootManager.copyBatch(context, ops,
                        (filesDone, bytesDone, currentItem) -> {
                            if (progress != null) {
                                progress.onProgress((int) Math.min(Integer.MAX_VALUE, filesDone),
                                        bytesDone, currentItem);
                            }
                        }, control);
                if (!success) throw new NativeCopyException("Native copy batch did not complete");
                return;
            } catch (TransferCancelledException | NativeCopyException e) {
                // An I/O failure is not a missing tool. Never hide it by copying
                // the whole batch again (or letting a partial copy look complete).
                throw e;
            } catch (IOException unavailable) {
                RootManager.getInstance(context).copyAllPreserving(ops, progress, control);
            } finally {
                RootManager.getInstance(context).invalidateListCache();
            }
            return;
        }
        if (backend == Backend.SHIZUKU) {
            if (ShizukuShell.isGranted()) {
                try {
                    boolean success = NativeRootManager.shizukuCopyBatch(context, ops,
                            (filesDone, bytesDone, currentItem) -> {
                                if (progress != null) {
                                    progress.onProgress((int) Math.min(Integer.MAX_VALUE, filesDone),
                                            bytesDone, currentItem);
                                }
                            }, control);
                    if (success) {
                        for (CopyOp op : ops) ShizukuListingCache.invalidateTree(op.dest);
                        return;
                    }
                } catch (TransferCancelledException | NativeCopyException e) {
                    for (CopyOp op : ops) ShizukuListingCache.invalidateTree(op.dest);
                    throw e;
                } catch (IOException ignored) {
                }
            }
            ShizukuManager.copyAllPreserving(context, ops, progress, control);
            return;
        }
        int files = 0;
        long bytes = 0L;
        for (CopyOp op : ops) {
            if (op.directory) FileUtils.copyFolder(new File(op.src), new File(op.dest));
            else FileUtils.copyFile(new File(op.src), new File(op.dest));
            preserveTime(context, op.src, op.dest);
            files += Math.max(0, op.files);
            bytes += Math.max(0L, op.bytes);
            if (progress != null) progress.onProgress(files, bytes);
        }
    }

    /**
     * Counts files and bytes through the active elevated backend, because the
     * app process cannot list paths like {@code /data/data/...}.
     *
     * @return null when no elevated backend is active
     */
    public static FileUtils.MeasureSet measureSetElevated(Context context, List<String> paths) {
        if (paths == null || paths.isEmpty()) return null;
        Backend backend = fileBackend(context);
        try {
            if (backend == Backend.ROOT) {
                FileUtils.MeasureSet nativeSet = NativeRootManager.scan(context, paths);
                if (nativeSet != null && nativeSet.total.files > 0) {
                    return nativeSet;
                }
                return RootManager.getInstance(context).measureSet(paths);
            }
            if (backend == Backend.SHIZUKU) return ShizukuManager.measureSet(context, paths);
        } catch (Exception ignored) {
        }
        return null;
    }

    /**
     * Deletes every path in one round trip when the backend allows it.
     *
     * @return the paths that were handled by the backend.
     */
    public static List<String> deleteAll(Context context, List<String> paths, boolean useElevated) throws IOException {
        return deleteAll(context, paths, useElevated, null);
    }

    public static List<String> deleteAll(Context context, List<String> paths, boolean useElevated,
                                         ShellProgress.Listener progress) throws IOException {
        if (paths == null || paths.isEmpty()) return new ArrayList<>();
        if (useElevated) {
            Backend backend = fileBackend(context);
            if (backend == Backend.ROOT) {
                List<String> removed = RootManager.getInstance(context).deleteAll(paths, progress);
                RootStaging.purgeForDeletedPaths(context, removed);
                return removed;
            }
            if (backend == Backend.SHIZUKU) {
                ShizukuManager.deleteAll(context, paths, progress);
                RootStaging.purgeForDeletedPaths(context, paths);
                return paths;
            }
        }
        List<String> done = new ArrayList<>();
        for (String path : paths) {
            delete(context, path, false);
            done.add(path);
            if (progress != null) progress.onProgress(done.size(), 0L);
        }
        return done;
    }

    /**
     * Recursive delete that reports one step per entry removed, so the
     * dialog keeps moving instead of jumping from 0% when {@code rm -rf}
     * returns.
     */
    public static void deleteTree(Context context, List<String> paths, boolean useElevated,
                                  ShellProgress.Listener progress) throws IOException {
        deleteTree(context, paths, useElevated, progress, null);
    }

    /**
     * Recursive delete with a pause / cancel token attached.
     */
    public static void deleteTree(Context context, List<String> paths, boolean useElevated,
                                  ShellProgress.Listener progress,
                                  TransferControl control) throws IOException {
        if (paths == null || paths.isEmpty()) return;
        if (useElevated) {
            Backend backend = fileBackend(context);
            if (backend == Backend.ROOT) {
                try {
                    NativeRootManager.delete(context, paths, (itemsDone, bytesDone, currentItem) -> {
                        if (progress != null) {
                            progress.onProgress((int) Math.min(Integer.MAX_VALUE, itemsDone), 0L, currentItem);
                        }
                    }, control);
                } catch (TransferCancelledException | NativeDeleteException failed) {
                    throw failed;
                } catch (IOException unavailable) {
                    // The helper never started. A running destructive batch is
                    // never replayed, and all backends use the same entry unit.
                    RootManager.getInstance(context).deleteTree(paths, progress, control);
                } finally {
                    RootManager.getInstance(context).invalidateListCache();
                }
                RootStaging.purgeForDeletedPaths(context, paths);
                return;
            }
            if (backend == Backend.SHIZUKU) {
                if (ShizukuShell.isGranted()) {
                    try {
                        NativeRootManager.shizukuDelete(context, paths, (itemsDone, bytesDone, currentItem) -> {
                            if (progress != null) progress.onProgress((int) Math.min(Integer.MAX_VALUE, itemsDone), 0L, currentItem);
                        }, control);
                        for (String p : paths) ShizukuListingCache.invalidateTree(p);
                        RootStaging.purgeForDeletedPaths(context, paths);
                        return;
                    } catch (TransferCancelledException | NativeDeleteException failed) {
                        for (String p : paths) ShizukuListingCache.invalidateTree(p);
                        throw failed;
                    } catch (IOException ignored) {
                    }
                }
                ShizukuManager.deleteTree(context, paths, progress, control);
                RootStaging.purgeForDeletedPaths(context, paths);
                return;
            }
        }
        final int[] done = {0};
        FileUtils.TransferListener perEntry = new FileUtils.TransferListener() {
            @Override
            public void onFile(File source, File destination) {
                if (source == null) return;
                ++done[0];
                if (progress != null) progress.onProgress(done[0], 0L, source.getName());
            }

            @Override
            public void onBytes(long count) {
            }

            @Override
            public void checkpoint() {
                // The plain delete path honours the same pause / cancel token.
                if (control != null) control.checkpoint();
            }
        };
        try {
            NativeRootManager.localDelete(context, paths, (itemsDone, bytesDone, currentItem) -> {
                if (progress != null) {
                    progress.onProgress((int) Math.min(Integer.MAX_VALUE, itemsDone), 0L, currentItem);
                }
            }, control);
            invalidateTreeCaches(context, paths);
            RootStaging.purgeForDeletedPaths(context, paths);
            return;
        } catch (TransferCancelledException | NativeDeleteException failed) {
            invalidateTreeCaches(context, paths);
            throw failed;
        } catch (IOException ignored) {
            // Native helper could not start locally; fall back to parallel Java deletion.
        }
        try {
            for (String path : paths) {
                if (!FileUtils.deleteTreeParallel(new File(path), perEntry)) throw new IOException("Cannot delete " + path);
            }
        } finally {
            invalidateTreeCaches(context, paths);
        }
        RootStaging.purgeForDeletedPaths(context, paths);
    }

    private static void invalidateTreeCaches(Context context, List<String> paths) {
        if (paths == null || paths.isEmpty()) return;
        RootManager root = context != null ? RootManager.getInstance(context) : null;
        for (String path : paths) {
            if (path == null || path.isEmpty()) continue;
            if (root != null) root.invalidateTree(path);
            ShizukuListingCache.invalidateTree(path);
        }
    }

    /** Directories under {@code paths}; the unit {@link #deleteTree} counts in. */
    public static int countDirsElevated(Context context, List<String> paths) {
        if (paths == null || paths.isEmpty()) return 0;
        Backend backend = fileBackend(context);
        try {
            if (backend == Backend.ROOT) return RootManager.getInstance(context).countDirs(paths);
            if (backend == Backend.SHIZUKU) return ShizukuManager.countDirs(context, paths);
        } catch (Exception ignored) {
        }
        return 0;
    }

    public static void mkdir(Context context, String path, boolean useElevated) throws IOException {
        if (useElevated) {
            Backend backend = fileBackend(context);
            if (backend == Backend.ROOT) {
                RootManager.getInstance(context).mkdir(path);
                return;
            }
            if (backend == Backend.SHIZUKU) {
                ShizukuManager.mkdir(context, path);
                return;
            }
        }
        File dir = new File(path);
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) throw new IOException("mkdir failed");
    }

    public static void delete(Context context, String path, boolean useElevated) throws IOException {
        if (useElevated) {
            Backend backend = fileBackend(context);
            if (backend == Backend.ROOT) {
                RootManager.getInstance(context).delete(path);
                RootStaging.purgeForDeletedPath(context, path);
                return;
            }
            if (backend == Backend.SHIZUKU) {
                ShizukuManager.delete(context, path);
                RootStaging.purgeForDeletedPath(context, path);
                return;
            }
        }
        deletePlainRecursive(new File(path));
        RootStaging.purgeForDeletedPath(context, path);
    }

    private static void deletePlainRecursive(File f) throws IOException {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deletePlainRecursive(k);
        }
        if (!f.delete() && f.exists()) throw new IOException("delete failed");
    }

    public static void rename(Context context, String oldPath, String newPath, boolean useElevated) throws IOException {
        // Prefer direct FUSE rename first (mirroring move()) so /storage/emulated/0
        // updates go through /dev/fuse instead of mpio's /data/media bypass, which
        // can leave stale kernel FUSE i_size on Android 15.
        if (new File(oldPath).renameTo(new File(newPath))) return;
        if (useElevated) {
            Backend backend = fileBackend(context);
            if (backend == Backend.ROOT) {
                RootManager.getInstance(context).rename(oldPath, newPath);
                return;
            }
            if (backend == Backend.SHIZUKU) {
                ShizukuManager.rename(context, oldPath, newPath);
                return;
            }
        }
        throw new IOException("rename failed");
    }

    public static void touch(Context context, String path, boolean useElevated) throws IOException {
        if (useElevated) {
            Backend backend = fileBackend(context);
            if (backend == Backend.ROOT) {
                RootManager.getInstance(context).touch(path);
                return;
            }
            if (backend == Backend.SHIZUKU) {
                ShizukuManager.touch(context, path);
                return;
            }
        }
        File f = new File(path);
        if (!FileUtils.createNewFile(f) && !f.exists()) throw new IOException("touch failed");
    }

    public static ShellSession.ShellResult execute(Context context, String command, int timeout) {
        Backend backend = active(context);
        if (backend == Backend.ROOT) return RootManager.getInstance(context).execute(command, timeout);
        return new ShellSession.ShellResult(-1, "", "No shell backend enabled");
    }

    public static boolean touchMtime(Context context, String path, long millis) {
        try {
            if (new File(path).setLastModified(millis)) return true;
        } catch (Exception ignored) {
        }
        try {
            Backend backend = fileBackend(context);
            if (backend == Backend.ROOT) {
                if (NativeRootManager.rootTouch(context, path, millis)) return true;
                long secs = millis / 1000L;
                return RootManager.getInstance(context)
                        .execute("touch -d @" + secs + " " + ShellQuote.escapeShellArg(path), 10)
                        .isSuccess();
            }
            if (backend == Backend.SHIZUKU) {
                if (ShizukuManager.isAllowed(path)) {
                    ShizukuManager.touchMtime(context, path, millis);
                    return true;
                }
                return ShizukuManager.touchMtimeShell(path, millis);
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static long dirSize(Context context, String path) {
        if (path == null || path.isEmpty()) return -1;
        try {
            Backend backend = fileBackend(context);
            if (backend == Backend.ROOT) {
                long fast = NativeRootManager.dirSize(context, path, 3500L);
                if (fast >= 0 || fast == NativeRootManager.DIR_SIZE_TIMED_OUT) {
                    return fast;
                }
                RootManager rm = RootManager.getInstance(context);
                String safeCmd = "timeout 5 du -sk " + ShellQuote.escapeShellArg(path) + " 2>/dev/null || du -sk " + ShellQuote.escapeShellArg(path) + " 2>/dev/null";
                ShellSession.ShellResult r = rm.executeFs(safeCmd, 5);
                if (r == null || !r.isSuccess() || r.output() == null || r.output().trim().isEmpty()) {
                    r = rm.execute(safeCmd, 5);
                }
                if (r != null && r.isSuccess() && r.output() != null && !r.output().trim().isEmpty()) {
                    String firstToken = r.output().trim().split("\\s+")[0].trim();
                    try {
                        long kb = Long.parseLong(firstToken);
                        if (kb >= 0) return kb * 1024L;
                    } catch (NumberFormatException ignored) {}
                }
                return -1;
            }
            if (backend == Backend.SHIZUKU) {
                return ShizukuManager.dirSize(context, path);
            }
        } catch (Exception ignored) {
        }
        return -1;
    }

    public static Map<String, Long> dirSizeTree(Context context, String path) {
        Map<String, Long> map = new HashMap<>();
        if (path == null || path.isEmpty()) return map;
        try {
            Backend backend = fileBackend(context);
            if (backend == Backend.ROOT) {
                File[] siblings = RootManager.getInstance(context).listRootFilesWithStat(path);
                if (siblings != null) {
                    List<String> directories = new ArrayList<>();
                    for (File sibling : siblings) if (sibling.isDirectory()) directories.add(sibling.getAbsolutePath());
                    if (directories.isEmpty()) return map;
                    map.putAll(NativeRootManager.sizes(context, directories, 5000));
                    if (!map.isEmpty()) return map;
                }
                RootManager rm = RootManager.getInstance(context);
                String safeCmd = "timeout 5 du -d 1 -k " + ShellQuote.escapeShellArg(path) + " 2>/dev/null || du -d 1 -k " + ShellQuote.escapeShellArg(path) + " 2>/dev/null";
                ShellSession.ShellResult r = rm.executeFs(safeCmd, 5);
                if (r == null || !r.isSuccess() || r.output() == null || r.output().trim().isEmpty()) {
                    r = rm.execute(safeCmd, 5);
                }
                if (r != null && r.isSuccess() && r.output() != null && !r.output().trim().isEmpty()) {
                    String[] lines = r.output().split("\n");
                    for (String line : lines) {
                        line = line.trim();
                        if (line.isEmpty()) continue;
                        String[] parts = line.split("\\s+", 2);
                        if (parts.length == 2) {
                            try {
                                long kb = Long.parseLong(parts[0].trim());
                                String p = parts[1].trim();
                                if (kb >= 0 && !p.isEmpty()) {
                                    map.put(p, kb * 1024L);
                                }
                            } catch (NumberFormatException ignored) {}
                        }
                    }
                }
                return map;
            }
            if (backend == Backend.SHIZUKU) {
                Map<String, Long> shizukuMap = ShizukuManager.dirSizeTree(context, path);
                if (shizukuMap != null && !shizukuMap.isEmpty()) {
                    map.putAll(shizukuMap);
                }
            }
        } catch (Exception ignored) {}
        return map;
    }

    public static void warmUp(Context context) {
        try {
            Backend backend = active(context);
            if (backend == Backend.SHIZUKU) {
                ShizukuManager.warmUp(context);
            } else if (backend == Backend.ROOT) {
                RootManager.getInstance(context).kickNsProbe();
            }
        } catch (Exception ignored) {
        }
    }

    public static void uploadFile(Context context, File localSrc, String dstAbs) throws IOException {
        Backend backend = fileBackend(context);
        if (backend == Backend.ROOT) {
            copyFile(context, localSrc.getAbsolutePath(), dstAbs, true);
            return;
        }
        if (backend == Backend.SHIZUKU) {
            ShizukuManager.streamTo(context, localSrc, dstAbs);
            return;
        }
        throw new IOException("No elevated access enabled");
    }

    public static void stageFile(Context context, String srcAbs, File dst) throws IOException {
        if (SafFs.isSafPath(srcAbs)) {
            // A provider document: stream it into the staging copy through the
            // ContentResolver; no elevated backend is involved.
            SafFs.init(context);
            SafFs.copyToRecursive(SafFs.statWrap(srcAbs), dst, null);
            return;
        }
        Backend backend = fileBackend(context);
        if (backend == Backend.ROOT) {
            copyFile(context, srcAbs, dst.getAbsolutePath(), true);
            execute(context, "chmod a+r " + ShellQuote.escapeShellArg(dst.getAbsolutePath()), 30);
            preserveTime(context, srcAbs, dst.getAbsolutePath());
            return;
        }
        if (backend == Backend.SHIZUKU) {
            File parent = dst.getParentFile();
            if (parent != null && !parent.isDirectory()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            try (OutputStream os = new FileOutputStream(dst)) {
                ShizukuManager.streamFrom(context, srcAbs, os, Long.MAX_VALUE);
            } catch (IOException e) {
                //noinspection ResultOfMethodCallIgnored
                dst.delete();
                throw e;
            }
            long t = ShizukuManager.getMtime(context, srcAbs);
            if (t > 0) {
                //noinspection ResultOfMethodCallIgnored
                dst.setLastModified(t);
            }
            return;
        }
        throw new IOException("No elevated access enabled");
    }

    public static void stageTree(Context context, String srcAbs, File dst) throws IOException {
        if (SafFs.isSafPath(srcAbs)) {
            SafFs.init(context);
            SafFs.copyToRecursive(SafFs.statWrap(srcAbs), dst, null);
            return;
        }
        Backend backend = fileBackend(context);
        if (backend == Backend.ROOT) {
            copyDir(context, srcAbs, dst.getAbsolutePath(), true);
            execute(context, "chmod -R a+rX " + ShellQuote.escapeShellArg(dst.getAbsolutePath()), 30);
            return;
        }
        if (backend == Backend.SHIZUKU) {
            stageTreeShizuku(context, srcAbs, dst, new java.util.HashSet<>(), 0);
            return;
        }
        throw new IOException("No elevated access enabled");
    }

    private static void stageTreeShizuku(Context context, String srcAbs, File dst,
                                         java.util.Set<String> visitedDirs, int depth) throws IOException {
        if (depth > 64) return;
        String cleanSrc = PathGuards.normalizePath(srcAbs);
        if (cleanSrc.isEmpty()) cleanSrc = srcAbs;
        if (!visitedDirs.add(cleanSrc)) return;

        File[] kids = ShizukuManager.listWithStat(context, srcAbs);
        if (kids == null) throw new IOException("Cannot list " + srcAbs);
        if (!dst.isDirectory() && !dst.mkdirs() && !dst.isDirectory()) {
            throw new IOException("Cannot create staging dir");
        }
        String base = srcAbs.endsWith("/") && srcAbs.length() > 1
                ? srcAbs.substring(0, srcAbs.length() - 1) : srcAbs;
        for (File k : kids) {
            String childPath = "/".equals(base) ? "/" + k.getName() : base + "/" + k.getName();
            File d = new File(dst, k.getName());
            if (k.isDirectory()) {
                if (k instanceof ShizukuFile sf && sf.isLink()) {
                    // Skip symlinked directories to avoid copying outside target trees or looping.
                    continue;
                }
                stageTreeShizuku(context, childPath, d, visitedDirs, depth + 1);
            } else {
                stageFile(context, childPath, d);
            }
        }
    }

    /**
     * Whether an elevated backend is enabled, answered from preferences only.
     *
     * <p>{@link #fileOpsOn} also probes the device (a {@code su} spawn, a
     * Shizuku ping). Callers that run on a provider thread only need the
     * setting, and paying a shell round trip there turns one folder open into a
     * visible stall.
     */
    public static boolean fileOpsConfigured(Context context) {
        if (context == null) return false;
        // Per-channel decision, not the derived legacy mode: root and
        // Shizuku coexist, and either one with its file-ops preference on
        // is enough. The Dhizuku device-owner shell cannot do file ops.
        if (AdbAccess.connected() || rootOpsEnabled(context)) return true;
        if (PrivilegeChannelPrefs.enabled(context, PrivilegeChannelPrefs.Channel.SHIZUKU)) {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
            if (prefs.getBoolean("shizuku_file_ops", false)) return true;
        }
        return false;
    }

    /**
     * True when root or Shizuku can copy paths this app uid cannot reach.
     *
     * <p>Android/{data,obb,media} are readable only by root or the shell user, so
     * a copy that mixes them with ordinary folders has to be handed to root/{@code mpio}
     * or {@code cp} rather than pulled through the cache one file at a time.
     */
    public static boolean shellCopyOn(Context context) {
        if (context == null) return false;
        try {
            Backend backend = fileBackend(context);
            if (backend == Backend.ROOT) {
                return rootOpsEnabled(context);
            }
            if (backend == Backend.SHIZUKU) {
                return ShizukuShell.isGranted();
            }
            return false;
        } catch (Throwable e) {
            return false;
        }
    }

    /** True when {@code f} is a path only the shell, not this uid, can touch. */
    private static boolean isShellOnlyPath(File f) {
        if (f == null) return false;
        try {
            if (ShizukuFile.isShizukuPath(f)) return true;
            return PathGuards.isRootOnlyPath(f.getAbsolutePath());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Whether copying {@code src} to {@code dest} must run in the shell.
     *
     * <p>Streaming such a path through {@link FileUtils} first materialises a
     * cache copy with its own shell process, so the data crosses the pipe twice
     * and every file costs a process spawn: exactly what made copying out of
     * Android/data feel slower than a native file manager.
     */
    public static boolean needsShellCopy(Context context, File src, File dest) {
        if (!shellCopyOn(context)) return false;
        return isShellOnlyPath(src) || isShellOnlyPath(dest);
    }

    /** True when the path is reachable only through root or Shizuku. */
    public static boolean needsShellAccess(Context context, String absPath) {
        if (context == null || absPath == null || absPath.isEmpty()) return false;
        if (needsElevated(context, absPath)) return true;
        try {
            if (ShizukuFile.isRestrictedAndroidDataPath(absPath)) {
                // File reachability, not the shell champion: Dhizuku must
                // not make Android/data look reachable.
                return fileBackend(context) != Backend.NONE;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** Opens a seekable document descriptor, staging privileged reads privately. */
    public static ParcelFileDescriptor openReadFd(Context context, String absPath) throws IOException {
        return openReadFd(context, absPath, null);
    }

    public static ParcelFileDescriptor openReadFd(Context context, String absPath,
                                                android.os.CancellationSignal signal) throws IOException {
        if (signal != null) signal.throwIfCanceled();
        if (absPath == null || !absPath.startsWith("/")) {
            throw new IOException("Refusing to open non-absolute path");
        }
        File f = new File(absPath);
        if (f.isFile() && f.canRead()) {
            return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
        }
        Backend backend = fileBackend(context);
        if (backend == Backend.ROOT) {
            if (!canUseRoot(context)) {
                throw new IOException("Root file access is disabled or unavailable");
            }
            RootManager rm = RootManager.getInstance(context);
            return DocumentReadCache.open(context.getCacheDir(), signal,
                    out -> rm.streamFromRoot(absPath, out, Long.MAX_VALUE));
        }
        if (backend == Backend.SHIZUKU) {
            if (!canUseShizuku(context)) {
                throw new IOException("Shizuku file access is disabled or unavailable");
            }
            return DocumentReadCache.open(context.getCacheDir(), signal,
                    out -> ShizukuManager.streamFrom(context, absPath, out, Long.MAX_VALUE));
        }
        throw new IOException("Not readable: " + absPath);
    }

    public static void preserveTime(Context context, String srcAbs, String dstAbs) {
        try {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
            if (!prefs.getBoolean("preserve_mtime", true)) return;
            long t = 0;
            try {
                t = new File(srcAbs).lastModified();
            } catch (Exception ignored) {
            }
            if (t <= 0) t = getMtime(context, srcAbs);
            if (t <= 0) return;
            File dst = new File(dstAbs);
            if (dst.exists() && dst.canWrite()) {
                //noinspection ResultOfMethodCallIgnored
                dst.setLastModified(t);
                return;
            }
            Backend backend = fileBackend(context);
            if (backend == Backend.ROOT) {
                if (NativeRootManager.rootTouch(context, dstAbs, t)) return;
                RootManager rm = RootManager.getInstance(context);
                long secs = t / 1000L;
                rm.execute("touch -d @" + secs + " " + ShellQuote.escapeShellArg(dstAbs), 10);
            } else if (backend == Backend.SHIZUKU) {
                ShizukuManager.touchMtime(context, dstAbs, t);
            }
        } catch (Exception ignored) {
        }
    }
}
