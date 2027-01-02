package io.github.abdu.privilege.internal;

import io.github.abdu.privilege.api.FileOpsSession.CopyOp;
import io.github.abdu.privilege.api.WorkingModePrefsPort;
import io.github.abdu.privilege.api.ShellSession.ShellResult;
import io.github.abdu.privilege.api.ShellProgress;
import io.github.abdu.privilege.internal.ShizukuManager;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.TransferControl;
import android.content.Context;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;
import java.util.regex.Pattern;




public class RootManager {

    private static volatile RootManager instance;
    Context context;
    volatile Boolean rootAvailable = null;
    final Object lock = new Object();
    final Object rootProbeLock = new Object();
    final PersistentRootShell queryShell;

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


    public void setWorkingMode(WorkingModePrefsPort.WorkingMode mode) { RootAccessOps.setWorkingMode(this, mode); }

    public boolean autoEnableRootIfAvailable() { return RootAccessOps.autoEnableRootIfAvailable(this); }

    public boolean isRootMode() { return RootAccessOps.isRootMode(this); }


    public boolean isShizukuMode() { return RootAccessOps.isShizukuMode(this); }

    public String suBinary() { return RootAccessOps.suBinary(this); }

    /**
     * Blocking boolean probe kept for existing callers: {@code false} on a
     * transient failure (throw / timeout / interrupt) for this call only.
     * A transient failure never poisons the cache — see
     * {@link #probeRootAvailable()}.
     */
    public boolean isRootAvailable() {
        return RootAccessOps.isRootAvailable(this);
    }

    /**
     * Blocking tri-state probe for IO-thread callers (Settings probes):
     * {@code TRUE}/{@code FALSE} only for a definitive result from a
     * completed probe, {@code null} when the probe failed transiently
     * (exception, 5s timeout, interrupt). Only definitive results are
     * cached; a transient failure leaves the cache unknown so the next
     * probe retries instead of replaying a poisoned {@code false}.
     */
    public Boolean probeRootAvailable() {
        return RootAccessOps.probeRootAvailable(this);
    }

    /**
     * Last definitive root status, or null if no probe has completed
     * definitively yet. Never executes su.
     */
    public Boolean peekRootAvailable() {
        return RootAccessOps.peekRootAvailable(this);
    }

    /** Availability already confirmed by the app; never starts su. */
    public boolean isRootAvailableCached() {
        return RootAccessOps.isRootAvailableCached(this);
    }


    public void refreshRootCache() { RootAccessOps.refreshRootCache(this); }

    public boolean isSilentInstallEnabled() { return RootAccessOps.isSilentInstallEnabled(this); }

    public boolean isRootFileOpsEnabled() { return RootAccessOps.isRootFileOpsEnabled(this); }

    public boolean isRootExtractorEnabled() { return RootAccessOps.isRootExtractorEnabled(this); }


    public static boolean isChmodModeValid(String mode) { return RootFsMutateOps.isChmodModeValid(instance, mode); }

    public static boolean isChownOwnerValid(String owner) { return RootFsMutateOps.isChownOwnerValid(instance, owner); }

    public static boolean isRebootModeValid(String mode) { return RootFsMutateOps.isRebootModeValid(instance, mode); }

    public ShellResult execute(String command) { return RootExecOps.execute(this, command, 30); }

    public ShellResult execute(String command, int timeoutSeconds) { return RootExecOps.execute(this, command, timeoutSeconds); }

    private ShellResult spawnSu(String command, int timeoutSeconds) { return RootExecOps.spawnSu(this, command, timeoutSeconds, null); }

    /**
     * Runs {@code command} as root, forwarding {@link ShellProgress} markers from
     * its stdout to {@code progress} as they arrive.
     *
     * <p>The drain thread is the only place that sees output while the process
     * is alive, so it is also the only place that can turn a long batch into
     * live numbers. Marker lines are consumed here and never reach the returned
     * output, so callers that parse stdout (cat, ls, stat) are unaffected.
     */
    private ShellResult spawnSu(String command, int timeoutSeconds, ShellProgress.Listener progress) {
        return RootExecOps.spawnSu(this, command, timeoutSeconds, progress, null);
    }

    /**
     * Runs a command, honouring a pause / cancel token while it runs.
     *
     * <p>The batch reports its own process id, and every signal is sent
     * through a second privileged shell: the batch runs as root, so the app
     * itself is not allowed to signal it. Pausing suspends the batch so it
     * continues exactly where it stopped; cancelling kills it and everything
     * it started, so no work continues in the background.
     */
    ShellResult spawnSu(String command, int timeoutSeconds, ShellProgress.Listener progress,
                        TransferControl control) {
        return RootExecOps.spawnSu(this, command, timeoutSeconds, progress, control);
    }

