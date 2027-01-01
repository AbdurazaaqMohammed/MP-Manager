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

/** W-13 RM chain pass C (R20): root listing cache extracted from RootManager. Collaborator owns the LRU cache and its TTLs; holds back-ref {@code rm}. Bodies byte-identical modulo rm.-qualification of shell members. */
final class RootListCache {
    private final RootManager rm;

    RootListCache(RootManager manager) {
        this.rm = manager;
    }

    public File[] listRootFilesWithStat(String dirPath) {
        File[] cached = cachedList(dirPath);
        if (cached != null) return cached;
        File[] fresh = rm.listRootFilesFresh(dirPath);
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

    synchronized File[] cachedList(String dirPath) {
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

    synchronized void putCachedList(String dirPath, File[] files) {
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
        return trimTrailingSlash(RootManager.emulatedAlias(p));
    }

    private static String trimTrailingSlash(String path) { return RootShellRules.defaultInstance.trimTrailingSlash(path); }

    private static String parentOfPath(String norm) { return RootShellRules.defaultInstance.parentOfPath(norm); }

    public synchronized void invalidateListCache() {
        try {
            listCache.evictAll();
        } catch (Exception ignored) {
        }
    }
}
