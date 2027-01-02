package io.github.abdurazaaqmohammed.privilege.internal;

import io.github.abdurazaaqmohammed.privilege.api.AdbAccess;
import io.github.abdurazaaqmohammed.MPManager.BuildConfig;
import io.github.abdurazaaqmohammed.data.prefs.PrivilegeChannelPrefs;
import io.github.abdurazaaqmohammed.data.prefs.WorkingModePrefs;
import io.github.abdurazaaqmohammed.privilege.api.FileOpsSession.CopyOp;
import io.github.abdurazaaqmohammed.privilege.api.NativeCopyException;
import io.github.abdurazaaqmohammed.privilege.api.NativeDeleteException;
import io.github.abdurazaaqmohammed.util.io.DirectoryStats;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.io.SharedStorageCompat;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

import android.content.Context;
import android.os.Build;
import android.system.Os;
import android.system.OsConstants;

import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Manages the native I/O daemon (libmpio.so) across Root, Shizuku (shell uid 2000),
 * and local non-root modes, providing fast persistent serve I/O, zero-copy batch
 * transfers with disk-synced progress, native search/grep, and single-pass hashing.
 */
public final class NativeRootManager {

    private static final String BIN_NAME = "mpio";
    private static final String JNI_LIB_NAME = "libmpio.so";
    private static volatile String cachedMpioPath = null;
    private static final Object extractLock = new Object();

    private static final class ClientGroup {
        final Object lock = new Object();
        volatile MpioServeClient main;
        volatile MpioServeClient size;
        volatile MpioServeClient find;

        void resetAll() {
            if (main != null) main.reset();
            if (size != null) size.reset();
            if (find != null) find.reset();
        }
    }

    private static final ClientGroup ROOT_CLIENTS = new ClientGroup();
    private static final ClientGroup SHIZUKU_CLIENTS = new ClientGroup();
    private static final ClientGroup LOCAL_CLIENTS = new ClientGroup();

    public static final long DIR_SIZE_TIMED_OUT = -2L;

    public record BatchSizeResult(Map<String, Long> sizes, List<String> timedOut, List<String> failed) {
    }
    public interface ProgressCallback {
        void onProgress(long filesDone, long bytesDone, String currentItem);
    }

    private enum Channel { ROOT, SHIZUKU, LOCAL }

    private static MpioServeClient getClient(Context context, ClientGroup group, Channel ch, int slot) {
        if (context == null) return null;
        MpioServeClient cur = slot == 0 ? group.main : (slot == 1 ? group.size : group.find);
        if (cur != null) return cur;
        synchronized (group.lock) {
            cur = slot == 0 ? group.main : (slot == 1 ? group.size : group.find);
            if (cur != null) return cur;
            final Context app = context.getApplicationContext();
            MpioServeClient.DaemonLauncher launcher = switch (ch) {
                case ROOT -> globalNs -> {
                    String cmd = "exec " + ShellQuote.escapeShellArg(getMpioPath(app)) + " serve";
                    return new ProcessBuilder(RootManager.suCommandForNs(app, cmd, globalNs))
                            .redirectErrorStream(false)
                            .start();
                };
                case SHIZUKU -> globalNs -> {
                    if (!ShizukuShell.isGranted()) throw new IOException("Shizuku not granted");
                    String cmd = "exec " + ShellQuote.escapeShellArg(getMpioPath(app)) + " serve";
                    return ShizukuShell.startInteractiveProcess(cmd);
                };
                case LOCAL -> globalNs ->
                        new ProcessBuilder(getMpioPath(app), "serve")
                                .redirectErrorStream(false)
                                .start();
            };
            cur = new MpioServeClient(launcher);
            if (slot == 0) group.main = cur;
            else if (slot == 1) group.size = cur;
            else group.find = cur;
            return cur;
        }
    }

    private static boolean useGlobalNs(Context context, Channel ch) {
        return ch == Channel.ROOT && RootManager.getInstance(context).prefersGlobalNs();
    }

    private static Channel resolveChannel(Context context) {
        if (context != null) {
            // Channel switches are authoritative (Root > Shizuku here; the
            // native serve layer has no Dhizuku client).
            if (PrivilegeChannelPrefs.enabled(context, PrivilegeChannelPrefs.Channel.ROOT)) {
                RootManager rm = RootManager.getInstance(context);
                if (rm.isRootAvailable()) return Channel.ROOT;
            }
            if ((AdbAccess.connected() || PrivilegeChannelPrefs.enabled(context, PrivilegeChannelPrefs.Channel.SHIZUKU))
                    && ShizukuShell.isGranted()) {
                return Channel.SHIZUKU;
            }
        }
        return Channel.LOCAL;
    }

    private static ClientGroup groupFor(Channel ch) {
        return switch (ch) {
            case ROOT -> ROOT_CLIENTS;
            case SHIZUKU -> SHIZUKU_CLIENTS;
            case LOCAL -> LOCAL_CLIENTS;
        };
    }

    /**
     * Lists directory entries via the persistent {@code mpio serve} root daemon.
     * Returns {@code null} when the daemon is unavailable, lacks {@code serve},
     * or cannot open {@code dirPath}.
     */
    public static File[] listDir(Context context, String dirPath) {
        if (context == null) return null;
        RootManager rm = RootManager.getInstance(context);
        if (!rm.isRootAvailable()) return null;
        MpioServeClient client = getClient(context, ROOT_CLIENTS, Channel.ROOT, 0);
        if (client == null || client.isUnsupported()) return null;
        return client.listDir(dirPath, rm.prefersGlobalNs());
    }