    /**
     * Runs a signal command with root rights.
     *
     * <p>It deliberately bypasses the shared lock: the batch that is being
     * signalled still holds it, and waiting for it would defeat the purpose.
     */
    private void runSignalCommand(String command) {
        RootExecOps.runSignalCommand(this, command);
    }

    public static String[] suCommandForFs(Context context, String shellCommand) { return RootExecOps.suCommandForFs(instance, context, shellCommand); }

    static String[] suCommandForNs(Context context, String shellCommand, boolean global) { return RootExecOps.suCommandForNs(instance, context, shellCommand, global); }

    String[] suCommandForFs(String shellCommand) { return RootExecOps.suCommandForFs(this, shellCommand); }

    public ShellResult executeGlobalNs(String command, int timeoutSeconds) { return RootExecOps.executeGlobalNs(this, command, timeoutSeconds, null); }

    public ShellResult executeGlobalNs(String command, int timeoutSeconds, ShellProgress.Listener progress) { return RootExecOps.executeGlobalNs(this, command, timeoutSeconds, progress, null); }

    /**
     * Runs a command in the global mount namespace with a pause / cancel token.
     */
    public ShellResult executeGlobalNs(String command, int timeoutSeconds, ShellProgress.Listener progress,
                                        TransferControl control) {
        return RootExecOps.executeGlobalNs(this, command, timeoutSeconds, progress, control);
    }

    volatile int nsWinner;
    volatile boolean nsProbing;

    public void kickNsProbe() { RootExecOps.kickNsProbe(this); }

    public boolean prefersGlobalNs() { return RootExecOps.prefersGlobalNs(this); }


    private static int parseCount(ShellResult r) { return RootExecOps.parseCount(instance, r); }

    public ShellResult executeFs(String command, int timeoutSeconds) { return RootExecOps.executeFs(this, command, timeoutSeconds, null); }

    public ShellResult executeFs(String command, int timeoutSeconds, ShellProgress.Listener progress) { return RootExecOps.executeFs(this, command, timeoutSeconds, progress, null); }

    /**
     * Runs a command with a pause / cancel token attached.
     */
    public ShellResult executeFs(String command, int timeoutSeconds, ShellProgress.Listener progress,
                                 TransferControl control) {
        return RootExecOps.executeFs(this, command, timeoutSeconds, progress, control);
    }

    public List<String> listFiles(String path) throws IOException { return RootFsInfoOps.listFiles(this, path); }


    public boolean exists(String path) { return RootFsInfoOps.exists(this, path); }

    public boolean isDirectory(String path) { return RootFsInfoOps.isDirectory(this, path); }

    public boolean isFile(String path) { return RootFsInfoOps.isFile(this, path); }

    public long getFileSize(String path) { return RootFsInfoOps.getFileSize(this, path); }

    static String emulatedAlias(String path) { return RootFsInfoOps.emulatedAlias(instance, path); }

    public String getPermissions(String path) { return RootFsInfoOps.getPermissions(this, path); }

    public String getOwner(String path) { return RootFsInfoOps.getOwner(this, path); }


    public void chmod(String path, String mode) throws IOException { RootFsMutateOps.chmod(this, path, mode); }

    /**
     * chmod through the mount-namespace probe. Reading a file's mode uses
     * {@link #executeFs} while the old write path used plain {@code execute}, so
     * on devices that need the global namespace the write hit a path the target
     * was not visible at and failed.
     */
    public void chmodFs(String path, String mode) throws IOException {
        RootFsMutateOps.chmodFs(this, path, mode);
    }

    public void chown(String path, String owner, String group) throws IOException { RootFsMutateOps.chown(this, path, owner, group); }

    public void mkdir(String path) throws IOException { RootFsMutateOps.mkdir(this, path); }

    public void delete(String path) throws IOException { RootFsMutateOps.delete(this, path); }

    public void deleteFile(String path) throws IOException { RootFsMutateOps.deleteFile(this, path); }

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
    private String rmProbe(String rmKind, String target, int timeoutSeconds) {
        return RootFsMutateOps.rmProbe(this, rmKind, target, timeoutSeconds);
    }

    public void rename(String oldPath, String newPath) throws IOException { RootFsMutateOps.rename(this, oldPath, newPath); }

