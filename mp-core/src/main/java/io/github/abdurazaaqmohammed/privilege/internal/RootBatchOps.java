package io.github.abdurazaaqmohammed.privilege.internal;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeChannelPrefsPort.Channel;
import io.github.abdurazaaqmohammed.privilege.api.WorkingModePrefsPort;
import io.github.abdurazaaqmohammed.util.misc.CorePortsHolder;
import io.github.abdurazaaqmohammed.privilege.api.FileOpsSession.CopyOp;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession.ShellResult;
import io.github.abdurazaaqmohammed.privilege.internal.PrivilegedInstaller;

import io.github.abdurazaaqmohammed.privilege.internal.RootFile;
import io.github.abdurazaaqmohammed.privilege.internal.ShellBatchControl;
import io.github.abdurazaaqmohammed.privilege.internal.ShellProcess;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuManager;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.io.SharedStorageCompat;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.text.PackageGuards;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.os.ParcelFileDescriptor;
import androidx.preference.PreferenceManager;
import android.text.TextUtils;
import android.util.LruCache;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.tools.shell.RootPathRules;
import io.github.abdurazaaqmohammed.domain.tools.shell.RootShellRules;

/** W-13 RM chain pass D (R12-R14): batch copy/move/delete/measure extracted from RootManager. Collaborator holds back-ref {@code rm}. Bodies byte-identical modulo rm.-qualification of shell members. */
final class RootBatchOps {
    private final RootManager rm;

    RootBatchOps(RootManager manager) {
        this.rm = manager;
    }

    /**
     * Runs every copy in one shell process. Copying item by item cost one
     * {@code su} spawn each, all serialised behind the same rm.lock, so even a
     * handful of small files felt slow.
     *
     * <p>Each op appends a {@link ShellProgress} marker with the running totals,
     * so the batch stays a single process while the UI still gets a number after
     * every item instead of one jump at the end.
     */
    public void copyAllPreserving(List<CopyOp> ops) throws IOException {
        copyAllPreserving(ops, null);
    }

    public void copyAllPreserving(List<CopyOp> ops, ShellProgress.Listener progress) throws IOException {
        copyAllPreserving(ops, progress, null);
    }

    /**
     * Copies a batch, with a pause / cancel token attached to the shell.
     */
    public void copyAllPreserving(List<CopyOp> ops, ShellProgress.Listener progress,
                                   TransferControl control) throws IOException {
        runBatch(ops, progress, control, false);
    }

    /**
     * Shared batch core for {@code copyAllPreserving} and {@code moveAll}.
     * {@code move} selects the {@code mv -f} verb, the source critical-path
     * guard and the filesystem-truth failure check; the emitted command
     * sequence is identical to the previous per-method bodies.
     */
    private void runBatch(List<CopyOp> ops, ShellProgress.Listener progress,
                          TransferControl control, boolean move) throws IOException {
        if (ops == null || ops.isEmpty()) return;
        // The batch reports its own process id first, so the app can signal it.
        StringBuilder cmd = new StringBuilder(ShellProgress.reportPid());
        int count = 0;
        int timeout = 0;
        int filesDone = 0;
        long bytesDone = 0L;
        for (CopyOp op : ops) {
            String src = op.src;
            String dest = op.dest;
            if (src == null || dest == null || src.isEmpty() || dest.isEmpty() || src.equals(dest)) continue;
            if (move && PathGuards.isPathBlocked(src)) {
                throw new IOException("Blocked: refusing to move critical path: " + src);
            }
            cmd.append(" && ");
            if (op.destExists && op.directory && !PathGuards.isPathBlocked(dest)) {
                cmd.append("rm -rf -- ").append(ShellQuote.escapeShellArg(dest)).append(" && ");
            }
            String parent = new File(dest).getParent();
            if (parent != null) cmd.append("mkdir -p ").append(ShellQuote.escapeShellArg(parent)).append(" && ");
            cmd.append(move ? "mv -f -- " : op.directory ? "cp -rpf -- " : "cp -pf -- ")
                    .append(ShellQuote.escapeShellArg(src)).append(' ').append(ShellQuote.escapeShellArg(dest));
            filesDone += Math.max(0, op.files);
            bytesDone += Math.max(0L, op.bytes);
            cmd.append(ShellProgress.report(filesDone, bytesDone));
            count++;
            // The batch is killed when this expires and its work is thrown
            // away, so the budget must cover what the payload really needs:
            // per-item handling plus a conservative 10 MB/s of transfer time.
            timeout += (int) Math.max(op.directory ? 120 : 60, op.bytes / (10L * 1024 * 1024));
        }
        if (count == 0) return;
        ShellResult result = rm.executeFs(cmd.toString(), Math.max(60, timeout), progress, control);
        if (!result.isSuccess() && !(move && moveCompletedDespiteError(ops))) {
            throw new IOException((move ? "move failed: " : "copy failed: ") + result.error());
        }
        rm.invalidateListCache();
    }

