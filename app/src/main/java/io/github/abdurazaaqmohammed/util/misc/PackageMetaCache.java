package io.github.abdurazaaqmohammed.util.misc;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.util.LruCache;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * In-memory smart caches for expensive PackageManager metadata (installed apps,
 * resolved labels, and component/package icons) plus a monotonic package-change
 * generation counter so feature caches invalidate cleanly on installs/removals.
 */
public final class PackageMetaCache {

    private static final long PACKAGE_LIST_TTL_MS = 60_000L;
    private static final int ICON_CACHE_SIZE = 128;
    private static final int LABEL_CACHE_SIZE = 256;

    private static final AtomicInteger PACKAGE_EPOCH = new AtomicInteger(0);
    private static final LruCache<String, Drawable> ICON_CACHE = new LruCache<>(ICON_CACHE_SIZE);
    private static final LruCache<String, String> LABEL_CACHE = new LruCache<>(LABEL_CACHE_SIZE);

    private static final Object LIST_LOCK = new Object();
    private static List<ApplicationInfo> sAppsCache;
    private static long sAppsCacheAt;
    private static int sAppsEpoch = -1;

    private static List<PackageInfo> sPackagesCache;
    private static long sPackagesCacheAt;
    private static int sPackagesEpoch = -1;

    private PackageMetaCache() {
    }

    /** Current monotonic package generation; bumps on package install/remove/update. */
    public static int packageEpoch() {
        return PACKAGE_EPOCH.get();
    }

    /** Drops cached package lists, icons, and labels, and advances the epoch. */
    public static void invalidateAll() {
        PACKAGE_EPOCH.incrementAndGet();
        synchronized (LIST_LOCK) {
            sAppsCache = null;
            sAppsCacheAt = 0L;
            sPackagesCache = null;
            sPackagesCacheAt = 0L;
        }
        ICON_CACHE.evictAll();
        LABEL_CACHE.evictAll();
    }

    private static long elapsedRealtimeSafe() {
        try {
            return SystemClock.elapsedRealtime();
        } catch (Throwable ignored) {
            return System.currentTimeMillis();
        }
    }

    public static String componentKey(String pkg, String cls) {
        if (pkg == null) return "";
        return (cls == null || cls.isEmpty()) ? pkg : pkg + "/" + cls;
    }

    public static String peekLabel(String key) {
        return key == null || key.isEmpty() ? null : LABEL_CACHE.get(key);
    }

    public static Drawable peekIcon(String key) {
        return key == null || key.isEmpty() ? null : ICON_CACHE.get(key);
    }

    public static String getOrLoadLabel(PackageManager pm, ApplicationInfo info) {
        if (info == null) return "";
        String key = info.packageName;
        String cached = peekLabel(key);
        if (cached != null) return cached;
        String label = key == null ? "" : key;
        if (pm != null) {
            try {
                CharSequence cs = pm.getApplicationLabel(info);
                if (cs != null && cs.length() > 0) label = cs.toString();
            } catch (Exception ignored) {
            }
        }
        if (key != null && !key.isEmpty()) LABEL_CACHE.put(key, label);
        return label;
    }

    public static String getOrLoadLabel(PackageManager pm, ResolveInfo info) {
        if (info == null || info.activityInfo == null) return "";
        String key = componentKey(info.activityInfo.packageName, info.activityInfo.name);
        String cached = peekLabel(key);
        if (cached != null) return cached;
        String label = info.activityInfo.packageName != null ? info.activityInfo.packageName : "";
        if (pm != null) {
            try {
                CharSequence cs = info.loadLabel(pm);
                if (cs != null && cs.length() > 0) label = cs.toString();
            } catch (Exception ignored) {
            }
        }
        if (!key.isEmpty()) LABEL_CACHE.put(key, label);
        return label;
    }

    public static Drawable getOrLoadIcon(PackageManager pm, String packageName) {
        if (packageName == null || packageName.isEmpty()) return null;
        Drawable cached = peekIcon(packageName);
        if (cached != null) return cached;
        if (pm == null) return null;
        try {
            Drawable icon = pm.getApplicationIcon(packageName);
            if (icon != null) ICON_CACHE.put(packageName, icon);
            return icon;
        } catch (Exception ignored) {
            return null;
        }
    }

    public static Drawable getOrLoadIcon(PackageManager pm, ResolveInfo info) {
        if (info == null || info.activityInfo == null) return null;
        String key = componentKey(info.activityInfo.packageName, info.activityInfo.name);
        Drawable cached = peekIcon(key);
        if (cached != null) return cached;
        if (pm == null) return null;
        try {
            Drawable icon = info.loadIcon(pm);
            if (icon != null && !key.isEmpty()) ICON_CACHE.put(key, icon);
            return icon;
        } catch (Exception ignored) {
            return null;
        }
    }

    public static List<ApplicationInfo> getInstalledApplications(Context context) {
        if (context == null) return Collections.emptyList();
        long now = elapsedRealtimeSafe();
        int epoch = PACKAGE_EPOCH.get();
        synchronized (LIST_LOCK) {
            if (sAppsCache != null && sAppsEpoch == epoch
                    && now - sAppsCacheAt >= 0 && now - sAppsCacheAt < PACKAGE_LIST_TTL_MS) {
                return new ArrayList<>(sAppsCache);
            }
        }
        List<ApplicationInfo> fresh = new ArrayList<>();
        try {
            List<ApplicationInfo> queried = context.getPackageManager().getInstalledApplications(0);
            if (queried != null) fresh.addAll(queried);
        } catch (Exception ignored) {
        }
        synchronized (LIST_LOCK) {
            if (PACKAGE_EPOCH.get() == epoch) {
                sAppsCache = Collections.unmodifiableList(new ArrayList<>(fresh));
                sAppsCacheAt = elapsedRealtimeSafe();
                sAppsEpoch = epoch;
            }
        }
        return fresh;
    }

    public static List<PackageInfo> getInstalledPackages(Context context) {
        if (context == null) return Collections.emptyList();
        long now = elapsedRealtimeSafe();
        int epoch = PACKAGE_EPOCH.get();
        synchronized (LIST_LOCK) {
            if (sPackagesCache != null && sPackagesEpoch == epoch
                    && now - sPackagesCacheAt >= 0 && now - sPackagesCacheAt < PACKAGE_LIST_TTL_MS) {
                return new ArrayList<>(sPackagesCache);
            }
        }
        List<PackageInfo> fresh = new ArrayList<>();
        try {
            List<PackageInfo> queried = context.getPackageManager().getInstalledPackages(0);
            if (queried != null) fresh.addAll(queried);
        } catch (Exception ignored) {
        }
        synchronized (LIST_LOCK) {
            if (PACKAGE_EPOCH.get() == epoch) {
                sPackagesCache = Collections.unmodifiableList(new ArrayList<>(fresh));
                sPackagesCacheAt = elapsedRealtimeSafe();
                sPackagesEpoch = epoch;
            }
        }
        return fresh;
    }
}
