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

public class RootManager {

    private static volatile RootManager instance;
    final Context context;
    volatile Boolean rootAvailable = null;
    final Object lock = new Object();
    final Object rootProbeLock = new Object();
    final PersistentRootShell queryShell;
    private final RootModeGates modeGates = new RootModeGates(this);
    private final RootShellRunner shellRunner = new RootShellRunner(this);
    private final RootFileQueries fileQueries = new RootFileQueries(this);
    private final RootFileMutations fileMutations = new RootFileMutations(this);
    private final RootStreamOps streamOps = new RootStreamOps(this);
    private final RootInstallOps installOps = new RootInstallOps(this);

    /** Shared with {@link ShizukuManager}, whose shell fallback parses the same output. */
    static final Pattern LS_LONG_LINE = Pattern.compile("^(\\S+)\\s+(?:\\d+\\s+)?\\S+\\s+\\S+\\s+(\\d+)\\s+((?:\\d{4}-\\d{2}-\\d{2}|\\d{2}-\\d{2}|[A-Z][a-z]{2}\\s+\\d{1,2})\\s+\\S+|\\d{2}-\\d{2}-\\d{4}|\\d{4}-\\d{2}-\\d{2})\\s+(.*)$");

    private RootManager(Context context) {
        this.context = context.getApplicationContext();
        this.queryShell = new PersistentRootShell(globalNs -> {
            String[] cmd = globalNs
                    ? new String[]{suBinary(), "-c", "exec nsenter --mount=/proc/1/ns/mnt -- /system/bin/sh"}
                    : new String[]{suBinary()};
            return Runtime.getRuntime().exec(cmd);
        });
    }

    public static RootManager getInstance(Context context) {
        if (instance == null) {
            synchronized (RootManager.class) {
                if (instance == null) {
                    instance = new RootManager(context);
                }
            }
        }
        return instance;
    }

    public static RootManager getInstance() {
        return instance;
    }

    public WorkingModePrefsPort.WorkingMode getWorkingMode() { return modeGates.getWorkingMode(); }
    public void setWorkingMode(WorkingModePrefsPort.WorkingMode mode) { modeGates.setWorkingMode(mode); }
    public boolean autoEnableRootIfAvailable() { return modeGates.autoEnableRootIfAvailable(); }
    public boolean isRootMode() { return modeGates.isRootMode(); }
    public boolean isRootUsable() { return modeGates.isRootUsable(); }
    public boolean isShizukuMode() { return modeGates.isShizukuMode(); }
    public String suBinary() { return modeGates.suBinary(); }
    public boolean isRootAvailable() { return modeGates.isRootAvailable(); }
    public Boolean probeRootAvailable() { return modeGates.probeRootAvailable(); }
    public Boolean peekRootAvailable() { return modeGates.peekRootAvailable(); }
    public boolean isRootAvailableCached() { return modeGates.isRootAvailableCached(); }
    public void refreshRootCache() { modeGates.refreshRootCache(); }
    public boolean isSilentInstallEnabled() { return modeGates.isSilentInstallEnabled(); }
    public boolean isRootFileOpsEnabled() { return modeGates.isRootFileOpsEnabled(); }
    public boolean isRootExtractorEnabled() { return modeGates.isRootExtractorEnabled(); }
    public ShellResult execute(String command) { return shellRunner.execute(command); }
    public ShellResult execute(String command, int timeoutSeconds) { return shellRunner.execute(command, timeoutSeconds); }
    public ShellResult executeGlobalNs(String command, int timeoutSeconds) { return shellRunner.executeGlobalNs(command, timeoutSeconds); }
    public ShellResult executeGlobalNs(String command, int timeoutSeconds, ShellProgress.Listener progress) { return shellRunner.executeGlobalNs(command, timeoutSeconds, progress); }
    public ShellResult executeGlobalNs(String command, int timeoutSeconds, ShellProgress.Listener progress,
                                       TransferControl control) { return shellRunner.executeGlobalNs(command, timeoutSeconds, progress, control); }
    public void kickNsProbe() { shellRunner.kickNsProbe(); }
    public boolean prefersGlobalNs() { return shellRunner.prefersGlobalNs(); }
    public ShellResult executeFs(String command, int timeoutSeconds) { return shellRunner.executeFs(command, timeoutSeconds); }
    public ShellResult executeFs(String command, int timeoutSeconds, ShellProgress.Listener progress) { return shellRunner.executeFs(command, timeoutSeconds, progress); }
    public ShellResult executeFs(String command, int timeoutSeconds, ShellProgress.Listener progress,
                                 TransferControl control) { return shellRunner.executeFs(command, timeoutSeconds, progress, control); }
    public ShellResult executeWithInput(String command, String input) { return shellRunner.executeWithInput(command, input); }
    public static String[] suCommandForFs(Context context, String shellCommand) { return RootShellRunner.suCommandForFs(context, shellCommand); }
    static String[] suCommandForNs(Context context, String shellCommand, boolean global) { return RootShellRunner.suCommandForNs(context, shellCommand, global); }

