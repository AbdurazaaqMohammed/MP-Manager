package io.github.abdu.ui.main;
// FileIconLoader row-view and zip-entry setup. Bodies move verbatim from FileIconLoader.

import io.github.abdu.domain.files.ZipEntryInfo;
import io.github.abdu.domain.main.IconCacheKeyRules;
import io.github.abdu.privilege.internal.RootFile;
import io.github.abdu.privilege.internal.ShizukuFile;
import io.github.abdu.ui.viewer.ApkDrawableRenderer;
import io.github.abdu.ui.viewer.SvgRenderer;
import io.github.abdu.util.archive.ArchiveBrowseUtil;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.text.FileSize;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import org.apache.commons.io.FilenameUtils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.Locale;

public final class FileIconSetupOps {
    /** Configures the ".." parent navigation row with its distinct 3D parent folder icon. */
    public static void setupUpView(FileIconLoader host, ImageView icon, TextView detail) {
        FileIconRowStatsOps.syncThemeIcons(host);
        icon.setTag(null);
        icon.setImageDrawable(host.cachedUpFolderIcon);
        if (detail != null) {
            host.pendingFolderRows.remove(detail);
            detail.setTag(null);
            detail.setVisibility(View.GONE);
        }
    }

    /** Listing metadata only: no thumbnails, content sniffing, shell stats or folder walks. */
    public static void setupMetadataView(FileIconLoader host, String name, boolean directory, long size, long modified,
                                  boolean up, ImageView icon, TextView detail) {
        FileIconRowStatsOps.syncThemeIcons(host);
        icon.setTag(null);
        detail.setTag(null);
        icon.setImageDrawable(up ? host.cachedUpFolderIcon : (directory ? host.cachedFolderIcon : FileIconResolveOps.resolveNonFolderIcon(host, name, icon, false)));
        FileIconRowStatsOps.applyDateTextSize(host, detail);
        if (up) {
            detail.setText("");
            detail.setVisibility(View.GONE);
        } else if (directory && modified <= 0) {
            detail.setText("");
            detail.setVisibility(View.INVISIBLE);
        } else {
            detail.setVisibility(View.VISIBLE);
            String date = modified > 0 || !directory ? FileIconThumbnailOps.uiPrefs().formatDate(host.datePattern, modified) : "";
            detail.setText(directory ? date : date + " " + FileSize.getHumanReadableFileSize(size));
        }
    }

    public static void setupZipEntryView(FileIconLoader host, ZipEntryInfo zipEntry, ImageView fileIconView, TextView fileDateView) {
        if (zipEntry == null) return;
        FileIconRowStatsOps.syncThemeIcons(host);
        if (zipEntry.isDirectory() && "..".equals(zipEntry.getName())) {
            fileIconView.setImageDrawable(host.cachedUpFolderIcon);
            fileDateView.setVisibility(View.INVISIBLE);
            return;
        }
        if (zipEntry.isDirectory() && zipEntry.getFullPath() != null) {
            fileIconView.setImageDrawable(host.cachedFolderIcon);
            fileDateView.setVisibility(View.VISIBLE);
            FileIconRowStatsOps.applyDateTextSize(host, fileDateView);
            StringBuilder sb = new StringBuilder(FileIconThumbnailOps.uiPrefs().formatDate(host.datePattern, zipEntry.getLastModified()));
            if (!"never".equals(host.folderSizeMode)) {
                sb.append(' ').append(FileSize.getHumanReadableFileSize(zipEntry.getSize()));
            }
            fileDateView.setText(sb);
        } else if (zipEntry.isDirectory()) {
            fileIconView.setImageDrawable(host.cachedFolderIcon);
            fileDateView.setVisibility(View.INVISIBLE);
        } else {
            FileIconResolveOps.setupZipEntryNonFolderIconView(host, zipEntry, fileIconView);
            // Replaces the static type icon with the real picture / rendered
            // drawable once the entry is decoded (kept as-is on failure).
            setupZipThumbnailAsync(host, zipEntry, fileIconView);
            fileDateView.setVisibility(View.VISIBLE);
            FileIconRowStatsOps.applyDateTextSize(host, fileDateView);
            StringBuilder sb = new StringBuilder(FileIconThumbnailOps.uiPrefs().formatDate(host.datePattern, zipEntry.getLastModified()));
            if (!"never".equals(host.folderSizeMode)) {
                sb.append(' ').append(FileSize.getHumanReadableFileSize(zipEntry.getSize()));
            }
            fileDateView.setText(sb);
        }
    }

    /** Images, plus drawable/mipmap XMLs (vector & shape drawables render like pictures). */
    public static boolean isZipThumbnailCandidate(String fullPath) {
        if (fullPath == null || fullPath.endsWith("/")) return false;
        String lower = fullPath.toLowerCase(Locale.ROOT);
        String ext = FilenameUtils.getExtension(lower);
        String dot = ext == null || ext.isEmpty() ? "" : "." + ext;
        if (FileUtils.matchExt(dot, FileUtils.IMAGE_EXTS)) return true;
        return ApkDrawableRenderer.isDrawableXmlPath(fullPath);
    }

