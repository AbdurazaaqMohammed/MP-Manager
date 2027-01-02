package io.github.abdu.ui.main;
import io.github.abdu.ui.common.util.FileIconSpec;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.files.DirSizeStore;
import io.github.abdu.domain.settings.main.UiPrefsPort;
import io.github.abdu.domain.files.ZipEntryInfo;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.privilege.internal.RootFile;
import io.github.abdu.privilege.internal.ShizukuFile;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.util.misc.AppExecutors;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.util.LruCache;
import android.widget.ImageView;
import android.widget.TextView;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicInteger;







public class FileIconLoader {
    private static DirSizeStore store() { return FileIconRowStatsOps.store(); }
    static final ExecutorService iconLoaderService = AppExecutors.fixedWorkerPool(4);
    /**
     * Backend (root/Shizuku) stat lookups run here instead of on the icon pool.
     * Each one may spawn a shell process, and sharing the pool let a listing of
     * stat requests starve real icon work.
     */
    static final ExecutorService backendStatService = AppExecutors.fixedWorkerPool(2);
    /**
     * Folder-size walks run alone, delayed and at minimum priority. A recursive
     * walk of a big tree hammers storage; racing it against listing and icon
     * I/O on cold start is what made opening the app feel slow.
     */
    static final ScheduledExecutorService folderSizeService = AppExecutors.dedicatedScheduler("folder-size");
    static final Object STATS_LOCK = new Object();
    static final SyncCache<Drawable> iconCache = new SyncCache<>(300);
    static final SyncCache<Drawable> badgeCache = new SyncCache<>(500);
    /** Rendered thumbnails for entries inside archives (images + drawable XMLs). */
    static final SyncCache<Drawable> zipThumbCache = new SyncCache<>(400);
    static final SyncCache<String> pkgNameCache = new SyncCache<>(500);
    static final SyncCache<Long> mtimeCache = new SyncCache<>(400);
    static final SyncCache<Long> sizeCache = new SyncCache<>(400);
    private static final SyncCache<Boolean> elfStatusCache = new SyncCache<>(1000);
    static final Set<String> pendingStats = new HashSet<>();

    /** android.util.LruCache is not thread safe and rows bind on the UI thread
     *  while loaders fill it from background threads, so every access is guarded. */
    static final class SyncCache<V> {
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
    static Drawable cachedUpFolderIcon, cachedFolderIcon, cachedApkIcon, cachedImageIcon, cachedVideoIcon, cachedRiveIcon,
            cachedDexIcon, cachedArscIcon,
            cachedMusicIcon, cachedArchiveIcon, cachedPdfIcon, cachedTextIcon, cachedFileIcon, cachedStickerIcon, cachedElfIcon, cachedImgIcon,
            cachedDbIcon, cachedFontIcon, cachedBinaryIcon, cachedProtoIcon, cachedDocIcon, cachedSheetIcon, cachedSlideIcon, cachedScriptIcon, cachedBackupIcon, cachedCertIcon;
    static final Map<FileIconSpec, Drawable> cachedCodeIcons = new IdentityHashMap<>();
    static int cachedIconTheme = -1;
    static int cachedIconEpoch = -1;
    static boolean cachedIconDark;
    static String cachedIconStyle;
    static int cachedIconBucket = -1;
    /**
     * Bumped whenever {@link #ensureCachedIcons} rebuilds the shared theme
     * icons (theme/epoch/dark/3D/density change). Async tasks capture it at
     * schedule time and skip cache puts and UI applies resolved against a
     * superseded theme, so callbacks cannot re-poison the invalidated caches
     * with stale artwork.
     */
    static volatile int iconThemeVersion;
    /**
     * Types whose row art a theme pack explicitly configures ("apk",
     * "image", "video"): for those, {@link #resolveNonFolderIcon} skips the
     * real content icon (APK app icon, media thumbnail) so the pack art
     * wins. Empty when no pack overrides these keys.
     */
    static volatile Set<String> packArtKeys = Collections.emptySet();

    final MainActivity context;
    final boolean isInZip;

    /**
     * Row metrics snapshotted once per listing (one loader instance serves one
     * adapter). Reading prefs and resolving the active backend used to happen on
     * every bind, which made big folders stutter while scrolling.
     */
    float dateTextSize;
    int dateTextSizePx;
    String datePattern;
    private final boolean elevatedFileOps;
    /** Render Unix permissions instead of dates for non-user-storage rows. */
    boolean showPerms;
    /** always: recursive sizes everywhere; archive: zip metadata only; never: no sizes. */
    final String folderSizeMode;
    /** Backend readiness snapshotted once per listing; a binder ping per row stuttered scroll. */
    final boolean elevatedStatsAvailable;
    /** Per-listing memo of [isDir, length, mtime] so rebinds do not re-stat. */
    final Map<String, long[]> metaMemo = new ConcurrentHashMap<>();
    /**
     * Per-listing memo of permission display strings ("rwxr-x--x (750)");
     * "" marks a miss so rebinds do not retry. Instance-scoped like metaMemo
     * so the next listing (and the refresh after a chmod) re-resolves instead
     * of serving a stale mode.
     */
    final Map<String, String> permMemo = new ConcurrentHashMap<>();
    /** Per-listing memo of resolved icons, so classification runs once per path. */
    final Map<String, Drawable> iconMemo = new ConcurrentHashMap<>();
    int loaderThemeVersion;
    volatile boolean cancelled = false;