    public static boolean isChmodModeValid(String mode) {
        return RootShellRules.defaultInstance.isChmodModeValid(mode);
    }

    public static boolean isChownOwnerValid(String owner) {
        return RootShellRules.defaultInstance.isChownOwnerValid(owner);
    }

    public static boolean isRebootModeValid(String mode) {
        return RootShellRules.defaultInstance.isRebootModeValid(mode);
    }

    public List<String> listFiles(String path) throws IOException { return fileQueries.listFiles(path); }
    public boolean exists(String path) { return fileQueries.exists(path); }
    public boolean isDirectory(String path) { return fileQueries.isDirectory(path); }
    public boolean isFile(String path) { return fileQueries.isFile(path); }
    public long getFileSize(String path) { return fileQueries.getFileSize(path); }
    public String getPermissions(String path) { return fileQueries.getPermissions(path); }
    public String getOwner(String path) { return fileQueries.getOwner(path); }
    public boolean needsRootFor(String path) { return fileQueries.needsRootFor(path); }
    public RootEntry statEntry(String path) { return fileQueries.statEntry(path); }

    public void chmod(String path, String mode) throws IOException { fileMutations.chmod(path, mode); }
    public void chmodFs(String path, String mode) throws IOException { fileMutations.chmodFs(path, mode); }
    public void chown(String path, String owner, String group) throws IOException { fileMutations.chown(path, owner, group); }
    public void mkdir(String path) throws IOException { fileMutations.mkdir(path); }
    public void delete(String path) throws IOException { fileMutations.delete(path); }
    public void deleteFile(String path) throws IOException { fileMutations.deleteFile(path); }
    public void rename(String oldPath, String newPath) throws IOException { fileMutations.rename(oldPath, newPath); }
    public void rename(String oldPath, String newPath, TransferControl control) throws IOException { fileMutations.rename(oldPath, newPath, control); }
    public void copyFile(String src, String dest) throws IOException { fileMutations.copyFile(src, dest); }
    public void copyFilePreserving(String src, String dest) throws IOException { fileMutations.copyFilePreserving(src, dest); }
    public void copyDir(String src, String dest) throws IOException { fileMutations.copyDir(src, dest); }
    public void copyDirPreserving(String src, String dest) throws IOException { fileMutations.copyDirPreserving(src, dest); }
    public void touch(String path) throws IOException { fileMutations.touch(path); }
    public void ln(String target, String link) throws IOException { fileMutations.ln(target, link); }
    public String readFile(String path) throws IOException { return fileMutations.readFile(path); }
    public void writeFile(String path, String content) throws IOException { fileMutations.writeFile(path, content); }
    public void appendFile(String path, String content) throws IOException { fileMutations.appendFile(path, content); }

    public ParcelFileDescriptor openReadPipe(String srcPath) throws IOException { return streamOps.openReadPipe(srcPath); }
    public long streamFromRoot(String srcPath, OutputStream out, long maxBytes) throws IOException { return streamOps.streamFromRoot(srcPath, out, maxBytes); }
    public void streamToRoot(File localSrc, String dstPath) throws IOException { streamOps.streamToRoot(localSrc, dstPath); }

    public void installSilent(String apkPath) throws IOException { installOps.installSilent(apkPath); }
    public void installWithInstaller(List<String> apkPaths, String installerPkg, int flags) throws IOException { installOps.installWithInstaller(apkPaths, installerPkg, flags); }
    public String getLastInstallWarning() { return installOps.getLastInstallWarning(); }
    public void installSplitSilent(List<String> apkPaths) throws IOException { installOps.installSplitSilent(apkPaths); }

    

