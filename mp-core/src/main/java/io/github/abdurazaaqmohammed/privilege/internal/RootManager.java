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
    private final RootBatchOps batchOps = new RootBatchOps(this);
    private final RootDirListing dirListing = new RootDirListing(this);
    private final RootPmOps pmOps = new RootPmOps(this);
    private final RootListCache listCacheOps = new RootListCache(this);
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

    public void copyAllPreserving(List<CopyOp> ops) throws IOException { batchOps.copyAllPreserving(ops); }
    public void copyAllPreserving(List<CopyOp> ops, ShellProgress.Listener progress) throws IOException { batchOps.copyAllPreserving(ops, progress); }
    public void copyAllPreserving(List<CopyOp> ops, ShellProgress.Listener progress, TransferControl control) throws IOException { batchOps.copyAllPreserving(ops, progress, control); }
    public void moveAll(List<CopyOp> ops, ShellProgress.Listener progress) throws IOException { batchOps.moveAll(ops, progress); }
    public void moveAll(List<CopyOp> ops, ShellProgress.Listener progress, TransferControl control) throws IOException { batchOps.moveAll(ops, progress, control); }
    public List<String> deleteAll(List<String> paths) throws IOException { return batchOps.deleteAll(paths); }
    public List<String> deleteAll(List<String> paths, ShellProgress.Listener progress) throws IOException { return batchOps.deleteAll(paths, progress); }
    public List<String> deleteAll(List<String> paths, ShellProgress.Listener progress, TransferControl control) throws IOException { return batchOps.deleteAll(paths, progress, control); }
    public List<String> deleteTree(List<String> paths, ShellProgress.Listener progress) throws IOException { return batchOps.deleteTree(paths, progress); }
    public List<String> deleteTree(List<String> paths, ShellProgress.Listener progress, TransferControl control) throws IOException { return batchOps.deleteTree(paths, progress, control); }
    public int countDirs(List<String> paths) { return batchOps.countDirs(paths); }
    public FileUtils.Measure measure(List<String> paths) { return batchOps.measure(paths); }
    public FileUtils.MeasureSet measureSet(List<String> paths) { return batchOps.measureSet(paths); }

    File[] listRootFilesFresh(String dirPath) { return dirListing.listRootFilesFresh(dirPath); }
    public File[] listAppDataDirsExplicit(String dirPath) { return dirListing.listAppDataDirsExplicit(dirPath); }
    public File[] listRootFilesPortable(String dirPath) { return dirListing.listRootFilesPortable(dirPath); }
    public File[] listRootFilesDetailed(String dirPath) { return dirListing.listRootFilesDetailed(dirPath); }

    public void uninstallSilent(String packageName) throws IOException { pmOps.uninstallSilent(packageName); }
    public void clearAppData(String packageName) throws IOException { pmOps.clearAppData(packageName); }
    public void forceStopApp(String packageName) throws IOException { pmOps.forceStopApp(packageName); }
    public void enableApp(String packageName) throws IOException { pmOps.enableApp(packageName); }
    public void disableApp(String packageName) throws IOException { pmOps.disableApp(packageName); }
    public List<String> getAppApkPaths(String packageName) { return pmOps.getAppApkPaths(packageName); }
    public String getAppUid(String packageName) { return pmOps.getAppUid(packageName); }
    public List<String> getAppDataDirs(String packageName) { return pmOps.getAppDataDirs(packageName); }
    public List<String> getInstalledPackages() throws IOException { return pmOps.getInstalledPackages(); }
    public void reboot(String mode) throws IOException { pmOps.reboot(mode); }
    public String getBuildProp() throws IOException { return pmOps.getBuildProp(); }
    public void backupAppData(String packageName, String outputPath) throws IOException { pmOps.backupAppData(packageName, outputPath); }
    public void restoreAppData(String packageName, String archivePath) throws IOException { pmOps.restoreAppData(packageName, archivePath); }

    public File[] listRootFilesWithStat(String dirPath) { return listCacheOps.listRootFilesWithStat(dirPath); }
    public void invalidatePath(String dirPath) { listCacheOps.invalidatePath(dirPath); }
    public void invalidateTree(String path) { listCacheOps.invalidateTree(path); }
    public void invalidateListCache() { listCacheOps.invalidateListCache(); }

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
































    static int parseCountMarker(ShellResult r, String marker) {
        return ShellMarkerOps.parseCountMarker(r, marker);
    }



    /** Thin delegate to the merged parser in {@link ShellMarkerOps} (was an exact duplicate). */
    static FileUtils.MeasureSet parseMeasureSet(ShellResult r, int expected) {
        return ShellMarkerOps.parseMeasureSet(r, expected);
    }
























    private static String findUidInDump(String dump) {
        return RootShellRules.defaultInstance.findUidInDump(dump);
    }



    







    public static final long MAX_STAGE_BYTES = 1024L * 1024L * 1024L; // 1 GB for large APKs/archives

    public record RootEntry(String path, boolean exists, boolean isDirectory, boolean isFile,
                            long length, long lastModified, String mode) {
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














}
