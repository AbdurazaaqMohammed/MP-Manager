package io.github.abdu.privilege.internal;

import io.github.abdu.privilege.api.ShellProgress;
import io.github.abdu.privilege.api.ShellSession.ShellResult;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.PathGuards;
import io.github.abdu.util.io.SharedStorageCompat;
import io.github.abdu.util.io.TransferControl;
import io.github.abdu.util.text.ShellQuote;
import io.github.abdu.domain.tools.shell.RootShellRules;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

// RootManager root permission, create and delete mutations. Bodies move verbatim from RootManager.
public final class RootFsMutateOps {

    private RootFsMutateOps() {
    }

    public static void chmod(RootManager host, String path, String mode) throws IOException {
        if (!isChmodModeValid(host, mode)) {
            throw new IOException("Invalid chmod mode: " + mode + ". Must be 3-4 octal digits (e.g. 755, 0644)");
        }
        if (NativeRootManager.rootChmod(host.context, path, mode, false)) {
            RootListCacheOps.invalidateListCache(host);
            return;
        }
        ShellResult result = RootExecOps.execute(host, "chmod " + mode + " " + ShellQuote.escapeShellArg(path));
        if (!result.isSuccess()) throw new IOException("chmod failed: " + result.error());
    }

    /**
     * chmod through the mount-namespace probe. Reading a file's mode uses
     * {@link #executeFs} while the old write path used plain {@code execute}, so
     * on devices that need the global namespace the write hit a path the target
     * was not visible at and failed.
     */
    public static void chmodFs(RootManager host, String path, String mode) throws IOException {
        if (!isChmodModeValid(host, mode)) {
            throw new IOException("Invalid chmod mode: " + mode + ". Must be 3-4 octal digits (e.g. 755, 0644)");
        }
        if (NativeRootManager.rootChmod(host.context, path, mode, false)) {
            RootListCacheOps.invalidateListCache(host);
            return;
        }
        ShellResult result = RootExecOps.executeFs(host, "chmod " + mode + " -- " + ShellQuote.escapeShellArg(RootFsInfoOps.emulatedAlias(host, path)), 30);
        if (!result.isSuccess()) {
            // Retry without the namespace and alias in case the probe is wrong here.
            result = RootExecOps.execute(host, "chmod " + mode + " -- " + ShellQuote.escapeShellArg(path), 30);
            if (!result.isSuccess()) throw new IOException("chmod failed: " + result.error());
        }
        RootListCacheOps.invalidateListCache(host);
    }

    public static void chown(RootManager host, String path, String owner, String group) throws IOException {
        String arg;
        if (group != null) {
            if (!isChownOwnerValid(host, owner + ":" + group)) {
                throw new IOException("Invalid owner/group: " + owner + ":" + group);
            }
            arg = owner + ":" + group;
        } else {
            if (!isChownOwnerValid(host, owner)) {
                throw new IOException("Invalid owner: " + owner);
            }
            arg = owner;
        }
        if (NativeRootManager.rootChown(host.context, path, owner, group, false)) {
            RootListCacheOps.invalidateListCache(host);
            return;
        }
        ShellResult result = RootExecOps.execute(host, "chown " + arg + " " + ShellQuote.escapeShellArg(path));
        if (!result.isSuccess()) throw new IOException("chown failed: " + result.error());
    }

    public static void mkdir(RootManager host, String path) throws IOException {
        if (NativeRootManager.rootMkdir(host.context, path)) {
            RootListCacheOps.invalidateListCache(host);
            return;
        }
        ShellResult result = RootExecOps.executeFs(host, "mkdir -p " + ShellQuote.escapeShellArg(path), 30);
        if (!result.isSuccess()) throw new IOException("mkdir failed: " + result.error());
        RootListCacheOps.invalidateListCache(host);
    }

    public static void delete(RootManager host, String path) throws IOException {
        if (path == null || path.isEmpty()) {
            throw new IOException("Refusing to delete empty path");
        }
        if (PathGuards.isPathBlocked(path)) {
            throw new IOException("Blocked: refusing to delete critical path: " + path);
        }
        File file = new File(path);
        if (SharedStorageCompat.canDeleteThroughApp(file) && FileUtils.deleteTree(file, null)) {
            RootListCacheOps.invalidateListCache(host);
            return;
        }
        // The FUSE view of /storage/emulated is frequently unwritable (or not
        // even mounted) for the su shell, while the raw backing directory
        // /data/media/X is - stat/chmod already go through the alias for the
        // same reason. Without it, deletes inside Android/{data,obb,media}
        // failed silently on many ROMs.
        String target = RootFsInfoOps.emulatedAlias(host, path);
        String failure = rmProbe(host, "rm -rf", target, 120);
        if (failure != null) {
            // One retry on the raw path, for setups where the alias does not
            // resolve (e.g. secondary users with a different media node).
            failure = rmProbe(host, "rm -rf", path, 120);
        }
        if (failure != null) throw new IOException("delete failed: " + failure);
        RootListCacheOps.invalidateListCache(host);
    }