    /**
     * Moves one path with {@code mv}, with a pause / cancel token attached.
     *
     * <p>The timeout is generous because a cross-filesystem {@code mv} streams
     * the whole payload; the transfer honours {@code control}, so a cancelled
     * move is stopped through the elevated backend instead of waiting for the
     * cap. A non-zero exit after the data landed (a failed preserve step) is
     * not a failure: the filesystem is the truth, not the exit code.
     */
    public void rename(String oldPath, String newPath, TransferControl control) throws IOException {
        RootFsMutateOps.rename(this, oldPath, newPath, control);
    }


    public void copyFile(String src, String dest) throws IOException { RootCopyMoveOps.copyFile(this, src, dest); }

    public void copyFilePreserving(String src, String dest) throws IOException { RootCopyMoveOps.copyFilePreserving(this, src, dest); }

    public void copyDir(String src, String dest) throws IOException { RootCopyMoveOps.copyDir(this, src, dest); }

    public void copyDirPreserving(String src, String dest) throws IOException { RootCopyMoveOps.copyDirPreserving(this, src, dest); }

    public void copyAllPreserving(List<CopyOp> ops) throws IOException { RootCopyMoveOps.copyAllPreserving(this, ops); }

    public void copyAllPreserving(List<CopyOp> ops, ShellProgress.Listener progress) throws IOException { RootCopyMoveOps.copyAllPreserving(this, ops, progress); }

    public void copyAllPreserving(List<CopyOp> ops, ShellProgress.Listener progress,
                                   TransferControl control) throws IOException {
        RootCopyMoveOps.copyAllPreserving(this, ops, progress, control);
    }

    public void moveAll(List<CopyOp> ops, ShellProgress.Listener progress) throws IOException { RootCopyMoveOps.moveAll(this, ops, progress); }

    public void moveAll(List<CopyOp> ops, ShellProgress.Listener progress,
                        TransferControl control) throws IOException {
        RootCopyMoveOps.moveAll(this, ops, progress, control);
    }

    private boolean moveCompletedDespiteError(List<CopyOp> ops) { return RootCopyMoveOps.moveCompletedDespiteError(this, ops); }

    public List<String> deleteAll(List<String> paths) throws IOException { return RootRemoveOps.deleteAll(this, paths); }

    public List<String> deleteAll(List<String> paths, ShellProgress.Listener progress) throws IOException { return RootRemoveOps.deleteAll(this, paths, progress); }

    /**
     * Deletes a batch, with a pause / cancel token attached to the shell.
     */
    public List<String> deleteAll(List<String> paths, ShellProgress.Listener progress,
                                  TransferControl control) throws IOException {
        return RootRemoveOps.deleteAll(this, paths, progress, control);
    }


    public List<String> deleteTree(List<String> paths, ShellProgress.Listener progress) throws IOException { return RootRemoveOps.deleteTree(this, paths, progress); }

    /**
     * Deletes each path recursively, with a pause / cancel token attached.
     */
    public List<String> deleteTree(List<String> paths, ShellProgress.Listener progress,
                                   TransferControl control) throws IOException {
        return RootRemoveOps.deleteTree(this, paths, progress, control);
    }

    public int countDirs(List<String> paths) { return RootMeasureOps.countDirs(this, paths); }

    static int parseCountMarker(ShellResult r, String marker) { return ShellMarkerOps.parseCountMarker(r, marker); }

    public FileUtils.Measure measure(List<String> paths) { return RootMeasureOps.measure(this, paths); }

    public FileUtils.MeasureSet measureSet(List<String> paths) { return RootMeasureOps.measureSet(this, paths); }

    static FileUtils.MeasureSet parseMeasureSet(ShellResult r, int expected) { return ShellMarkerOps.parseMeasureSet(r, expected); }

    public void touch(String path) throws IOException { RootFileIoOps.touch(this, path); }



    public void writeFile(String path, String content) throws IOException { RootFileIoOps.writeFile(this, path, content); }




    public void installWithInstaller(List<String> apkPaths, String installerPkg, int flags) throws IOException { RootInstallOps.installWithInstaller(this, apkPaths, installerPkg, flags); }

    volatile String lastInstallWarning = "";

    public String getLastInstallWarning() { return RootInstallOps.getLastInstallWarning(this); }


    private static String parseSessionId(String output) { return RootInstallOps.parseSessionId(output); }


    public void uninstallSilent(String packageName) throws IOException { RootAppOps.uninstallSilent(this, packageName); }

    public void clearAppData(String packageName) throws IOException { RootAppOps.clearAppData(this, packageName); }

    public void forceStopApp(String packageName) throws IOException { RootAppOps.forceStopApp(this, packageName); }

    public void enableApp(String packageName) throws IOException { RootAppOps.enableApp(this, packageName); }

    public void disableApp(String packageName) throws IOException { RootAppOps.disableApp(this, packageName); }


