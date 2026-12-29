package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.files.DirSizeStore;
import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.feature.apk.ApkIconHelper;
import io.github.abdurazaaqmohammed.feature.rive.RiveRuntimeLibs;
import io.github.abdurazaaqmohammed.feature.rive.RiveThumbnailCache;
import io.github.abdurazaaqmohammed.ui.rive.RiveThumbnailRenderer;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.privilege.internal.RootFile;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuFile;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.viewer.ApkDrawableRenderer;
import io.github.abdurazaaqmohammed.ui.viewer.SvgRenderer;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.io.FileTreeStats;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.StickerUtil;
import io.github.abdurazaaqmohammed.util.text.FilePermissions;
import io.github.abdurazaaqmohammed.util.text.FileSize;
import io.github.abdurazaaqmohammed.util.text.PackageGuards;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;


import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.InputStream;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.media.ThumbnailUtils;
import android.provider.MediaStore;
import android.system.Os;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Collections;
import java.util.Locale;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.ratul.topactivity.App;

public class FileIconLoader {
    /** Folder-size cache through the domain port. */
    private static DirSizeStore store() {
        return ServiceLocator.get().dirSizeStore();
    }


    // shortcut: dedicated bounded icon pool; AppExecutors.io() is shared with
    // the shell-spawning stat pool below, whose listings starved icon work before.
    private static final ExecutorService iconLoaderService = Executors.newFixedThreadPool(4);
    /**
     * Backend (root/Shizuku) stat lookups run here instead of on the icon pool.
     * Each one may spawn a shell process, and sharing the pool let a listing of
     * stat requests starve real icon work.
     */
    // shortcut: stays a private pool; mapping it onto the shared icon/io pool
    // would reopen exactly the starvation this split fixed.
    private static final ExecutorService backendStatService = Executors.newFixedThreadPool(2);
    /**
     * Folder-size walks run alone, delayed and at minimum priority. A recursive
     * walk of a big tree hammers storage; racing it against listing and icon
     * I/O on cold start is what made opening the app feel slow.
     */
    // shortcut: private scheduled pool; AppExecutors has no scheduled executor,
    // and these walks need the delay plus single-thread MIN_PRIORITY isolation.
    private static final ScheduledExecutorService folderSizeService =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "folder-size");
                t.setPriority(Thread.MIN_PRIORITY);
                return t;
            });
    private static final Object STATS_LOCK = new Object();
    private static final SyncCache<Drawable> iconCache = new SyncCache<>(300);
    private static final SyncCache<Drawable> badgeCache = new SyncCache<>(500);
    /** Rendered thumbnails for entries inside archives (images + drawable XMLs). */
    private static final SyncCache<Drawable> zipThumbCache = new SyncCache<>(400);
    private static final SyncCache<String> pkgNameCache = new SyncCache<>(500);
    private static final SyncCache<Long> mtimeCache = new SyncCache<>(400);
    private static final SyncCache<Long> sizeCache = new SyncCache<>(400);
    private static final SyncCache<Boolean> elfStatusCache = new SyncCache<>(1000);
    private static final Set<String> pendingStats = new HashSet<>();

    /** android.util.LruCache is not thread safe and rows bind on the UI thread
     *  while loaders fill it from background threads, so every access is guarded. */
    private static final class SyncCache<V> {
        private final LruCache<String, V> cache;
        SyncCache(int maxEntries) {
            cache = new LruCache<>(maxEntries);
        }
        V get(String key) {
            synchronized (cache) {
                return cache.get(key);
            }
        }
        void put(String key, V value) {
            synchronized (cache) {
                cache.put(key, value);
            }
        }
        /** Drops every entry; used when the theme state changes. */
        void clear() {
            synchronized (cache) {
                cache.evictAll();
            }
        }
    }
    private static Drawable cachedUpFolderIcon, cachedFolderIcon, cachedApkIcon, cachedImageIcon, cachedVideoIcon, cachedRiveIcon,
            cachedDexIcon, cachedArscIcon,
            cachedMusicIcon, cachedArchiveIcon, cachedPdfIcon, cachedTextIcon, cachedFileIcon, cachedStickerIcon, cachedElfIcon, cachedImgIcon,
            cachedDbIcon, cachedFontIcon, cachedBinaryIcon, cachedProtoIcon, cachedDocIcon, cachedSheetIcon, cachedSlideIcon, cachedScriptIcon, cachedBackupIcon, cachedCertIcon;
    private static final Map<FileIconSpec, Drawable> cachedCodeIcons = new IdentityHashMap<>();
    private static int cachedIconTheme = -1;
    private static int cachedIconEpoch = -1;
    private static boolean cachedIconDark;
    private static String cachedIconStyle;
    private static int cachedIconBucket = -1;
    /**
     * Bumped whenever {@link #ensureCachedIcons} rebuilds the shared theme
     * icons (theme/epoch/dark/3D/density change). Async tasks capture it at
     * schedule time and skip cache puts and UI applies resolved against a
     * superseded theme, so callbacks cannot re-poison the invalidated caches
     * with stale artwork.
     */
    private static volatile int iconThemeVersion;
    /**
     * Types whose row art a theme pack explicitly configures ("apk",
     * "image", "video"): for those, {@link #resolveNonFolderIcon} skips the
     * real content icon (APK app icon, media thumbnail) so the pack art
     * wins. Empty when no pack overrides these keys.
     */
    private static volatile Set<String> packArtKeys = Collections.emptySet();

    private final MainActivity context;
    private final boolean isInZip;

    /**
     * Row metrics snapshotted once per listing (one loader instance serves one
     * adapter). Reading prefs and resolving the active backend used to happen on
     * every bind, which made big folders stutter while scrolling.
     */
    private float dateTextSize;
    private int dateTextSizePx;
    private String datePattern;
    private final boolean elevatedFileOps;
    /** Render Unix permissions instead of dates for non-user-storage rows. */
    private boolean showPerms;
    /** always: recursive sizes everywhere; archive: zip metadata only; never: no sizes. */
    private final String folderSizeMode;
    /** Backend readiness snapshotted once per listing; a binder ping per row stuttered scroll. */
    private final boolean elevatedStatsAvailable;
    /** Per-listing memo of [isDir, length, mtime] so rebinds do not re-stat. */
    private final Map<String, long[]> metaMemo = new ConcurrentHashMap<>();
    /**
     * Per-listing memo of permission display strings ("rwxr-x--x (750)");
     * "" marks a miss so rebinds do not retry. Instance-scoped like metaMemo
     * so the next listing (and the refresh after a chmod) re-resolves instead
     * of serving a stale mode.
     */
    private final Map<String, String> permMemo = new ConcurrentHashMap<>();
    /** Per-listing memo of resolved icons, so classification runs once per path. */
    private final Map<String, Drawable> iconMemo = new ConcurrentHashMap<>();
    private int loaderThemeVersion;
    private volatile boolean cancelled = false;

    private static final class PendingFolderRow {
        final File file;
        final String path;
        final String prefix;

        PendingFolderRow(File file, String path, String prefix) {
            this.file = file;
            this.path = path;
            this.prefix = prefix;
        }
    }

    /** UI-thread-only map of visible TextViews waiting for a batch dir size measurement. */
    private final Map<TextView, PendingFolderRow> pendingFolderRows = new WeakHashMap<>();
    private final Object scrollBatchLock = new Object();
    private final List<File> pendingScrollDirs = new ArrayList<>();
    private final Set<String> pendingScrollPaths = new HashSet<>();
    private final Set<String> queriedTreeParents = Collections.synchronizedSet(new HashSet<>());
    private ScheduledFuture<?> scrollBatchFuture;

    private static final int SIZE_BATCH_FIRST_CHUNK = 12;
    private static final int SIZE_BATCH_NEXT_CHUNK = 24;
    private static final long SIZE_SCROLL_COALESCE_MS = 60L;

    /** Cancels in-flight batch folder size prefetching when navigating away or detaching adapter. */
    public void cancel() {
        cancelled = true;
        queriedTreeParents.clear();
        synchronized (scrollBatchLock) {
            if (scrollBatchFuture != null) {
                scrollBatchFuture.cancel(false);
                scrollBatchFuture = null;
            }
            pendingScrollDirs.clear();
            pendingScrollPaths.clear();
        }
        AppExecutors.runOnUiIfAlive(context, pendingFolderRows::clear);
    }

    /**
     * Ceiling on backend stat lookups for one listing. A listing normally has
     * the metadata already (RootFile caches it, ShizukuFile now parses it out of
     * {@code ls -l}, plain Files use a local stat), so anything beyond a handful
     * means a backend we cannot get data out of quickly. Rather than queue
     * hundreds of shell calls and leave dates blank for seconds, give up and
     * leave the row without a date.
     */
    private static final int MAX_BACKEND_STATS_PER_LISTING = 48;
    private final AtomicInteger backendStatBudget =
            new AtomicInteger(MAX_BACKEND_STATS_PER_LISTING);

    private boolean claimBackendStatSlot(String tag) {
        if (backendStatBudget.getAndDecrement() <= 0) {
            // Remember the refusal so rebinding this row does not retry.
            synchronized (STATS_LOCK) {
                sizeCache.put(tag, -1L);
                mtimeCache.put(tag, 0L);
            }
            return false;
        }
        return true;
    }

    public FileIconLoader(MainActivity context, boolean isInZip) {
        this(context, isInZip, false);
    }

    public FileIconLoader(MainActivity context, boolean isInZip, boolean metadataOnly) {
        this.context = context;
        this.isInZip = isInZip;
        reloadDisplayPrefs();
        String mode;
        try {
            mode = ServiceLocator.get().appSettingsPrefs()
                    .getString("pref_folder_size_mode", "archive");
        } catch (Exception e) {
            mode = "archive";
        }
        this.folderSizeMode = mode;
        boolean elevated = false;
        try {
            elevated = !metadataOnly
                    && PrivilegeManager.Files.fileBackendCached(context) != PrivilegeManager.Backend.NONE;
        } catch (Exception ignored) {
        }
        this.elevatedFileOps = elevated;
        // Ready checks are peek-only so adapter creation on the UI thread never
        // blocks on synchronous Binder IPC or su spawns.
        this.elevatedStatsAvailable = elevated
                || (PrivilegeManager.Root.isRootMode(context)
                        && PrivilegeManager.Root.isRootAvailableCached(context))
                || PrivilegeManager.Shizuku.hasPermissionCached();
        ensureCachedIcons(context, context.theme);
        this.loaderThemeVersion = iconThemeVersion;
    }

    private void syncThemeIcons() {
        ensureCachedIcons(context, context.theme);
        if (loaderThemeVersion != iconThemeVersion) {
            loaderThemeVersion = iconThemeVersion;
            iconMemo.clear();
        }
    }

    /** Refreshes display prefs (scale, date format, permissions) after Settings edits. */
    public void reloadDisplayPrefs() {
        this.dateTextSize = uiPrefs().dateSize(uiPrefs().scale());
        this.dateTextSizePx = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,
                this.dateTextSize, context.getResources().getDisplayMetrics()));
        this.datePattern = uiPrefs().datePattern();
        boolean nextShowPerms = uiPrefs().showFilePermissions();
        if (nextShowPerms != this.showPerms) {
            this.showPerms = nextShowPerms;
            permMemo.clear();
        }
    }

    public static Drawable getCachedApkIcon() {
        return cachedApkIcon;
    }

    /** Configures the ".." parent navigation row with its distinct 3D parent folder icon. */
    public void setupUpView(ImageView icon, TextView detail) {
        syncThemeIcons();
        icon.setTag(null);
        icon.setImageDrawable(cachedUpFolderIcon);
        if (detail != null) {
            pendingFolderRows.remove(detail);
            detail.setTag(null);
            detail.setVisibility(View.GONE);
        }
    }

    /** Listing metadata only: no thumbnails, content sniffing, shell stats or folder walks. */
    public void setupMetadataView(String name, boolean directory, long size, long modified,
                                  boolean up, ImageView icon, TextView detail) {
        syncThemeIcons();
        icon.setTag(null);
        detail.setTag(null);
        icon.setImageDrawable(up ? cachedUpFolderIcon : (directory ? cachedFolderIcon : resolveNonFolderIcon(name, icon, false)));
        applyDateTextSize(detail);
        if (up) {
            detail.setText("");
            detail.setVisibility(View.GONE);
        } else if (directory && modified <= 0) {
            detail.setText("");
            detail.setVisibility(View.INVISIBLE);
        } else {
            detail.setVisibility(View.VISIBLE);
            String date = modified > 0 || !directory ? uiPrefs().formatDate(datePattern, modified) : "";
            detail.setText(directory ? date : date + " " + FileSize.getHumanReadableFileSize(size));
        }
    }

    public void setupZipEntryView(ZipEntryInfo zipEntry, ImageView fileIconView, TextView fileDateView) {
        if (zipEntry == null) return;
        syncThemeIcons();
        if (zipEntry.isDirectory() && "..".equals(zipEntry.getName())) {
            fileIconView.setImageDrawable(cachedUpFolderIcon);
            fileDateView.setVisibility(View.INVISIBLE);
            return;
        }
        if (zipEntry.isDirectory() && zipEntry.getFullPath() != null) {
            fileIconView.setImageDrawable(cachedFolderIcon);
            fileDateView.setVisibility(View.VISIBLE);
            applyDateTextSize(fileDateView);
            StringBuilder sb = new StringBuilder(uiPrefs().formatDate(datePattern, zipEntry.getLastModified()));
            if (!"never".equals(folderSizeMode)) {
                sb.append(' ').append(FileSize.getHumanReadableFileSize(zipEntry.getSize()));
            }
            fileDateView.setText(sb);
        } else if (zipEntry.isDirectory()) {
            fileIconView.setImageDrawable(cachedFolderIcon);
            fileDateView.setVisibility(View.INVISIBLE);
        } else {
            setupZipEntryNonFolderIconView(zipEntry, fileIconView);
            // Replaces the static type icon with the real picture / rendered
            // drawable once the entry is decoded (kept as-is on failure).
            setupZipThumbnailAsync(zipEntry, fileIconView);
            fileDateView.setVisibility(View.VISIBLE);
            applyDateTextSize(fileDateView);
            StringBuilder sb = new StringBuilder(uiPrefs().formatDate(datePattern, zipEntry.getLastModified()));
            if (!"never".equals(folderSizeMode)) {
                sb.append(' ').append(FileSize.getHumanReadableFileSize(zipEntry.getSize()));
            }
            fileDateView.setText(sb);
        }
    }

    /** Cap so a giant archive entry is never decoded into memory for a row icon. */
    private static final long MAX_ZIP_THUMB_BYTES = 5 * 1024 * 1024;

    /** Images, plus drawable/mipmap XMLs (vector & shape drawables render like pictures). */
    private static boolean isZipThumbnailCandidate(String fullPath) {
        if (fullPath == null || fullPath.endsWith("/")) return false;
        String lower = fullPath.toLowerCase(Locale.ROOT);
        String ext = FilenameUtils.getExtension(lower);
        String dot = ext == null || ext.isEmpty() ? "" : "." + ext;
        if (FileUtils.matchExt(dot, FileUtils.IMAGE_EXTS)) return true;
        return ApkDrawableRenderer.isDrawableXmlPath(fullPath);
    }

    /** Row icons are small; rendering at 3x keeps them crisp without wasting memory. */
    private static final int THUMB_RENDER_PX = 96;

    /**
     * Loads a real thumbnail for an archive entry: images are decoded straight
     * from the entry stream; drawable XMLs (binary AXML inside APKs or plain
     * text XML) are inflated into a Drawable and rendered. Results are cached
     * per archive+entry+archive-mtime, including the fallback icon on failure,
     * so scrolling never re-decodes.
     */
    public void setupZipThumbnailAsync(ZipEntryInfo zipEntry, ImageView fileIconView) {
        if (zipEntry == null || fileIconView == null) return;
        String fullPath = zipEntry.getFullPath();
        File zip = zipEntry.getZipFile();
        if (fullPath == null || zip == null || !isZipThumbnailCandidate(fullPath)) {
            fileIconView.setTag(null);
            return;
        }
        if (zipEntry.getSize() <= 0 || zipEntry.getSize() > MAX_ZIP_THUMB_BYTES) {
            fileIconView.setTag(null);
            return;
        }
        String key = io.github.abdurazaaqmohammed.domain.main.IconCacheKeyRules.defaultInstance.zipThumbCacheKey(zip.getAbsolutePath(), fullPath, zip.lastModified());
        Drawable cached = zipThumbCache.get(key);
        if (cached != null) {
            fileIconView.setTag(null);
            fileIconView.setImageDrawable(cached);
            return;
        }
        fileIconView.setTag(key);
        int themeAtStart = iconThemeVersion;
        iconLoaderService.execute(() -> {
            if (!key.equals(fileIconView.getTag())) return;
            Drawable result = loadZipEntryDrawable(zip, fullPath);
            if (result == null) result = cachedImageIcon;
            final Drawable finalResult = result;
            if (iconThemeVersion != themeAtStart) return;
            zipThumbCache.put(key, finalResult);
            AppExecutors.runOnUiIfAlive(context, () -> {
                if (iconThemeVersion != themeAtStart) return;
                if (key.equals(fileIconView.getTag())) fileIconView.setImageDrawable(finalResult);
            });
        });
    }

    private Drawable loadZipEntryDrawable(File zip, String fullPath) {
        String lower = fullPath.toLowerCase(Locale.ROOT);
        String ext = "." + FilenameUtils.getExtension(lower);
        try {
            if (FileUtils.matchExt(ext, FileUtils.IMAGE_EXTS)) {
                Bitmap bm = decodeZipBitmap(zip, fullPath);
                return bm != null ? new BitmapDrawable(context.getResources(), bm) : null;
            }
            // Compiled (binary AXML) drawables must be inflated through the APK's
            // own resource table - see ApkDrawableRenderer for why the old
            // "decode to text + Drawable.createFromXml" approach never worked.
            ApkDrawableRenderer.Result result =
                    ApkDrawableRenderer.render(context, zip, fullPath, THUMB_RENDER_PX);
            Bitmap rendered = ApkDrawableRenderer.rasterize(result, null, 0, THUMB_RENDER_PX);
            if (rendered == null) return null;
            // A checkerboard keeps white/black artwork visible in every theme.
            Bitmap composited = ApkDrawableRenderer.onCheckerboard(rendered,
                    Math.max(6, rendered.getWidth() / 8));
            return new BitmapDrawable(context.getResources(), composited);
        } catch (Throwable t) {
            return null;
        }
    }

    private static byte[] readZipEntry(File zip, String entryPath) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (InputStream in = ArchiveBrowseUtil.openEntry(zip, entryPath)) {
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (baos.size() + n > MAX_ZIP_THUMB_BYTES) return null;
                baos.write(buf, 0, n);
            }
        } catch (Throwable t) {
            return null;
        }
        return baos.toByteArray();
    }

    private static Bitmap decodeZipBitmap(File zip, String entryPath) {
        if (SvgRenderer.isSvgName(entryPath)) {
            return SvgRenderer.decodeBytes(readZipEntry(zip, entryPath), THUMB_RENDER_PX);
        }
        try (InputStream in = ArchiveBrowseUtil.openEntry(zip, entryPath)) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, options);
            if (options.outWidth <= 0 || options.outHeight <= 0) return null;
            int width = options.outWidth;
            int height = options.outHeight;
            int scale = 1;
            while (width / 2 >= 128 && height / 2 >= 128) {
                width /= 2;
                height /= 2;
                scale *= 2;
            }
            try (InputStream in2 = ArchiveBrowseUtil.openEntry(zip, entryPath)) {
                options.inSampleSize = scale;
                options.inJustDecodeBounds = false;
                return BitmapFactory.decodeStream(in2, null, options);
            }
        } catch (Throwable t) {
            return null;
        }
    }

    public void setupFileView(File file, ImageView fileIconView, TextView fileDateView) {
        syncThemeIcons();
        long[] meta = metaOf(file);
        if (meta[0] == 1) {
            fileIconView.setImageDrawable(cachedFolderIcon);
            showFolderDate(file, fileDateView, meta);
        } else {
            pendingFolderRows.remove(fileDateView);
            long len = meta[1];
            long mt = meta[2];
            boolean listedStat = (file instanceof RootFile rf && rf.hasRootStat())
                    || (file instanceof ShizukuFile sf && sf.hasStat());
            boolean ghost = !listedStat && len <= 0 && mt <= 0 && isGhostFile(file);
            if ((len > 0 || mt > 0) || ghost || !elevatedStatsAvailable || listedStat) {
                fileDateView.setTag(null);
                if (ghost || (listedStat && len <= 0 && mt <= 0 && !showPerms)) {
                    fileDateView.setVisibility(View.INVISIBLE);
                } else if (listedStat && len <= 0 && mt <= 0) {
                    String perms = detailPrefixIfPerms(file);
                    if (perms != null) {
                        fileDateView.setVisibility(View.VISIBLE);
                        applyDateTextSize(fileDateView);
                        fileDateView.setText(new StringBuilder(perms)
                                .append(' ').append(FileSize.getHumanReadableFileSize(0)));
                    } else {
                        fileDateView.setVisibility(View.INVISIBLE);
                    }
                } else {
                    showFileStats(file, fileDateView, len, mt);
                    maybeFetchPerms(file, fileDateView, len, mt);
                }
            } else {
                showFileStatsAsync(file, fileDateView);
            }
            setupNonFolderIconView(file.getPath(), fileIconView);
        }
    }

    private String detailPrefixIfPerms(File file) {
        if (!showPerms || file == null) return null;
        try {
            String path = file.getAbsolutePath();
            return isUserStorage(path) ? null : permOf(file, path);
        } catch (Exception e) {
            return null;
        }
    }

    private void showFileStats(File file, TextView view, long size, long mtime) {
        view.setVisibility(View.VISIBLE);
        applyDateTextSize(view);
        view.setText(new StringBuilder(detailPrefix(file, mtime))
                .append(' ').append(FileSize.getHumanReadableFileSize(size)));
    }

    /**
     * TextView.setTextSize() re-measures and requests a layout even when the size
     * is unchanged. Called per bound row that made every bind cost a layout pass,
     * which is what made big folders stutter while scrolling.
     */
    private void applyDateTextSize(TextView view) {
        if (view.getTextSize() != dateTextSizePx) view.setTextSize(dateTextSize);
    }

    /**
     * Leading detail text for a row: the formatted date, or Unix permissions
     * when the permissions option is on and the path is outside user storage.
     * Unknown permissions fall back to the date until the async lookup replaces
     * them.
     */
    private String detailPrefix(File file, long mtime) {
        String date = uiPrefs().formatDate(datePattern, mtime);
        if (!showPerms || file == null) return date;
        String path;
        try {
            path = file.getAbsolutePath();
        } catch (Exception e) {
            return date;
        }
        if (isUserStorage(path)) return date;
        String perms = permOf(file, path);
        return perms != null ? perms : date;
    }

    /**
     * Permission display for a path ("rwxr-x--x (750)"), or null when unknown.
     * Listing-carried metadata first ({@link RootFile} and {@link ShizukuFile} cache
     * either the {@code ls -l} mode column or octal stat output), then a local
     * {@code lstat}, which answers every world-stat-able path such as /system
     * with no shell at all. Misses are not memoized here so the async backend
     * lookup can fill the memo.
     */
    private String permOf(File file, String path) {
        String memo = permMemo.get(path);
        if (memo != null) return memo.isEmpty() ? null : memo;
        String perms = null;
        String mode = null;
        if (file instanceof RootFile) {
            mode = ((RootFile) file).getRootMode();
        } else if (file instanceof ShizukuFile) {
            mode = ((ShizukuFile) file).getMode();
        }
        if (mode != null) {
            perms = FilePermissions.formatLsMode(mode);
            if (perms == null) perms = FilePermissions.formatOctal(mode);
        }
        if (perms == null) {
            int stMode = statModeLocal(path);
            if (stMode >= 0) perms = FilePermissions.formatMode(stMode);
        }
        if (perms != null) permMemo.put(path, perms);
        return perms;
    }

    /** Local lstat; -1 when the app uid cannot stat the path. */
    private static int statModeLocal(String path) {
        try {
            return Os.lstat(path).st_mode;
        } catch (Throwable t) {
            return -1;
        }
    }

    private boolean canElevateStats() {
        return elevatedStatsAvailable;
    }

    /**
     * {@code stat -c %a} through the active backend, or null when it cannot
     * answer. The root mirror alone returns "Root mode is disabled" outside
     * root mode, which used to memoize a permanent miss for every row while
     * Shizuku was live; under Shizuku the shared shell session answers.
     */
    private String backendPermissions(String path) {
        try {
            if (PrivilegeManager.Root.isRootAvailable(context)) {
                PrivilegeManager.Root.StatInfo st = PrivilegeManager.Root.statInfo(context, path);
                if (st != null && st.exists() && st.mode() != null) {
                    return FilePermissions.formatOctal(st.mode());
                }
                return FilePermissions.formatOctal(
                        PrivilegeManager.Root.getPermissions(context, path));
            }
            if (PrivilegeManager.active(context) == PrivilegeManager.Backend.SHIZUKU
                    || PrivilegeManager.Shizuku.ready()) {
                ShellSession.Result r = PrivilegeManager.shell().exec(
                        "stat -c %a " + ShellQuote.escapeShellArg(path), 30);
                if (r.success && r.stdout != null) {
                    return FilePermissions.formatOctal(r.stdout.trim());
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Kicks the backend permission lookup for a row whose date is already shown. */
    private void maybeFetchPerms(File file, TextView view, long size, long mtime) {
        if (!showPerms) return;
        String path;
        try {
            path = file.getAbsolutePath();
        } catch (Exception e) {
            return;
        }
        if (isUserStorage(path) || permMemo.get(path) != null) return;
        if (!canElevateStats()) {
            permMemo.put(path, "");
            return;
        }
        requestBackendPerms(file, path, view, size, mtime);
    }

    /**
     * Backend permission lookup for one path, deduped per path like the
     * size/mtime stats and bounded by the same per-listing budget. Resolves
     * perms or "" (failed) into the memo and re-renders the row while it is
     * still bound to this path; folder rows fall back to their date detail
     * instead of staying blank.
     */
    private void requestBackendPerms(File file, String path, TextView view, long size, long mtime) {
        // Tag the row first: when a lookup for this path is already in flight
        // that one renders it, and a recycled row must not keep a stale tag.
        view.setTag(path);
        synchronized (STATS_LOCK) {
            if (!pendingStats.add(path)) return;
        }
        if (backendStatBudget.getAndDecrement() <= 0) {
            releasePending(path);
            // Budget spent: remember the miss so rebinding does not retry, and
            // keep the ordinary detail visible.
            permMemo.put(path, "");
            if (treatAsFolder(file)) restoreFolderRow(file, view, mtime);
            return;
        }
        backendStatService.execute(() -> {
            if (!path.equals(view.getTag())) {
                releasePending(path);
                return;
            }
            String resolved = backendPermissions(path);
            releasePending(path);
            permMemo.put(path, resolved != null ? resolved : "");
            if (!path.equals(view.getTag())) return;
            final String perms = resolved;
            AppExecutors.runOnUiIfAlive(context, () -> {
                if (!path.equals(view.getTag())) return;
                if (perms != null) {
                    if (treatAsFolder(file)) {
                        renderFolderDetail(file, view, perms);
                    } else {
                        view.setVisibility(View.VISIBLE);
                        applyDateTextSize(view);
                        view.setText(new StringBuilder(perms)
                                .append(' ').append(FileSize.getHumanReadableFileSize(size)));
                    }
                } else if (treatAsFolder(file)) {
                    restoreFolderRow(file, view, mtime);
                }
            });
        });
    }

    /** Date-based folder detail again after permissions turned out unavailable. */
    private void restoreFolderRow(File file, TextView view, long mtime) {
        showFolderDate(file, view, new long[]{1, 0, mtime});
    }

    /** Folder row detail: permissions text, plus the folder size per its mode. */
    private void renderFolderDetail(File file, TextView view, String perms) {
        if (uiPrefs().folderSizeMode() == UiPrefsPort.FOLDER_SIZE_NONE) {
            view.setVisibility(View.VISIBLE);
            applyDateTextSize(view);
            view.setText(perms);
            return;
        }
        showFolderSizeAndDate(file, view, perms);
    }

    /**
     * isDir/size/mtime for a listing entry, memoized per listing. Every rebind
     * of a plain {@link File} otherwise costs three syscalls, which is what made
     * large system folders such as /vendor stutter while scrolling.
     */
    private long[] metaOf(File file) {
        String key;
        try {
            key = file.getAbsolutePath();
        } catch (Exception e) {
            return statDirect(file);
        }
        long[] memo = metaMemo.get(key);
        if (memo != null) return memo;
        long[] fresh = statDirect(file);
        metaMemo.put(key, fresh);
        return fresh;
    }

    private static long[] statDirect(File file) {
        long[] meta = new long[3];
        meta[0] = treatAsFolder(file) ? 1 : 0;
        // Read the date for folders too. Leaving it at 0 made every folder row
        // take the backend path and spawn a shell stat, which was far slower
        // than the local stat that already answers this.
        try {
            meta[2] = file.lastModified();
        } catch (Exception ignored) {
        }
        if (meta[0] == 0) {
            try {
                meta[1] = file.length();
            } catch (Exception ignored) {
            }
        }
        return meta;
    }

    private void showFileStatsAsync(File file, TextView fileDateView) {
        String tag = file.getAbsolutePath();
        Long cachedSize = sizeCache.get(tag);
        Long cachedMtime = mtimeCache.get(tag);
        if (cachedSize != null && cachedMtime != null) {
            fileDateView.setTag(null);
            if (cachedSize > 0 || cachedMtime > 0) {
                showFileStats(file, fileDateView, cachedSize, cachedMtime);
                maybeFetchPerms(file, fileDateView, cachedSize, cachedMtime);
            } else {
                fileDateView.setVisibility(View.INVISIBLE);
            }
            return;
        }
        fileDateView.setVisibility(View.INVISIBLE);
        fileDateView.setTag(tag);
        if (!claimBackendStatSlot(tag)) return;
        synchronized (STATS_LOCK) {
            // A shell stat per row per bind is what made /vendor crawl, so only
            // one lookup per path may be in flight and failures are cached too.
            if (!pendingStats.add(tag)) return;
        }
        backendStatService.execute(() -> {
            if (!tag.equals(fileDateView.getTag())) {
                releasePending(tag);
                return;
            }
            long size = -1;
            long mtime = 0;
            boolean usedSingleStat = false;
            try {
                if (PrivilegeManager.Root.isRootAvailable(context)) {
                    PrivilegeManager.Root.StatInfo st = PrivilegeManager.Root.statInfo(context, tag);
                    if (st != null && st.exists()) {
                        usedSingleStat = true;
                        size = st.isDirectory() ? 0L : Math.max(0L, st.length());
                        mtime = Math.max(0L, st.lastModified());
                        if (showPerms && !isUserStorage(tag) && permMemo.get(tag) == null) {
                            String resolved = st.mode() != null ? FilePermissions.formatOctal(st.mode()) : null;
                            permMemo.put(tag, resolved != null ? resolved : "");
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            if (!usedSingleStat) {
                try {
                    size = PrivilegeManager.Files.getSize(context, tag);
                } catch (Exception ignored) {}
                try {
                    mtime = PrivilegeManager.Files.getMtime(context, tag);
                } catch (Exception ignored) {}
                // Piggyback the permission lookup on the same backend round trip
                // instead of queueing a second shell stat for the row.
                if (showPerms && !isUserStorage(tag) && permMemo.get(tag) == null) {
                    String resolved = backendPermissions(tag);
                    permMemo.put(tag, resolved != null ? resolved : "");
                }
            }
            releasePending(tag);
            sizeCache.put(tag, size);
            mtimeCache.put(tag, mtime);
            if (!tag.equals(fileDateView.getTag())) return;
            // Memoize the negative result too. Empty files stat as 0/0, and
            // without this every rebind of an empty root-only row asked the
            // backend again, spending two shell spawns each time.
            long[] memo = new long[]{0, Math.max(0, size), Math.max(0, mtime)};
            metaMemo.put(tag, memo);
            if (size <= 0 && mtime <= 0) return;
            final long finalSize = memo[1];
            final long finalMtime = memo[2];
            AppExecutors.runOnUiIfAlive(context, () -> {
                if (tag.equals(fileDateView.getTag())) showFileStats(file, fileDateView, finalSize, finalMtime);
            });
        });
    }

    private static void releasePending(String tag) {
        synchronized (STATS_LOCK) {
            pendingStats.remove(tag);
        }
    }

    private static boolean treatAsFolder(File file) {
        try {
            if (file instanceof ShizukuFile || (file instanceof RootFile && ((RootFile) file).hasRootStat()))
                return file.isDirectory();
            if (file.isDirectory()) return file.exists();
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isGhostFile(File file) {
        try {
            if (file instanceof ShizukuFile || file instanceof RootFile) return false;
            return !file.exists();
        } catch (Exception e) {
            return false;
        }
    }

    private void showFolderDate(File file, TextView fileDateView, long[] meta) {
        long mtime = meta[2];
        // Permissions option: folders outside user storage show permissions
        // instead of the date (size still follows its own mode).
        if (showPerms) {
            String path;
            try {
                path = file.getAbsolutePath();
            } catch (Exception e) {
                path = null;
            }
            if (path != null && !isUserStorage(path)) {
                String perms = permOf(file, path);
                if (perms != null) {
                    fileDateView.setTag(null);
                    renderFolderDetail(file, fileDateView, perms);
                    return;
                }
                if (permMemo.get(path) == null) {
                    if (!canElevateStats()) {
                        permMemo.put(path, "");
                    } else {
                        // Unknown so far: one budgeted backend lookup owns the
                        // row and falls back to the date logic below on failure
                        // or for later rebinds.
                        fileDateView.setVisibility(View.INVISIBLE);
                        requestBackendPerms(file, path, fileDateView, 0, mtime);
                        return;
                    }
                }
            }
        }
        int sizeMode = uiPrefs().folderSizeMode();
        if (sizeMode == UiPrefsPort.FOLDER_SIZE_NONE) {
            // "Never": date-only row
            fileDateView.setTag(null);
            if (mtime > 0) {
                fileDateView.setVisibility(View.VISIBLE);
                applyDateTextSize(fileDateView);
                fileDateView.setText(uiPrefs().formatDate(datePattern, mtime));
                return;
            }
        } else if (mtime > 0) {
            fileDateView.setTag(null);
            showFolderSizeAndDate(file, fileDateView, uiPrefs().formatDate(datePattern, mtime));
            return;
        }

        String tag = file.getAbsolutePath();
        Long cached = mtimeCache.get(tag);
        if (cached != null && cached > 0) {
            fileDateView.setTag(null);
            if (sizeMode == UiPrefsPort.FOLDER_SIZE_NONE) {
                fileDateView.setVisibility(View.VISIBLE);
                applyDateTextSize(fileDateView);
                fileDateView.setText(uiPrefs().formatDate(datePattern, cached));
            } else {
                showFolderSizeAndDate(file, fileDateView, uiPrefs().formatDate(datePattern, cached));
            }
            return;
        }

        boolean canElevate = canElevateStats()
                && !(file instanceof RootFile rf && rf.hasRootStat())
                && !(file instanceof ShizukuFile sf && sf.hasStat());

        if (!canElevate) {
            fileDateView.setTag(null);
            fileDateView.setVisibility(View.INVISIBLE);
            return;
        }

        fileDateView.setVisibility(View.INVISIBLE);
        fileDateView.setTag(tag);
        if (!claimBackendStatSlot(tag)) return;
        synchronized (STATS_LOCK) {
            if (!pendingStats.add(tag)) return;
        }
        backendStatService.execute(() -> {
            if (!tag.equals(fileDateView.getTag())) {
                releasePending(tag);
                return;
            }
            long m = 0;
            try {
                m = PrivilegeManager.Files.getMtime(context, tag);
            } catch (Exception ignored) {}
            releasePending(tag);
            mtimeCache.put(tag, m);
            if (m <= 0 || !tag.equals(fileDateView.getTag())) return;
            long[] memo = metaMemo.get(tag);
            if (memo != null) memo[2] = m;
            final long finalM = m;
            AppExecutors.runOnUiIfAlive(context, () -> {
                if (tag.equals(fileDateView.getTag())) {
                    if (sizeMode == UiPrefsPort.FOLDER_SIZE_NONE) {
                        fileDateView.setVisibility(View.VISIBLE);
                        applyDateTextSize(fileDateView);
                        fileDateView.setText(uiPrefs().formatDate(datePattern, finalM));
                    } else {
                        showFolderSizeAndDate(file, fileDateView, uiPrefs().formatDate(datePattern, finalM));
                    }
                }
            });
        });
    }

    public static boolean isUserStorage(String path) {
        if (path == null) return false;
        return path.startsWith("/storage/")
                || path.startsWith("/sdcard")
                || path.startsWith("/mnt/media_rw/")
                || path.startsWith("/mnt/sdcard")
                || path.equals("/storage")
                || path.equals("/sdcard");
    }

    private boolean shouldMeasureFolder(File file, int mode) {
        if (file == null || mode == UiPrefsPort.FOLDER_SIZE_NONE || !treatAsFolder(file)) return false;
        String path;
        try {
            path = file.getAbsolutePath();
        } catch (Exception e) {
            return false;
        }
        if (FileTreeStats.virtualFilesystem(path)) return false;
        if (mode == UiPrefsPort.FOLDER_SIZE_USER && !isUserStorage(path)) return false;
        return true;
    }

    /**
     * Upfront batch prefetcher called when an adapter binds a folder listing.
     * Measures uncached visible subdirectories first via one persistent {@code mpio serve}
     * batch round-trip (or Shizuku {@code dirSizeTree} fallback when unrooted),
     * then remaining folders in chunked low-priority slices.
     */
    public void prefetchListingSizes(Object[] values) {
        if (cancelled || isInZip || values == null || values.length == 0) return;
        final int mode = uiPrefs().folderSizeMode();
        if (mode == UiPrefsPort.FOLDER_SIZE_NONE) return;
        final Object[] snapshot = values.clone();
        folderSizeService.execute(() -> {
            if (cancelled) return;
            List<File> candidates = new ArrayList<>();
            for (Object item : snapshot) {
                if (cancelled) return;
                if (item instanceof File f && shouldMeasureFolder(f, mode)) {
                    candidates.add(f);
                }
            }
            if (!candidates.isEmpty() && !cancelled) {
                runBatchPrefetch(candidates);
            }
        });
    }

    private void runBatchPrefetch(List<File> candidates) {
        if (cancelled) return;
        Map<String, Long> cachedHits = new HashMap<>();
        List<File> uncached = new ArrayList<>();
        for (File dir : candidates) {
            if (cancelled) return;
            Long cached = store().peek(dir);
            if (cached != null) {
                cachedHits.put(dir.getAbsolutePath(), cached);
            } else if (!store().isInCooldown(dir)) {
                uncached.add(dir);
            }
        }
        if (!cachedHits.isEmpty()) {
            postApplyFolderSizes(cachedHits);
        }
        if (uncached.isEmpty() || cancelled) return;

        int endFirst = Math.min(SIZE_BATCH_FIRST_CHUNK, uncached.size());
        measureDirectoryBatch(uncached.subList(0, endFirst));
        for (int i = endFirst; i < uncached.size(); i += SIZE_BATCH_NEXT_CHUNK) {
            if (cancelled) return;
            int end = Math.min(i + SIZE_BATCH_NEXT_CHUNK, uncached.size());
            measureDirectoryBatch(uncached.subList(i, end));
        }
    }

    private void enqueueScrollFolder(File file) {
        if (cancelled || file == null) return;
        String path = file.getAbsolutePath();
        synchronized (scrollBatchLock) {
            if (pendingScrollPaths.contains(path) || pendingScrollDirs.size() >= 64) return;
            pendingScrollPaths.add(path);
            pendingScrollDirs.add(file);
            if (scrollBatchFuture == null || scrollBatchFuture.isDone()) {
                scrollBatchFuture = folderSizeService.schedule(
                        this::drainScrollBatch, SIZE_SCROLL_COALESCE_MS, TimeUnit.MILLISECONDS);
            }
        }
    }

    private void drainScrollBatch() {
        List<File> batch;
        synchronized (scrollBatchLock) {
            scrollBatchFuture = null;
            if (pendingScrollDirs.isEmpty() || cancelled) {
                pendingScrollDirs.clear();
                pendingScrollPaths.clear();
                return;
            }
            batch = new ArrayList<>(pendingScrollDirs);
            pendingScrollDirs.clear();
            pendingScrollPaths.clear();
        }
        List<File> needed = new ArrayList<>(batch.size());
        Map<String, Long> hits = new HashMap<>();
        for (File dir : batch) {
            Long cached = store().peek(dir);
            if (cached != null) {
                hits.put(dir.getAbsolutePath(), cached);
            } else if (!store().isInCooldown(dir)) {
                needed.add(dir);
            }
        }
        if (!hits.isEmpty()) postApplyFolderSizes(hits);
        if (!needed.isEmpty() && !cancelled) measureDirectoryBatch(needed);
    }

    private void measureDirectoryBatch(List<File> dirs) {
        if (cancelled || dirs == null || dirs.isEmpty()) return;
        List<File> claimed = new ArrayList<>(dirs.size());
        List<String> claimedPaths = new ArrayList<>(dirs.size());
        for (File d : dirs) {
            String p = d.getAbsolutePath();
            if (store().tryClaimScan(p)) {
                claimed.add(d);
                claimedPaths.add(p);
            }
        }
        if (claimed.isEmpty()) return;
        try {
            boolean needsElevatedProbe = (PrivilegeManager.Root.isRootMode(context)
                        && PrivilegeManager.Root.isRootAvailableCached(context))
                    || PrivilegeManager.active(context) == PrivilegeManager.Backend.ROOT;
            // Unreadable/system dirs only justify a live su probe when the user
            // already selected Root mode in Settings; never prompt on first launch.
            if (!needsElevatedProbe && PrivilegeManager.Root.isRootMode(context)) {
                for (File d : claimed) {
                    String p = d.getAbsolutePath();
                    if (!isUserStorage(p) || PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(p) || !d.canRead()) {
                        needsElevatedProbe = true;
                        break;
                    }
                }
            }
            boolean rootAvail = false;
            if (needsElevatedProbe) {
                try {
                    rootAvail = PrivilegeManager.Root.isRootAvailable(context);
                } catch (Exception ignored) {
                }
            }
            boolean useNativeBatch = rootAvail;
            if (!useNativeBatch) {
                boolean anyNeedsShizuku = false;
                for (File d : claimed) {
                    String p = d.getAbsolutePath();
                    if (!isUserStorage(p) || PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(p) || !d.canRead()) {
                        anyNeedsShizuku = true;
                        break;
                    }
                }
                if (anyNeedsShizuku
                        && PrivilegeManager.Files.fileBackendCached(context) == PrivilegeManager.Backend.SHIZUKU
                        && PrivilegeManager.Native.isShizukuNativeReady(context)) {
                    useNativeBatch = true;
                }
            }
            Map<String, Long> batchResolved = Collections.emptyMap();
            if (useNativeBatch) {
                final Map<String, Long> uiBuffer = new HashMap<>();
                final long[] lastFlushMs = {System.currentTimeMillis()};
                PrivilegeManager.Native.BatchResult batch =
                        PrivilegeManager.Native.measureSizesBatch(context, claimedPaths, 500L, 2000L,
                                (path, bytes) -> {
                                    store().record(new File(path), bytes);
                                    if (!cancelled) {
                                        uiBuffer.put(path, bytes);
                                        long now = System.currentTimeMillis();
                                        if (now - lastFlushMs[0] >= 80L) {
                                            lastFlushMs[0] = now;
                                            Map<String, Long> flush = new HashMap<>(uiBuffer);
                                            uiBuffer.clear();
                                            postApplyFolderSizes(flush);
                                        }
                                    }
                                });
                if (!cancelled && !uiBuffer.isEmpty()) {
                    postApplyFolderSizes(new HashMap<>(uiBuffer));
                    uiBuffer.clear();
                }
                if (!batch.sizes().isEmpty()) {
                    store().scheduleSave();
                }
                for (String t : batch.timedOut()) {
                    store().recordCooldown(t, DirSizeStore.COOLDOWN_TIMEOUT_MS);
                }
                for (String f : batch.failed()) {
                    store().recordCooldown(f, DirSizeStore.COOLDOWN_ERROR_MS);
                }
                if (batch.sizes() != null) batchResolved = batch.sizes();
                if (batchResolved.keySet().containsAll(claimedPaths)) {
                    return;
                }
                // Partial batch (some timed out / failed / missing): fall
                // through to the fallback below for the unresolved paths
                // instead of dropping them.
            }

            // Unrooted/fallback path: try parent tree once via Shizuku per parent across chunks,
            // then local stack walk for normal app-readable folders.
            Map<String, Long> resolved = new HashMap<>();
            List<File> remaining = new ArrayList<>();
            for (File d : claimed) {
                if (cancelled) return;
                String p = d.getAbsolutePath();
                if (batchResolved.containsKey(p)) continue;
                boolean needsShell = !isUserStorage(p)
                        || PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(p)
                        || !d.canRead();
                if (!needsShell) {
                    long sz = calculateLocalFolderSize(d);
                    if (sz >= 0L) {
                        resolved.put(p, sz);
                        postApplyFolderSizes(java.util.Collections.singletonMap(p, sz));
                    } else {
                        store().recordCooldown(p, DirSizeStore.COOLDOWN_TIMEOUT_MS);
                    }
                    continue;
                }
                File parent = d.getParentFile();
                if (parent != null && queriedTreeParents.add(parent.getAbsolutePath())) {
                    Map<String, Long> tree = PrivilegeManager.Files.dirSizeTree(context, parent.getAbsolutePath());
                    if (tree != null && !tree.isEmpty()) {
                        resolved.putAll(tree);
                        postApplyFolderSizes(tree);
                    }
                }
                if (!resolved.containsKey(p)) {
                    Long treeCached = store().peek(d);
                    if (treeCached != null) {
                        resolved.put(p, treeCached);
                        postApplyFolderSizes(java.util.Collections.singletonMap(p, treeCached));
                    } else {
                        remaining.add(d);
                    }
                }
            }
            for (File d : remaining) {
                if (cancelled) return;
                String p = d.getAbsolutePath();
                long du = PrivilegeManager.Files.dirSize(context, p);
                if (du >= 0L) {
                    resolved.put(p, du);
                    postApplyFolderSizes(java.util.Collections.singletonMap(p, du));
                } else {
                    store().recordCooldown(p,
                            du == PrivilegeManager.Native.DIR_SIZE_TIMED_OUT
                                    ? DirSizeStore.COOLDOWN_TIMEOUT_MS
                                    : DirSizeStore.COOLDOWN_ERROR_MS);
                }
            }
            if (!resolved.isEmpty()) {
                store().recordBatch(resolved);
            }
        } finally {
            store().releaseScans(claimedPaths);
        }
    }

    private void postApplyFolderSizes(Map<String, Long> sizes) {
        if (cancelled || sizes == null || sizes.isEmpty()) return;
        AppExecutors.runOnUiIfAlive(context, () -> {
            if (cancelled) return;
            Iterator<Map.Entry<TextView, PendingFolderRow>> it = pendingFolderRows.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<TextView, PendingFolderRow> entry = it.next();
                TextView tv = entry.getKey();
                PendingFolderRow row = entry.getValue();
                if (tv == null || row == null || !row.path.equals(tv.getTag())) {
                    it.remove();
                    continue;
                }
                Long sz = sizes.get(row.path);
                if (sz != null && sz >= 0L) {
                    tv.setText(new StringBuilder(row.prefix)
                            .append(' ')
                            .append(FileSize.getHumanReadableFileSize(sz)));
                    it.remove();
                }
            }
        });
    }

    private void showFolderSizeAndDate(File file, TextView fileDateView, String dateStr) {
        fileDateView.setVisibility(View.VISIBLE);
        applyDateTextSize(fileDateView);
        if (file == null) {
            pendingFolderRows.remove(fileDateView);
            fileDateView.setText(dateStr);
            return;
        }
        int mode = uiPrefs().folderSizeMode();
        if (mode == UiPrefsPort.FOLDER_SIZE_NONE) {
            pendingFolderRows.remove(fileDateView);
            fileDateView.setText(dateStr);
            return;
        }
        String path = file.getAbsolutePath();
        if (mode == UiPrefsPort.FOLDER_SIZE_USER && !isUserStorage(path)) {
            pendingFolderRows.remove(fileDateView);
            fileDateView.setText(dateStr);
            return;
        }
        Long cached = store().peek(file);
        if (cached != null) {
            pendingFolderRows.remove(fileDateView);
            fileDateView.setTag(null);
            fileDateView.setText(new StringBuilder(dateStr).append(' ').append(FileSize.getHumanReadableFileSize(cached)));
            return;
        }
        fileDateView.setText(dateStr);
        if (!shouldMeasureFolder(file, mode) || store().isInCooldown(path)) {
            pendingFolderRows.remove(fileDateView);
            return;
        }
        fileDateView.setTag(path);
        pendingFolderRows.put(fileDateView, new PendingFolderRow(file, path, dateStr));
        if (store().isReady() && !store().isInFlight(path)) {
            enqueueScrollFolder(file);
        }
    }

    private static final int SIZE_WALK_MAX_ENTRIES = 20000;
    private static final long SIZE_WALK_MAX_TIME_MS = 4000;

    private static long calculateLocalFolderSize(File dir) {
        if (dir == null || !treatAsFolder(dir)) return 0;
        String path = dir.getAbsolutePath();
        if (FileTreeStats.virtualFilesystem(path)) return 0;
        if (!dir.canRead()) return -1;
        long deadline = System.currentTimeMillis() + SIZE_WALK_MAX_TIME_MS;
        ArrayDeque<File> stack = new ArrayDeque<>();
        stack.push(dir);
        long total = 0;
        int visited = 0;
        boolean rootChecked = false;
        while (!stack.isEmpty()) {
            if (++visited > SIZE_WALK_MAX_ENTRIES || System.currentTimeMillis() > deadline) return -1;
            File f = stack.pop();
            File[] children;
            try {
                children = f.listFiles();
            } catch (Exception e) {
                children = null;
            }
            if (!rootChecked) {
                rootChecked = true;
                if (children == null) return -1; // Unreadable root directory should never be treated as 0B
            }
            if (children == null) return -1;
            for (File c : children) {
                if (c == null) continue;
                if (FileUtils.isSymlink(c)) continue;
                if (c.isDirectory()) {
                    stack.push(c);
                } else {
                    total += c.length();
                }
            }
        }
        return total;
    }

    private static boolean isDataAppRoot(String path) {
        if (path == null || path.isEmpty()) return false;
        String p = io.github.abdurazaaqmohammed.domain.main.IconCacheKeyRules.defaultInstance.trimTrailingSlash(path);
        return p.equals("/data/app");
    }

    private static boolean isInsideDataApp(String path) {
        if (path == null || path.isEmpty()) return false;
        String p = io.github.abdurazaaqmohammed.domain.main.IconCacheKeyRules.defaultInstance.trimTrailingSlash(path);
        return p.startsWith("/data/app/");
    }

    private String resolvePackageName(File file, String listedDir) {
        String name = file.getName();
        if (name == null || name.isEmpty()) return null;
        if (isDataRoot(listedDir)) {
            return PackageGuards.isPackageNameValid(name) ? name : null;
        }
        if (isDataAppRoot(listedDir)) {
            // Android 8+: /data/app/~~.../com.pkg-... or legacy /data/app/com.pkg-...
            int dash = name.indexOf('-');
            String possiblePkg = dash > 0 ? name.substring(0, dash) : name;
            if (PackageGuards.isPackageNameValid(possiblePkg)) {
                return possiblePkg;
            }
            if (file.isDirectory()) {
                File[] children = null;
                try {
                    children = file.listFiles();
                } catch (Exception ignored) {}
                if (children != null && children.length > 0) {
                    for (File c : children) {
                        String cn = c.getName();
                        int cDash = cn.indexOf('-');
                        String cPkg = cDash > 0 ? cn.substring(0, cDash) : cn;
                        if (PackageGuards.isPackageNameValid(cPkg)) {
                            return cPkg;
                        }
                    }
                } else if (PrivilegeManager.Files.fileOpsOn(context)) {
                    // Try fast shell lookup if unreadable by normal user
                    try {
                        ShellSession.ShellResult r =
                                PrivilegeManager.Root.executeFs(context,
                                        "ls -1 -- " + ShellQuote.escapeShellArg(file.getAbsolutePath()) + " 2>/dev/null | head -n 5", 5);
                        if (r != null && r.isSuccess() && r.output() != null) {
                            for (String line : r.output().split("\\r?\\n")) {
                                String cn = line.trim();
                                int cDash = cn.indexOf('-');
                                String cPkg = cDash > 0 ? cn.substring(0, cDash) : cn;
                                if (PackageGuards.isPackageNameValid(cPkg)) {
                                    return cPkg;
                                }
                            }
                        }
                    } catch (Exception ignored) {}
                }
            }
        } else if (isInsideDataApp(listedDir)) {
            // Inside ~~...: folders like com.example.app-hash
            int dash = name.indexOf('-');
            String possiblePkg = dash > 0 ? name.substring(0, dash) : name;
            if (PackageGuards.isPackageNameValid(possiblePkg)) {
                return possiblePkg;
            }
        }
        return null;
    }

    public void requestRowBadge(File file, ImageView badgeView, String listedDir) {
        if (file == null || badgeView == null || isInZip) return;
        String name = file.getName();
        if (name == null || name.isEmpty()) return;
        String tag = file.getAbsolutePath();

        // 1. Check split APK candidates (.apks, .xapk, etc.) first
boolean splitCandidate = io.github.abdurazaaqmohammed.domain.main.IconCacheKeyRules.defaultInstance.isSplitArchiveName(name);
        if (splitCandidate) {
            String key = io.github.abdurazaaqmohammed.domain.main.IconCacheKeyRules.defaultInstance.splitBadgeCacheKey(tag);
            Drawable cached = badgeCache.get(key);
            if (cached != null) {
                badgeView.setImageDrawable(cached);
                badgeView.setVisibility(View.VISIBLE);
                return;
            }
        }

        // 2. Fast in-memory check for cached package
        String cachedPkg = pkgNameCache.get(tag);
        if (cachedPkg != null) {
            if (!cachedPkg.isEmpty()) {
                String key = io.github.abdurazaaqmohammed.domain.main.IconCacheKeyRules.defaultInstance.pkgBadgeCacheKey(cachedPkg);
                Drawable cached = badgeCache.get(key);
                if (cached != null) {
                    badgeView.setImageDrawable(cached);
                    badgeView.setVisibility(View.VISIBLE);
                    return;
                }
            } else if (!splitCandidate) {
                return;
            }
        }

        boolean maybeApp = isDataRoot(listedDir) || isDataAppRoot(listedDir) || isInsideDataApp(listedDir);
        if (!maybeApp && !splitCandidate) return;

        badgeView.setTag(tag);
        AppExecutors.mainHandler().postDelayed(() -> {
            if (!tag.equals(badgeView.getTag())) return;
            iconLoaderService.execute(() -> {
                if (!tag.equals(badgeView.getTag())) return;
                try {
                    String targetPkg = pkgNameCache.get(tag);
                    if (targetPkg == null) {
                        targetPkg = resolvePackageName(file, listedDir);
                        pkgNameCache.put(tag, targetPkg != null ? targetPkg : "");
                    }
                    if (targetPkg == null || targetPkg.isEmpty()) {
                        if (splitCandidate && file.isFile()) {
                            String key = io.github.abdurazaaqmohammed.domain.main.IconCacheKeyRules.defaultInstance.splitBadgeCacheKey(tag);
                            Drawable icon = badgeCache.get(key);
                            if (icon == null) {
                                Drawable raw = ApkIconHelper.getApkIcon(context, tag);
                                if (raw != null) {
                                    icon = circleDrawable(context.getResources(), raw);
                                    if (icon != null) badgeCache.put(key, icon);
                                }
                            }
                            if (icon != null) {
                                final Drawable finalIcon = icon;
                                AppExecutors.runOnUiIfAlive(context, () -> {
                                    if (tag.equals(badgeView.getTag())) {
                                        badgeView.setImageDrawable(finalIcon);
                                        badgeView.setVisibility(View.VISIBLE);
                                    }
                                });
                            }
                        }
                        return;
                    }

                    String key = "pkg:" + targetPkg;
                    Drawable icon = badgeCache.get(key);
                    if (icon == null) {
                        Drawable appIcon = loadInstalledAppIcon(targetPkg);
                        if (appIcon != null) {
                            icon = circleDrawable(context.getResources(), appIcon);
                            if (icon != null) badgeCache.put(key, icon);
                        }
                    }
                    if (icon != null) {
                        final Drawable finalIcon = icon;
                        AppExecutors.runOnUiIfAlive(context, () -> {
                            if (tag.equals(badgeView.getTag())) {
                                badgeView.setImageDrawable(finalIcon);
                                badgeView.setVisibility(View.VISIBLE);
                            }
                        });
                    }
                } catch (Exception ignored) {}
            });
        }, 50);
    }

    private Drawable loadInstalledAppIcon(String pkg) {
        try {
            return context.getPackageManager().getApplicationIcon(pkg);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static boolean isDataRoot(String path) {
        if (path == null || path.isEmpty()) return false;
        String p = io.github.abdurazaaqmohammed.domain.main.IconCacheKeyRules.defaultInstance.trimTrailingSlash(path);
        if (p.endsWith("/Android/data") || p.endsWith("/Android/obb") || p.endsWith("/Android/media")) return true;
        if (p.equals("/data/data")) return true;
        String leaf = p.substring(p.lastIndexOf('/') + 1);
        String parent = p.substring(0, p.lastIndexOf('/'));
        if (!leaf.matches("[0-9]+")) return false;
        return parent.equals("/data/user") || parent.equals("/data/user_de");
    }

    private static Drawable circleDrawable(Resources res, Drawable d) {
        Bitmap bm = toBitmap(d);
        if (bm == null) return null;
        int w = bm.getWidth();
        int h = bm.getHeight();
        if (w <= 0 || h <= 0) return null;
        int size = Math.min(w, h);
        Bitmap square;
        try {
            square = Bitmap.createBitmap(bm, (w - size) / 2, (h - size) / 2, size, size);
        } catch (Exception e) {
            return null;
        }
        try {
            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            c.drawCircle(size / 2f, size / 2f, size / 2f, paint);
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
            c.drawBitmap(square, 0, 0, paint);
            return new BitmapDrawable(res, out);
        } catch (Exception e) {
            return null;
        }
    }

    private static Bitmap toBitmap(Drawable d) {
        if (d == null) return null;
        try {
            if (d instanceof BitmapDrawable) {
                Bitmap b = ((BitmapDrawable) d).getBitmap();
                if (b != null) return b;
            }
            int w = d.getIntrinsicWidth();
            int h = d.getIntrinsicHeight();
            if (w <= 0) w = 192;
            if (h <= 0) h = 192;
            Bitmap bm = Bitmap.createBitmap(Math.min(w, 512), Math.min(h, 512), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bm);
            d.setBounds(0, 0, c.getWidth(), c.getHeight());
            d.draw(c);
            return bm;
        } catch (Exception e) {
            return null;
        }
    }

    private void setupZipEntryNonFolderIconView(ZipEntryInfo zipEntry, ImageView fileIconView) {
        String path = zipEntry != null ? zipEntry.getFullPath() : null;
        if (path == null) {
            setupNonFolderIconView("", fileIconView);
            return;
        }
        Drawable memo = iconMemo.get(path);
        if (memo != null) {
            fileIconView.setImageDrawable(memo);
            return;
        }
        String ext = FilenameUtils.getExtension(path);
        if (ext != null) ext = "." + ext.toLowerCase(Locale.ROOT);
        else ext = "";

        if (FileUtils.isElf(path)) {
            iconMemo.put(path, cachedElfIcon);
            fileIconView.setImageDrawable(cachedElfIcon);
            return;
        }
        setupNonFolderIconView(path, fileIconView);
    }

    private void setupNonFolderIconView(String path, ImageView fileIconView) {
        if (!isInZip) {
            Drawable cached = iconCache.get(path);
            if (cached != null) {
                fileIconView.setImageDrawable(cloneForView(cached));
                return;
            }
        }
        fileIconView.setImageDrawable(resolveNonFolderIcon(path, fileIconView));
    }

    /**
     * Resolves the icon for a path. The result is memoized per listing: only
     * APKs and images ever produced a cache hit before, so every ordinary file
     * re-ran the extension classification on every bind.
     */
    private Drawable resolveNonFolderIcon(String path, ImageView fileIconView) {
        return resolveNonFolderIcon(path, fileIconView, !isInZip);
    }

    private Drawable resolveNonFolderIcon(String path, ImageView fileIconView, boolean loadContent) {
        Drawable memo = iconMemo.get(path);
        if (memo != null) return memo;
        String ext = FilenameUtils.getExtension(path);
        if (ext != null) ext = "." + ext.toLowerCase(Locale.ROOT);
        else ext = "";

        Drawable resolved;
        if (ApkIconHelper.isApkLikeExt(ext)) {
            if (isSplitApkExt(ext)) {
                resolved = cachedArchiveIcon;
            } else {
                resolved = cachedApkIcon;
                // Pack art for the APK type owns the row: no real APK icon load.
                if (loadContent && !packArtKeys.contains(FileIconSpec.APK.iconKey())) {
                    loadApkIconAsync(path, fileIconView);
                }
            }
        } else if (FileUtils.matchExt(ext, FileUtils.IMAGE_EXTS)) {
            resolved = cachedImageIcon;
            if (loadContent && !packArtKeys.contains(FileIconSpec.IMAGE.iconKey())) {
                loadThumbnailAsync(path, fileIconView, false);
            }
        } else if (FileUtils.matchExt(ext, FileUtils.VIDEO_EXTS)) {
            resolved = cachedVideoIcon;
            if (loadContent && !packArtKeys.contains(FileIconSpec.VIDEO.iconKey())) {
                loadThumbnailAsync(path, fileIconView, true);
            }
        } else if (FileUtils.matchExt(ext, FileUtils.AUDIO_EXTS)) {
            resolved = cachedMusicIcon;
        } else if (".riv".equals(ext)) {
            resolved = cachedRiveIcon;
            if (loadContent) loadRiveThumbnailAsync(path, fileIconView);
        } else if (FileUtils.matchExt(ext, FileUtils.ARCHIVE_EXTS)) {
            resolved = cachedArchiveIcon;
        } else if (".pdf".equals(ext)) {
            resolved = cachedPdfIcon;
        } else if (".dex".equals(ext)) {
            resolved = cachedDexIcon;
        } else if (".arsc".equals(ext)) {
            resolved = cachedArscIcon;
        } else {
            FileIconSpec codeSpec = FileIconSpec.codeSpecForExt(ext);
            Drawable codeDrawable = codeSpec != null ? cachedCodeIcons.get(codeSpec) : null;
            if (codeDrawable != null) {
                resolved = codeDrawable;
            } else if (FileIconSpec.isDatabaseExt(ext)) {
                resolved = cachedDbIcon;
            } else if (FileIconSpec.isFontExt(ext)) {
                resolved = cachedFontIcon;
            } else if (FileIconSpec.isBinaryExt(ext)) {
                resolved = cachedBinaryIcon;
            } else if (FileIconSpec.isProtoExt(ext)) {
                resolved = cachedProtoIcon;
            } else if (FileIconSpec.isWordExt(ext)) {
                resolved = cachedDocIcon;
            } else if (FileIconSpec.isSheetExt(ext)) {
                resolved = cachedSheetIcon;
            } else if (FileIconSpec.isSlideExt(ext)) {
                resolved = cachedSlideIcon;
            } else if (FileIconSpec.isScriptExt(ext)) {
                resolved = cachedScriptIcon;
            } else if (FileIconSpec.isBackupExt(ext)) {
                resolved = cachedBackupIcon;
            } else if (FileIconSpec.isCertExt(ext)) {
                resolved = cachedCertIcon;
            } else if (FileUtils.matchExt(ext, FileUtils.TEXT_EXTS)) {
                resolved = cachedTextIcon;
            } else if (".img".equals(ext) || ".iso".equals(ext) || ".vdi".equals(ext) || ".vhd".equals(ext)
                    || ".vhdx".equals(ext) || ".vmdk".equals(ext) || ".qcow2".equals(ext) || ".ext4".equals(ext)
                    || ".wad".equals(ext) || ".payload".equals(ext) || "payload.bin".equalsIgnoreCase(FilenameUtils.getName(path))) {
                resolved = cachedImgIcon;
            } else if (FileUtils.isElf(path)) {
                resolved = cachedElfIcon;
            } else if (!isInZip) {
                resolved = cachedFileIcon;
                loadMagicOrElfIconAsync(path, fileIconView);
            } else {
                resolved = cachedFileIcon;
            }
        }
        if (UiPrefsPort.ICON_STYLE_MODERN.equals(cachedIconStyle) && ext.length() > 1) {
            resolved = modernDrawableForResolved(resolved, ext);
        }
        iconMemo.put(path, resolved);
        return resolved;
    }

    private Drawable modernDrawableForResolved(Drawable resolved, String ext) {
        FileIconSpec spec = null;
        if (resolved == cachedFileIcon) spec = FileIconSpec.FILE;
        else if (resolved == cachedTextIcon) spec = FileIconSpec.TEXT;
        else if (resolved == cachedArchiveIcon) spec = FileIconSpec.ARCHIVE;
        else if (resolved == cachedScriptIcon) spec = FileIconSpec.SCRIPT;
        else if (resolved == cachedDbIcon) spec = FileIconSpec.DATABASE;
        else if (resolved == cachedBinaryIcon) spec = FileIconSpec.BINARY;
        else if (resolved == cachedDocIcon) spec = FileIconSpec.DOCUMENT;
        else if (resolved == cachedSheetIcon) spec = FileIconSpec.SHEET;
        else if (resolved == cachedSlideIcon) spec = FileIconSpec.SLIDE;
        else if (resolved == cachedFontIcon) spec = FileIconSpec.FONT;
        else if (resolved == cachedBackupIcon) spec = FileIconSpec.BACKUP;
        else if (resolved == cachedCertIcon) spec = FileIconSpec.CERTIFICATE;
        else if (resolved == cachedImgIcon) spec = FileIconSpec.DISK;
        else if (resolved == cachedMusicIcon) spec = FileIconSpec.AUDIO;
        else if (resolved == cachedImageIcon) spec = FileIconSpec.IMAGE;
        else if (resolved == cachedVideoIcon) spec = FileIconSpec.VIDEO;
        else if (resolved == cachedApkIcon) spec = FileIconSpec.APK;
        else if (resolved == cachedRiveIcon) spec = FileIconSpec.RIVE;
        else if (resolved == cachedPdfIcon) spec = FileIconSpec.PDF;
        else if (resolved == cachedDexIcon) spec = FileIconSpec.DEX;
        else if (resolved == cachedArscIcon) spec = FileIconSpec.ARSC;
        else if (resolved == cachedElfIcon) spec = FileIconSpec.ELF;
        else if (resolved == cachedProtoIcon) spec = FileIconSpec.PROTO;
        else if (resolved == cachedStickerIcon) spec = FileIconSpec.STICKER;
        else {
            for (Map.Entry<FileIconSpec, Drawable> e : cachedCodeIcons.entrySet()) {
                if (e.getValue() == resolved) {
                    spec = e.getKey();
                    break;
                }
            }
        }
        return spec != null ? spec.drawable(context, ext) : resolved;
    }

    private void loadMagicOrElfIconAsync(String path, ImageView fileIconView) {
        fileIconView.setTag(path);
        int themeAtStart = iconThemeVersion;
        iconLoaderService.execute(() -> {
            if (!path.equals(fileIconView.getTag())) return;
            try {
                Drawable magicIcon = probeMagicBytes(path);
                // Probed result is theme art; a mid-load theme change must not
                // re-poison the invalidated cache or the row.
                if (magicIcon == null || iconThemeVersion != themeAtStart) return;
                iconMemo.put(path, magicIcon);
                iconCache.put(path, magicIcon);
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (iconThemeVersion != themeAtStart) return;
                    if (path.equals(fileIconView.getTag())) fileIconView.setImageDrawable(magicIcon);
                });
            } catch (Exception ignored) {}
        });
    }

    private Drawable probeMagicBytes(String path) {
        try {
            String resolved = resolveAccessiblePath(path);
            File f = new File(resolved);
            if (!f.canRead()) return null;
            byte[] header = new byte[16];
            try (FileInputStream fis = new FileInputStream(f)) {
                int read = fis.read(header);
                if (read < 4) return null;
            }

            // 1. ELF (Executable and Linkable Format)
            if (header[0] == 0x7F && header[1] == 'E' && header[2] == 'L' && header[3] == 'F') {
                return cachedElfIcon;
            }

            // 2. SQLite 3 Database: "SQLite format 3\000"
            if (header[0] == 'S' && header[1] == 'Q' && header[2] == 'L' && header[3] == 'i') {
                return cachedDbIcon;
            }

            // 3. DEX (Dalvik Executable): "dex\n"
            if (header[0] == 'd' && header[1] == 'e' && header[2] == 'x' && header[3] == 0x0A) {
                return cachedDexIcon;
            }

            // 4. ZIP / APK / JAR: "PK\003\004"
            if (header[0] == 0x50 && header[1] == 0x4B && header[2] == 0x03 && header[3] == 0x04) {
                return cachedArchiveIcon;
            }

            // 5. PDF: "%PDF"
            if (header[0] == '%' && header[1] == 'P' && header[2] == 'D' && header[3] == 'F') {
                return cachedPdfIcon;
            }

            // 6. PNG Image: 0x89 'P' 'N' 'G'
            if ((header[0] & 0xFF) == 0x89 && header[1] == 'P' && header[2] == 'N' && header[3] == 'G') {
                return cachedImageIcon;
            }

            // 7. JPEG Image: 0xFF 0xD8 0xFF
            if ((header[0] & 0xFF) == 0xFF && (header[1] & 0xFF) == 0xD8 && (header[2] & 0xFF) == 0xFF) {
                return cachedImageIcon;
            }

            // 8. GIF Image: "GIF8"
            if (header[0] == 'G' && header[1] == 'I' && header[2] == 'F' && header[3] == '8') {
                return cachedImageIcon;
            }

            // 9. WebP: "RIFF....WEBP"
            if (header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F') {
                return cachedImageIcon;
            }

            // 10. Shell script: "#!"
            if (header[0] == '#' && header[1] == '!') {
                return cachedScriptIcon;
            }

            // 11. TTF / OTF Font: 0x00 0x01 0x00 0x00 or "OTTO"
            if ((header[0] == 0x00 && header[1] == 0x01 && header[2] == 0x00 && header[3] == 0x00)
                    || (header[0] == 'O' && header[1] == 'T' && header[2] == 'T' && header[3] == 'O')) {
                return cachedFontIcon;
            }

            // 12. GZIP Archive: 0x1F 0x8B
            if ((header[0] & 0xFF) == 0x1F && (header[1] & 0xFF) == 0x8B) {
                return cachedArchiveIcon;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static boolean isSplitApkExt(String extWithDot) {
        return ".apks".equals(extWithDot) || ".xapk".equals(extWithDot)
                || ".apkm".equals(extWithDot) || ".aspk".equals(extWithDot);
    }

    private Drawable cloneForView(Drawable drawable) {
        if (drawable == null) return null;
        Drawable.ConstantState state = drawable.getConstantState();
        return state != null ? state.newDrawable(context.getResources()) : drawable;
    }

    private void loadApkIconAsync(String path, ImageView fileIconView) {
        fileIconView.setTag(path);
        int themeAtStart = iconThemeVersion;
        iconLoaderService.execute(() -> {
            if (!path.equals(fileIconView.getTag())) return;
            try {
                Drawable icon = iconCache.get(path);
                if (icon == null) {
                    icon = ApkIconHelper.getApkIcon(context, path);
                    if (icon != null && iconThemeVersion == themeAtStart) {
                        iconCache.put(path, icon);
                    }
                }
                if (icon != null && iconThemeVersion == themeAtStart) {
                    final Drawable finalIcon = icon;
                    AppExecutors.runOnUiIfAlive(context, () -> {
                        if (iconThemeVersion != themeAtStart) return;
                        if (path.equals(fileIconView.getTag())) {
                            fileIconView.setImageDrawable(cloneForView(finalIcon));
                        }
                    });
                }
            } catch (Exception ignored) {}
        });
    }

    private void loadThumbnailAsync(String path, ImageView fileIconView, boolean isVideo) {
        fileIconView.setTag(path);
        int themeAtStart = iconThemeVersion;
        iconLoaderService.execute(() -> {
            if (!path.equals(fileIconView.getTag())) return;
            Bitmap bitmap = isVideo ? loadVideoThumbnail(path) : loadImageThumbnail(path);
            if (bitmap != null) {
                if (!path.equals(fileIconView.getTag())) return;
                applyLoadedThumbnail(path, fileIconView,
                        new BitmapDrawable(context.getResources(), bitmap), themeAtStart);
            } else if (!isVideo && iconThemeVersion == themeAtStart) {
                // If an image (like a WhatsApp animated sticker .webp) failed decode,
                // check if it is actually a zip/lottie container or special package
                try {
                    String resolved = resolveAccessiblePath(path);
                    File f = new File(resolved);
                    if (StickerUtil.isLottieSticker(f)) {
                        Bitmap stickerBm = StickerUtil.renderThumbnailBitmap(f, 160);
                        applyLoadedThumbnail(path, fileIconView, stickerBm != null
                                ? new BitmapDrawable(context.getResources(), stickerBm)
                                : cachedStickerIcon, themeAtStart);
                    } else if (isZipFileFormat(path)) {
                        applyLoadedThumbnail(path, fileIconView, cachedArchiveIcon, themeAtStart);
                    }
                } catch (Throwable ignored) {}
            }
        });
    }

    /** Caches and applies a loaded row icon unless the theme moved on mid-load. */
    private void applyLoadedThumbnail(String path, ImageView fileIconView, Drawable icon, int themeAtStart) {
        if (icon == null || iconThemeVersion != themeAtStart) return;
        iconCache.put(path, icon);
        AppExecutors.runOnUiIfAlive(context, () -> {
            if (iconThemeVersion != themeAtStart) return;
            if (path.equals(fileIconView.getTag())) fileIconView.setImageDrawable(cloneForView(icon));
        });
    }

    /**
     * Rive rows keep the branded type icon until a real frame exists. The
     * viewer drops a frame into {@link RiveThumbnailCache} after a successful
     * load; a row without one asks the off-screen renderer for a small frame,
     * which stays queued behind scrolling work and is skipped on failure.
     */
    private void loadRiveThumbnailAsync(String path, ImageView fileIconView) {
        if (isInZip || path == null) return;
        fileIconView.setTag(path);
        int themeAtStart = iconThemeVersion;
        File file = new File(resolveAccessiblePath(path));
        iconLoaderService.execute(() -> {
            if (!path.equals(fileIconView.getTag()) || iconThemeVersion != themeAtStart) return;
            Bitmap cached = RiveThumbnailCache.load(context, file, THUMB_RENDER_PX);
            if (cached != null) {
                applyLoadedThumbnail(path, fileIconView,
                        new BitmapDrawable(context.getResources(), cached), themeAtStart);
                return;
            }
            if (RiveThumbnailCache.hasFailure(context, file)) return;
            // Thumbnails never prompt or download the Rive runtime: until the
            // viewer has downloaded it (after consent) the branded icon stays.
            if (!RiveRuntimeLibs.isLoaded() && !RiveRuntimeLibs.isInstalled(context)) return;
            AppExecutors.runOnUiIfAlive(context, () -> {
                if (!path.equals(fileIconView.getTag()) || iconThemeVersion != themeAtStart) return;
                RiveThumbnailRenderer.request(context, file, THUMB_RENDER_PX, bitmap -> {
                    if (bitmap == null) return;
                    if (iconThemeVersion != themeAtStart) {
                        bitmap.recycle();
                        return;
                    }
                    RiveThumbnailCache.storeAsync(context, file, bitmap);
                    Drawable drawable = new BitmapDrawable(context.getResources(), bitmap);
                    iconCache.put(path, drawable);
                    if (path.equals(fileIconView.getTag())) {
                        fileIconView.setImageDrawable(cloneForView(drawable));
                    }
                });
            });
        });
    }

    private static boolean isZipFileFormat(String path) {
        if (path == null) return false;
        try {
            String resolved = resolveAccessiblePath(path);
            File f = new File(resolved);
            if (f.canRead()) {
                try (FileInputStream fis = new FileInputStream(f)) {
                    byte[] header = new byte[4];
                    if (fis.read(header) == 4) {
                        return header[0] == 0x50 && header[1] == 0x4B && header[2] == 0x03 && header[3] == 0x04;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static void ensureCachedIcons(Context context, int theme) {
        Resources res = context.getResources();
        float density = res.getDisplayMetrics().density;
        int bucket = (int) (density * 4);
        int epoch = ThemeRegistry.currentEpoch();
        boolean dark = ThemeRegistry.isDarkTheme(context);
        String iconStyle = uiPrefs().fileIconStyle();
        if (cachedIconTheme == theme && cachedIconEpoch == epoch
                && cachedIconDark == dark && Objects.equals(cachedIconStyle, iconStyle)
                && cachedIconBucket == bucket) return;
        cachedIconTheme = theme;
        cachedIconEpoch = epoch;
        cachedIconDark = dark;
        cachedIconStyle = iconStyle;
        cachedIconBucket = bucket;
        // iconCache (magic probe, sticker/zip tiles) and zipThumbCache (image
        // fallback tile) can hold theme art; drop it so a theme switch never
        // serves old epoch/dark artwork. Content thumbnails re-derive on demand.
        iconCache.clear();
        zipThumbCache.clear();
        cachedUpFolderIcon = FileIconSpec.parentDrawable(context);
        cachedFolderIcon = FileIconSpec.FOLDER.drawable(context);
        cachedApkIcon = FileIconSpec.APK.drawable(context);
        cachedImageIcon = FileIconSpec.IMAGE.drawable(context);
        cachedVideoIcon = FileIconSpec.VIDEO.drawable(context);
        cachedRiveIcon = FileIconSpec.RIVE.drawable(context);
        cachedMusicIcon = FileIconSpec.AUDIO.drawable(context);
        cachedArscIcon = FileIconSpec.ARSC.drawable(context);
        cachedDexIcon = FileIconSpec.DEX.drawable(context);
        cachedArchiveIcon = FileIconSpec.ARCHIVE.drawable(context);
        cachedStickerIcon = FileIconSpec.STICKER.drawable(context);
        cachedPdfIcon = FileIconSpec.PDF.drawable(context);
        cachedTextIcon = FileIconSpec.TEXT.drawable(context);
        for (FileIconSpec codeSpec : new FileIconSpec[]{
                FileIconSpec.JAVA, FileIconSpec.KOTLIN, FileIconSpec.XML,
                FileIconSpec.JSON, FileIconSpec.PYTHON, FileIconSpec.SMALI, FileIconSpec.JS}) {
            cachedCodeIcons.put(codeSpec, codeSpec.drawable(context));
        }
        cachedElfIcon = FileIconSpec.ELF.drawable(context);
        cachedImgIcon = FileIconSpec.DISK.drawable(context);
        cachedDbIcon = FileIconSpec.DATABASE.drawable(context);
        cachedFontIcon = FileIconSpec.FONT.drawable(context);
        cachedBinaryIcon = FileIconSpec.BINARY.drawable(context);
        cachedProtoIcon = FileIconSpec.PROTO.drawable(context);
        cachedDocIcon = FileIconSpec.DOCUMENT.drawable(context);
        cachedSheetIcon = FileIconSpec.SHEET.drawable(context);
        cachedSlideIcon = FileIconSpec.SLIDE.drawable(context);
        cachedScriptIcon = FileIconSpec.SCRIPT.drawable(context);
        cachedBackupIcon = FileIconSpec.BACKUP.drawable(context);
        cachedCertIcon = FileIconSpec.CERTIFICATE.drawable(context);
        cachedFileIcon = FileIconSpec.forPath("", false, theme).drawable(context);
        // Content-loaded kinds the pack explicitly configures: their pack art
        // wins and resolveNonFolderIcon skips the content load. Pack changes
        // bump the theme epoch, so this stays current.
        Set<String> art = new HashSet<>(3);
        for (FileIconSpec spec : new FileIconSpec[]{FileIconSpec.APK, FileIconSpec.IMAGE, FileIconSpec.VIDEO}) {
            if (FileIconSpec.packIconFile(context, spec.iconKey()) != null) art.add(spec.iconKey());
        }
        packArtKeys = Collections.unmodifiableSet(art);
        // Last, so async tasks only see the new version once the rebuilt icon
        // set is fully in place.
        iconThemeVersion++;
    }

    private static String resolveAccessiblePath(String path) {
        if (path == null) return null;
        if (path.startsWith("/data/media/0/")) {
            return "/storage/emulated/0/" + path.substring("/data/media/0/".length());
        } else if (path.startsWith("/data/media/")) {
            return "/storage/emulated/" + path.substring("/data/media/".length());
        }
        return path;
    }

    public static Bitmap loadImageThumbnail(String path) {
        if (SafFs.isSafPath(path)) {
            if (SvgRenderer.isSvgName(path)) {
                return SvgRenderer.decodeThumbnail(path, 160);
            }
            // Provider documents have no readable path: decode through the
            // ContentResolver stream (bounds pass, then the scaled pass).
            try (InputStream in = FileUtils.getInputStream(new File(path))) {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inJustDecodeBounds = true;
                BitmapFactory.decodeStream(in, null, options);
                int width = options.outWidth;
                int height = options.outHeight;
                int scale = 1;
                while (Math.max(width, height) / 2 >= 256) {
                    width /= 2;
                    height /= 2;
                    scale *= 2;
                }
                try (InputStream in2 = FileUtils.getInputStream(new File(path))) {
                    options.inSampleSize = scale;
                    options.inJustDecodeBounds = false;
                    return BitmapFactory.decodeStream(in2, null, options);
                }
            } catch (Throwable t) {
                return null;
            }
        }
        String resolvedPath = resolveAccessiblePath(path);
        Bitmap bitmap = decodeBitmapFromFile(resolvedPath);
        if (bitmap == null && !resolvedPath.equals(path)) {
            bitmap = decodeBitmapFromFile(path);
        }
        if (bitmap == null) {
            bitmap = loadImageThumbnailElevated(path);
        }
        return bitmap;
    }

    private static Bitmap loadImageThumbnailElevated(String path) {
        try {
            Context app = App.getInstance();
            if (app == null) return null;
            PrivilegeManager.Backend backend = PrivilegeManager.active(app);
            if (backend == PrivilegeManager.Backend.NONE) return null;
            if (!PrivilegeManager.Files.needsElevated(app, path)) return null;
            if (backend == PrivilegeManager.Backend.ROOT) {
                return decodeBitmapViaRootStream(path);
            }
            if (backend == PrivilegeManager.Backend.SHIZUKU) {
                return decodeBitmapViaShizukuStream(path);
            }
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Bitmap decodeBitmapFromFile(String filePath) {
        try {
            File f = new File(filePath);
            if (!f.canRead()) return null;
            if (SvgRenderer.isSvgName(filePath)) {
                return SvgRenderer.decodeThumbnail(filePath, 160);
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(filePath, options);

            int width = options.outWidth;
            int height = options.outHeight;
            if (width <= 0 || height <= 0) return null;

            int scale = 1;
            while (Math.max(width, height) / 2 >= 256) {
                width /= 2;
                height /= 2;
                scale *= 2;
            }

            options.inSampleSize = scale;
            options.inJustDecodeBounds = false;
            return BitmapFactory.decodeFile(filePath, options);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Bitmap decodeBitmapViaRootStream(String path) {
        try {
            Context app = App.getInstance();
            if (app == null || !PrivilegeManager.Root.isRootMode(app)
                    || !PrivilegeManager.Root.isRootAvailable(app)) return null;
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            PrivilegeManager.Root.streamFromRoot(app, path, baos, 2 * 1024 * 1024); // Up to 2MB for thumbnail
            byte[] data = baos.toByteArray();
            if (data == null || data.length == 0) return null;
            return decodeBitmapFromBytes(path, data);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Mirrors {@link #decodeBitmapViaRootStream} for the Shizuku backend, so
     * images under Android/data (or other unreadable paths) still get
     * thumbnails on non-rooted devices.
     */
    private static Bitmap decodeBitmapViaShizukuStream(String path) {
        try {
            if (!PrivilegeManager.Shizuku.ready()) return null;
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            PrivilegeManager.Shizuku.streamFrom(App.getInstance(), path, baos, 2 * 1024 * 1024); // Up to 2MB for thumbnail
            byte[] data = baos.toByteArray();
            if (data == null || data.length == 0) return null;
            return decodeBitmapFromBytes(path, data);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Bitmap decodeBitmapFromBytes(String path, byte[] data) {
        if (SvgRenderer.isSvgName(path)) {
            return SvgRenderer.decodeBytes(data, 160);
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, options);

        int width = options.outWidth;
        int height = options.outHeight;
        if (width <= 0 || height <= 0) return null;

        int scale = 1;
        while (Math.max(width, height) / 2 >= 256) {
            width /= 2;
            height /= 2;
            scale *= 2;
        }

        options.inSampleSize = scale;
        options.inJustDecodeBounds = false;
        return BitmapFactory.decodeByteArray(data, 0, data.length, options);
    }

    /** Videos larger than this stay on the default icon; staging a 2GB file for a thumbnail costs more than it returns. */
    private static final long VIDEO_THUMBNAIL_STAGE_LIMIT = 64L * 1024 * 1024;

    /**
     * MP4 metadata usually sits at the file tail, so streaming the head yields no
     * frame. Stage the whole file through the privileged backend instead, capped
     * at {@link #VIDEO_THUMBNAIL_STAGE_LIMIT} so a huge video never gets copied
     * just to draw a 160dp icon.
     */
    private static Bitmap loadVideoThumbnailElevated(String path) {
        File staged = null;
        try {
            Context app = App.getInstance();
            if (app == null || PrivilegeManager.active(app) == PrivilegeManager.Backend.NONE) {
                return null;
            }
            if (!PrivilegeManager.Files.needsElevated(app, path)) {
                return null;
            }
            long size = PrivilegeManager.Files.getSize(app, path);
            if (size <= 0 || size > VIDEO_THUMBNAIL_STAGE_LIMIT) return null;
            staged = PrivilegeManager.Staging.stageForRead(app, path);
            if (staged == null || !staged.isFile()) return null;
            return ThumbnailUtils.createVideoThumbnail(staged.getAbsolutePath(), MediaStore.Video.Thumbnails.MINI_KIND);
        } catch (Throwable t) {
            return null;
        } finally {
            if (staged != null) {
                //noinspection ResultOfMethodCallIgnored
                staged.delete();
            }
        }
    }

    public static Bitmap loadVideoThumbnail(String path) {
        String resolvedPath = resolveAccessiblePath(path);
        try {
            Bitmap b = ThumbnailUtils.createVideoThumbnail(resolvedPath, MediaStore.Video.Thumbnails.MINI_KIND);
            if (b != null) return b;
        } catch (Throwable ignored) {}
        if (!resolvedPath.equals(path)) {
            try {
                Bitmap b = ThumbnailUtils.createVideoThumbnail(path, MediaStore.Video.Thumbnails.MINI_KIND);
                if (b != null) return b;
            } catch (Throwable ignored) {}
        }
        return loadVideoThumbnailElevated(path);
    }

    private static UiPrefsPort uiPrefs() {
        return ServiceLocator.get().uiPrefs();
    }
}