    public static void deleteFile(RootManager host, String path) throws IOException {
        if (path == null || path.isEmpty()) {
            throw new IOException("Refusing to delete empty path");
        }
        if (PathGuards.isPathBlocked(path)) {
            throw new IOException("Blocked: refusing to delete critical path: " + path);
        }
        File file = new File(path);
        if (SharedStorageCompat.canDeleteThroughApp(file) && file.delete()) {
            RootListCacheOps.invalidateListCache(host);
            return;
        }
        String target = RootFsInfoOps.emulatedAlias(host, path);
        String failure = rmProbe(host, "rm -f", target, 30);
        if (failure != null) failure = rmProbe(host, "rm -f", path, 30);
        if (failure != null) throw new IOException("delete failed: " + failure);
        RootListCacheOps.invalidateListCache(host);
    }

    /**
     * Runs one {@code rm} followed by an existence probe of the same path.
     *
     * <p>The probe matters because an {@code rm} that silently did nothing (a
     * FUSE denial inside Android/data, a namespace where the target is not
     * visible) still exits 0, so only {@code [ ! -e ]} can tell the two cases
     * apart; the probe reports the @@MPFAIL marker the drain thread forwards.
     *
     * @return null when the path is gone, otherwise the failure detail
     */
    static String rmProbe(RootManager host, String rmKind, String target, int timeoutSeconds) {
        AtomicBoolean probeFailed =
                new AtomicBoolean(false);
        String arg = ShellQuote.escapeShellArg(target);
        ShellResult result = RootExecOps.executeFs(host, rmKind + " -- " + arg
                + " ; [ ! -e " + arg + " ] || echo @@MPFAIL", timeoutSeconds,
                new ShellProgress.Listener() {
                    @Override
                    public void onProgress(int filesDone, long bytesDone) {
                    }

                    @Override
                    public void onFailure() {
                        probeFailed.set(true);
                    }
                });
        if (!result.isSuccess() || probeFailed.get()) {
            return result.error() == null || result.error().isEmpty() ? "path still exists" : result.error();
        }
        return null;
    }

    public static void rename(RootManager host, String oldPath, String newPath) throws IOException {
        rename(host, oldPath, newPath, null);
    }

    /**
     * Moves one path with {@code mv}, with a pause / cancel token attached.
     *
     * <p>The timeout is generous because a cross-filesystem {@code mv} streams
     * the whole payload; the transfer honours {@code control}, so a cancelled
     * move is stopped through the elevated backend instead of waiting for the
     * cap. A non-zero exit after the data landed (a failed preserve step) is
     * not a failure: the filesystem is the truth, not the exit code.
     */
    public static void rename(RootManager host, String oldPath, String newPath, TransferControl control) throws IOException {
        if (control != null) control.checkpoint();
        if (NativeRootManager.rootRename(host.context, oldPath, newPath)) {
            RootListCacheOps.invalidateListCache(host);
            return;
        }
        ShellResult result = RootExecOps.executeFs(host, "mv " + ShellQuote.escapeShellArg(oldPath) + " " + ShellQuote.escapeShellArg(newPath),
                3600, null, control);
        if (!result.isSuccess() && !(RootCopyMoveOps.isGone(host, oldPath) && RootFsInfoOps.exists(host, newPath))) {
            throw new IOException("rename failed: " + result.error());
        }
        RootListCacheOps.invalidateListCache(host);
    }

    public static boolean isChmodModeValid(RootManager host, String mode) {
        return RootShellRules.defaultInstance.isChmodModeValid(mode);
    }

    public static boolean isChownOwnerValid(RootManager host, String owner) {
        return RootShellRules.defaultInstance.isChownOwnerValid(owner);
    }

    public static boolean isRebootModeValid(RootManager host, String mode) {
        return RootShellRules.defaultInstance.isRebootModeValid(mode);
    }
}