    /**
     * Lists directory entries via Shizuku's persistent {@code mpio serve} process,
     * converting entries to {@link ShizukuFile} for Shizuku pipeline compatibility.
     */
    public static File[] shizukuListDir(Context context, String dirPath) {
        if (context == null || dirPath == null || !ShizukuShell.isGranted()) return null;
        MpioServeClient client = getClient(context, SHIZUKU_CLIENTS, Channel.SHIZUKU, 0);
        if (client == null || client.isUnsupported()) return null;
        File[] raw = client.listDir(dirPath, false);
        if (raw == null || (raw.length == 0 && AdbAccess.connected())) return null; // ask ls too
        ShizukuFile[] out = new ShizukuFile[raw.length];
        for (int i = 0; i < raw.length; i++) {
            File f = raw[i];
            if (f instanceof RootFile rf) {
                out[i] = new ShizukuFile(rf.getAbsolutePath(), rf.isDirectory(), rf.length(),
                        rf.lastModified(), rf.isLink(), rf.getRootMode(), true);
            } else {
                out[i] = new ShizukuFile(f.getAbsolutePath(), f.isDirectory(), f.length(),
                        f.lastModified(), false, null, true);
            }
        }
        return out;
    }

    /**
     * Stats a single path via the persistent {@code mpio serve} root daemon.
     * Returns {@code null} when the daemon is unavailable or permission requires fallback.
     */
    public static RootManager.RootEntry stat(Context context, String path) {
        if (context == null) return null;
        RootManager rm = RootManager.getInstance(context);
        if (!rm.isRootAvailable()) return null;
        MpioServeClient client = getClient(context, ROOT_CLIENTS, Channel.ROOT, 0);
        if (client == null || client.isUnsupported()) return null;
        String actual = RootManager.emulatedAlias(path);
        RootManager.RootEntry entry = client.stat(actual, rm.prefersGlobalNs());
        if (entry != null && actual != null && !actual.equals(path)) {
            return new RootManager.RootEntry(path, entry.exists(), entry.isDirectory(),
                    entry.isFile(), entry.length(), entry.lastModified(), entry.mode());
        }
        return entry;
    }

    /** Tears down persistent {@code mpio serve} processes so the next call starts fresh. */
    public static void resetServe() {
        ROOT_CLIENTS.resetAll();
        SHIZUKU_CLIENTS.resetAll();
        LOCAL_CLIENTS.resetAll();
    }

    /** Tears down Shizuku {@code mpio serve} processes when Shizuku binder dies. */
    public static void resetShizukuServe() {
        SHIZUKU_CLIENTS.resetAll();
    }