    String[] suCommandForFs(String shellCommand) {
        return suCommandForFs(context, shellCommand);
    }

    volatile int nsWinner;
    volatile boolean nsProbing;
    






    static String emulatedAlias(String path) { return RootPathRules.defaultInstance.emulatedAlias(path); }


















    /**
     * Runs every copy in one shell process. Copying item by item cost one
     * {@code su} spawn each, all serialised behind the same lock, so even a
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
        ShellResult result = executeFs(cmd.toString(), Math.max(60, timeout), progress, control);
        if (!result.isSuccess() && !(move && moveCompletedDespiteError(ops))) {
            throw new IOException((move ? "move failed: " : "copy failed: ") + result.error());
        }
        invalidateListCache();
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
            if (exists(src) || !exists(dest)) return false;
        }
        return true;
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
            invalidateListCache();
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
        ShellResult result = executeFs(cmd.toString(), Math.max(30, targets.size() * 30), relay, control);
        if (failed.get() || !result.isSuccess()) {
            throw new IOException("delete failed: " + result.error());
        }
        invalidateListCache();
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
            invalidateListCache();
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
            String arg = ShellQuote.escapeShellArg(emulatedAlias(path));
            // Count the entries once and unlink in one command. A per-directory
            // rm process (and a final repeat sweep) was very slow for large trees.
            cmd.append(" ; n=$(find ").append(arg).append(" 2>/dev/null | wc -l)")
                    .append(" ; rm -rf -- ").append(arg)
                    .append(" ; [ $? -eq 0 ] && [ ! -e ").append(arg).append(" ] && [ ! -L ").append(arg)
                    .append(" ] && echo @@MPPROG \"$n\" 0 || echo @@MPFAIL");
        }
        ShellResult result = executeFs(cmd.toString(), Math.max(120, targets.size() * 60), relay, control);
        if (failed.get() || !result.isSuccess()) throw new IOException("delete failed: " + result.error());
        invalidateListCache();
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
        for (String p : paths) cmd.append(' ').append(ShellQuote.escapeShellArg(emulatedAlias(p)));
        cmd.append(" -type d 2>/dev/null | wc -l)");
        ShellResult r = executeFs(cmd.toString(), Math.max(30, paths.size() * 20));
        return ShellMarkerOps.parseCountMarker(r, "@@MPDIRS");
    }

    static int parseCountMarker(ShellResult r, String marker) {
        return ShellMarkerOps.parseCountMarker(r, marker);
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
        ShellResult r = executeFs(cmd.toString(), Math.max(30, paths.size() * 20));
        FileUtils.MeasureSet parsed = ShellMarkerOps.parseMeasureSet(r, paths.size());
        return parsed != null
                ? parsed
                : new FileUtils.MeasureSet(new FileUtils.Measure(1, 0L), new ArrayList<>());
    }

    /** Thin delegate to the merged parser in {@link ShellMarkerOps} (was an exact duplicate). */
    static FileUtils.MeasureSet parseMeasureSet(ShellResult r, int expected) {
        return ShellMarkerOps.parseMeasureSet(r, expected);
    }