    /**
     * Moves a whole selection in one {@code su} round trip.
     *
     * <p>{@code mv} is a rename on the same filesystem — instant, whatever the
     * size of the tree — and falls back to copy+unlink by itself across
     * filesystems, which is exactly move semantics. The previous approach
     * (copy preserving + delete) streamed every byte even for a rename inside
     * one folder.</p>
     */
    public void moveAll(List<CopyOp> ops, ShellProgress.Listener progress) throws IOException {
        moveAll(ops, progress, null);
    }

    /**
     * Moves a batch, with a pause / cancel token attached to the shell.
     */
    public void moveAll(List<CopyOp> ops, ShellProgress.Listener progress,
                        TransferControl control) throws IOException {
        runBatch(ops, progress, control, true);
    }

    /**
     * True when a "failed" {@code mv} batch actually landed.
     *
     * <p>{@code mv} across filesystems copies, unlinks the source and can still
     * exit non-zero afterwards (a failed preserve step, a late stat error), and
     * on a full disk it may fail while a partial destination sits next to an
     * intact source. The exit code alone cannot tell those apart, and treating
     * a completed move as failed makes the caller's fallback recycle the good
     * destination and re-copy from a source that no longer exists — observed as
     * a moved file "disappearing" into the recycle bin. Trusting the filesystem
     * state is the only reliable signal: every source gone and every
     * destination present means the batch succeeded.
     */
    private boolean moveCompletedDespiteError(List<CopyOp> ops) {
        if (ops == null || ops.isEmpty()) return false;
        for (CopyOp op : ops) {
            String src = op.src;
            String dest = op.dest;
            if (src == null || dest == null || src.isEmpty() || dest.isEmpty() || src.equals(dest)) continue;
            // Complete only when the source is gone AND the destination is there.
            // A partial failure (source intact, partial destination) and a batch
            // that never started both read as "not moved" and stay failures.
            if (rm.exists(src) || !rm.exists(dest)) return false;
        }
        return true;
    }