    /** Returns true when {@code libmpio.so} (or fallback binary) is executable on this device. */
    public static boolean hasNativeBinary(Context context) {
        if (context == null) return false;
        try {
            String path = getMpioPath(context);
            return path != null && new File(path).canExecute();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Returns true when Shizuku is granted and {@code libmpio.so} can execute natively. */
    public static boolean isShizukuNativeReady(Context context) {
        return ShizukuShell.isGranted() && hasNativeBinary(context);
    }

    /**
     * Returns the executable path of {@code libmpio.so} (preferring {@code nativeLibraryDir},
     * which SELinux allows executing across Root, Shizuku, and app UID on Android 10+).
     */
    public static String getMpioPath(Context context) throws IOException {
        if (cachedMpioPath != null) {
            File f = new File(cachedMpioPath);
            if (f.exists() && f.canExecute()) return cachedMpioPath;
        }

        synchronized (extractLock) {
            if (cachedMpioPath != null) {
                File f = new File(cachedMpioPath);
                if (f.exists() && f.canExecute()) return cachedMpioPath;
            }
            String nativeDir = context.getApplicationInfo() != null ? context.getApplicationInfo().nativeLibraryDir : null;
            if (nativeDir != null && !nativeDir.isEmpty()) {
                File jniBin = new File(nativeDir, JNI_LIB_NAME);
                if (jniBin.isFile() && jniBin.canExecute()) {
                    cachedMpioPath = jniBin.getAbsolutePath();
                    return cachedMpioPath;
                }
            }

            // Legacy asset fallback (with version stamp so we do not re-extract every launch).
            File internalDir = new File(context.getFilesDir(), "bin");
            if (!internalDir.isDirectory() && !internalDir.mkdirs()) {
                throw new IOException("Cannot create native tools directory: " + internalDir);
            }
            File mpioBin = new File(internalDir, BIN_NAME);
            File verFile = new File(internalDir, "mpio.ver");
            String expectedVer = Integer.toString(BuildConfig.VERSION_CODE);
            if (mpioBin.isFile() && mpioBin.canExecute() && matchesVersion(verFile, expectedVer)) {
                cachedMpioPath = mpioBin.getAbsolutePath();
                return cachedMpioPath;
            }

            String preferredAbi = "arm64-v8a";
            if (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0) {
                for (String abi : Build.SUPPORTED_ABIS) {
                    if ("arm64-v8a".equals(abi) || "armeabi-v7a".equals(abi)
                            || "x86_64".equals(abi) || "x86".equals(abi)) {
                        preferredAbi = abi;
                        break;
                    }
                }
            }

            String assetPath = "bin/" + preferredAbi + "/" + BIN_NAME;
            File temporary = File.createTempFile("mpio-", ".tmp", internalDir);
            try {
                try (InputStream in = context.getAssets().open(assetPath);
                     FileOutputStream out = new FileOutputStream(temporary)) {
                    FileUtils.copyFile(in, out);
                    out.getFD().sync();
                }
                if (temporary.length() == 0 || !temporary.setExecutable(true, false)
                        || !temporary.setReadable(true, false) || !temporary.renameTo(mpioBin)) {
                    throw new IOException("Cannot install native helper: " + mpioBin);
                }
                try (FileOutputStream vout = new FileOutputStream(verFile)) {
                    vout.write(expectedVer.getBytes(StandardCharsets.UTF_8));
                } catch (IOException ignored) {
                }
            } finally {
                if (temporary.exists()) temporary.delete();
            }

            cachedMpioPath = mpioBin.getAbsolutePath();
            return cachedMpioPath;
        }
    }

    private static boolean matchesVersion(File verFile, String expected) {
        if (!verFile.isFile()) return false;
        try {
            byte[] data = new byte[(int) Math.min(64L, verFile.length())];
            try (InputStream in = new java.io.FileInputStream(verFile)) {
                int n = in.read(data);
                return n > 0 && expected.equals(new String(data, 0, n, StandardCharsets.UTF_8).trim());
            }
        } catch (IOException e) {
            return false;
        }
    }

    // ---- serve v3 operations (Root, Shizuku, Local) ------------------------

    public static MpioServeClient.ExtendedStat rootStatExtended(Context context, String path) {
        if (context == null || !RootManager.getInstance(context).isRootAvailable()) return null;
        MpioServeClient client = getClient(context, ROOT_CLIENTS, Channel.ROOT, 0);
        if (client == null || client.isUnsupported()) return null;
        return client.statExtended(path, RootManager.getInstance(context).prefersGlobalNs());
    }

    public static boolean rootRename(Context context, String oldPath, String newPath) {
        if (context == null || !RootManager.getInstance(context).isRootAvailable()) return false;
        MpioServeClient client = getClient(context, ROOT_CLIENTS, Channel.ROOT, 0);
        if (client == null || client.isUnsupported()) return false;
        return client.rename(oldPath, newPath, RootManager.getInstance(context).prefersGlobalNs()) == 0;
    }

    public static boolean rootMkdir(Context context, String path) {
        if (context == null || !RootManager.getInstance(context).isRootAvailable()) return false;
        MpioServeClient client = getClient(context, ROOT_CLIENTS, Channel.ROOT, 0);
        if (client == null || client.isUnsupported()) return false;
        return client.mkdir(path, null, RootManager.getInstance(context).prefersGlobalNs()) == 0;
    }

    public static boolean rootTouch(Context context, String path, long mtimeMs) {
        if (context == null || !RootManager.getInstance(context).isRootAvailable()) return false;
        MpioServeClient client = getClient(context, ROOT_CLIENTS, Channel.ROOT, 0);
        if (client == null || client.isUnsupported()) return false;
        return client.touch(path, mtimeMs, RootManager.getInstance(context).prefersGlobalNs()) == 0;
    }

    public static boolean rootSymlink(Context context, String target, String linkPath, boolean force) {
        if (context == null || !RootManager.getInstance(context).isRootAvailable()) return false;
        MpioServeClient client = getClient(context, ROOT_CLIENTS, Channel.ROOT, 0);
        if (client == null || client.isUnsupported()) return false;
        return client.symlink(target, linkPath, force, RootManager.getInstance(context).prefersGlobalNs()) == 0;
    }

    public static boolean rootChmod(Context context, String path, String modeOctal, boolean recursive) {
        if (context == null || !RootManager.getInstance(context).isRootAvailable()) return false;
        MpioServeClient client = getClient(context, ROOT_CLIENTS, Channel.ROOT, 0);
        if (client == null || client.isUnsupported()) return false;
        return client.chmod(path, modeOctal, recursive, RootManager.getInstance(context).prefersGlobalNs()) == 0;
    }

    public static boolean rootChown(Context context, String path, String owner, String group, boolean recursive) {
        if (context == null || !RootManager.getInstance(context).isRootAvailable()) return false;
        MpioServeClient client = getClient(context, ROOT_CLIENTS, Channel.ROOT, 0);
        if (client == null || client.isUnsupported()) return false;
        return client.chown(path, owner, group, recursive, RootManager.getInstance(context).prefersGlobalNs()) == 0;
    }

    public static long rootStreamRead(Context context, String srcPath, OutputStream out, long maxBytes) {
        if (context == null || srcPath == null || out == null
                || !RootManager.getInstance(context).isRootAvailable()) return -1L;
        MpioServeClient client = getClient(context, ROOT_CLIENTS, Channel.ROOT, 0);
        if (client == null || client.isUnsupported()) return -1L;
        return client.readBytes(srcPath, out, maxBytes, RootManager.getInstance(context).prefersGlobalNs());
    }

    public static boolean rootStreamWrite(Context context, File localSrc, String dstPath) {
        if (context == null || !RootManager.getInstance(context).isRootAvailable()) return false;
        MpioServeClient client = getClient(context, ROOT_CLIENTS, Channel.ROOT, 0);
        if (client == null || client.isUnsupported()) return false;
        return client.writeBytes(localSrc, dstPath, RootManager.getInstance(context).prefersGlobalNs()) == 0;
    }

    public static MpioServeClient.DiskSpace statvfs(Context context, String path) {
        if (context == null || path == null || path.isEmpty()) return null;
        Channel ch = resolveChannel(context);
        MpioServeClient client = getClient(context, groupFor(ch), ch, 0);
        if (client == null || client.isUnsupported()) return null;
        MpioServeClient.DiskSpace ds = client.statvfs(path, useGlobalNs(context, ch));
        if (ds == null && ch != Channel.LOCAL) {
            MpioServeClient local = getClient(context, LOCAL_CLIENTS, Channel.LOCAL, 0);
            if (local != null && !local.isUnsupported()) return local.statvfs(path, false);
        }
        return ds;
    }

    /**
     * Single-pass native file hashing (CRC32, MD5, SHA-1, SHA-256, SHA-512) working
     * across Root, Shizuku, and local app-accessible files. Returns {@code null} when unavailable.
     */
    public static Map<String, String> hashAll(Context context, String path) {
        if (context == null || path == null || path.isEmpty()) return null;
        Channel ch = resolveChannel(context);
        MpioServeClient client = getClient(context, groupFor(ch), ch, 1);
        MpioServeClient.HashResult hr = (client != null && !client.isUnsupported())
                ? client.hashFile(path, useGlobalNs(context, ch)) : null;
        if (hr == null && ch != Channel.LOCAL) {
            MpioServeClient local = getClient(context, LOCAL_CLIENTS, Channel.LOCAL, 1);
            if (local != null && !local.isUnsupported()) hr = local.hashFile(path, false);
        }
        if (hr == null) return null;
        Map<String, String> out = new LinkedHashMap<>();
        out.put("MD5", hr.md5());
        out.put("SHA-1", hr.sha1());
        out.put("SHA-256", hr.sha256());
        out.put("SHA-512", hr.sha512());
        out.put("CRC32", hr.crc32());
        return out;
    }

    /**
     * Native file search & content grep routed across Root, Shizuku, or local mode.
     * Returns false when native search cannot run (e.g. invalid POSIX regex or unavailable daemon).
     */
    public static boolean find(Context context, String dir, String query, int flags, String textInside,
                               long minSize, long maxSize, int maxResults,
                               Consumer<MpioServeClient.FindEntry> onHit, BooleanSupplier isCancelled) {
        if (context == null || dir == null || dir.isEmpty()) return false;
        Channel ch = resolveChannel(context);
        MpioServeClient client = getClient(context, groupFor(ch), ch, 2);
        if (client != null && !client.isUnsupported()) {
            if (client.find(dir, query, flags, textInside, minSize, maxSize, maxResults,
                    useGlobalNs(context, ch), onHit, isCancelled)) {
                return true;
            }
        }
        return false;
    }

    // ---- Scan & folder sizing ----------------------------------------------

    public static FileUtils.Measure scan(Context context, String path) {
        if (path == null) return null;
        List<String> paths = new ArrayList<>();
        paths.add(path);
        FileUtils.MeasureSet set = scan(context, paths);
        return set != null ? set.total : null;
    }

    public static FileUtils.MeasureSet scan(Context context, List<String> paths) {
        if (paths == null || paths.isEmpty()) return null;
        NativeScanResult result = scanStats(context, paths, null, 120_000);
        if (result == null || !result.total.complete()) return null;
        List<FileUtils.Measure> items = new ArrayList<>();
        for (DirectoryStats item : result.items) items.add(measure(item));
        return new FileUtils.MeasureSet(measure(result.total), items);
    }

    private static FileUtils.Measure measure(DirectoryStats stats) {
        FileUtils.Measure measure = new FileUtils.Measure((int) Math.min(Integer.MAX_VALUE, stats.files()), stats.bytes());
        measure.dirs = (int) Math.min(Integer.MAX_VALUE, stats.folders());
        return measure;
    }

    public static DirectoryStats stats(Context context, String path, TransferControl control, long timeoutMs) {
        if (context != null && path != null && control == null && timeoutMs > 0 && timeoutMs <= 10_000L) {
            RootManager rm = RootManager.getInstance(context);
            if (rm.isRootAvailable()) {
                MpioServeClient client = getClient(context, ROOT_CLIENTS, Channel.ROOT, 1);
                if (client != null && !client.isUnsupported()) {
                    MpioServeClient.ServeDirStats fast = client.dirStats(path, rm.prefersGlobalNs(), timeoutMs);
                    if (fast != null) {
                        long errors = fast.timedOut() ? Math.max(1L, fast.errors()) : fast.errors();
                        return new DirectoryStats(fast.files(), fast.dirs(), fast.bytes(), fast.hidden(), errors);
                    }
                }
            }
        }
        NativeScanResult result = scanStats(context, Collections.singletonList(path), control, timeoutMs);
        return result == null ? null : result.total;
    }

    public static List<DirectoryStats> stats(Context context, List<String> paths, TransferControl control, long timeoutMs) {
        NativeScanResult result = scanStats(context, paths, control, timeoutMs);
        return result == null ? null : result.items;
    }

    public static long dirSize(Context context, String path, long timeoutMs) {
        if (context == null || path == null || path.isEmpty()) return -1L;
        Channel ch = resolveChannel(context);
        if (ch == Channel.ROOT) {
            String actual = RootManager.emulatedAlias(path);
            MpioServeClient client = getClient(context, ROOT_CLIENTS, Channel.ROOT, 1);
            if (client != null && !client.isUnsupported()) {
                MpioServeClient.ServeDirStats fast = client.dirStats(actual, useGlobalNs(context, ch), timeoutMs);
                if (fast != null) {
                    if (fast.timedOut()) return DIR_SIZE_TIMED_OUT;
                    return fast.isCompleteMeasure() ? fast.bytes() : -1L;
                }
            }
            DirectoryStats fallback = stats(context, actual, null, timeoutMs);
            if (fallback != null && (fallback.complete() || fallback.files() > 0 || fallback.folders() > 0)) {
                return fallback.bytes();
            }
            return -1L;
        }
        MpioServeClient client = getClient(context, groupFor(ch), ch, 1);
        if (client != null && !client.isUnsupported()) {
            MpioServeClient.ServeDirStats fast = client.dirStats(path, false, timeoutMs);
            if (fast != null) {
                if (fast.timedOut()) return DIR_SIZE_TIMED_OUT;
                return fast.isCompleteMeasure() ? fast.bytes() : -1L;
            }
        }
        return -1L;
    }

    public static BatchSizeResult measureSizesBatch(Context context, List<String> paths,
                                                    long perItemMs, long totalTimeoutMs) {
        return measureSizesBatch(context, paths, perItemMs, totalTimeoutMs, null);
    }

    public static BatchSizeResult measureSizesBatch(Context context, List<String> paths,
                                                    long perItemMs, long totalTimeoutMs,
                                                    java.util.function.BiConsumer<String, Long> onItemReady) {
        Map<String, Long> sizes = new HashMap<>();
        List<String> timedOut = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        if (context == null || paths == null || paths.isEmpty()) {
            return new BatchSizeResult(sizes, timedOut, failed);
        }
        Channel ch = resolveChannel(context);
        List<String> queryPaths = paths;
        Map<String, String> aliasToOrig = null;
        if (ch == Channel.ROOT) {
            queryPaths = new ArrayList<>(paths.size());
            aliasToOrig = new HashMap<>(paths.size());
            for (String p : paths) {
                String q = RootManager.emulatedAlias(p);
                queryPaths.add(q);
                if (q != null && !aliasToOrig.containsKey(q)) {
                    aliasToOrig.put(q, p);
                }
            }
        }
        final Map<String, String> reverseMap = aliasToOrig;
        MpioServeClient client = getClient(context, groupFor(ch), ch, 1);
        if (client != null && !client.isUnsupported()) {
            Map<String, MpioServeClient.ServeDirStats> fast =
                    client.dirSizesBatch(queryPaths, useGlobalNs(context, ch), perItemMs, totalTimeoutMs,
                            onItemReady == null ? null : (path, item) -> {
                                if (item != null && !item.timedOut() && item.isCompleteMeasure()) {
                                    String origPath = reverseMap != null ? reverseMap.getOrDefault(path, path) : path;
                                    onItemReady.accept(origPath, item.bytes());
                                }
                            });
            if (fast != null) {
                for (int i = 0; i < paths.size(); i++) {
                    String origPath = paths.get(i);
                    String queryPath = queryPaths.get(i);
                    MpioServeClient.ServeDirStats item = fast.get(queryPath);
                    if (item == null) {
                        failed.add(origPath);
                    } else if (item.timedOut()) {
                        timedOut.add(origPath);
                    } else if (item.isCompleteMeasure()) {
                        sizes.put(origPath, item.bytes());
                    } else {
                        failed.add(origPath);
                    }
                }
                return new BatchSizeResult(sizes, timedOut, failed);
            }
        }
        if (ch == Channel.ROOT) {
            NativeScanResult result = scanStats(context, queryPaths, null, totalTimeoutMs);
            if (result != null) {
                for (int i = 0; i < paths.size() && i < result.items.size(); i++) {
                    DirectoryStats item = result.items.get(i);
                    if (item.complete()) {
                        sizes.put(paths.get(i), item.bytes());
                    } else {
                        failed.add(paths.get(i));
                    }
                }
                return new BatchSizeResult(sizes, timedOut, failed);
            }
        }
        failed.addAll(paths);
        return new BatchSizeResult(sizes, timedOut, failed);
    }

    /** One native traversal per sibling, in one persistent query; works in Root, Shizuku, and Local modes. */
    public static Map<String, Long> sizes(Context context, List<String> paths, long timeoutMs) {
        long perItemMs = paths == null || paths.isEmpty() ? timeoutMs
                : Math.max(1200L, Math.min(timeoutMs, 3500L));
        return measureSizesBatch(context, paths, perItemMs, timeoutMs).sizes();
    }

    // ---- List writing helpers ----------------------------------------------

    private static byte[] encodePaths(List<String> paths) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(paths.size() * 48);
        for (String path : paths) {
            if (path == null || path.isEmpty() || path.indexOf('\0') >= 0) throw new IOException("Invalid native path");
            out.write(path.getBytes(StandardCharsets.UTF_8));
            out.write(0);
        }
        return out.toByteArray();
    }

    private static byte[] encodeCopyList(List<CopyOp> ops) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(ops.size() * 96);
        int count = 0;
        for (CopyOp op : ops) {
            if (op == null || op.src == null || op.dest == null || op.src.isEmpty()
                    || op.dest.isEmpty() || op.src.equals(op.dest)
                    || op.src.indexOf('\0') >= 0 || op.dest.indexOf('\0') >= 0) {
                continue;
            }
            out.write(op.src.getBytes(StandardCharsets.UTF_8));
            out.write(0);
            out.write(op.dest.getBytes(StandardCharsets.UTF_8));
            out.write(0);
            count++;
        }
        return count == 0 ? null : out.toByteArray();
    }

