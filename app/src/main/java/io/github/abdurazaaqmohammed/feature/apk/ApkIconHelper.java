package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;

import io.github.abdurazaaqmohammed.util.io.StoragePathChecks;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ApkIconHelper {
    private static final int MAX_DISK_CACHE_FILES = 400;
    private static final int PRUNE_EVERY_WRITES = 32;
    private static final AtomicInteger sDiskWrites = new AtomicInteger();
    private static final int LOCK_STRIPES = 32;
    private static final Object[] CACHE_LOCKS = new Object[LOCK_STRIPES];
    static {
        for (int i = 0; i < LOCK_STRIPES; i++) {
            CACHE_LOCKS[i] = new Object();
        }
    }

    private static Object lockFor(String key) {
        return CACHE_LOCKS[(key.hashCode() & Integer.MAX_VALUE) % LOCK_STRIPES];
    }

    private ApkIconHelper() {}

    public static boolean isApkLikeExt(String extWithDot) {
        return StoragePathChecks.isApkLikeExt(extWithDot);
    }

    public static boolean isApkLikeFile(String name) {
        return StoragePathChecks.isApkLikeFile(name);
    }

    /**
     * True for archives that are really signable APKs. Split bundles
     * (.apks/.xapk/.apkm/.aspk) are containers, so signing one rewrites the
     * container rather than the app inside it.
     */
    public static boolean isApkArchiveName(String name) {
        return StoragePathChecks.isApkArchiveName(name);
    }

    public static Drawable getApkIcon(Context context, String path) {
        if (context == null || path == null) return null;
        String resolvedPath = path;
        if (path.startsWith("/data/media/0/")) {
            resolvedPath = "/storage/emulated/0/" + path.substring("/data/media/0/".length());
        } else if (path.startsWith("/data/media/")) {
            resolvedPath = "/storage/emulated/" + path.substring("/data/media/".length());
        }
        File src = new File(resolvedPath);
        if (!src.isFile() || !src.canRead()) {
            src = new File(path);
            if (!src.isFile() || !src.canRead()) return null;
            resolvedPath = path;
        }
        path = resolvedPath;
        long mtime = 0;
        long size = 0;
        try { mtime = src.lastModified(); size = src.length(); } catch (Exception ignored) {}
        File cached = diskCacheFile(context, path, mtime, size);
        String lockKey = cached != null ? cached.getAbsolutePath() : (path + "|" + mtime + "|" + size);
        synchronized (lockFor(lockKey)) {
            if (cached != null && cached.isFile() && cached.length() > 0) {
                try {
                    Bitmap bm = BitmapFactory.decodeFile(cached.getAbsolutePath());
                    if (bm != null && bm.getWidth() > 0 && bm.getHeight() > 0) {
                        return new BitmapDrawable(context.getResources(), bm);
                    }
                    cached.delete();
                } catch (Exception ignored) {}
            }
            Drawable icon = null;
            try {
                String lower = path.toLowerCase(Locale.ROOT);
                if (lower.endsWith(".apk")) {
                    icon = loadFromPlainApk(context, path);
                } else {
                    icon = loadFromSplitContainer(context, path);
                }
            } catch (Exception ignored) { icon = null; }
            if (icon != null) {
                Bitmap bm = drawableToBitmap(icon);
                if (bm != null && bm.getWidth() > 0 && bm.getHeight() > 0) {
                    if (cached != null) saveBitmapAtomically(bm, cached);
                    return new BitmapDrawable(context.getResources(), bm);
                }
            }
            return icon;
        }
    }

    private static Drawable loadFromPlainApk(Context context, String path) {
        try {
            PackageManager pm = context.getPackageManager();
            PackageInfo pi = pm.getPackageArchiveInfo(path, 0);
            if (pi == null || pi.applicationInfo == null) return null;
            ApplicationInfo ai = pi.applicationInfo;
            if (TextUtils.isEmpty(ai.sourceDir) || TextUtils.isEmpty(ai.publicSourceDir)) {
                ai.sourceDir = path;
                ai.publicSourceDir = path;
            }
            return ai.loadIcon(pm);
        } catch (Exception ignored) { return null; }
    }

    private static Drawable loadFromSplitContainer(Context context, String path) {
        ZipFile zf = null;
        try {
            zf = new ZipFile(path);
            Enumeration<? extends ZipEntry> en = zf.entries();
            ZipEntry iconEntry = null;
            ZipEntry firstApkEntry = null;
            String firstApkName = null;
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e == null || e.isDirectory()) continue;
                String n = e.getName();
                if (n == null) continue;
                String ln = n.toLowerCase(Locale.ROOT);
                String base = ln.contains("/") ? ln.substring(ln.lastIndexOf('/') + 1) : ln;
                if (base.equals("icon.png")) {
                    iconEntry = e;
                    break;
                }
            }
            if (iconEntry != null) {
                InputStream is = null;
                try {
                    is = zf.getInputStream(iconEntry);
                    Bitmap bm = BitmapFactory.decodeStream(is);
                    if (bm != null) return new BitmapDrawable(context.getResources(), bm);
                } catch (Exception ignored) {
                } finally {
                    try { if (is != null) is.close(); } catch (Exception ignored) {}
                }
            }
            en = zf.entries();
            long bestSize = -1;
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e == null || e.isDirectory()) continue;
                String n = e.getName();
                if (n == null) continue;
                if (!n.toLowerCase(Locale.ROOT).endsWith(".apk")) continue;
                if (firstApkEntry == null) { firstApkEntry = e; firstApkName = n; bestSize = e.getSize(); continue; }
                String bn = n.toLowerCase(Locale.ROOT);
                String fb = firstApkName.toLowerCase(Locale.ROOT);
                boolean eBase = bn.endsWith("base.apk") || bn.endsWith("master.apk") || bn.endsWith("main.apk");
                boolean fBase = fb.endsWith("base.apk") || fb.endsWith("master.apk") || fb.endsWith("main.apk");
                if (eBase && !fBase) { firstApkEntry = e; firstApkName = n; bestSize = e.getSize(); }
                else if (!eBase && !fBase && e.getSize() > bestSize) { firstApkEntry = e; firstApkName = n; bestSize = e.getSize(); }
            }
            if (firstApkEntry == null) return null;
            File tmp = null;
            try {
                File dir = new File(context.getCacheDir(), "apk_icon_tmp");
                dir.mkdirs();
                tmp = File.createTempFile("inner_", ".apk", dir);
                InputStream is = null;
                OutputStream os = null;
                try {
                    is = zf.getInputStream(firstApkEntry);
                    os = new FileOutputStream(tmp);
                    byte[] buf = new byte[65536];
                    int r;
                    while ((r = is.read(buf)) != -1) os.write(buf, 0, r);
                } finally {
                    try { if (os != null) os.close(); } catch (Exception ignored) {}
                    try { if (is != null) is.close(); } catch (Exception ignored) {}
                }
                if (tmp.isFile() && tmp.length() > 0) return loadFromPlainApk(context, tmp.getAbsolutePath());
                return null;
            } finally {
                try { if (tmp != null) tmp.delete(); } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {
            return null;
        } finally {
            try { if (zf != null) zf.close(); } catch (Exception ignored) {}
        }
    }

    private static File diskCacheFile(Context context, String path, long mtime, long size) {
        try {
            File dir = new File(context.getCacheDir(), "apk_icon_cache");
            dir.mkdirs();
            String key = path + "|" + mtime + "|" + size;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(32);
            for (int i = 0; i < 16; i++) {
                int b = digest[i] & 0xFF;
                hex.append(Character.forDigit(b >>> 4, 16));
                hex.append(Character.forDigit(b & 0x0F, 16));
            }
            return new File(dir, hex + ".png");
        } catch (Exception ignored) { return null; }
    }

    /** Writes a PNG atomically via temp file + rename so crashes never leave truncated icons. */
    public static void saveBitmapAtomically(Bitmap bm, File out) {
        if (bm == null || out == null) return;
        saveBitmapAtomically(bm, out, MAX_DISK_CACHE_FILES, sDiskWrites);
    }

    /** Writes a PNG atomically and runs throttled LRU-by-mtime pruning on the cache directory. */
    public static void saveBitmapAtomically(Bitmap bm, File out, int maxFiles, AtomicInteger counter) {
        if (bm == null || out == null) return;
        File parent = out.getParentFile();
        if (parent == null) return;
        if (!parent.exists()) parent.mkdirs();
        File tmp = null;
        boolean committed = false;
        try {
            tmp = File.createTempFile("icon_", ".tmp", parent);
            boolean ok;
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                ok = bm.compress(Bitmap.CompressFormat.PNG, 100, fos);
                if (ok) fos.flush();
            }
            if (ok && tmp.length() > 0) {
                if (tmp.renameTo(out)) {
                    committed = true;
                } else {
                    out.delete();
                    if (tmp.renameTo(out)) committed = true;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (!committed && tmp != null) {
                try { tmp.delete(); } catch (Exception ignored) {}
            }
        }
        if (committed && maxFiles > 0 && counter != null) {
            pruneDiskCache(parent, maxFiles, counter);
        }
    }

    /** Deletes oldest cache files only every {@link #PRUNE_EVERY_WRITES} writes to avoid per-icon sorts. */
    public static void pruneDiskCache(File dir, int maxFiles, AtomicInteger counter) {
        if (dir == null || maxFiles <= 0 || counter == null) return;
        if ((counter.incrementAndGet() & (PRUNE_EVERY_WRITES - 1)) != 0) return;
        try {
            File[] files = dir.listFiles();
            if (files == null || files.length <= maxFiles) return;
            Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
            for (int i = 0; i < files.length - maxFiles; i++) {
                try { files[i].delete(); } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
    }

    private static Bitmap drawableToBitmap(Drawable d) {
        if (d == null) return null;
        try {
            if (d instanceof BitmapDrawable) {
                Bitmap b = ((BitmapDrawable) d).getBitmap();
                if (b != null && !b.isRecycled() && b.getWidth() > 0 && b.getHeight() > 0) return b;
            }
            int w = d.getIntrinsicWidth();
            int h = d.getIntrinsicHeight();
            if (w <= 0) w = 192;
            if (h <= 0) h = 192;
            int maxDim = Math.max(w, h);
            if (maxDim > 512) {
                float scale = 512f / maxDim;
                w = Math.max(1, Math.round(w * scale));
                h = Math.max(1, Math.round(h * scale));
            }
            Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bm);
            d.setBounds(0, 0, c.getWidth(), c.getHeight());
            d.draw(c);
            return bm;
        } catch (Exception ignored) { return null; }
    }
}