    public void uninstallSilent(String packageName) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        if (PackageGuards.isCriticalPackage(packageName)) {
            throw new IOException("Blocked: refusing to uninstall critical system app: " + packageName);
        }
        ShellResult result = executeWithInput("pm uninstall " + ShellQuote.escapeShellArg(packageName), null);
        if (!result.isSuccess() || !result.output().contains("Success")) {
            throw new IOException("Uninstall failed: " + result.error() + " " + result.output());
        }
    }

    public void clearAppData(String packageName) throws IOException {
        pmSimple("clear data of", "pm clear", "clear data", packageName);
    }

    public void forceStopApp(String packageName) throws IOException {
        pmSimple("force stop", "am force-stop", "force stop", packageName);
    }

    public void enableApp(String packageName) throws IOException {
        pmSimple(null, "pm enable", "enable", packageName);
    }

    public void disableApp(String packageName) throws IOException {
        pmSimple("disable", "pm disable-user --user 0", "disable", packageName);
    }

    /**
     * Guards a package operation, runs one {@code pm}/{@code am} command and
     * wraps failures. {@code guardVerb} null skips the critical-package check
     * (enable is safe on any package).
     */
    private void pmSimple(String guardVerb, String command, String label, String packageName) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        if (guardVerb != null && PackageGuards.isCriticalPackage(packageName)) {
            throw new IOException("Blocked: refusing to " + guardVerb + " critical system app: " + packageName);
        }
        ShellResult result = execute(command + " " + ShellQuote.escapeShellArg(packageName));
        if (!result.isSuccess()) throw new IOException(label + " failed: " + result.error());
    }


    public List<String> getAppApkPaths(String packageName) {
        List<String> out = new ArrayList<>();
        if (!PackageGuards.isPackageNameValid(packageName)) return out;
        ShellResult result = executeFs("pm path " + ShellQuote.escapeShellArg(packageName), 30);
        if (result != null && result.isSuccess() && result.output() != null) {
            String output = result.output();
            int start = 0;
            while (start <= output.length()) {
                int nl = output.indexOf((char) 10, start);
                String line = nl < 0 ? output.substring(start) : output.substring(start, nl);
                if (nl < 0) start = output.length() + 1;
                else start = nl + 1;
                String t = line.trim();
                if (t.endsWith(String.valueOf((char) 13))) t = t.substring(0, t.length() - 1).trim();
                if (t.startsWith("package:")) t = t.substring(8).trim();
                if (!t.isEmpty()) out.add(t);
            }
        }
        return out;
    }

    public String getAppUid(String packageName) {
        if (!PackageGuards.isPackageNameValid(packageName)) return null;
        ShellResult dump = executeFs("pm dump " + ShellQuote.escapeShellArg(packageName), 30);
        if (dump != null && dump.isSuccess() && dump.output() != null) {
            String uid = findUidInDump(dump.output());
            if (uid != null) return uid;
        }
        ShellResult statResult = executeFs("stat -c %u " + ShellQuote.escapeShellArg("/data/data/" + packageName), 30);
        if (statResult != null && statResult.isSuccess() && statResult.output() != null) {
            String t = statResult.output().trim();
            if (!t.isEmpty()) return t;
        }
        return null;
    }

    private static String findUidInDump(String dump) {
        return RootShellRules.defaultInstance.findUidInDump(dump);
    }

    public List<String> getAppDataDirs(String packageName) {
        List<String> dirs = new ArrayList<>();
        if (!PackageGuards.isPackageNameValid(packageName)) return dirs;
        // /data/data, /data/user/0 and /data/user_de/0 are the same dir seen
        // through different mount views (likewise /sdcard vs
        // /storage/emulated/0), so return at most one per group to avoid
        // showing duplicates. First candidate in each group wins.
        String[][] groups = {
                {
                        "/data/data/" + packageName,
                        "/data/user/0/" + packageName,
                        "/data/user_de/0/" + packageName,
                },
                {
                        "/sdcard/Android/data/" + packageName,
                        "/storage/emulated/0/Android/data/" + packageName,
                },
        };
        for (String[] candidates : groups) {
            for (String path : candidates) {
                ShellResult result = executeFs("test -d " + ShellQuote.escapeShellArg(path) + " && echo exists", 30);
                if (result != null && result.isSuccess() && result.output() != null
                        && "exists".equals(result.output().trim())) {
                    dirs.add(path);
                    break;
                }
            }
        }
        return dirs;
    }

    public List<String> getInstalledPackages() throws IOException {
        ShellResult result = execute("pm list packages -f");
        if (!result.isSuccess()) throw new IOException("list packages failed: " + result.error());
        List<String> packages = new ArrayList<>();
        for (String line : result.output().split("\n")) {
            if (line.startsWith("package:")) {
                packages.add(line.substring(8).trim());
            }
        }
        return packages;
    }

    

    public void reboot(String mode) throws IOException {
        if (!isRebootModeValid(mode)) {
            throw new IOException("Invalid reboot mode: " + mode);
        }
        String cmd;
        if (TextUtils.isEmpty(mode)) {
            cmd = "reboot";
        } else {
            cmd = "reboot " + mode;
        }
        ShellResult result = execute(cmd);
        if (!result.isSuccess()) throw new IOException("reboot failed: " + result.error());
    }


    public String getBuildProp() throws IOException {
        return readFile("/system/build.prop");
    }


    public void backupAppData(String packageName, String outputPath) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        ShellResult result = execute("tar -cf " + ShellQuote.escapeShellArg(outputPath) + " -C /data/data " + ShellQuote.escapeShellArg(packageName), 120);
        if (!result.isSuccess()) throw new IOException("backup failed: " + result.error());
    }

    public void restoreAppData(String packageName, String archivePath) throws IOException {
        if (!PackageGuards.isPackageNameValid(packageName)) {
            throw new IOException("Invalid package name: " + packageName);
        }
        ShellResult listResult = execute("tar -tf " + ShellQuote.escapeShellArg(archivePath) + " 2>/dev/null", 60);
        if (!listResult.isSuccess()) {
            throw new IOException("Cannot list archive: " + listResult.error());
        }
        for (String member : listResult.output().split("\n")) {
            String m = member.trim();
            if (m.isEmpty() || m.equals(".") || m.equals("./")) continue;
            if (m.startsWith("/")) {
                throw new IOException("Blocked: archive contains absolute entry: " + m);
            }
            for (String seg : m.split("/")) {
                if (seg.equals("..")) {
                    throw new IOException("Blocked: archive contains parent entry: " + m);
                }
            }
        }
        ShellResult result = execute("tar -xf " + ShellQuote.escapeShellArg(archivePath) + " -C /data/data", 120);
        if (!result.isSuccess()) throw new IOException("restore failed: " + result.error());
        String dataPath = "/data/data/" + packageName;
        ShellResult existsCheck = execute("test -d " + ShellQuote.escapeShellArg(dataPath) + " && echo yes || echo no");
        if (existsCheck.isSuccess() && "yes".equals(existsCheck.output().trim())) {
            execute("chmod -R 771 " + ShellQuote.escapeShellArg(dataPath));
            execute("chown -R $(stat -c %U:%G " + ShellQuote.escapeShellArg(dataPath) + " 2>/dev/null || echo system:system) " + ShellQuote.escapeShellArg(dataPath));
        }
    }

    public static final long MAX_STAGE_BYTES = 1024L * 1024L * 1024L; // 1 GB for large APKs/archives

    public record RootEntry(String path, boolean exists, boolean isDirectory, boolean isFile,
                            long length, long lastModified, String mode) {
    }



    public File[] listRootFilesWithStat(String dirPath) {
        File[] cached = cachedList(dirPath);
        if (cached != null) return cached;
        File[] fresh = listRootFilesFresh(dirPath);
        putCachedList(dirPath, fresh);
        return fresh == null ? null : fresh.clone();
    }

    private record ListCacheEntry(File[] files, long at) {
    }

    private final LruCache<String, ListCacheEntry> listCache = new LruCache<>(160);
    private static final long LIST_CACHE_TTL = 30000L;
    private static final long PACKAGE_ROOT_CACHE_TTL = 2L * 60 * 1000L; // 2 minutes for Android/data and Android/obb
    private static final long STATIC_DIR_CACHE_TTL = 15L * 60 * 1000L; // 15 minutes for static system dirs

    private static boolean isStaticSystemDir(String dir) {
        return RootShellRules.defaultInstance.isStaticSystemDir(dir);
    }

    private static boolean isPackageRootDir(String dir) { return RootPathRules.defaultInstance.isPackageRootDir(dir); }

    private synchronized File[] cachedList(String dirPath) {
        if (dirPath == null) return null;
        try {
            ListCacheEntry e = listCache.get(dirPath);
            long ttl = isStaticSystemDir(dirPath)
                    ? STATIC_DIR_CACHE_TTL
                    : (isPackageRootDir(dirPath) ? PACKAGE_ROOT_CACHE_TTL : LIST_CACHE_TTL);
            if (e != null && e.files != null && System.currentTimeMillis() - e.at < ttl) {
                return e.files.clone();
            }
            if (e != null) listCache.remove(dirPath);
        } catch (Exception ignored) {
        }
        return null;
    }

    private synchronized void putCachedList(String dirPath, File[] files) {
        if (dirPath == null) return;
        try {
            if (files == null) {
                listCache.remove(dirPath);
                return;
            }
            listCache.put(dirPath, new ListCacheEntry(files.clone(), System.currentTimeMillis()));
        } catch (Exception ignored) {
        }
    }

    public synchronized void invalidatePath(String dirPath) {
        if (dirPath == null) return;
        try {
            listCache.remove(dirPath);
            String target = canonicalCacheKey(dirPath);
            for (String key : listCache.snapshot().keySet()) {
                if (key != null && target.equals(canonicalCacheKey(key))) {
                    listCache.remove(key);
                }
            }
        } catch (Exception ignored) {
        }
    }

    public synchronized void invalidateTree(String path) {
        if (path == null || path.isEmpty()) return;
        try {
            String norm = canonicalCacheKey(path);
            String prefix = "/".equals(norm) ? "/" : norm + "/";
            String parent = parentOfPath(norm);
            for (String key : listCache.snapshot().keySet()) {
                if (key == null) continue;
                String k = canonicalCacheKey(key);
                if (k.equals(norm) || k.startsWith(prefix) || (parent != null && k.equals(parent))) {
                    listCache.remove(key);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static String canonicalCacheKey(String path) {
        String p = trimTrailingSlash(path);
        if (p.equals("/sdcard") || p.startsWith("/sdcard/")) {
            p = "/storage/emulated/0" + p.substring("/sdcard".length());
        }
        return trimTrailingSlash(emulatedAlias(p));
    }

    private static String trimTrailingSlash(String path) { return RootShellRules.defaultInstance.trimTrailingSlash(path); }

    private static String parentOfPath(String norm) { return RootShellRules.defaultInstance.parentOfPath(norm); }

    public synchronized void invalidateListCache() {
        try {
            listCache.evictAll();
        } catch (Exception ignored) {
        }
    }

    private File[] listRootFilesFresh(String dirPath) {
        if (dirPath == null || dirPath.isEmpty() || !isRootUsable()) return null;
        String actual = emulatedAlias(dirPath);
        boolean remappedAlias = !actual.equals(dirPath);
        File[] nativeFiles = NativeRootManager.listDir(context, actual);
        if (!isAppDataDir(actual)) {
            if (nativeFiles != null) {
                return remappedAlias ? remapParent(nativeFiles, dirPath) : nativeFiles;
            }
            File[] primary = listRootFilesLsLong(actual);
            if (primary != null) return remapParent(primary, dirPath);
            // Only fall back when listing actually failed (null), never for valid empty folders.
            File[] detailed = listRootFilesDetailed(actual);
            if (detailed != null) return remapParent(detailed, dirPath);
            File[] portable = listRootFilesPortable(actual);
            return portable != null ? remapParent(portable, dirPath) : null;
        }
        // The real directory listing is authoritative no matter how small it is.
        File[] primary = nativeFiles != null ? nativeFiles : listRootFilesLsLong(actual);
        if (primary != null && primary.length > 0) {
            return (nativeFiles != null && !remappedAlias) ? primary : remapParent(primary, dirPath);
        }
        File[] explicit = listAppDataDirsExplicit(actual);
        File[] merged = unionRootFiles(primary, explicit);
        if (merged != null && merged.length > 0) return remapParent(merged, dirPath);
        File[] detailed = listRootFilesDetailed(actual);
        if (detailed != null) return remapParent(detailed, dirPath);
        File[] portable = listRootFilesPortable(actual);
        return remapParent(unionRootFiles(merged, portable), dirPath);
    }

    private static File[] remapParent(File[] files, String newParent) {
        if (files == null) return null;
        String cleanParent = (newParent != null && newParent.endsWith("/") && newParent.length() > 1)
                ? newParent.substring(0, newParent.length() - 1) : newParent;
        for (int i = 0; i < files.length; i++) {
            File f = files[i];
            if (f == null) continue;
            if (f instanceof RootFile) {
                RootFile r = (RootFile) f;
                files[i] = new RootFile(cleanParent, r.getName(), r.exists(), r.isDirectory(), r.isFile(), r.length(), r.lastModified(), r.getRootMode(), r.isLink());
            } else {
                files[i] = new File(cleanParent, f.getName());
            }
        }
        return files;
    }

    private File[] listRootFilesLsLong(String dirPath) {
        if (dirPath == null || dirPath.isEmpty() || !isRootUsable()) return null;
        String cleanPath = (dirPath.endsWith("/") && dirPath.length() > 1)
                ? dirPath.substring(0, dirPath.length() - 1) : dirPath;
        ShellResult result = executeFs(LsListingSupport.buildSingleCallLsCommand(cleanPath), 15);
        if (!result.isSuccess() || result.output() == null) return null;
        return LsListingSupport.parseLsWithLinksOutput(cleanPath, result.output(), false);
    }



    /**
     * Parses the date field of an {@code ls -l} line. Toybox prints several
     * shapes depending on the file's age and build, and the previous parser
     * only understood two of them, so every line in the {@code MM-DD HH:MM}
     * form was discarded - which silently emptied a listing and dropped the
     * whole folder onto the metadata-less fallback.
     */
    static long parseLsDateTimeFlexible(String dateTime) {
        return LsTimeOps.parseLsDateTimeFlexible(dateTime);
    }

    private static boolean isAppDataDir(String dirPath) {
        return RootShellRules.defaultInstance.isAppDataDir(dirPath);
    }

    private static File[] unionRootFiles(File[] a, File[] b) {
        LinkedHashMap<String, File> map = new LinkedHashMap<>();
        if (a != null) {
            for (File f : a) {
                if (f != null && !map.containsKey(f.getName())) map.put(f.getName(), f);
            }
        }
        if (b != null) {
            for (File f : b) {
                if (f != null && !map.containsKey(f.getName())) map.put(f.getName(), f);
            }
        }
        if (map.isEmpty()) return a != null ? a : b;
        return map.values().toArray(new File[0]);
    }

    public File[] listAppDataDirsExplicit(String dirPath) {
        if (dirPath == null || dirPath.isEmpty() || !isRootUsable()) return null;
        String base = dirPath.endsWith("/") && dirPath.length() > 1
                ? dirPath.substring(0, dirPath.length() - 1) : dirPath;
        List<String> pkgs = new ArrayList<>();
        // Enumerate the filesystem, not PackageManager. getInstalledApplications()
        // only sees packages visible to this app and for the current user, so on
        // devices with restricted package visibility /data/data ended up showing
        // just a few directories even though root could see every app dir. Names
        // found here are also passed to stat, so stale app dirs survive.
        try {
            ShellResult found = executeFs("find " + ShellQuote.escapeShellArg(base)
                    + " -mindepth 1 -maxdepth 1 -print", 30);
            if (found != null && found.isSuccess() && found.output() != null) {
                for (String line : found.output().split("\\r?\\n")) {
                    String full = line.trim();
                    if (full.isEmpty()) continue;
                    String name = full.substring(full.lastIndexOf('/') + 1);
                    if (name.isEmpty() || name.equals(".") || name.equals("..")) continue;
                    pkgs.add(name);
                }
            }
        } catch (Exception ignored) {
        }
        // Only if the shell cannot enumerate the directory at all, fall back to
        // the installed package list (it is still better than nothing).
        if (pkgs.isEmpty()) {
            try {
                List<ApplicationInfo> apps =
                        context.getPackageManager().getInstalledApplications(0);
                if (apps != null) {
                    for (ApplicationInfo app : apps) {
                        if (app != null && PackageGuards.isPackageNameValid(app.packageName)) pkgs.add(app.packageName);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (pkgs.isEmpty()) return null;
        List<File> out = new ArrayList<>();
        for (int i = 0; i < pkgs.size(); i += 150) {
            int end = Math.min(i + 150, pkgs.size());
            StringBuilder script = new StringBuilder("for p in");
            for (int j = i; j < end; j++) {
                script.append(" ").append(ShellQuote.escapeShellArg(base + "/" + pkgs.get(j)));
            }
            script.append("; do [ -e \"$p\" ] || [ -L \"$p\" ] || continue; ");
            script.append("if s=$(stat -c '%n\037%F\037%s\037%Y\037%a' \"$p\" 2>/dev/null); then :; ");
            script.append("else s=$(printf '%s\037unknown\0370\0370\037' \"$p\"); fi; ");
            script.append("if [ -d \"$p\" ]; then printf '%s\0371\\n' \"$s\"; ");
            script.append("else printf '%s\0370\\n' \"$s\"; fi; done");
            try {
                ShellResult r = executeFs(script.toString(), 30);
                if (r.isSuccess() && r.output() != null) parseStatLines(out, r.output(), base);
            } catch (Exception ignored) {
            }
        }
        return out.toArray(new File[0]);
    }

    private void parseStatLines(List<File> files, String output, String fallbackParent) {
        for (String line : output.split("\\r?\\n")) {
            if (line.trim().isEmpty()) continue;
            String[] parts = line.split("\037", -1);
            if (parts.length < 6) continue;
            String full = parts[0];
            String name = full;
            String parent = fallbackParent;
            int slash = full.lastIndexOf('/');
            if (slash >= 0) {
                if (slash + 1 < full.length()) name = full.substring(slash + 1);
                parent = full.substring(0, slash);
            }
            if (name.isEmpty() || name.equals(".") || name.equals("..")) continue;
            long size;
            long mtime;
            try {
                size = Long.parseLong(parts[2].trim());
            } catch (NumberFormatException e) {
                size = 0L;
            }
            try {
                mtime = Long.parseLong(parts[3].trim()) * 1000L;
            } catch (NumberFormatException e) {
                mtime = 0L;
            }
            String mode = parts[4].trim();
            boolean dir = "1".equals(parts[5].trim());
            files.add(new RootFile(parent, name,
                    true, dir, !dir,
                    dir ? 0L : Math.max(0L, size), mtime,
                    mode.isEmpty() ? null : mode));
        }
    }

    public File[] listRootFilesPortable(String dirPath) {
        if (dirPath == null || dirPath.isEmpty() || !isRootUsable()) return null;
        String cleanPath = (dirPath.endsWith("/") && dirPath.length() > 1)
                ? dirPath.substring(0, dirPath.length() - 1) : dirPath;
        String cleanArg = ShellQuote.escapeShellArg(cleanPath);
        String listTarget = cleanPath.endsWith("/") ? cleanPath : cleanPath + "/";
        String prefix = "[ -d " + cleanArg + " ] || exit 2; ";
        ShellResult result = executeFs(prefix + "ls -1ALp -- " + ShellQuote.escapeShellArg(listTarget) + " 2>/dev/null", 30);
        if (result != null && result.exitCode() == 2) return null;
        if (result == null || !result.isSuccess() || result.output() == null || result.output().trim().isEmpty()) {
            result = executeFs(prefix + "ls -1Ap -- " + ShellQuote.escapeShellArg(listTarget) + " 2>/dev/null", 30);
        }
        if (result == null || !result.isSuccess() || result.output() == null) return null;
        List<File> files = new ArrayList<>();
        for (String line : result.output().split("\\r?\\n")) {
            if (line.isEmpty()) continue;
            boolean dir = line.endsWith("/");
            String name = dir ? line.substring(0, line.length() - 1) : line;
            int slash = name.lastIndexOf('/');
            if (slash >= 0) name = name.substring(slash + 1);
            if (name.isEmpty() || name.equals(".") || name.equals("..")) continue;
            files.add(new RootFile(cleanPath, name, true, dir, !dir, 0L, 0L, null));
        }
        return files.toArray(new File[0]);
    }

    public File[] listRootFilesDetailed(String dirPath) {
        if (dirPath == null || dirPath.isEmpty()) return null;
        String cleanPath = (dirPath.endsWith("/") && dirPath.length() > 1)
                ? dirPath.substring(0, dirPath.length() - 1) : dirPath;
        String script = "d=" + ShellQuote.escapeShellArg(cleanPath) + "; "
                + "[ -d \"$d\" ] || exit 2; "
                + "for f in \"$d\"/* \"$d\"/.*; do "
                + "[ -e \"$f\" ] || [ -L \"$f\" ] || continue; "
                + "case \"$f\" in \"$d/..\"|\"$d/.\") continue;; esac; "
                + "if s=$(stat -c '%n\037%F\037%s\037%Y\037%a' \"$f\" 2>/dev/null); then :; "
                + "else s=$(printf '%s\037unknown\0370\0370\037' \"$f\"); fi; "
                + "if [ -d \"$f\" ] || [ -d \"$f\"/ ]; then printf '%s\0371\\n' \"$s\"; "
                + "else printf '%s\0370\\n' \"$s\"; fi; "
                + "done";
        ShellResult result = executeFs(script, 30);
        if (!result.isSuccess() || result.output() == null) return null;
        List<File> files = new ArrayList<>();
        parseStatLines(files, result.output(), cleanPath);
        return files.toArray(new File[0]);
    }








}
