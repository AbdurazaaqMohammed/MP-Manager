// FileIconLoader thumbnail decode, cache rebuild, and async row loaders. Bodies move verbatim from FileIconLoader.
package io.github.abdu.ui.main;

import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.files.PathAccessRules;
import io.github.abdu.domain.settings.main.UiPrefsPort;
import io.github.abdu.feature.apk.ApkIconHelper;
import io.github.abdu.feature.rive.RiveRuntimeLibs;
import io.github.abdu.feature.rive.RiveThumbnailCache;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.FileIconSpec;
import io.github.abdu.ui.rive.RiveThumbnailRenderer;
import io.github.abdu.ui.viewer.SvgRenderer;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.SafFs;
import io.github.abdu.util.media.VideoThumbnailExtractor;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.StickerUtil;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

public final class FileIconThumbnailOps {

    private FileIconThumbnailOps() {
    }

    public static void loadApkIconAsync(FileIconLoader host, String path, ImageView fileIconView) {
        fileIconView.setTag(path);
        int themeAtStart = host.iconThemeVersion;
        host.iconLoaderService.execute(() -> {
            if (!path.equals(fileIconView.getTag())) return;
            try {
                Drawable icon = host.iconCache.get(path);
                if (icon == null) {
                    icon = ApkIconHelper.getApkIcon(host.context, path);
                    if (icon != null && host.iconThemeVersion == themeAtStart) {
                        host.iconCache.put(path, icon);
                    }
                }
                if (icon != null && host.iconThemeVersion == themeAtStart) {
                    final Drawable finalIcon = icon;
                    AppExecutors.runOnUiIfAlive(host.context, () -> {
                        if (host.iconThemeVersion != themeAtStart) return;
                        if (path.equals(fileIconView.getTag())) {
                            fileIconView.setImageDrawable(FileIconResolveOps.cloneForView(host, finalIcon));
                        }
                    });
                }
            } catch (Exception ignored) {}
        });
    }
    public static void loadThumbnailAsync(FileIconLoader host, String path, ImageView fileIconView, boolean isVideo) {
        fileIconView.setTag(path);
        int themeAtStart = host.iconThemeVersion;
        host.iconLoaderService.execute(() -> {
            if (!path.equals(fileIconView.getTag())) return;
            Bitmap bitmap = isVideo ? loadVideoThumbnail(path) : loadImageThumbnail(path);
            if (bitmap != null) {
                if (!path.equals(fileIconView.getTag())) return;
                applyLoadedThumbnail(host, path, fileIconView,
                        new BitmapDrawable(host.context.getResources(), bitmap), themeAtStart);
            } else if (!isVideo && host.iconThemeVersion == themeAtStart) {
                // If an image (like a WhatsApp animated sticker .webp) failed decode,
                // check if it is actually a zip/lottie container or special package
                try {
                    String resolved = resolveAccessiblePath(path);
                    File f = new File(resolved);
                    if (StickerUtil.isLottieSticker(f)) {
                        Bitmap stickerBm = StickerUtil.renderThumbnailBitmap(f, 160);
                        applyLoadedThumbnail(host, path, fileIconView, stickerBm != null
                                ? new BitmapDrawable(host.context.getResources(), stickerBm)
                                : host.cachedStickerIcon, themeAtStart);
                    } else if (isZipFileFormat(path)) {
                        applyLoadedThumbnail(host, path, fileIconView, host.cachedArchiveIcon, themeAtStart);
                    }
                } catch (Throwable ignored) {}
            }
        });
    }
    /** Caches and applies a loaded row icon unless the theme moved on mid-load. */
    public static void applyLoadedThumbnail(FileIconLoader host, String path, ImageView fileIconView, Drawable icon, int themeAtStart) {
        if (icon == null || host.iconThemeVersion != themeAtStart) return;
        host.iconCache.put(path, icon);
        AppExecutors.runOnUiIfAlive(host.context, () -> {
            if (host.iconThemeVersion != themeAtStart) return;
            if (path.equals(fileIconView.getTag())) fileIconView.setImageDrawable(FileIconResolveOps.cloneForView(host, icon));
        });
    }
    /**
     * Rive rows keep the branded type icon until a real frame exists. The
     * viewer drops a frame into {@link RiveThumbnailCache} after a successful
     * load; a row without one asks the off-screen renderer for a small frame,
     * which stays queued behind scrolling work and is skipped on failure.
     */
    public static void loadRiveThumbnailAsync(FileIconLoader host, String path, ImageView fileIconView) {
        if (host.isInZip || path == null) return;
        fileIconView.setTag(path);
        int themeAtStart = host.iconThemeVersion;
        File file = new File(resolveAccessiblePath(path));
        host.iconLoaderService.execute(() -> {
            if (!path.equals(fileIconView.getTag()) || host.iconThemeVersion != themeAtStart) return;
            Bitmap cached = RiveThumbnailCache.load(host.context, file, host.THUMB_RENDER_PX);
            if (cached != null) {
                applyLoadedThumbnail(host, path, fileIconView,
                        new BitmapDrawable(host.context.getResources(), cached), themeAtStart);
                return;
            }
            if (RiveThumbnailCache.hasFailure(host.context, file)) return;
            // Thumbnails never prompt or download the Rive runtime: until the
            // viewer has downloaded it (after consent) the branded icon stays.
            if (!RiveRuntimeLibs.isLoaded() && !RiveRuntimeLibs.isInstalled(host.context)) return;
            AppExecutors.runOnUiIfAlive(host.context, () -> {
                if (!path.equals(fileIconView.getTag()) || host.iconThemeVersion != themeAtStart) return;
                RiveThumbnailRenderer.request(host.context, file, host.THUMB_RENDER_PX, bitmap -> {
                    if (bitmap == null) return;
                    if (host.iconThemeVersion != themeAtStart) {
                        bitmap.recycle();
                        return;
                    }
                    RiveThumbnailCache.storeAsync(host.context, file, bitmap);
                    Drawable drawable = new BitmapDrawable(host.context.getResources(), bitmap);
                    host.iconCache.put(path, drawable);
                    if (path.equals(fileIconView.getTag())) {
                        fileIconView.setImageDrawable(FileIconResolveOps.cloneForView(host, drawable));
                    }
                });
            });
        });
    }
    public static boolean isZipFileFormat(String path) {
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
    public static void ensureCachedIcons(Context context, int theme) {
        Resources res = context.getResources();
        float density = res.getDisplayMetrics().density;
        int bucket = (int) (density * 4);
        int epoch = ThemeRegistry.currentEpoch();
        boolean dark = ThemeRegistry.isDarkTheme(context);
        String iconStyle = uiPrefs().fileIconStyle();
        if (FileIconLoader.cachedIconTheme == theme && FileIconLoader.cachedIconEpoch == epoch
                && FileIconLoader.cachedIconDark == dark && Objects.equals(FileIconLoader.cachedIconStyle, iconStyle)
                && FileIconLoader.cachedIconBucket == bucket) return;
        FileIconLoader.cachedIconTheme = theme;
        FileIconLoader.cachedIconEpoch = epoch;
        FileIconLoader.cachedIconDark = dark;
        FileIconLoader.cachedIconStyle = iconStyle;
        FileIconLoader.cachedIconBucket = bucket;
        // iconCache (magic probe, sticker/zip tiles) and zipThumbCache (image
        // fallback tile) can hold theme art; drop it so a theme switch never
        // serves old epoch/dark artwork. Content thumbnails re-derive on demand.
        FileIconLoader.iconCache.clear();
        FileIconLoader.zipThumbCache.clear();
        FileIconLoader.cachedUpFolderIcon = FileIconSpec.parentDrawable(context);
        FileIconLoader.cachedFolderIcon = FileIconSpec.FOLDER.drawable(context);
        FileIconLoader.cachedApkIcon = FileIconSpec.APK.drawable(context);
        FileIconLoader.cachedImageIcon = FileIconSpec.IMAGE.drawable(context);
        FileIconLoader.cachedVideoIcon = FileIconSpec.VIDEO.drawable(context);
        FileIconLoader.cachedRiveIcon = FileIconSpec.RIVE.drawable(context);
        FileIconLoader.cachedMusicIcon = FileIconSpec.AUDIO.drawable(context);
        FileIconLoader.cachedArscIcon = FileIconSpec.ARSC.drawable(context);
        FileIconLoader.cachedDexIcon = FileIconSpec.DEX.drawable(context);
        FileIconLoader.cachedArchiveIcon = FileIconSpec.ARCHIVE.drawable(context);
        FileIconLoader.cachedStickerIcon = FileIconSpec.STICKER.drawable(context);
        FileIconLoader.cachedPdfIcon = FileIconSpec.PDF.drawable(context);
        FileIconLoader.cachedTextIcon = FileIconSpec.TEXT.drawable(context);
        for (FileIconSpec codeSpec : new FileIconSpec[]{
                FileIconSpec.JAVA, FileIconSpec.KOTLIN, FileIconSpec.XML,
                FileIconSpec.JSON, FileIconSpec.PYTHON, FileIconSpec.SMALI, FileIconSpec.JS}) {
            FileIconLoader.cachedCodeIcons.put(codeSpec, codeSpec.drawable(context));
        }
        FileIconLoader.cachedElfIcon = FileIconSpec.ELF.drawable(context);
        FileIconLoader.cachedImgIcon = FileIconSpec.DISK.drawable(context);
        FileIconLoader.cachedDbIcon = FileIconSpec.DATABASE.drawable(context);
        FileIconLoader.cachedFontIcon = FileIconSpec.FONT.drawable(context);
        FileIconLoader.cachedBinaryIcon = FileIconSpec.BINARY.drawable(context);
        FileIconLoader.cachedProtoIcon = FileIconSpec.PROTO.drawable(context);
        FileIconLoader.cachedDocIcon = FileIconSpec.DOCUMENT.drawable(context);
        FileIconLoader.cachedSheetIcon = FileIconSpec.SHEET.drawable(context);
        FileIconLoader.cachedSlideIcon = FileIconSpec.SLIDE.drawable(context);
        FileIconLoader.cachedScriptIcon = FileIconSpec.SCRIPT.drawable(context);
        FileIconLoader.cachedBackupIcon = FileIconSpec.BACKUP.drawable(context);
        FileIconLoader.cachedCertIcon = FileIconSpec.CERTIFICATE.drawable(context);
        FileIconLoader.cachedFileIcon = FileIconSpec.forPath("", false, theme).drawable(context);
        // Content-loaded kinds the pack explicitly configures: their pack art
        // wins and resolveNonFolderIcon skips the content load. Pack changes
        // bump the theme epoch, so this stays current.
        Set<String> art = new HashSet<>(3);
        for (FileIconSpec spec : new FileIconSpec[]{FileIconSpec.APK, FileIconSpec.IMAGE, FileIconSpec.VIDEO}) {
            if (FileIconSpec.packIconFile(context, spec.iconKey()) != null) art.add(spec.iconKey());
        }
        FileIconLoader.packArtKeys = Collections.unmodifiableSet(art);
        // Last, so async tasks only see the new version once the rebuilt icon
        // set is fully in place.
        FileIconLoader.iconThemeVersion++;
    }
    public static String resolveAccessiblePath(String path) {
        return PathAccessRules.defaultInstance.resolveAccessiblePath(path);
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
    public static Bitmap loadImageThumbnailElevated(String path) {
        try {
            Context app = io.github.abdu.util.misc.AppContextHolder.get();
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
    public static Bitmap decodeBitmapFromFile(String filePath) {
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
    public static Bitmap decodeBitmapViaRootStream(String path) {
        try {
            Context app = io.github.abdu.util.misc.AppContextHolder.get();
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
    public static Bitmap decodeBitmapViaShizukuStream(String path) {
        try {
            if (!PrivilegeManager.Shizuku.ready()) return null;
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            PrivilegeManager.Shizuku.streamFrom(io.github.abdu.util.misc.AppContextHolder.get(), path, baos, 2 * 1024 * 1024); // Up to 2MB for thumbnail
            byte[] data = baos.toByteArray();
            if (data == null || data.length == 0) return null;
            return decodeBitmapFromBytes(path, data);
        } catch (Throwable t) {
            return null;
        }
    }
    public static Bitmap decodeBitmapFromBytes(String path, byte[] data) {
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
    /**
     * MP4 metadata usually sits at the file tail, so streaming the head yields no
     * frame. Stage the whole file through the privileged backend instead, capped
     * at {@link FileIconLoader#VIDEO_THUMBNAIL_STAGE_LIMIT} so a huge video never gets copied
     * just to draw a 160dp icon.
     */
    public static Bitmap loadVideoThumbnailElevated(String path) {
        File staged = null;
        try {
            Context app = io.github.abdu.util.misc.AppContextHolder.get();
            if (app == null || PrivilegeManager.active(app) == PrivilegeManager.Backend.NONE) {
                return null;
            }
            if (!PrivilegeManager.Files.needsElevated(app, path)) {
                return null;
            }
            long size = PrivilegeManager.Files.getSize(app, path);
            if (size <= 0 || size > FileIconLoader.VIDEO_THUMBNAIL_STAGE_LIMIT) return null;
            staged = PrivilegeManager.Staging.stageForRead(app, path);
            if (staged == null || !staged.isFile()) return null;
            return VideoThumbnailExtractor.loadThumbnail(staged.getAbsolutePath(), VideoThumbnailExtractor.DEFAULT_MAX_PX);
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
        Bitmap b = VideoThumbnailExtractor.loadThumbnail(resolvedPath,
                VideoThumbnailExtractor.DEFAULT_MAX_PX);
        if (b != null) return b;
        if (!resolvedPath.equals(path)) {
            b = VideoThumbnailExtractor.loadThumbnail(path,
                    VideoThumbnailExtractor.DEFAULT_MAX_PX);
            if (b != null) return b;
        }
        return loadVideoThumbnailElevated(path);
    }
    public static UiPrefsPort uiPrefs() {
        return UiPortsPrefs.uiPrefs();
    }
}