    /**
     * Loads a real thumbnail for an archive entry: images are decoded straight
     * from the entry stream; drawable XMLs (binary AXML inside APKs or plain
     * text XML) are inflated into a Drawable and rendered. Results are cached
     * per archive+entry+archive-mtime, including the fallback icon on failure,
     * so scrolling never re-decodes.
     */
    public static void setupZipThumbnailAsync(FileIconLoader host, ZipEntryInfo zipEntry, ImageView fileIconView) {
        if (zipEntry == null || fileIconView == null) return;
        String fullPath = zipEntry.getFullPath();
        File zip = zipEntry.getZipFile();
        if (fullPath == null || zip == null || !isZipThumbnailCandidate(fullPath)) {
            fileIconView.setTag(null);
            return;
        }
        if (zipEntry.getSize() <= 0 || zipEntry.getSize() > host.MAX_ZIP_THUMB_BYTES) {
            fileIconView.setTag(null);
            return;
        }
        String key = IconCacheKeyRules.defaultInstance.zipThumbCacheKey(zip.getAbsolutePath(), fullPath, zip.lastModified());
        Drawable cached = host.zipThumbCache.get(key);
        if (cached != null) {
            fileIconView.setTag(null);
            fileIconView.setImageDrawable(cached);
            return;
        }
        fileIconView.setTag(key);
        int themeAtStart = host.iconThemeVersion;
        host.iconLoaderService.execute(() -> {
            if (!key.equals(fileIconView.getTag())) return;
            Drawable result = loadZipEntryDrawable(host, zip, fullPath);
            if (result == null) result = host.cachedImageIcon;
            final Drawable finalResult = result;
            if (host.iconThemeVersion != themeAtStart) return;
            host.zipThumbCache.put(key, finalResult);
            AppExecutors.runOnUiIfAlive(host.context, () -> {
                if (host.iconThemeVersion != themeAtStart) return;
                if (key.equals(fileIconView.getTag())) fileIconView.setImageDrawable(finalResult);
            });
        });
    }

    public static Drawable loadZipEntryDrawable(FileIconLoader host, File zip, String fullPath) {
        String lower = fullPath.toLowerCase(Locale.ROOT);
        String ext = "." + FilenameUtils.getExtension(lower);
        try {
            if (FileUtils.matchExt(ext, FileUtils.IMAGE_EXTS)) {
                Bitmap bm = decodeZipBitmap(host, zip, fullPath);
                return bm != null ? new BitmapDrawable(host.context.getResources(), bm) : null;
            }
            // Compiled (binary AXML) drawables must be inflated through the APK's
            // own resource table - see ApkDrawableRenderer for why the old
            // "decode to text + Drawable.createFromXml" approach never worked.
            ApkDrawableRenderer.Result result =
                    ApkDrawableRenderer.render(host.context, zip, fullPath, host.THUMB_RENDER_PX);
            Bitmap rendered = ApkDrawableRenderer.rasterize(result, null, 0, host.THUMB_RENDER_PX);
            if (rendered == null) return null;
            // A checkerboard keeps white/black artwork visible in every theme.
            Bitmap composited = ApkDrawableRenderer.onCheckerboard(rendered,
                    Math.max(6, rendered.getWidth() / 8));
            return new BitmapDrawable(host.context.getResources(), composited);
        } catch (Throwable t) {
            return null;
        }
    }

    public static byte[] readZipEntry(FileIconLoader host, File zip, String entryPath) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (InputStream in = ArchiveBrowseUtil.openEntry(zip, entryPath)) {
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (baos.size() + n > host.MAX_ZIP_THUMB_BYTES) return null;
                baos.write(buf, 0, n);
            }
        } catch (Throwable t) {
            return null;
        }
        return baos.toByteArray();
    }

    public static Bitmap decodeZipBitmap(FileIconLoader host, File zip, String entryPath) {
        if (SvgRenderer.isSvgName(entryPath)) {
            return SvgRenderer.decodeBytes(readZipEntry(host, zip, entryPath), host.THUMB_RENDER_PX);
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

    public static void setupFileView(FileIconLoader host, File file, ImageView fileIconView, TextView fileDateView) {
        FileIconRowStatsOps.syncThemeIcons(host);
        long[] meta = FileIconRowStatsOps.metaOf(host, file);
        if (meta[0] == 1) {
            fileIconView.setImageDrawable(host.cachedFolderIcon);
            FileIconStatsOps.showFolderDate(host, file, fileDateView, meta);
        } else {
            host.pendingFolderRows.remove(fileDateView);
            long len = meta[1];
            long mt = meta[2];
            boolean listedStat = (file instanceof RootFile rf && rf.hasRootStat())
                    || (file instanceof ShizukuFile sf && sf.hasStat());
            boolean ghost = !listedStat && len <= 0 && mt <= 0 && FileIconSizeOps.isGhostFile(file);
            if ((len > 0 || mt > 0) || ghost || !host.elevatedStatsAvailable || listedStat) {
                fileDateView.setTag(null);
                if (ghost || (listedStat && len <= 0 && mt <= 0 && !host.showPerms)) {
                    fileDateView.setVisibility(View.INVISIBLE);
                } else if (listedStat && len <= 0 && mt <= 0) {
                    String perms = FileIconRowStatsOps.detailPrefixIfPerms(host, file);
                    if (perms != null) {
                        fileDateView.setVisibility(View.VISIBLE);
                        FileIconRowStatsOps.applyDateTextSize(host, fileDateView);
                        fileDateView.setText(new StringBuilder(perms)
                                .append(' ').append(FileSize.getHumanReadableFileSize(0)));
                    } else {
                        fileDateView.setVisibility(View.INVISIBLE);
                    }
                } else {
                    FileIconRowStatsOps.showFileStats(host, file, fileDateView, len, mt);
                    FileIconRowStatsOps.maybeFetchPerms(host, file, fileDateView, len, mt);
                }
            } else {
                FileIconStatsOps.showFileStatsAsync(host, file, fileDateView);
            }
            FileIconResolveOps.setupNonFolderIconView(host, file.getPath(), fileIconView);
        }
    }
}
