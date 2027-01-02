package io.github.abdurazaaqmohammed.privilege.internal;

import io.github.abdurazaaqmohammed.privilege.api.AdbAccess;
import io.github.abdurazaaqmohammed.privilege.internal.RootManager;
import io.github.abdurazaaqmohammed.privilege.internal.ShellBatchControl;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.privilege.internal.ShizukuShell;
import io.github.abdurazaaqmohammed.privilege.internal.ipc.IFileService;
import io.github.abdurazaaqmohammed.privilege.internal.ipc.ShizukuConnection;
import io.github.abdurazaaqmohammed.privilege.internal.ipc.ShizukuFileService;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.io.ShizukuTraversablePaths;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.privilege.api.FileOpsSession.CopyOp;
import rikka.shizuku.Shizuku;

public final class ShizukuManager {

    public static final int PERMISSION_CODE = 5101;

    private static final Pattern ALLOWED =
            Pattern.compile("^(?:/storage/emulated/\\d+|/sdcard)/Android/(data|obb|media)(/.*)?$");

    private static volatile Boolean cachedRunning;
    private static volatile Boolean cachedPermission;

    private ShizukuManager() {
    }

    public static Boolean peekRunningCached() {
        return AdbAccess.supported() ? Boolean.valueOf(AdbAccess.connected()) : cachedRunning;
    }

    public static Boolean peekPermissionCached() {
        return AdbAccess.supported() ? Boolean.valueOf(AdbAccess.connected()) : cachedPermission;
    }

    public static boolean isRunningCached() {
        return Boolean.TRUE.equals(peekRunningCached());
    }

    public static boolean hasPermissionCached() {
        return isRunningCached() && Boolean.TRUE.equals(peekPermissionCached());
    }

    /**
     * Blocking tri-state probe: caches only a successful ping (or a
     * definitive pre-v11 / pre-API-23 answer). A throw (binder not yet
     * received, dead binder IPC, ...) returns {@code null} and leaves the
     * cache untouched — unknown when nothing definitive was ever cached —
     * so a transient failure is never replayed as "not running".
     */
    public static Boolean probeRunning() {
        if (AdbAccess.supported()) return AdbAccess.connected();
        if (Build.VERSION.SDK_INT < 23) {
            cachedRunning = false;
            return Boolean.FALSE;
        }
        try {
            if (Shizuku.isPreV11()) {
                cachedRunning = false;
                return Boolean.FALSE;
            }
            boolean running = Shizuku.pingBinder();
            cachedRunning = running;
            return running;
        } catch (Throwable e) {
            return null;
        }
    }

    public static boolean isRunning() {
        return Boolean.TRUE.equals(probeRunning());
    }

    /**
     * Blocking tri-state permission probe, mirroring {@link #probeRunning()}:
     * only a successful check (or a definitive not-running answer) is
     * cached; throws and unknown-running leave the permission cache
     * untouched. {@code null} means unknown.
     */
    public static Boolean probePermission() {
        Boolean running = probeRunning();
        if (running == null) return null;
        if (AdbAccess.supported() || !running) {
            cachedPermission = running;
            return running;
        }
        try {
            boolean granted = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
            cachedPermission = granted;
            return granted;
        } catch (Throwable e) {
            return null;
        }
    }

    public static boolean hasPermission() {
        return Boolean.TRUE.equals(probePermission());
    }

    public static boolean isDeniedForever() {
        try {
            return !AdbAccess.supported() && isRunning() && Shizuku.shouldShowRequestPermissionRationale();
        } catch (Throwable e) {
            return false;
        }
    }

    public static boolean ready() {
        if (AdbAccess.supported()) return AdbAccess.connected();
        try {
            return isRunning() && hasPermission();
        } catch (Throwable e) {
            return false;
        }
    }

    public static void clearCachedState() {
        cachedRunning = null;
        cachedPermission = null;
    }

    public static void requestPermission(Activity activity,
                                         Shizuku.OnRequestPermissionResultListener listener) {
        try {
            if (AdbAccess.supported() || Shizuku.isPreV11()) return;
            Shizuku.addRequestPermissionResultListener(listener);
            Shizuku.requestPermission(PERMISSION_CODE);
        } catch (Throwable ignored) {
        }
    }

    public static void removePermissionListener(Shizuku.OnRequestPermissionResultListener listener) {
        try {
            Shizuku.removeRequestPermissionResultListener(listener);
        } catch (Throwable ignored) {
        }
    }

    public static void warmUp(Context context) {
        if (context == null || AdbAccess.supported() || !ready()) return;
        ShizukuConnection.ensureBackground(context);
    }

    public static void stopFileService(Context context) {
        if (context != null) ShizukuConnection.unbind(context);
    }

    private static IFileService serviceSync(Context context) throws IOException {
        if (!ready()) throw new IOException("Shizuku not connected or permission missing");
        IFileService s = ShizukuConnection.await(context, 20000);
        if (s == null) throw new IOException("Shizuku service unavailable");
        return s;
    }

    private static IFileService serviceFast() throws IOException {
        if (!ready()) throw new IOException("Shizuku not connected or permission missing");
        IFileService s = ShizukuConnection.peek();
        if (s == null) throw new IOException("Shizuku service starting, try again");
        return s;
    }

    /** Returns the bound user service without blocking non-Android/data paths if still binding. */
    private static IFileService readServiceFastForPath(Context context, String path) {
        if (AdbAccess.connected() || !ready()) return null;
        IFileService s = ShizukuConnection.peek();
        if (s == null && context != null) {
            if (isAllowed(path)) {
                s = ShizukuConnection.await(context, 1500);
            } else {
                ShizukuConnection.ensureBackground(context);
            }
        }
        return s;
    }

    private static IFileService readServiceFast(Context context) {
        return readServiceFastForPath(context, null);
    }