    public List<String> getAppApkPaths(String packageName) { return RootAppOps.getAppApkPaths(this, packageName); }

    public String getAppUid(String packageName) { return RootAppOps.getAppUid(this, packageName); }

    private static String findUidInDump(String dump) { return RootAppOps.findUidInDump(dump); }

    public List<String> getAppDataDirs(String packageName) { return RootAppOps.getAppDataDirs(this, packageName); }



    public void reboot(String mode) throws IOException { RootSysStateOps.reboot(this, mode); }






    public static final long MAX_STAGE_BYTES = 1024L * 1024L * 1024L; // 1 GB for large APKs/archives

    public record RootEntry(String path, boolean exists, boolean isDirectory, boolean isFile,
                            long length, long lastModified, String mode) {
    }

    public boolean needsRootFor(String path) { return RootEntryStatOps.needsRootFor(this, path); }

    public RootManager.RootEntry statEntry(String path) { return RootEntryStatOps.statEntry(this, path); }

    public File[] listRootFilesWithStat(String dirPath) { return RootDirListingOps.listRootFilesWithStat(this, dirPath); }

    record ListCacheEntry(File[] files, long at) {
    }

    final LruCache<String, ListCacheEntry> listCache = new LruCache<>(160);
    static final long LIST_CACHE_TTL = 30000L;
    static final long PACKAGE_ROOT_CACHE_TTL = 2L * 60 * 1000L; // 2 minutes for Android/data and Android/obb
    static final long STATIC_DIR_CACHE_TTL = 15L * 60 * 1000L; // 15 minutes for static system dirs
    private static final Pattern PACKAGE_ROOT_DIR = Pattern.compile(
            "^/(?:storage/emulated/\\d+|sdcard|data/media/\\d+)/Android/(?:data|obb)/?$");

    private static boolean isStaticSystemDir(String dir) { return RootListCacheOps.isStaticSystemDir(null, dir); }

    private static boolean isPackageRootDir(String dir) { return RootListCacheOps.isPackageRootDir(null, dir); }



    public synchronized void invalidatePath(String dirPath) { RootListCacheOps.invalidatePath(this, dirPath); }

    public synchronized void invalidateTree(String path) { RootListCacheOps.invalidateTree(this, path); }

    private static String canonicalCacheKey(String path) { return RootListCacheOps.canonicalCacheKey(null, path); }

    private static String trimTrailingSlash(String path) { return RootListCacheOps.trimTrailingSlash(null, path); }

    private static String parentOfPath(String norm) { return RootListCacheOps.parentOfPath(null, norm); }

    public synchronized void invalidateListCache() { RootListCacheOps.invalidateListCache(this); }






    /**
     * Parses the date field of an {@code ls -l} line. Toybox prints several
     * shapes depending on the file's age and build, and the previous parser
     * only understood two of them, so every line in the {@code MM-DD HH:MM}
     * form was discarded - which silently emptied a listing and dropped the
     * whole folder onto the metadata-less fallback.
     */
    static long parseLsDateTimeFlexible(String dateTime) {
        return RootDirListingOps.parseLsDateTimeFlexible(null, dateTime);
    }

    private static boolean isAppDataDir(String dirPath) { return RootDirListingOps.isAppDataDir(null, dirPath); }






    /**
     * Streams a root-only file into a pipe and hands out the read end.
     *
     * <p>A DocumentsProvider cannot pass on a descriptor it opened with its own
     * uid, so the bytes are produced by {@code su -c cat} in a background pump
     * and the consumer reads them from the pipe. Nothing is buffered in memory,
     * so a multi-gigabyte path behaves exactly like a small one.
     */
    public ParcelFileDescriptor openReadPipe(String srcPath) throws IOException {
        return RootPipeStreamOps.openReadPipe(this, srcPath);
    }

    private static void closeQuietly(ParcelFileDescriptor pfd) { RootPipeStreamOps.closeQuietly(null, pfd); }

    public long streamFromRoot(String srcPath, OutputStream out, long maxBytes) throws IOException { return RootPipeStreamOps.streamFromRoot(this, srcPath, out, maxBytes); }

    /**
     * Binary-safe root write-back: streams a local staged file into
     * {@code su -c "cat > dst"}. Using {@code cat >} (truncate) preserves the
     * existing inode owner/permissions when overwriting, which is safer than
     * {@code cp} (which could orphan perms). Refuses blocked/critical paths.
     */
    public void streamToRoot(File localSrc, String dstPath) throws IOException {
        RootPipeStreamOps.streamToRoot(this, localSrc, dstPath);
    }





}