    /**
     * Removes every path in one shell process. Deleting a selection item by
     * item cost one {@code su} spawn each, all serialised behind the same rm.lock,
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
    public List<String> deleteAll(List<String> paths) throws IOException {
        return deleteAll(paths, null);
    }

    public List<String> deleteAll(List<String> paths, ShellProgress.Listener progress) throws IOException {
        return deleteAll(paths, progress, null);
    }

    /**
     * Deletes a batch, with a pause / cancel token attached to the shell.
     */
    public List<String> deleteAll(List<String> paths, ShellProgress.Listener progress,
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
        targets = deleteSharedPaths(targets, progress, control, sharedDone, false);
        if (targets.isEmpty()) {
            rm.invalidateListCache();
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
        ShellResult result = rm.executeFs(cmd.toString(), Math.max(30, targets.size() * 30), relay, control);
        if (failed.get() || !result.isSuccess()) {
            throw new IOException("delete failed: " + result.error());
        }
        rm.invalidateListCache();
        return allTargets;
    }

    /** Leave public-storage deletions in the app's FUSE view; root-only paths stay native. */
    private List<String> deleteSharedPaths(List<String> paths, ShellProgress.Listener progress,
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
    public List<String> deleteTree(List<String> paths, ShellProgress.Listener progress) throws IOException {
        return deleteTree(paths, progress, null);
    }

    /**
     * Deletes each path recursively, with a pause / cancel token attached.
     */
    public List<String> deleteTree(List<String> paths, ShellProgress.Listener progress,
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
        targets = deleteSharedPaths(targets, progress, control, done, true);
        if (targets.isEmpty()) {
            rm.invalidateListCache();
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
            String arg = ShellQuote.escapeShellArg(RootManager.emulatedAlias(path));
            // Count the entries once and unlink in one command. A per-directory
            // rm process (and a final repeat sweep) was very slow for large trees.
            cmd.append(" ; n=$(find ").append(arg).append(" 2>/dev/null | wc -l)")
                    .append(" ; rm -rf -- ").append(arg)
                    .append(" ; [ $? -eq 0 ] && [ ! -e ").append(arg).append(" ] && [ ! -L ").append(arg)
                    .append(" ] && echo @@MPPROG \"$n\" 0 || echo @@MPFAIL");
        }
        ShellResult result = rm.executeFs(cmd.toString(), Math.max(120, targets.size() * 60), relay, control);
        if (failed.get() || !result.isSuccess()) throw new IOException("delete failed: " + result.error());
        rm.invalidateListCache();
        return allTargets;
    }

    /**
     * Number of directories under {@code paths}, which is the unit
     * {@link #deleteTree} reports in.
     */
    public int countDirs(List<String> paths) {
        if (paths == null || paths.isEmpty()) return 0;
        StringBuilder cmd = new StringBuilder("echo @@MPDIRS $(");
        cmd.append("find");
        // Same alias {@link #deleteTree} walks, so the dialog is sized by the
        // same tree the delete actually sees.
        for (String p : paths) cmd.append(' ').append(ShellQuote.escapeShellArg(RootManager.emulatedAlias(p)));
        cmd.append(" -type d 2>/dev/null | wc -l)");
        ShellResult r = rm.executeFs(cmd.toString(), Math.max(30, paths.size() * 20));
        return ShellMarkerOps.parseCountMarker(r, "@@MPDIRS");
    }

    /**
     * Counts files and totals bytes across {@code paths} using the root shell,
     * because the app process cannot list them.
     *
     * <p>{@code du -sk} is used rather than {@code -sb}: every Android toolbox
     * ships {@code -s} and {@code -k}, while {@code -b} is not universal, and a
     * progress denominator does not need byte-exact disk usage.
     */
    public FileUtils.Measure measure(List<String> paths) {
        return measureSet(paths).total;
    }

    /**
     * Same as {@link #measure} but also returns one entry per input path, so a
     * batch copy can attribute a known share of the work to each item.
     *
     * <p>The per-path lines cost one extra {@code du} + {@code find} each, all
     * inside the single shell process that already had to be spawned.
     */
    public FileUtils.MeasureSet measureSet(List<String> paths) {
        if (paths == null || paths.isEmpty()) {
            return new FileUtils.MeasureSet(new FileUtils.Measure(1, 0L), new ArrayList<>());
        }
        StringBuilder cmd = new StringBuilder("echo @@MPM $(");
        cmd.append("du -sk");
        for (String p : paths) cmd.append(' ').append(ShellQuote.escapeShellArg(p));
        cmd.append(" 2>/dev/null | awk '{s+=$1} END {print s*1024+0}') $(");
        cmd.append("find");
        for (String p : paths) cmd.append(' ').append(ShellQuote.escapeShellArg(p));
        cmd.append(" -type f 2>/dev/null | wc -l)\n");
        for (int i = 0; i < paths.size(); i++) {
            String a = ShellQuote.escapeShellArg(paths.get(i));
            cmd.append("echo @@MPI ").append(i)
                    .append(" $(du -sk ").append(a).append(" 2>/dev/null | awk '{print $1*1024+0}')")
                    .append(" $(find ").append(a).append(" -type f 2>/dev/null | wc -l)\n");
        }
        ShellResult r = rm.executeFs(cmd.toString(), Math.max(30, paths.size() * 20));
        FileUtils.MeasureSet parsed = ShellMarkerOps.parseMeasureSet(r, paths.size());
        return parsed != null
                ? parsed
                : new FileUtils.MeasureSet(new FileUtils.Measure(1, 0L), new ArrayList<>());
    }
}