    static final class PendingFolderRow {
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
    final Map<TextView, PendingFolderRow> pendingFolderRows = new WeakHashMap<>();
    final Object scrollBatchLock = new Object();
    final List<File> pendingScrollDirs = new ArrayList<>();
    final Set<String> pendingScrollPaths = new HashSet<>();
    final Set<String> queriedTreeParents = Collections.synchronizedSet(new HashSet<>());
    ScheduledFuture<?> scrollBatchFuture;

    static final int SIZE_BATCH_FIRST_CHUNK = 12;
    static final int SIZE_BATCH_NEXT_CHUNK = 24;
    static final long SIZE_SCROLL_COALESCE_MS = 60L;

    public void cancel() { FileIconRowStatsOps.cancel(this); }

    /**
     * Ceiling on backend stat lookups for one listing. A listing normally has
     * the metadata already (RootFile caches it, ShizukuFile now parses it out of
     * {@code ls -l}, plain Files use a local stat), so anything beyond a handful
     * means a backend we cannot get data out of quickly. Rather than queue
     * hundreds of shell calls and leave dates blank for seconds, give up and
     * leave the row without a date.
     */
    private static final int MAX_BACKEND_STATS_PER_LISTING = 48;
    final AtomicInteger backendStatBudget =
            new AtomicInteger(MAX_BACKEND_STATS_PER_LISTING);


    public FileIconLoader(MainActivity context, boolean isInZip) {
        this(context, isInZip, false);
    }

    public FileIconLoader(MainActivity context, boolean isInZip, boolean metadataOnly) {
        this.context = context;
        this.isInZip = isInZip;
        reloadDisplayPrefs();
        String mode;
        try {
            mode = UiPortsPrefs.appSettingsPrefs()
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


    public void reloadDisplayPrefs() { FileIconRowStatsOps.reloadDisplayPrefs(this); }

    public static Drawable getCachedApkIcon() { return FileIconRowStatsOps.getCachedApkIcon(null); }

    public void setupUpView(ImageView icon, TextView detail) { FileIconSetupOps.setupUpView(this, icon, detail); }

    public void setupMetadataView(String name, boolean directory, long size, long modified,
                                  boolean up, ImageView icon, TextView detail) {
        FileIconSetupOps.setupMetadataView(this, name, directory, size, modified, up, icon, detail);
    }

    public void setupZipEntryView(ZipEntryInfo zipEntry, ImageView fileIconView, TextView fileDateView) { FileIconSetupOps.setupZipEntryView(this, zipEntry, fileIconView, fileDateView); }

    /** Cap so a giant archive entry is never decoded into memory for a row icon. */
    static final long MAX_ZIP_THUMB_BYTES = 5 * 1024 * 1024;


    /** Row icons are small; rendering at 3x keeps them crisp without wasting memory. */
    static final int THUMB_RENDER_PX = 96;





    public void setupFileView(File file, ImageView fileIconView, TextView fileDateView) { FileIconSetupOps.setupFileView(this, file, fileIconView, fileDateView); }




















    public static boolean isUserStorage(String path) { return FileIconSizeOps.isUserStorage(path); }


    /**
     * Upfront batch prefetcher called when an adapter binds a folder listing.
     * Measures uncached visible subdirectories first via one persistent {@code mpio serve}
     * batch round-trip (or Shizuku {@code dirSizeTree} fallback when unrooted),
     * then remaining folders in chunked low-priority slices.
     */
    public void prefetchListingSizes(Object[] values) {
        FileIconSizeOps.prefetchListingSizes(this, values);
    }







    static final int SIZE_WALK_MAX_ENTRIES = 20000;
    static final long SIZE_WALK_MAX_TIME_MS = 4000;





    public void requestRowBadge(File file, ImageView badgeView, String listedDir) { FileIconPackageOps.requestRowBadge(this, file, badgeView, listedDir); }







    private Drawable resolveNonFolderIcon(String path, ImageView fileIconView) { return FileIconResolveOps.resolveNonFolderIcon(this, path, fileIconView); }

    private Drawable resolveNonFolderIcon(String path, ImageView fileIconView, boolean loadContent) { return FileIconResolveOps.resolveNonFolderIcon(this, path, fileIconView, loadContent); }











    private static void ensureCachedIcons(Context context, int theme) { FileIconThumbnailOps.ensureCachedIcons(context, theme); }


    public static Bitmap loadImageThumbnail(String path) { return FileIconThumbnailOps.loadImageThumbnail(path); }






    /** Videos larger than this stay on the default icon; staging a 2GB file for a thumbnail costs more than it returns. */
    static final long VIDEO_THUMBNAIL_STAGE_LIMIT = 64L * 1024 * 1024;


    public static Bitmap loadVideoThumbnail(String path) { return FileIconThumbnailOps.loadVideoThumbnail(path); }

    private static UiPrefsPort uiPrefs() { return FileIconThumbnailOps.uiPrefs(); }
}
