package io.github.abdu.privilege.internal;

import io.github.abdu.privilege.api.ShellProgress;
import io.github.abdu.privilege.api.ShellSession.ShellResult;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.PathGuards;
import io.github.abdu.util.io.SharedStorageCompat;
import io.github.abdu.util.io.TransferControl;
import io.github.abdu.util.text.ShellQuote;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

// RootManager batch delete commands with progress relay. Bodies move verbatim from RootManager.
public final class RootRemoveOps {

    private RootRemoveOps() {
    }

    /**
     * Removes every path in one shell process. Deleting a selection item by
     * item cost one {@code su} spawn each, all serialised behind the same lock,
     * so even a handful of empty files felt slow.
     *
     * <p>Paths are removed in chunks rather than all at once: {@code rm} is
     * cheap to invoke inside an already-running shell, and a marker per chunk
     * is what gives the dialog a moving counter. Failures no longer abort the
     * batch (they are reported through the marker stream), so a single
     * undeletable path cannot leave the rest of the selection behind.
     *
     * @return the paths that were actually removed.
     */
    public static List<String> deleteAll(RootManager host, List<String> paths) throws IOException {
        return deleteAll(host, paths, null);
    }

    public static List<String> deleteAll(RootManager host, List<String> paths, ShellProgress.Listener progress) throws IOException {
        return deleteAll(host, paths, progress, null);
    }

    /**
     * Deletes a batch, with a pause / cancel token attached to the shell.
     */
    public static List<String> deleteAll(RootManager host, List<String> paths, ShellProgress.Listener progress,
                                  TransferControl control) throws IOException {
        List<String> targets = new ArrayList<>();
        for (String path : paths) {
            if (path == null || path.isEmpty()) continue;
            if (PathGuards.isPathBlocked(path))
                throw new IOException("Blocked: refusing to delete critical path: " + path);
            targets.add(path);
        }
        if (targets.isEmpty()) return targets;

        List<String> allTargets = targets;
        int[] sharedDone = {0};
        targets = deleteSharedPaths(host, targets, progress, control, sharedDone, false);
        if (targets.isEmpty()) {
            RootListCacheOps.invalidateListCache(host);
            return allTargets;
        }

        final int chunk = 32;
        final AtomicBoolean failed =
                new AtomicBoolean(false);
        ShellProgress.Listener relay = new ShellProgress.Listener() {
            @Override
            public void onProgress(int filesDone, long bytesDone) {
                if (progress != null) progress.onProgress(filesDone, bytesDone);
            }

            @Override
            public void onFailure() {
                failed.set(true);
                if (progress != null) progress.onFailure();
            }
        };

        StringBuilder cmd = new StringBuilder(ShellProgress.reportPid());
        int done = 0;
        for (int i = 0; i < targets.size(); i += chunk) {
            int end = Math.min(targets.size(), i + chunk);
            cmd.append(" ; rm -rf --");
            for (int j = i; j < end; j++) cmd.append(' ').append(ShellQuote.escapeShellArg(targets.get(j)));
            cmd.append(ShellProgress.reportFailure());
            done = sharedDone[0] + end;
            cmd.append(ShellProgress.reportAlways(done, 0L));
        }
        ShellResult result = RootExecOps.executeFs(host, cmd.toString(), Math.max(30, targets.size() * 30), relay, control);
        if (failed.get() || !result.isSuccess()) {
            throw new IOException("delete failed: " + result.error());
        }
        RootListCacheOps.invalidateListCache(host);
        return allTargets;
    }

    /** Leave public-storage deletions in the app's FUSE view; root-only paths stay native. */
    public static List<String> deleteSharedPaths(RootManager host, List<String> paths, ShellProgress.Listener progress,
                                          TransferControl control, int[] done, boolean countDirs) {
        List<String> remaining = new ArrayList<>();
        FileUtils.TransferListener listener = new FileUtils.TransferListener() {
            @Override public void onFile(File source, File destination) {
                if (countDirs) {
                    if (progress != null) progress.onProgress(++done[0], 0L);
                    else done[0]++;
                }
            }
            @Override public void onBytes(long count) {
            }
            @Override public void checkpoint() {
                if (control != null) control.checkpoint();
            }
        };
        for (String path : paths) {
            if (control != null) control.checkpoint();
            File file = new File(path);
            if (SharedStorageCompat.canDeleteThroughApp(file) && FileUtils.deleteTreeParallel(file, listener)) {
                if (!countDirs) {
                    if (progress != null) progress.onProgress(++done[0], 0L);
                    else done[0]++;
                }
            } else {
                remaining.add(path);
            }
        }
        return remaining;
    }

    /**
     * Deletes each path recursively, reporting progress as it goes.
     *
     * <p>Fallback when mpio cannot start: count a root's entries, then delete
     * that root in one rm invocation. Public storage stays in the app's FUSE
     * view and reports each successful unlink. Counters use the same entry unit
     * as mpio, without replaying successful roots or spawning rm per directory.
     *
     * <p>Markers here carry the entry delta per root; the relay turns them
     * back into a running total for the caller.
     *
     * @return the paths that were removed.
     */
    public static List<String> deleteTree(RootManager host, List<String> paths, ShellProgress.Listener progress) throws IOException {
        return deleteTree(host, paths, progress, null);
    }

    /**
     * Deletes each path recursively, with a pause / cancel token attached.
     */
    public static List<String> deleteTree(RootManager host, List<String> paths, ShellProgress.Listener progress,
                                   TransferControl control) throws IOException {
        List<String> targets = new ArrayList<>();
        for (String path : paths) {
            if (path == null || path.isEmpty()) continue;
            if (PathGuards.isPathBlocked(path))
                throw new IOException("Blocked: refusing to delete critical path: " + path);
            targets.add(path);
        }
        if (targets.isEmpty()) return targets;

        final int[] done = {0};
        List<String> allTargets = targets;
        targets = deleteSharedPaths(host, targets, progress, control, done, true);
        if (targets.isEmpty()) {
            RootListCacheOps.invalidateListCache(host);
            return allTargets;
        }
        final AtomicBoolean failed =
                new AtomicBoolean(false);
        ShellProgress.Listener relay = new ShellProgress.Listener() {
            @Override
            public void onProgress(int delta, long bytesDone) {
                if (delta > 0) done[0] += delta;
                if (progress != null) progress.onProgress(done[0], 0L);
            }

            @Override
            public void onFailure() {
                failed.set(true);
                if (progress != null) progress.onFailure();
            }
        };

        StringBuilder cmd = new StringBuilder(ShellProgress.reportPid());
        for (String path : targets) {
            // Delete through the /data/media alias (see {@link #delete}): the
            // FUSE view often rejects even the root shell inside Android/data.
            String arg = ShellQuote.escapeShellArg(RootFsInfoOps.emulatedAlias(host, path));
            // Count the entries once and unlink in one command. A per-directory
            // rm process (and a final repeat sweep) was very slow for large trees.
            cmd.append(" ; n=$(find ").append(arg).append(" 2>/dev/null | wc -l)")
                    .append(" ; rm -rf -- ").append(arg)
                    .append(" ; [ $? -eq 0 ] && [ ! -e ").append(arg).append(" ] && [ ! -L ").append(arg)
                    .append(" ] && echo @@MPPROG \"$n\" 0 || echo @@MPFAIL");
        }
        ShellResult result = RootExecOps.executeFs(host, cmd.toString(), Math.max(120, targets.size() * 60), relay, control);
        if (failed.get() || !result.isSuccess()) throw new IOException("delete failed: " + result.error());
        RootListCacheOps.invalidateListCache(host);
        return allTargets;
    }
}