    static Boolean existsBinderIfConnected(String path) {
        if (path == null || AdbAccess.connected() || !ready()) return null;
        IFileService s = ShizukuConnection.peek();
        if (s == null) return null;
        try {
            return s.pathExists(path);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static Boolean isDirectoryBinderIfConnected(String path) {
        if (path == null || AdbAccess.connected() || !ready()) return null;
        IFileService s = ShizukuConnection.peek();
        if (s == null) return null;
        try {
            return s.pathIsDir(path);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static File[] listBinderAsShizukuFiles(Context context, String dirPath) {
        return listWithBinder(context, dirPath, true);
    }

    private static File[] listWithBinder(Context context, String dirPath, boolean asShizukuFile) {
        IFileService s = readServiceFastForPath(context, dirPath);
        if (s == null) return null;
        try {
            List<String> lines = s.dirStat(dirPath);
            if (lines == null) return null;
            return LsListingSupport.parseDirStatLines(dirPath, lines, asShizukuFile);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String serviceError(IFileService s) {
        try {
            String e = s.lastError();
            return e == null || e.isEmpty() ? "Shizuku operation failed" : e;
        } catch (Exception e) {
            return "Shizuku operation failed";
        }
    }

    public static String normalize(String path) {
        if (path == null || !path.startsWith("/")) return null;
        String[] parts = path.split("/");
        ArrayDeque<String> out = new ArrayDeque<>();
        for (String p : parts) {
            if (p.isEmpty() || p.equals(".")) continue;
            if (p.equals("..")) {
                if (!out.isEmpty()) out.removeLast();
            } else {
                out.add(p);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String s : out) sb.append('/').append(s);
        return sb.length() == 0 ? "/" : sb.toString();
    }

    public static boolean isAllowed(String path) {
        String n = normalize(path);
        if (n == null) return false;
        if (n.equals("/sdcard") || n.startsWith("/sdcard/")) {
            n = "/storage/emulated/0" + n.substring("/sdcard".length());
            if (n.isEmpty()) n = "/";
        }
        return ALLOWED.matcher(n).matches();
    }

    public static boolean isTopLevel(String path) {
        String n = normalize(path);
        if (n == null) return true;
        if (n.equals("/sdcard") || n.startsWith("/sdcard/")) {
            n = "/storage/emulated/0" + n.substring("/sdcard".length());
        }
        return n.equals("/storage/emulated/0/Android/data")
                || n.equals("/storage/emulated/0/Android/obb")
                || n.equals("/storage/emulated/0/Android/media");
    }

    private static void requireAllowed(String path) throws IOException {
        if (!ready()) throw new IOException("Shizuku not connected or permission missing");
        if (!isAllowed(path)) throw new IOException("Shizuku cannot access this path");
    }

    /**
     * Write, openRead, and shell commands keep using the shell fallback outside
     * app-private Android/{data,obb,media} trees so security boundaries stay intact.
     */
    private static boolean useShell(String path) {
        return AdbAccess.connected() || !isAllowed(path);
    }

    private static String shellArg(String path) {
        return ShellQuote.escapeShellArg(path);
    }

    /** Directory listing over the shell, using persistent mpio serve when available. */
    private static LsListingSupport.ParsedListing listWithShellResult(String dirPath) {
        try {
            File[] nativeFiles = NativeRootManager.shizukuListDir(ShizukuManager.appContextForNative(), dirPath);
            if (nativeFiles != null) {
                return new LsListingSupport.ParsedListing(nativeFiles, false);
            }
            ShizukuShell.Result r = ShizukuShell.exec(
                    LsListingSupport.buildSingleCallLsOrProbeCommand(dirPath), 30);
            if (r == null || r.exitCode == 4 || r.stdout == null) return null;
            LsListingSupport.ParsedListing parsed = LsListingSupport.parseSinglePassOutput(dirPath, r.stdout, false);
            if (!r.success && !parsed.traversableFallback && (parsed.files == null || parsed.files.length == 0)) return null;
            return parsed;
        } catch (Throwable e) {
            return null;
        }
    }

    private static IOException shellError(String what, ShizukuShell.Result r) {
        String err = r == null ? null : (r.stderr == null || r.stderr.isEmpty() ? r.stdout : r.stderr);
        if (err != null && err.length() > 200) err = err.substring(0, 200);
        return new IOException(err == null || err.trim().isEmpty() ? what + " failed" : err.trim());
    }

    /**
     * Last-resort delete through the Shizuku shell.
     *
     * <p>The user service deletes with plain {@code java.io.File} as the shell
     * uid, which the FUSE layer of some ROMs refuses even inside the allowed
     * Android/{data,obb,media} trees. An adb-style shell process (what
     * {@code adb shell rm} uses) is usually still allowed to unlink there, so
     * a service refusal retries over the shell before giving up.
     */
    private static boolean deleteViaShell(String path) {
        try {
            if (!ShizukuShell.isGranted()) return false;
            if (PathGuards.isPathBlocked(path)) return false;
            String arg = shellArg(path);
            // rm followed by an existence probe, so a silent FUSE refusal is
            // not reported as success (rm -rf exits 0 when nothing matched).
            ShizukuShell.Result r = ShizukuShell.exec(
                    "rm -rf -- " + arg + " ; [ ! -e " + arg + " ]", 120);
            return r != null && r.success;
        } catch (Throwable t) {
            return false;
        }
    }

    private static void throwIfShellFails(String command, String what, int timeout) throws IOException {
        throwIfShellFails(command, what, timeout, null);
    }

    /**
     * Wall-clock budget for a shell batch: per-item handling plus a
     * conservative 10 MB/s for the payload. A timeout kills the batch and
     * throws its work away, so big transfers must get the time they need
     * instead of a flat per-item count that a multi-gigabyte copy blows
     * through while it is still making progress.
     */
    private static int batchTimeout(List<CopyOp> ops) {
        int timeout = 60;
        if (ops != null) {
            for (CopyOp op : ops) {
                if (op.src == null || op.dest == null) continue;
                timeout += (int) Math.max(op.directory ? 120 : 60, op.bytes / (10L * 1024 * 1024));
            }
        }
        return timeout;
    }

    /**
     * True when a "failed" move batch actually landed: every source is gone and
     * every destination is present. See the matching check in
     * {@link RootManager#moveAll} for why the exit code alone cannot be trusted.
     */
    private static boolean moveCompletedDespiteError(Context context, List<CopyOp> ops) {
        if (ops == null || ops.isEmpty()) return false;
        for (CopyOp op : ops) {
            String src = op.src;
            String dest = op.dest;
            if (src == null || dest == null || src.isEmpty() || dest.isEmpty() || src.equals(dest)) continue;
            if (exists(context, src) || !exists(context, dest)) return false;
        }
        return true;
    }

    private static void throwIfShellFails(String command, String what, int timeout,
                                          ShellProgress.Listener progress) throws IOException {
        throwIfShellFails(command, what, timeout, progress, null);
    }

    /**
     * Runs a command with a pause / cancel token attached.
     *
     * <p>The batch reports its own process id and every signal is sent through
     * another Shizuku shell, because the batch runs as the shell user and the
     * app is not allowed to signal it directly.
     */
    private static void throwIfShellFails(String command, String what, int timeout,
                                          ShellProgress.Listener progress,
                                          TransferControl control) throws IOException {
        if (!ready()) throw new IOException("Shizuku not connected or permission missing");
        if (control == null) {
            ShizukuShell.Result r = ShizukuShell.exec(command, timeout, progress);
            if (r == null || !r.success) throw shellError(what, r);
            return;
        }
        ShellBatchControl batch = new ShellBatchControl(control, ShizukuManager::runSignalCommand);
        try {
            ShizukuShell.Result r = ShizukuShell.exec(command, timeout, batch.wrap(progress));
            if (batch.wasCancelled()) throw new TransferCancelledException();
            if (r == null || !r.success) throw shellError(what, r);
        } finally {
            batch.detach();
        }
    }

    /**
     * Runs a signal command as the shell user.
     *
     * <p>It runs on its own thread because the caller is the UI thread, and a
     * signal command costs a binder round trip.
     */
    private static void runSignalCommand(String command) {
        try {
            ShizukuShell.exec(command, 10, null);
        } catch (Throwable ignored) {
            // Signalling is best effort.
        }
    }

    public static boolean exists(Context context, String path) {
        ShizukuListingCache.StatEntry cached = ShizukuListingCache.getStatIfFresh(path);
        if (cached != null) return cached.exists;
        if (ShizukuConnection.peek() == null) ShizukuConnection.ensureBackground(context);
        boolean res;
        try {
            IFileService s = readServiceFastForPath(context, path);
            if (s != null) {
                res = s.pathExists(path);
                ShizukuListingCache.putStat(path, res, res ? null : Boolean.FALSE);
                return res;
            }
            res = useShell(path) && shellTest(path, "-e");
        } catch (Throwable e) {
            res = useShell(path) && shellTest(path, "-e");
        }
        ShizukuListingCache.putStat(path, res, res ? null : Boolean.FALSE);
        return res;
    }

    public static boolean isDirectory(Context context, String path) {
        ShizukuListingCache.StatEntry cached = ShizukuListingCache.getStatIfFresh(path);
        if (cached != null && cached.isDirectory != null) return cached.exists && cached.isDirectory;
        if (ShizukuConnection.peek() == null) ShizukuConnection.ensureBackground(context);
        boolean res;
        try {
            IFileService s = readServiceFastForPath(context, path);
            if (s != null) {
                res = s.pathIsDir(path);
                ShizukuListingCache.putStat(path, res ? true : (cached != null && cached.exists), res);
                return res;
            }
            res = useShell(path) && shellTest(path, "-d");
        } catch (Throwable e) {
            res = useShell(path) && shellTest(path, "-d");
        }
        ShizukuListingCache.putStat(path, res ? true : (cached != null && cached.exists), res);
        return res;
    }

    public static boolean isFile(Context context, String path) {
        ShizukuListingCache.StatEntry cached = ShizukuListingCache.getStatIfFresh(path);
        if (cached != null && cached.isDirectory != null) return cached.exists && !cached.isDirectory;
        if (ShizukuConnection.peek() == null) ShizukuConnection.ensureBackground(context);
        try {
            IFileService s = readServiceFastForPath(context, path);
            if (s != null) {
                boolean res = s.pathIsFile(path);
                if (res) ShizukuListingCache.putStat(path, true, false);
                return res;
            }
            if (useShell(path)) {
                boolean res = !shellTest(path, "-d") && shellTest(path, "-e");
                if (res) ShizukuListingCache.putStat(path, true, false);
                return res;
            }
            return false;
        } catch (Throwable e) {
            return useShell(path) && !shellTest(path, "-d") && shellTest(path, "-e");
        }
    }

    public static long getFileSize(Context context, String path) {
        try {
            IFileService s = readServiceFast(context);
            if (s != null) return s.pathSize(path);
            if (useShell(path)) return shellStat(path, "%s");
            return -1;
        } catch (Throwable e) {
            return useShell(path) ? shellStat(path, "%s") : -1;
        }
    }

    public static long getMtime(Context context, String path) {
        try {
            IFileService s = readServiceFast(context);
            if (s != null) return s.pathMtime(path);
            if (useShell(path)) {
                long m = shellStat(path, "%Y");
                return m < 0 ? 0 : m * 1000L;
            }
            return 0;
        } catch (Throwable e) {
            if (useShell(path)) {
                long m = shellStat(path, "%Y");
                return m < 0 ? 0 : m * 1000L;
            }
            return 0;
        }
    }

    private static boolean shellTest(String path, String op) {
        try {
            if (!ShizukuShell.isGranted()) return false;
            return ShizukuShell.exec("[ " + op + " " + ShellQuote.escapeShellArg(path) + " ]", 15).success;
        } catch (Throwable e) {
            return false;
        }
    }

    private static long shellStat(String path, String format) {
        try {
            if (!ShizukuShell.isGranted()) return -1;
            ShizukuShell.Result r = ShizukuShell.exec("stat -c " + format + " " + ShellQuote.escapeShellArg(path), 15);
            if (r == null || !r.success || r.stdout == null) return -1;
            return Long.parseLong(r.stdout.trim().split("\\s+")[0]);
        } catch (Throwable e) {
            return -1;
        }
    }

    public static boolean touchMtimeShell(String path, long millis) {
        try {
            if (PathGuards.isPathBlocked(path)) return false;
            long secs = millis / 1000L;
            return ShizukuShell.exec("touch -d @" + secs + " " + ShellQuote.escapeShellArg(path), 15).success;
        } catch (Throwable e) {
            return false;
        }
    }

    public static long streamFromShell(String srcPath, OutputStream out, long maxBytes) throws IOException {
        if (srcPath == null || srcPath.isEmpty()) throw new IOException("No source path");
        String arg = ShellQuote.escapeShellArg(srcPath);
        // `-e` only tests the directory entry, not read access: a path the shell
        // can stat but not read (many /vendor and /odm files) used to fail later
        // as an opaque "exit 1" from cat.
        if (!ShizukuShell.isGranted()) throw new IOException("Shizuku not granted");
        // Streamed, not buffered: execBytes() used to read the whole file into
        // one byte[] here, so a large file either crawled through the GC or died
        // with OutOfMemoryError. The two preflight spawns are gone as well - the
        // reason a failed read is reported now comes from cat's own stderr.
        ShizukuShell.Stream stream = ShizukuShell.execStream("cat -- " + arg);
        try {
            byte[] buf = new byte[131072];
            long total = 0;
            int n;
            while ((n = stream.in().read(buf)) != -1) {
                total += n;
                if (total > maxBytes) throw new IOException("File too large");
                out.write(buf, 0, n);
            }
            out.flush();
            if (!stream.finish(120)) throw new IOException(stream.describeFailure());
            return total;
        } finally {
            stream.close();
        }
    }

    public static long streamToShell(File localSrc, String dstPath) throws IOException {
        if (localSrc == null || !localSrc.isFile() || !localSrc.canRead()) {
            throw new IOException("Staged file unreadable");
        }
        if (PathGuards.isPathBlocked(dstPath)) throw new IOException("Blocked: refusing to write critical path");
        ShellTransports.writeAtomic(localSrc, dstPath);
        return localSrc.length();
    }

    static Context appContextForNative() {
        return io.github.ratul.topactivity.App.getInstance();
    }

    public static long dirSize(Context context, String path) {
        try {
            if (useShell(path)) {
                String cmd = "if command -v timeout >/dev/null 2>&1; then timeout 5 du -sk -- "
                        + shellArg(path) + " 2>/dev/null; else du -sk -- "
                        + shellArg(path) + " 2>/dev/null; fi";
                ShizukuShell.Result r = ShizukuShell.exec(cmd, 60);
                if (r == null || !r.success || r.stdout == null) return -1;
                String[] parts = r.stdout.trim().split("\\s+");
                return Long.parseLong(parts[0].trim()) * 1024L;
            }
            requireAllowed(path);
            return serviceSync(context).dirSize(path);
        } catch (Throwable e) {
            return -1;
        }
    }

    public static Map<String, Long> dirSizeTree(Context context, String path) {
        Map<String, Long> map = new HashMap<>();
        if (path == null || path.isEmpty()) return map;
        try {
            if (ShizukuShell.isGranted() && context != null) {
                File[] children = listWithStat(context, path);
                if (children != null) {
                    List<String> dirs = new ArrayList<>();
                    for (File c : children) if (c.isDirectory()) dirs.add(c.getAbsolutePath());
                    if (dirs.isEmpty()) return map;
                    Map<String, Long> batch = NativeRootManager.sizes(context, dirs, 5000L);
                    if (batch != null && !batch.isEmpty()) {
                        map.putAll(batch);
                        return map;
                    }
                }
            }
            if (ShizukuShell.isAvailable()) {
                String cmd = "timeout 5 du -d 1 -k -- " + shellArg(path) + " 2>/dev/null || du -d 1 -k -- " + shellArg(path) + " 2>/dev/null";
                ShizukuShell.Result r = ShizukuShell.exec(cmd, 5);
                if (r != null && r.success && r.stdout != null && !r.stdout.trim().isEmpty()) {
                    String[] lines = r.stdout.split("\n");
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
            }
        } catch (Throwable ignored) {}
        return map;
    }

    public static File[] listWithStat(Context context, String dirPath) {
        if (dirPath == null || dirPath.isEmpty()) return null;
        return ShizukuListingCache.getOrFetchDirectory(dirPath, false, () -> {
            IFileService s = readServiceFastForPath(context, dirPath);
            if (s != null) {
                try {
                    List<String> lines = s.dirStat(dirPath);
                    if (lines != null) {
                        boolean traversableOnly = !isAllowed(dirPath)
                                && !"/".equals(PathGuards.normalizePath(dirPath))
                                && !ShizukuTraversablePaths.candidateTargetsByDirectChild(dirPath).isEmpty();
                        return new ShizukuListingCache.FetchResult(
                                LsListingSupport.parseDirStatLines(dirPath, lines, false),
                                traversableOnly);
                    }
                } catch (Throwable ignored) {
                }
            }
            if (!useShell(dirPath)) return new ShizukuListingCache.FetchResult(null, false);
            LsListingSupport.ParsedListing parsed = listWithShellResult(dirPath);
            return parsed == null
                    ? new ShizukuListingCache.FetchResult(null, false)
                    : new ShizukuListingCache.FetchResult(parsed.files, parsed.traversableFallback);
        });
    }

    public static long streamFrom(Context context, String srcPath, OutputStream out, long maxBytes) throws IOException {
        if (useShell(srcPath)) return streamFromShell(srcPath, out, maxBytes);
        requireAllowed(srcPath);
        IFileService s = serviceSync(context);
        ParcelFileDescriptor pfd;
        try {
            pfd = s.openRead(srcPath, maxBytes);
        } catch (Exception e) {
            throw new IOException("Shizuku read failed: " + e.getMessage());
        }
        if (pfd == null) throw new IOException(serviceError(s));
        try (InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(pfd)) {
            byte[] buf = new byte[65536];
            long total = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > maxBytes) throw new IOException("File too large");
                out.write(buf, 0, n);
            }
            out.flush();
            return total;
        }
    }

    /**
     * Opens a Shizuku-only path for reading as a descriptor, for the Documents
     * provider.
     *
     * <p>Inside Android/{data,obb,media} the already-running user service
     * produces the descriptor itself; anywhere else the shell streams
     * {@code cat} into a pipe. No staging copy is made, so the size of the file
     * does not matter.</p>
     */
    public static ParcelFileDescriptor openReadPipe(Context context, String srcPath) throws IOException {
        if (srcPath == null || !srcPath.startsWith("/")) {
            throw new IOException("Refusing to open non-absolute path");
        }
        if (!ShizukuShell.isGranted()) throw new IOException("Shell access is not connected");
        if (!useShell(srcPath)) {
            requireAllowed(srcPath);
            try {
                IFileService s = serviceSync(context);
                ParcelFileDescriptor pfd = s.openRead(srcPath, Long.MAX_VALUE);
                if (pfd != null) return pfd;
            } catch (Exception ignored) {
                // The service only opens the app-private trees and may be
                // restarting; the shell below can still serve the same path.
            }
        }
        ParcelFileDescriptor[] pipe;
        try {
            pipe = ParcelFileDescriptor.createPipe();
        } catch (IOException e) {
            throw new IOException("Pipe failed: " + e.getMessage(), e);
        }
        final ShizukuShell.Stream stream;
        try {
            stream = ShizukuShell.execStream("cat -- " + shellArg(srcPath));
        } catch (IOException e) {
            closeQuietly(pipe);
            throw e;
        }
        Thread pump = new Thread(() -> {
            try (InputStream in = stream.in();
                 OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])) {
                byte[] buf = new byte[131072];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            } catch (Exception ignored) {
                // A reader that closes early surfaces here; the stream is closed
                // below either way.
            } finally {
                stream.close();
            }
        }, "mp-shizuku-read-pump");
        pump.setDaemon(true);
        pump.start();
        return pipe[0];
    }

    private static void closeQuietly(ParcelFileDescriptor[] pipe) {
        if (pipe == null) return;
        for (ParcelFileDescriptor p : pipe) {
            try {
                if (p != null) p.close();
            } catch (Exception ignored) {
            }
        }
    }

    public static void streamTo(Context context, File localSrc, String dstPath) throws IOException {
        try {
            if (useShell(dstPath)) {
                streamToShell(localSrc, dstPath);
                return;
            }
            requireAllowed(dstPath);
            if (isTopLevel(dstPath)) throw new IOException("Refusing protected top-level path");
            if (localSrc == null || !localSrc.isFile() || !localSrc.canRead()) {
                throw new IOException("Staged file unreadable");
            }
            if (localSrc.length() > ShizukuFileService.MAX_BYTES) throw new IOException("File too large");
            IFileService s = serviceSync(context);
            ParcelFileDescriptor[] pipe;
            try {
                pipe = ParcelFileDescriptor.createPipe();
            } catch (Exception e) {
                throw new IOException("Pipe failed: " + e.getMessage());
            }
            final ParcelFileDescriptor writeEnd = pipe[1];
            final File src = localSrc;
            Thread pump = new Thread(() -> {
                try (InputStream in = new FileInputStream(src);
                     OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(writeEnd)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                } catch (Exception ignored) {
                }
            });
            pump.start();
            long written;
            try {
                written = s.writeFile(dstPath, pipe[0], ShizukuFileService.MAX_BYTES);
            } catch (Exception e) {
                throw new IOException("Shizuku write failed: " + e.getMessage());
            } finally {
                try {
                    pipe[0].close();
                } catch (Exception ignored) {
                }
            }
            try {
                pump.join(60000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (written < 0) throw new IOException(serviceError(s));
        } finally {
            ShizukuListingCache.invalidateTree(dstPath);
        }
    }

    private static boolean isSharedStoragePath(String path) {
        String n = normalize(path);
        return n != null && (n.startsWith("/storage/emulated/") || "/sdcard".equals(n) || n.startsWith("/sdcard/"));
    }

    public static void copyFile(Context context, String src, String dest) throws IOException {
        try {
            if (useShell(src) || useShell(dest)) {
                File destParent = new File(dest).getParentFile();
                StringBuilder cmd = new StringBuilder();
                if (destParent != null) cmd.append("mkdir -p ").append(shellArg(destParent.getAbsolutePath())).append(" && ");
                // cp, not "cat > dest": the shell copies in the kernel instead of
                // pushing every byte through a pipe, which is what makes a copy from
                // Android/data as fast as the same copy in a native file manager.
                // Shared FUSE storage rejects chmod/chown/utimes from cp -p; fall back to cp -f.
                String copyCmd = "cp -pf -- " + shellArg(src) + ' ' + shellArg(dest);
                if (isSharedStoragePath(dest)) {
                    cmd.append('(').append(copyCmd)
                            .append(" || cp -f -- ").append(shellArg(src)).append(' ').append(shellArg(dest)).append(')');
                } else {
                    cmd.append(copyCmd);
                }
                throwIfShellFails(cmd.toString(), "copy", 600);
                return;
            }
            requireAllowed(src);
            requireAllowed(dest);
            if (isTopLevel(src) || isTopLevel(dest)) throw new IOException("Refusing protected top-level path");
            IFileService s = serviceSync(context);
            try {
                if (!s.copyFile(src, dest)) throw new IOException(serviceError(s));
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException("copy failed: " + e.getMessage());
            }
        } finally {
            ShizukuListingCache.invalidateTree(dest);
        }
    }

    public static void copyDir(Context context, String src, String dest) throws IOException {
        try {
            if (useShell(src) || useShell(dest)) {
                File destParent = new File(dest).getParentFile();
                StringBuilder cmd = new StringBuilder();
                if (destParent != null) cmd.append("mkdir -p ").append(shellArg(destParent.getAbsolutePath())).append(" && ");
                if (isSharedStoragePath(dest)) {
                    cmd.append("((mkdir -p ").append(shellArg(dest))
                            .append(" && (tar -c -C ").append(shellArg(src))
                            .append(" . | tar -xom -C ").append(shellArg(dest))
                            .append(")) || (rm -rf -- ").append(shellArg(dest))
                            .append(" && cp -rf -- ").append(shellArg(src)).append(' ').append(shellArg(dest)).append("))");
                } else {
                    cmd.append("((mkdir -p ").append(shellArg(dest))
                            .append(" && (tar -c -C ").append(shellArg(src))
                            .append(" . | tar -x -C ").append(shellArg(dest))
                            .append(")) || cp -rpf -- ").append(shellArg(src)).append(' ').append(shellArg(dest)).append(')');
                }
                throwIfShellFails(cmd.toString(), "copy", 300);
                return;
            }
            requireAllowed(src);
            requireAllowed(dest);
            if (isTopLevel(src) || isTopLevel(dest)) throw new IOException("Refusing protected top-level path");
            IFileService s = serviceSync(context);
            try {
                if (!s.copyDir(src, dest)) throw new IOException(serviceError(s));
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException("copy failed: " + e.getMessage());
            }
        } finally {
            ShizukuListingCache.invalidateTree(dest);
        }
    }

    /**
     * Runs every copy in one shell process when the shell can reach the paths,
     * and one binder round trip each when it cannot. Per-item shell copies cost
     * a fresh {@code sh -c} process each, which dominated multi-selection copies.
     */
    /**
     * Moves a selection with {@code mv} — a rename on the same filesystem, so
     * a move costs nothing regardless of size, and a copy+unlink only when the
     * two paths really are on different filesystems.
     */
    public static void moveAll(Context context, List<CopyOp> ops,
                               ShellProgress.Listener progress) throws IOException {
        moveAll(context, ops, progress, null);
    }

    /**
     * Moves every item, with a pause / cancel token attached.
     */
    public static void moveAll(Context context, List<CopyOp> ops,
                               ShellProgress.Listener progress,
                               TransferControl control) throws IOException {
        if (ops == null || ops.isEmpty()) return;
        StringBuilder shell = new StringBuilder(ShellProgress.reportPid());
        int shellOps = 0;
        int filesDone = 0;
        long bytesDone = 0L;
        List<CopyOp> service = new ArrayList<>();
        for (CopyOp op : ops) {
            String src = op.src;
            String dest = op.dest;
            if (src == null || dest == null || src.isEmpty() || dest.isEmpty() || src.equals(dest)) continue;
            if (PathGuards.isPathBlocked(src)) {
                throw new IOException("Refusing to move protected path");
            }
            if (useShell(src) || useShell(dest)) {
                shell.append(" && ");
                if (op.destExists && op.directory && !PathGuards.isPathBlocked(dest)) {
                    shell.append("rm -rf ").append(shellArg(dest)).append(" && ");
                }
                File destParent = new File(dest).getParentFile();
                if (destParent != null) shell.append("mkdir -p ").append(shellArg(destParent.getAbsolutePath())).append(" && ");
                shell.append("mv -f -- ").append(shellArg(src)).append(' ').append(shellArg(dest));
                filesDone += Math.max(0, op.files);
                bytesDone += Math.max(0L, op.bytes);
                shell.append(ShellProgress.report(filesDone, bytesDone));
                shellOps++;
            } else {
                service.add(op);
            }
        }
        try {
            if (shellOps > 0) {
                try {
                    throwIfShellFails(shell.toString(), "move", batchTimeout(ops), progress, control);
                } catch (IOException e) {
                    // mv can exit non-zero after the data landed (a failed preserve
                    // step on a cross-filesystem move). Trust the filesystem over
                    // the exit code, or the caller's fallback would recycle the
                    // good destination and re-copy from a vanished source.
                    if (!moveCompletedDespiteError(context, ops)) throw e;
                }
            }
            if (service.isEmpty()) return;
            IFileService s = serviceSync(context);
            for (CopyOp op : service) {
                try {
                    // Same guards the single rename uses: the binder path must not
                    // be talked into touching protected top-level locations.
                    requireAllowed(op.src);
                    requireAllowed(op.dest);
                    if (isTopLevel(op.src) || isTopLevel(op.dest)) {
                        throw new IOException("Refusing protected top-level path");
                    }
                    if (!s.renamePath(op.src, op.dest)) throw new IOException(serviceError(s));
                    filesDone += Math.max(0, op.files);
                    bytesDone += Math.max(0L, op.bytes);
                    if (progress != null) progress.onProgress(filesDone, bytesDone);
                } catch (Exception e) {
                    throw new IOException("move failed: " + e.getMessage(), e);
                }
            }
        } finally {
            invalidateCopyOps(ops, true);
        }
    }

    private static void invalidateCopyOps(List<CopyOp> ops, boolean includeSources) {
        if (ops == null) return;
        for (CopyOp op : ops) {
            if (op == null) continue;
            if (includeSources) ShizukuListingCache.invalidateTree(op.src);
            ShizukuListingCache.invalidateTree(op.dest);
        }
    }

    private static void invalidatePaths(List<String> paths) {
        if (paths == null) return;
        for (String path : paths) {
            ShizukuListingCache.invalidateTree(path);
        }
    }

    public static void copyAllPreserving(Context context, List<CopyOp> ops) throws IOException {
        copyAllPreserving(context, ops, null);
    }

    /**
     * Runs every copy in one shell process when the shell can reach the paths,
     * and one binder round trip each when it cannot. Per-item shell copies cost
     * a fresh {@code sh -c} process each, which dominated multi-selection copies.
     *
     * <p>Shell work emits a {@link ShellProgress} marker per item so the batch
     * stays one process while still reporting numbers; binder work reports after
     * each round trip.
     */
    public static void copyAllPreserving(Context context, List<CopyOp> ops,
                                         ShellProgress.Listener progress) throws IOException {
        copyAllPreserving(context, ops, progress, null);
    }

    /**
     * Copies every item, with a pause / cancel token attached.
     */
    public static void copyAllPreserving(Context context, List<CopyOp> ops,
                                         ShellProgress.Listener progress,
                                         TransferControl control) throws IOException {
        if (ops == null || ops.isEmpty()) return;
        // The batch reports its own process id first, so the app can signal it.
        StringBuilder shell = new StringBuilder(ShellProgress.reportPid());
        int shellOps = 0;
        int filesDone = 0;
        long bytesDone = 0L;
        List<CopyOp> service = new ArrayList<>();
        for (CopyOp op : ops) {
            String src = op.src;
            String dest = op.dest;
            if (src == null || dest == null || src.isEmpty() || dest.isEmpty() || src.equals(dest)) continue;
            if (useShell(src) || useShell(dest)) {
                shell.append(" && ");
                if (op.destExists && op.directory && !PathGuards.isPathBlocked(dest)) {
                    shell.append("rm -rf ").append(shellArg(dest)).append(" && ");
                }
                File destParent = new File(dest).getParentFile();
                if (destParent != null) shell.append("mkdir -p ").append(shellArg(destParent.getAbsolutePath())).append(" && ");
                if (op.directory) {
                    shell.append("cp -rpf -- ").append(shellArg(src)).append(' ').append(shellArg(dest));
                } else {
                    shell.append("cp -pf -- ").append(shellArg(src)).append(' ').append(shellArg(dest));
                }
                filesDone += Math.max(0, op.files);
                bytesDone += Math.max(0L, op.bytes);
                shell.append(ShellProgress.report(filesDone, bytesDone));
                shellOps++;
            } else {
                service.add(op);
            }
        }
        try {
            if (shellOps > 0) {
                throwIfShellFails(shell.toString(), "copy", batchTimeout(ops), progress, control);
            }
            if (service.isEmpty()) return;
            IFileService s = serviceSync(context);
            for (CopyOp op : service) {
                requireAllowed(op.src);
                requireAllowed(op.dest);
                if (isTopLevel(op.src) || isTopLevel(op.dest)) throw new IOException("Refusing protected top-level path");
                if (op.destExists && op.directory) {
                    try {
                        s.deletePath(op.dest);
                    } catch (Exception ignored) {
                    }
                }
                boolean ok;
                if (op.directory) {
                    try {
                        ok = s.copyDir(op.src, op.dest);
                    } catch (RemoteException e) {
                        throw new IOException("copy failed: " + e.getMessage());
                    }
                } else {
                    try {
                        ok = s.copyFile(op.src, op.dest);
                    } catch (RemoteException e) {
                        throw new IOException("copy failed: " + e.getMessage());
                    }
                }
                if (!ok) throw new IOException(serviceError(s));
                try {
                    s.touchMtime(op.dest, s.pathMtime(op.src));
                } catch (Exception ignored) {
                }
                filesDone += Math.max(0, op.files);
                bytesDone += Math.max(0L, op.bytes);
                if (progress != null) progress.onProgress(filesDone, bytesDone);
            }
        } finally {
            invalidateCopyOps(ops, false);
        }
    }

    public static void mkdir(Context context, String path) throws IOException {
        try {
            if (useShell(path)) {
                throwIfShellFails("mkdir -p " + shellArg(path), "mkdir", 30);
                return;
            }
            requireAllowed(path);
            IFileService s = serviceSync(context);
            try {
                if (!s.mkdir(path)) throw new IOException(serviceError(s));
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException("mkdir failed: " + e.getMessage());
            }
        } finally {
            ShizukuListingCache.invalidateTree(path);
        }
    }

    public static void delete(Context context, String path) throws IOException {
        try {
            if (useShell(path)) {
                if (PathGuards.isPathBlocked(path) || isTopLevel(path)) throw new IOException("Blocked: refusing to delete critical path");
                throwIfShellFails("rm -rf " + shellArg(path), "delete", 120);
                return;
            }
            requireAllowed(path);
            if (isTopLevel(path)) throw new IOException("Refusing protected top-level path");
            IFileService s = serviceSync(context);
            try {
                if (!s.deletePath(path)) throw new IOException(serviceError(s));
            } catch (IOException e) {
                if (deleteViaShell(path)) return;
                throw e;
            } catch (Exception e) {
                if (deleteViaShell(path)) return;
                throw new IOException("delete failed: " + e.getMessage());
            }
        } finally {
            ShizukuListingCache.invalidateTree(path);
        }
    }

    public static void deleteAll(Context context, List<String> paths) throws IOException {
        deleteAll(context, paths, null);
    }

    /**
     * Shell-deletable paths go out in chunks of 32 with a marker after each, so
     * one process still does the work but the dialog gets a moving counter.
     * Binder-deleted paths report after each round trip.
     */
    public static void deleteAll(Context context, List<String> paths,
                                 ShellProgress.Listener progress) throws IOException {
        deleteAll(context, paths, progress, null);
    }

    /**
     * Deletes every path, with a pause / cancel token attached.
     */
    public static void deleteAll(Context context, List<String> paths,
                                 ShellProgress.Listener progress,
                                 TransferControl control) throws IOException {
        if (paths == null || paths.isEmpty()) return;
        List<String> shellPaths = new ArrayList<>();
        List<String> service = new ArrayList<>();
        for (String path : paths) {
            if (path == null || path.isEmpty()) continue;
            if (useShell(path)) {
                if (PathGuards.isPathBlocked(path) || isTopLevel(path)) throw new IOException("Blocked: refusing to delete critical path");
                shellPaths.add(path);
            } else {
                requireAllowed(path);
                if (isTopLevel(path)) throw new IOException("Refusing protected top-level path");
                service.add(path);
            }
        }
        int done = 0;
        try {
            if (!shellPaths.isEmpty()) {
                StringBuilder shell = new StringBuilder(ShellProgress.reportPid());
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
                    }
                };
                for (int i = 0; i < shellPaths.size(); i += chunk) {
                    int end = Math.min(shellPaths.size(), i + chunk);
                    shell.append(" ; rm -rf --");
                    for (int j = i; j < end; j++) shell.append(' ').append(shellArg(shellPaths.get(j)));
                    shell.append(ShellProgress.reportFailure());
                    shell.append(ShellProgress.reportAlways(end, 0L));
                }
                throwIfShellFails(shell.toString(), "delete", Math.max(30, shellPaths.size() * 30), relay, control);
                if (failed.get()) throw new IOException("delete failed: some paths could not be removed");
                done = shellPaths.size();
            }
            if (service.isEmpty()) return;
            IFileService s = serviceSync(context);
            for (String path : service) {
                try {
                    if (!s.deletePath(path)) throw new IOException(serviceError(s));
                } catch (IOException e) {
                    if (deleteViaShell(path)) {
                        done++;
                        if (progress != null) progress.onProgress(done, 0L);
                        continue;
                    }
                    throw e;
                } catch (Exception e) {
                    if (deleteViaShell(path)) {
                        done++;
                        if (progress != null) progress.onProgress(done, 0L);
                        continue;
                    }
                    throw new IOException("delete failed: " + e.getMessage());
                }
                done++;
                if (progress != null) progress.onProgress(done, 0L);
            }
        } finally {
            invalidatePaths(paths);
        }
    }

    /**
     * Deletes each path recursively, reporting one marker per directory removed.
     *
     * <p>Same shape as {@link RootManager#deleteTree}: walking deepest-first and
     * running {@code rm -rf} per directory keeps the spawn count tied to the
     * directory count while giving the dialog a counter that moves, instead of
     * one opaque {@code rm -rf} that returns only when everything is gone.
     */
    public static void deleteTree(Context context, List<String> paths,
                                  ShellProgress.Listener progress) throws IOException {
        deleteTree(context, paths, progress, null);
    }

    /**
     * Deletes each path recursively, with a pause / cancel token attached.
     */
    public static void deleteTree(Context context, List<String> paths,
                                  ShellProgress.Listener progress,
                                  TransferControl control) throws IOException {
        if (paths == null || paths.isEmpty()) return;
        List<String> shellPaths = new ArrayList<>();
        List<String> service = new ArrayList<>();
        for (String path : paths) {
            if (path == null || path.isEmpty()) continue;
            if (useShell(path)) {
                if (PathGuards.isPathBlocked(path) || isTopLevel(path)) throw new IOException("Blocked: refusing to delete critical path");
                shellPaths.add(path);
            } else {
                requireAllowed(path);
                if (isTopLevel(path)) throw new IOException("Refusing protected top-level path");
                service.add(path);
            }
        }

        final int[] done = {0};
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
            }
        };

        try {
            if (!shellPaths.isEmpty()) {
                StringBuilder cmd = new StringBuilder(ShellProgress.reportPid());
                for (String path : shellPaths) {
                    String arg = shellArg(path);
                    cmd.append(" ; find ").append(arg).append(" -depth -type d 2>/dev/null")
                            .append(" | while IFS= read -r d; do rm -rf -- \"$d\" 2>/dev/null;")
                            .append(" echo @@MPPROG 1 0; done");
                    cmd.append(" ; rm -rf -- ").append(arg).append(" ; echo @@MPPROG 1 0");
                }
                throwIfShellFails(cmd.toString(), "delete", Math.max(120, shellPaths.size() * 60), relay, control);
                if (failed.get()) throw new IOException("delete failed: some paths could not be removed");
            }

            if (service.isEmpty()) return;
            IFileService s = serviceSync(context);
            for (String path : service) {
                try {
                    if (!s.deletePath(path)) throw new IOException(serviceError(s));
                } catch (IOException e) {
                    if (!deleteViaShell(path)) throw e;
                } catch (Exception e) {
                    if (!deleteViaShell(path)) throw new IOException("delete failed: " + e.getMessage());
                }
                done[0]++;
                if (progress != null) progress.onProgress(done[0], 0L);
            }
        } finally {
            invalidatePaths(paths);
        }
    }

    /** Directories under {@code paths}, the unit {@link #deleteTree} reports in. */
    public static int countDirs(Context context, List<String> paths) {
        if (paths == null || paths.isEmpty() || !ready()) return 0;
        StringBuilder cmd = new StringBuilder("echo @@MPDIRS $(");
        cmd.append("find");
        for (String p : paths) cmd.append(' ').append(shellArg(p));
        cmd.append(" -type d 2>/dev/null | wc -l)");
        ShizukuShell.Result r = ShizukuShell.exec(cmd.toString(), Math.max(30, paths.size() * 20));
        return RootManager.parseCountMarker(
                new ShellSession.ShellResult(r.exitCode, r.stdout, r.stderr), "@@MPDIRS");
    }

    /**
     * Counts files and totals bytes across {@code paths} from the shell side,
     * where the paths are actually readable.
     */
    public static FileUtils.Measure measure(Context context, List<String> paths) {
        return measureSet(context, paths).total;
    }

    public static FileUtils.MeasureSet measureSet(Context context, List<String> paths) {
        FileUtils.Measure empty = new FileUtils.Measure(1, 0L);
        if (paths == null || paths.isEmpty()) return new FileUtils.MeasureSet(empty, new ArrayList<>());
        if (!ready()) return new FileUtils.MeasureSet(empty, new ArrayList<>());
        StringBuilder cmd = new StringBuilder("echo @@MPM $(");
        cmd.append("du -sk");
        for (String p : paths) cmd.append(' ').append(shellArg(p));
        cmd.append(" 2>/dev/null | awk '{s+=$1} END {print s*1024+0}') $(");
        cmd.append("find");
        for (String p : paths) cmd.append(' ').append(shellArg(p));
        cmd.append(" -type f 2>/dev/null | wc -l)\n");
        for (int i = 0; i < paths.size(); i++) {
            String a = shellArg(paths.get(i));
            cmd.append("echo @@MPI ").append(i)
                    .append(" $(du -sk ").append(a).append(" 2>/dev/null | awk '{print $1*1024+0}')")
                    .append(" $(find ").append(a).append(" -type f 2>/dev/null | wc -l)\n");
        }
        ShizukuShell.Result r = ShizukuShell.exec(cmd.toString(), Math.max(30, paths.size() * 20));
        FileUtils.MeasureSet parsed = RootManager.parseMeasureSet(
                new ShellSession.ShellResult(r.exitCode, r.stdout, r.stderr), paths.size());
        return parsed != null ? parsed : new FileUtils.MeasureSet(empty, new ArrayList<>());
    }

    public static void rename(Context context, String oldPath, String newPath) throws IOException {
        try {
            if (useShell(oldPath) || useShell(newPath)) {
                if (isTopLevel(oldPath)) throw new IOException("Refusing protected top-level path");
                try {
                    throwIfShellFails("mv " + shellArg(oldPath) + " " + shellArg(newPath), "rename", 120);
                } catch (IOException e) {
                    if (!moveCompletedDespiteError(context,
                            Collections.singletonList(new CopyOp(oldPath, newPath, false, false, 1, 0L)))) throw e;
                }
                return;
            }
            requireAllowed(oldPath);
            requireAllowed(newPath);
            if (isTopLevel(oldPath) || isTopLevel(newPath)) {
                throw new IOException("Refusing protected top-level path");
            }
            IFileService s = serviceSync(context);
            try {
                if (!s.renamePath(oldPath, newPath)) throw new IOException(serviceError(s));
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException("rename failed: " + e.getMessage());
            }
        } finally {
            ShizukuListingCache.invalidateTree(oldPath);
            ShizukuListingCache.invalidateTree(newPath);
        }
    }

    public static void touch(Context context, String path) throws IOException {
        try {
            if (useShell(path)) {
                throwIfShellFails("touch " + shellArg(path), "touch", 30);
                return;
            }
            requireAllowed(path);
            IFileService s = serviceSync(context);
            try {
                if (!s.touchPath(path)) throw new IOException(serviceError(s));
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException("touch failed: " + e.getMessage());
            }
        } finally {
            ShizukuListingCache.invalidateTree(path);
        }
    }

    public static void touchMtime(Context context, String path, long millis) throws IOException {
        try {
            if (useShell(path)) {
                if (!touchMtimeShell(path, millis)) throw new IOException("touch failed");
                return;
            }
            requireAllowed(path);
            IFileService s = serviceSync(context);
            try {
                if (!s.touchMtime(path, millis)) throw new IOException(serviceError(s));
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException("touch failed: " + e.getMessage());
            }
        } finally {
            ShizukuListingCache.invalidateTree(path);
        }
    }

    public static int shellExit(Context context, String command, int timeoutSeconds) {
        try {
            if (AdbAccess.connected()) return ShizukuShell.exec(command, timeoutSeconds).exitCode;
            if (!ready()) return -1;
            IFileService s = serviceSync(context);
            String raw = s.shell(command, timeoutSeconds);
            if (raw == null) return -1;
            int cut = raw.indexOf('\n');
            String code = cut < 0 ? raw.trim() : raw.substring(0, cut).trim();
            return Integer.parseInt(code);
        } catch (Exception e) {
            return -1;
        }
    }

    public static boolean shellOk(Context context, String command, int timeoutSeconds) {
        return shellExit(context, command, timeoutSeconds) == 0;
    }

    public static boolean shellOkFast(Context context, String command, int timeoutSeconds) {
        try {
            if (AdbAccess.connected()) return shellOk(context, command, timeoutSeconds);
            if (!ready()) return false;
            IFileService s = ShizukuConnection.peek();
            if (s == null) {
                ShizukuConnection.ensureBackground(context);
                return false;
            }
            String raw = s.shell(command, timeoutSeconds);
            if (raw == null) return false;
            int cut = raw.indexOf('\n');
            String code = cut < 0 ? raw.trim() : raw.substring(0, cut).trim();
            return Integer.parseInt(code) == 0;
        } catch (Exception e) {
            return false;
        }
    }
}