    private static byte[] encodeMoveList(List<CopyOp> ops) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(ops.size() * 112);
        int count = 0;
        for (CopyOp op : ops) {
            if (op == null || op.src == null || op.dest == null || op.src.isEmpty()
                    || op.dest.isEmpty() || op.src.equals(op.dest)
                    || op.src.indexOf('\0') >= 0 || op.dest.indexOf('\0') >= 0) {
                continue;
            }
            if (PathGuards.isPathBlocked(op.src)) {
                throw new IOException("Blocked: refusing to move protected path: " + op.src);
            }
            out.write(op.src.getBytes(StandardCharsets.UTF_8));
            out.write(0);
            out.write(op.dest.getBytes(StandardCharsets.UTF_8));
            out.write(0);
            out.write(Integer.toString(Math.max(1, op.files)).getBytes(StandardCharsets.UTF_8));
            out.write(0);
            out.write(Long.toString(Math.max(0L, op.bytes)).getBytes(StandardCharsets.UTF_8));
            out.write(0);
            count++;
        }
        return count == 0 ? null : out.toByteArray();
    }

    private static File writeListTemp(Context context, String prefix, byte[] payload) throws IOException {
        if (payload == null) return null;
        File list = File.createTempFile(prefix, ".list", context.getCacheDir());
        try (OutputStream output = new BufferedOutputStream(new FileOutputStream(list))) {
            output.write(payload);
            return list;
        } catch (IOException error) { list.delete(); throw error; }
    }

    private static void feedStdinAsync(Process process, byte[] payload) {
        Thread writer = new Thread(() -> {
            try (OutputStream os = process.getOutputStream()) {
                if (payload != null && payload.length > 0) os.write(payload);
                os.flush();
            } catch (Throwable ignored) {
            }
        }, "mpio-stdin");
        writer.setDaemon(true);
        writer.start();
    }

    private static File writePaths(Context context, List<String> paths) throws IOException {
        return writeListTemp(context, "mpio-paths-", encodePaths(paths));
    }

    private static File writeCopyList(Context context, List<CopyOp> ops) throws IOException {
        return writeListTemp(context, "mpio-copy-", encodeCopyList(ops));
    }

    private static File writeMoveList(Context context, List<CopyOp> ops) throws IOException {
        return writeListTemp(context, "mpio-move-", encodeMoveList(ops));
    }

    private static NativeScanResult scanStats(Context context, List<String> paths, TransferControl control, long timeoutMs) {
        if (paths == null || paths.isEmpty()) return null;
        File list = null;
        Process process = null;
        AtomicBoolean finished = new AtomicBoolean();
        AtomicLong pid = new AtomicLong(-1);
        Thread watcher = null;
        try {
            if (control != null) control.checkpoint();
            list = writePaths(context, paths);
            String cmd = "echo MPIO_PID $$; exec " + ShellQuote.escapeShellArg(getMpioPath(context))
                    + " scan --list " + ShellQuote.escapeShellArg(list.getPath());
            process = new ProcessBuilder(RootManager.suCommandForFs(context, cmd)).redirectErrorStream(true).start();
            Process running = process;
            watcher = new Thread(() -> {
                long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs);
                boolean paused = false;
                while (!finished.get() && NativeProcess.isAlive(running)) {
                    if ((control != null && control.isCancelled()) || System.nanoTime() > deadline) {
                        if (pid.get() > 1) signal(context, "kill -CONT " + pid.get()
                                + " 2>/dev/null; kill -TERM " + pid.get() + " 2>/dev/null");
                        running.destroy();
                        return;
                    }
                    if (control != null && pid.get() > 1 && control.isPaused() != paused) {
                        paused = control.isPaused();
                        signal(context, "kill -" + (paused ? "STOP " : "CONT ") + pid.get() + " 2>/dev/null");
                    }
                    try { Thread.sleep(100); } catch (InterruptedException e) { return; }
                }
            }, "mpio-scan-control");
            watcher.setDaemon(true);
            watcher.start();
            NativeScanResult result = new NativeScanResult(paths.size());
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("MPIO_PID ")) {
                        try { pid.set(Long.parseLong(line.substring(9).trim())); } catch (NumberFormatException ignored) {}
                    } else result.accept(line);
                }
            }
            if (control != null && control.isCancelled()) throw new TransferCancelledException();
            return process.waitFor() == 0 && result.valid() ? result : null;
        } catch (TransferCancelledException cancelled) {
            throw cancelled;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return null;
        } catch (IOException ignored) {
            if (control != null && control.isCancelled()) throw new TransferCancelledException();
            return null;
        } finally {
            finished.set(true);
            if (watcher != null) watcher.interrupt();
            if (process != null && NativeProcess.isAlive(process)) {
                if (pid.get() > 1) signal(context, "kill -CONT " + pid.get()
                        + " 2>/dev/null; kill -TERM " + pid.get() + " 2>/dev/null");
                process.destroy();
            }
            if (list != null) list.delete();
        }
    }

    private static void signal(Context context, String command) {
        try {
            Process process = new ProcessBuilder(RootManager.suCommandForFs(context, command)).redirectErrorStream(true).start();
            try { if (!NativeProcess.await(process, 10_000)) process.destroy(); }
            finally { if (NativeProcess.isAlive(process)) process.destroy(); }
        } catch (Exception ignored) {}
    }

    private static void shizukuSignal(String command) {
        try {
            ShizukuShell.exec(command, 10);
        } catch (Exception ignored) {}
    }

    private static void localSignal(String command) {
        if (command == null || command.isEmpty()) return;
        for (String clause : command.split(";")) {
            String[] parts = clause.trim().split("\\s+");
            int sig = 0;
            int pid = -1;
            for (String token : parts) {
                if ("-STOP".equals(token)) sig = OsConstants.SIGSTOP;
                else if ("-CONT".equals(token)) sig = OsConstants.SIGCONT;
                else if ("-TERM".equals(token)) sig = OsConstants.SIGTERM;
                else if ("-KILL".equals(token)) sig = OsConstants.SIGKILL;
                else if (pid <= 1 && token.matches("\\d+")) {
                    try { pid = Integer.parseInt(token); } catch (NumberFormatException ignored) {}
                }
            }
            if (sig != 0 && pid > 1) {
                try {
                    Os.kill(pid, sig);
                } catch (Exception ignored) {
                }
            }
        }
    }

    // ---- Batch & single transfers (Root + Shizuku) -------------------------

    public static boolean copy(Context context, String src, String dest,
                               ProgressCallback callback, TransferControl control) throws IOException {
        if (control != null) control.checkpoint();
        String mpio = getMpioPath(context);
        String shellCmd = "echo MPIO_PID $$; exec " + ShellQuote.escapeShellArg(mpio)
                + " copy " + ShellQuote.escapeShellArg(src) + " " + ShellQuote.escapeShellArg(dest);
        String[] cmd = RootManager.suCommandForFs(context, shellCmd);
        Process process = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        return NativeCopyProcess.run(process, callback == null ? null : callback::onProgress, control,
                sig -> signal(context, sig));
    }

    public static boolean copyBatch(Context context, List<CopyOp> ops,
                                    ProgressCallback callback, TransferControl control) throws IOException {
        if (ops == null || ops.isEmpty()) return true;
        if (control != null) control.checkpoint();
        File list = writeCopyList(context, ops);
        if (list == null) return true;
        try {
            String mpio = getMpioPath(context);
            String shellCmd = "echo MPIO_PID $$; exec " + ShellQuote.escapeShellArg(mpio)
                    + " copy --list " + ShellQuote.escapeShellArg(list.getPath());
            Process process = new ProcessBuilder(RootManager.suCommandForFs(context, shellCmd))
                    .redirectErrorStream(true).start();
            return NativeCopyProcess.run(process, callback == null ? null : callback::onProgress,
                    control, sig -> signal(context, sig));
        } finally {
            list.delete();
        }
    }

    public static boolean moveBatch(Context context, List<CopyOp> ops,
                                    ProgressCallback callback, TransferControl control) throws IOException {
        if (ops == null || ops.isEmpty()) return true;
        if (control != null) control.checkpoint();
        File list = writeMoveList(context, ops);
        if (list == null) return true;
        try {
            String mpio = getMpioPath(context);
            String shellCmd = "echo MPIO_PID $$; exec " + ShellQuote.escapeShellArg(mpio)
                    + " move --list " + ShellQuote.escapeShellArg(list.getPath());
            Process process = new ProcessBuilder(RootManager.suCommandForFs(context, shellCmd))
                    .redirectErrorStream(true).start();
            return NativeCopyProcess.run(process, callback == null ? null : callback::onProgress,
                    control, sig -> signal(context, sig));
        } finally {
            list.delete();
        }
    }

    public static boolean shizukuCopyBatch(Context context, List<CopyOp> ops,
                                           ProgressCallback callback, TransferControl control) throws IOException {
        if (ops == null || ops.isEmpty()) return true;
        if (!ShizukuShell.isGranted()) throw new IOException("Shizuku not granted");
        if (control != null) control.checkpoint();
        byte[] payload = encodeCopyList(ops);
        if (payload == null) return true;
        String mpio = getMpioPath(context);
        String shellCmd = "echo MPIO_PID $$; exec " + ShellQuote.escapeShellArg(mpio)
                + " copy --list - 2>&1";
        Process process = ShizukuShell.startInteractiveProcess(shellCmd);
        feedStdinAsync(process, payload);
        return NativeCopyProcess.run(process, callback == null ? null : callback::onProgress,
                control, NativeRootManager::shizukuSignal);
    }

    public static boolean shizukuMoveBatch(Context context, List<CopyOp> ops,
                                           ProgressCallback callback, TransferControl control) throws IOException {
        if (ops == null || ops.isEmpty()) return true;
        if (!ShizukuShell.isGranted()) throw new IOException("Shizuku not granted");
        if (control != null) control.checkpoint();
        byte[] payload = encodeMoveList(ops);
        if (payload == null) return true;
        String mpio = getMpioPath(context);
        String shellCmd = "echo MPIO_PID $$; exec " + ShellQuote.escapeShellArg(mpio)
                + " move --list - 2>&1";
        Process process = ShizukuShell.startInteractiveProcess(shellCmd);
        feedStdinAsync(process, payload);
        return NativeCopyProcess.run(process, callback == null ? null : callback::onProgress,
                control, NativeRootManager::shizukuSignal);
    }

    public static boolean delete(Context context, String path,
                                 ProgressCallback callback, TransferControl control) throws IOException {
        return delete(context, Collections.singletonList(path), callback, control);
    }

    private static final class FastPublicDir {
        final File dir;
        final String canonicalPath;

        FastPublicDir(File dir, String canonicalPath) {
            this.dir = dir;
            this.canonicalPath = canonicalPath;
        }
    }

    private static String safeCanonical(File file) {
        try {
            return file.getCanonicalPath();
        } catch (Exception ignored) {
            return file.getAbsolutePath();
        }
    }

    public static boolean delete(Context context, List<String> paths,
                                 ProgressCallback callback, TransferControl control) throws IOException {
        List<String> nativePaths = new ArrayList<>();
        List<File> parallelFuseDirs = new ArrayList<>();
        List<FastPublicDir> fastPublicDirs = new ArrayList<>();
        for (String path : paths) {
            if (PathGuards.isPathBlocked(path)) throw new NativeDeleteException("Blocked: refusing to delete " + path);
        }
        final long[] done = {0L};
        FileUtils.TransferListener listener = new FileUtils.TransferListener() {
            @Override public void onFile(File source, File destination) {
                ++done[0];
                if (callback != null) callback.onProgress(done[0], 0L, source.getPath());
            }
            @Override public void onBytes(long count) {}
            @Override public void checkpoint() {
                if (control != null) control.checkpoint();
            }
        };

        for (String path : paths) {
            if (control != null) control.checkpoint();
            File file = new File(path);
            if (SharedStorageCompat.canDeleteThroughApp(file)) {
                if (!file.isDirectory() || FileUtils.isSymlink(file) || FileUtils.isSmallFlatDir(file)) {
                    if (!FileUtils.deleteTree(file, listener)) throw new NativeDeleteException("Cannot delete " + path);
                } else if (SharedStorageCompat.isPrimaryEmulatedPublicPath(file)) {
                    // Empty via /data/media/0 first (avoiding blocking FUSE directory rename),
                    // then remove the empty directory itself via FUSE rmdir.
                    fastPublicDirs.add(new FastPublicDir(file, safeCanonical(file)));
                } else {
                    parallelFuseDirs.add(file);
                }
            } else {
                nativePaths.add(path);
            }
        }

        if (!fastPublicDirs.isEmpty()) {
            List<String> fastPaths = new ArrayList<>(fastPublicDirs.size());
            for (FastPublicDir d : fastPublicDirs) fastPaths.add(d.dir.getAbsolutePath());
            File fastList = null;
            final long base = done[0];
            final long[] fastProgress = {0L};
            boolean fastCompleted = false;
            try {
                fastList = writePaths(context, fastPaths);
                String shellCmd = "echo MPIO_PID $$; exec " + ShellQuote.escapeShellArg(getMpioPath(context))
                        + " delete-contents --list " + ShellQuote.escapeShellArg(fastList.getPath());
                Process process = new ProcessBuilder(RootManager.suCommandForFs(context, shellCmd))
                        .redirectErrorStream(true).start();
                NativeCopyProcess.runDelete(process, (files, bytes, item) -> {
                    fastProgress[0] = files;
                    if (callback != null) callback.onProgress(base + files, bytes, item);
                }, control, command -> signal(context, command));
                done[0] = base + fastProgress[0];
                fastCompleted = true;
            } catch (TransferCancelledException cancelled) {
                for (FastPublicDir d : fastPublicDirs) {
                    SharedStorageCompat.purgeMediaStoreTreeAsync(context, d.canonicalPath);
                }
                throw cancelled;
            } catch (IOException unavailable) {
                if (!(unavailable instanceof NativeDeleteException)
                        && !(unavailable instanceof NativeCopyException)
                        && fastProgress[0] == 0L) {
                    // Root mpio never started: fall back cleanly to parallel FUSE deletion.
                    for (FastPublicDir d : fastPublicDirs) {
                        parallelFuseDirs.add(d.dir);
                    }
                } else {
                    for (FastPublicDir d : fastPublicDirs) {
                        SharedStorageCompat.purgeMediaStoreTreeAsync(context, d.canonicalPath);
                    }
                    if (unavailable instanceof NativeDeleteException) throw unavailable;
                    throw new NativeDeleteException("Cannot continue deletion after " + (base + fastProgress[0]) + " entries", unavailable);
                }
            } finally {
                if (fastList != null) fastList.delete();
            }

            if (fastCompleted) {
                for (FastPublicDir d : fastPublicDirs) {
                    if (control != null) control.checkpoint();
                    boolean gone = d.dir.delete();
                    if (!gone && d.dir.exists()) {
                        gone = FileUtils.deleteTreeParallel(d.dir, null);
                    }
                    if (!gone && d.dir.exists()) {
                        nativePaths.add(d.dir.getAbsolutePath());
                    } else {
                        done[0]++;
                        if (callback != null) callback.onProgress(done[0], 0L, d.dir.getPath());
                    }
                    SharedStorageCompat.purgeMediaStoreTreeAsync(context, d.canonicalPath);
                }
            }
        }

        for (File dir : parallelFuseDirs) {
            if (control != null) control.checkpoint();
            if (!FileUtils.deleteTreeParallel(dir, listener)) {
                throw new NativeDeleteException("Cannot delete " + dir.getAbsolutePath());
            }
        }

        if (nativePaths.isEmpty()) return true;
        File list = null;
        try {
            list = writePaths(context, nativePaths);
            String shellCmd = "echo MPIO_PID $$; exec " + ShellQuote.escapeShellArg(getMpioPath(context))
                    + " delete --list " + ShellQuote.escapeShellArg(list.getPath());
            Process process = new ProcessBuilder(RootManager.suCommandForFs(context, shellCmd)).redirectErrorStream(true).start();
            long base = done[0];
            return NativeCopyProcess.runDelete(process, callback == null ? null
                    : (files, bytes, item) -> callback.onProgress(base + files, bytes, item), control,
                    command -> signal(context, command));
        } catch (IOException unavailable) {
            if (unavailable instanceof NativeDeleteException || done[0] == 0) throw unavailable;
            throw new NativeDeleteException("Cannot continue deletion after " + done[0] + " entries", unavailable);
        } finally {
            if (list != null) list.delete();
        }
    }

    public static boolean localDelete(Context context, List<String> paths,
                                      ProgressCallback callback, TransferControl control) throws IOException {
        if (paths == null || paths.isEmpty()) return true;
        for (String path : paths) {
            if (PathGuards.isPathBlocked(path)) throw new NativeDeleteException("Blocked: refusing to delete " + path);
        }
        final long[] done = {0L};
        FileUtils.TransferListener listener = new FileUtils.TransferListener() {
            @Override public void onFile(File source, File destination) {
                ++done[0];
                if (callback != null) callback.onProgress(done[0], 0L, source != null ? source.getPath() : "");
            }
            @Override public void onBytes(long count) {}
            @Override public void checkpoint() {
                if (control != null) control.checkpoint();
            }
        };

        List<String> dirPaths = new ArrayList<>();
        for (String path : paths) {
            if (control != null) control.checkpoint();
            File file = new File(path);
            if (!file.isDirectory() || FileUtils.isSymlink(file) || FileUtils.isSmallFlatDir(file)) {
                if (!FileUtils.deleteTree(file, listener)) throw new NativeDeleteException("Cannot delete " + path);
            } else {
                dirPaths.add(path);
            }
        }
        if (dirPaths.isEmpty()) return true;

        File list = null;
        final long base = done[0];
        final long[] nativeDone = {0L};
        try {
            list = writePaths(context, dirPaths);
            Process process = new ProcessBuilder(getMpioPath(context), "delete", "--list", list.getPath())
                    .redirectErrorStream(true).start();
            return NativeCopyProcess.runDelete(process, (files, bytes, item) -> {
                nativeDone[0] = files;
                if (callback != null) callback.onProgress(base + files, bytes, item);
            }, control, NativeRootManager::localSignal);
        } catch (IOException unavailable) {
            if (base > 0L || nativeDone[0] > 0L || unavailable instanceof NativeDeleteException) {
                if (unavailable instanceof NativeDeleteException) throw unavailable;
                throw new NativeDeleteException("Cannot continue deletion after " + (base + nativeDone[0]) + " entries", unavailable);
            }
            throw unavailable;
        } finally {
            if (list != null) list.delete();
        }
    }

    public static boolean shizukuDelete(Context context, List<String> paths,
                                        ProgressCallback callback, TransferControl control) throws IOException {
        if (paths == null || paths.isEmpty()) return true;
        if (!ShizukuShell.isGranted()) throw new IOException("Shizuku not granted");
        for (String path : paths) {
            if (PathGuards.isPathBlocked(path)) throw new NativeDeleteException("Blocked: refusing to delete " + path);
        }
        byte[] payload = encodePaths(paths);
        final long[] nativeDone = {0L};
        try {
            String shellCmd = "echo MPIO_PID $$; exec " + ShellQuote.escapeShellArg(getMpioPath(context))
                    + " delete --list - 2>&1";
            Process process = ShizukuShell.startInteractiveProcess(shellCmd);
            feedStdinAsync(process, payload);
            return NativeCopyProcess.runDelete(process, (files, bytes, item) -> {
                nativeDone[0] = files;
                if (callback != null) callback.onProgress(files, bytes, item);
            }, control, NativeRootManager::shizukuSignal);
        } catch (NativeDeleteException failed) {
            if (nativeDone[0] == 0L && failed.getMessage() != null && !failed.getMessage().contains("DELETE_ERROR")) {
                throw new IOException(failed.getMessage(), failed);
            }
            throw failed;
        } catch (IOException unavailable) {
            if (nativeDone[0] > 0L) {
                throw new NativeDeleteException("Cannot continue deletion after " + nativeDone[0] + " entries", unavailable);
            }
            throw unavailable;
        }
    }
}
