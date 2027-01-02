// FileIconLoader icon resolution, memoization, and row view setup. Bodies move verbatim from FileIconLoader.
package io.github.abdu.ui.main;

import io.github.abdu.ui.common.util.FileIconSpec;
import io.github.abdu.domain.files.ZipEntryInfo;
import io.github.abdu.domain.main.IconCacheKeyRules;
import io.github.abdu.domain.settings.main.UiPrefsPort;
import io.github.abdu.feature.apk.ApkIconHelper;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.misc.AppExecutors;

import org.apache.commons.io.FilenameUtils;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

import java.io.FileInputStream;
import java.io.File;
import java.util.Locale;
import java.util.Map;

public final class FileIconResolveOps {

    private FileIconResolveOps() {
    }

    public static Drawable loadInstalledAppIcon(FileIconLoader host, String pkg) {
        try {
            return host.context.getPackageManager().getApplicationIcon(pkg);
        } catch (Exception ignored) {
            return null;
        }
    }
    public static boolean isDataRoot(String path) {
        if (path == null || path.isEmpty()) return false;
        String p = IconCacheKeyRules.defaultInstance.trimTrailingSlash(path);
        if (p.endsWith("/Android/data") || p.endsWith("/Android/obb") || p.endsWith("/Android/media")) return true;
        if (p.equals("/data/data")) return true;
        String leaf = p.substring(p.lastIndexOf('/') + 1);
        String parent = p.substring(0, p.lastIndexOf('/'));
        if (!leaf.matches("[0-9]+")) return false;
        return parent.equals("/data/user") || parent.equals("/data/user_de");
    }
    public static Drawable circleDrawable(Resources res, Drawable d) {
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
    public static Bitmap toBitmap(Drawable d) {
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
    public static void setupZipEntryNonFolderIconView(FileIconLoader host, ZipEntryInfo zipEntry, ImageView fileIconView) {
        String path = zipEntry != null ? zipEntry.getFullPath() : null;
        if (path == null) {
            setupNonFolderIconView(host, "", fileIconView);
            return;
        }
        Drawable memo = host.iconMemo.get(path);
        if (memo != null) {
            fileIconView.setImageDrawable(memo);
            return;
        }
        String ext = FilenameUtils.getExtension(path);
        if (ext != null) ext = "." + ext.toLowerCase(Locale.ROOT);
        else ext = "";

        if (FileUtils.isElf(path)) {
            host.iconMemo.put(path, host.cachedElfIcon);
            fileIconView.setImageDrawable(host.cachedElfIcon);
            return;
        }
        setupNonFolderIconView(host, path, fileIconView);
    }
    public static void setupNonFolderIconView(FileIconLoader host, String path, ImageView fileIconView) {
        if (!host.isInZip) {
            Drawable cached = host.iconCache.get(path);
            if (cached != null) {
                fileIconView.setImageDrawable(cloneForView(host, cached));
                return;
            }
        }
        fileIconView.setImageDrawable(resolveNonFolderIcon(host, path, fileIconView));
    }
    /**
     * Resolves the icon for a path. The result is memoized per listing: only
     * APKs and images ever produced a cache hit before, so every ordinary file
     * re-ran the extension classification on every bind.
     */
    public static Drawable resolveNonFolderIcon(FileIconLoader host, String path, ImageView fileIconView) {
        return resolveNonFolderIcon(host, path, fileIconView, !host.isInZip);
    }
    public static Drawable resolveNonFolderIcon(FileIconLoader host, String path, ImageView fileIconView, boolean loadContent) {
        Drawable memo = host.iconMemo.get(path);
        if (memo != null) return memo;
        String ext = FilenameUtils.getExtension(path);
        if (ext != null) ext = "." + ext.toLowerCase(Locale.ROOT);
        else ext = "";

        Drawable resolved;
        if (ApkIconHelper.isApkLikeExt(ext)) {
            if (isSplitApkExt(ext)) {
                resolved = host.cachedArchiveIcon;
            } else {
                resolved = host.cachedApkIcon;
                // Pack art for the APK type owns the row: no real APK icon load.
                if (loadContent && !host.packArtKeys.contains(FileIconSpec.APK.iconKey())) {
                    FileIconThumbnailOps.loadApkIconAsync(host, path, fileIconView);
                }
            }
        } else if (FileUtils.matchExt(ext, FileUtils.IMAGE_EXTS)) {
            resolved = host.cachedImageIcon;
            if (loadContent && !host.packArtKeys.contains(FileIconSpec.IMAGE.iconKey())) {
                FileIconThumbnailOps.loadThumbnailAsync(host, path, fileIconView, false);
            }
        } else if (FileUtils.matchExt(ext, FileUtils.VIDEO_EXTS)) {
            resolved = host.cachedVideoIcon;
            if (loadContent && !host.packArtKeys.contains(FileIconSpec.VIDEO.iconKey())) {
                FileIconThumbnailOps.loadThumbnailAsync(host, path, fileIconView, true);
            }
        } else if (FileUtils.matchExt(ext, FileUtils.AUDIO_EXTS)) {
            resolved = host.cachedMusicIcon;
        } else if (".riv".equals(ext)) {
            resolved = host.cachedRiveIcon;
            if (loadContent) FileIconThumbnailOps.loadRiveThumbnailAsync(host, path, fileIconView);
        } else if (FileUtils.matchExt(ext, FileUtils.ARCHIVE_EXTS)) {
            resolved = host.cachedArchiveIcon;
        } else if (".pdf".equals(ext)) {
            resolved = host.cachedPdfIcon;
        } else if (".dex".equals(ext)) {
            resolved = host.cachedDexIcon;
        } else if (".arsc".equals(ext)) {
            resolved = host.cachedArscIcon;
        } else {
            FileIconSpec codeSpec = FileIconSpec.codeSpecForExt(ext);
            Drawable codeDrawable = codeSpec != null ? host.cachedCodeIcons.get(codeSpec) : null;
            if (codeDrawable != null) {
                resolved = codeDrawable;
            } else if (FileIconSpec.isDatabaseExt(ext)) {
                resolved = host.cachedDbIcon;
            } else if (FileIconSpec.isFontExt(ext)) {
                resolved = host.cachedFontIcon;
            } else if (FileIconSpec.isBinaryExt(ext)) {
                resolved = host.cachedBinaryIcon;
            } else if (FileIconSpec.isProtoExt(ext)) {
                resolved = host.cachedProtoIcon;
            } else if (FileIconSpec.isWordExt(ext)) {
                resolved = host.cachedDocIcon;
            } else if (FileIconSpec.isSheetExt(ext)) {
                resolved = host.cachedSheetIcon;
            } else if (FileIconSpec.isSlideExt(ext)) {
                resolved = host.cachedSlideIcon;
            } else if (FileIconSpec.isScriptExt(ext)) {
                resolved = host.cachedScriptIcon;
            } else if (FileIconSpec.isBackupExt(ext)) {
                resolved = host.cachedBackupIcon;
            } else if (FileIconSpec.isCertExt(ext)) {
                resolved = host.cachedCertIcon;
            } else if (FileUtils.matchExt(ext, FileUtils.TEXT_EXTS)) {
                resolved = host.cachedTextIcon;
            } else if (".img".equals(ext) || ".iso".equals(ext) || ".vdi".equals(ext) || ".vhd".equals(ext)
                    || ".vhdx".equals(ext) || ".vmdk".equals(ext) || ".qcow2".equals(ext) || ".ext4".equals(ext)
                    || ".wad".equals(ext) || ".payload".equals(ext) || "payload.bin".equalsIgnoreCase(FilenameUtils.getName(path))) {
                resolved = host.cachedImgIcon;
            } else if (FileUtils.isElf(path)) {
                resolved = host.cachedElfIcon;
            } else if (!host.isInZip) {
                resolved = host.cachedFileIcon;
                loadMagicOrElfIconAsync(host, path, fileIconView);
            } else {
                resolved = host.cachedFileIcon;
            }
        }
        if (UiPrefsPort.ICON_STYLE_MODERN.equals(host.cachedIconStyle) && ext.length() > 1) {
            resolved = modernDrawableForResolved(host, resolved, ext);
        }
        host.iconMemo.put(path, resolved);
        return resolved;
    }
    public static Drawable modernDrawableForResolved(FileIconLoader host, Drawable resolved, String ext) {
        FileIconSpec spec = null;
        if (resolved == host.cachedFileIcon) spec = FileIconSpec.FILE;
        else if (resolved == host.cachedTextIcon) spec = FileIconSpec.TEXT;
        else if (resolved == host.cachedArchiveIcon) spec = FileIconSpec.ARCHIVE;
        else if (resolved == host.cachedScriptIcon) spec = FileIconSpec.SCRIPT;
        else if (resolved == host.cachedDbIcon) spec = FileIconSpec.DATABASE;
        else if (resolved == host.cachedBinaryIcon) spec = FileIconSpec.BINARY;
        else if (resolved == host.cachedDocIcon) spec = FileIconSpec.DOCUMENT;
        else if (resolved == host.cachedSheetIcon) spec = FileIconSpec.SHEET;
        else if (resolved == host.cachedSlideIcon) spec = FileIconSpec.SLIDE;
        else if (resolved == host.cachedFontIcon) spec = FileIconSpec.FONT;
        else if (resolved == host.cachedBackupIcon) spec = FileIconSpec.BACKUP;
        else if (resolved == host.cachedCertIcon) spec = FileIconSpec.CERTIFICATE;
        else if (resolved == host.cachedImgIcon) spec = FileIconSpec.DISK;
        else if (resolved == host.cachedMusicIcon) spec = FileIconSpec.AUDIO;
        else if (resolved == host.cachedImageIcon) spec = FileIconSpec.IMAGE;
        else if (resolved == host.cachedVideoIcon) spec = FileIconSpec.VIDEO;
        else if (resolved == host.cachedApkIcon) spec = FileIconSpec.APK;
        else if (resolved == host.cachedRiveIcon) spec = FileIconSpec.RIVE;
        else if (resolved == host.cachedPdfIcon) spec = FileIconSpec.PDF;
        else if (resolved == host.cachedDexIcon) spec = FileIconSpec.DEX;
        else if (resolved == host.cachedArscIcon) spec = FileIconSpec.ARSC;
        else if (resolved == host.cachedElfIcon) spec = FileIconSpec.ELF;
        else if (resolved == host.cachedProtoIcon) spec = FileIconSpec.PROTO;
        else if (resolved == host.cachedStickerIcon) spec = FileIconSpec.STICKER;
        else {
            for (Map.Entry<FileIconSpec, Drawable> e : host.cachedCodeIcons.entrySet()) {
                if (e.getValue() == resolved) {
                    spec = e.getKey();
                    break;
                }
            }
        }
        return spec != null ? spec.drawable(host.context, ext) : resolved;
    }
    public static void loadMagicOrElfIconAsync(FileIconLoader host, String path, ImageView fileIconView) {
        fileIconView.setTag(path);
        int themeAtStart = host.iconThemeVersion;
        host.iconLoaderService.execute(() -> {
            if (!path.equals(fileIconView.getTag())) return;
            try {
                Drawable magicIcon = probeMagicBytes(host, path);
                // Probed result is theme art; a mid-load theme change must not
                // re-poison the invalidated cache or the row.
                if (magicIcon == null || host.iconThemeVersion != themeAtStart) return;
                host.iconMemo.put(path, magicIcon);
                host.iconCache.put(path, magicIcon);
                AppExecutors.runOnUiIfAlive(host.context, () -> {
                    if (host.iconThemeVersion != themeAtStart) return;
                    if (path.equals(fileIconView.getTag())) fileIconView.setImageDrawable(magicIcon);
                });
            } catch (Exception ignored) {}
        });
    }
    public static Drawable probeMagicBytes(FileIconLoader host, String path) {
        try {
            String resolved = FileIconThumbnailOps.resolveAccessiblePath(path);
            File f = new File(resolved);
            if (!f.canRead()) return null;
            byte[] header = new byte[16];
            try (FileInputStream fis = new FileInputStream(f)) {
                int read = fis.read(header);
                if (read < 4) return null;
            }

            // 1. ELF (Executable and Linkable Format)
            if (header[0] == 0x7F && header[1] == 'E' && header[2] == 'L' && header[3] == 'F') {
                return host.cachedElfIcon;
            }

            // 2. SQLite 3 Database: "SQLite format 3\000"
            if (header[0] == 'S' && header[1] == 'Q' && header[2] == 'L' && header[3] == 'i') {
                return host.cachedDbIcon;
            }

            // 3. DEX (Dalvik Executable): "dex\n"
            if (header[0] == 'd' && header[1] == 'e' && header[2] == 'x' && header[3] == 0x0A) {
                return host.cachedDexIcon;
            }

            // 4. ZIP / APK / JAR: "PK\003\004"
            if (header[0] == 0x50 && header[1] == 0x4B && header[2] == 0x03 && header[3] == 0x04) {
                return host.cachedArchiveIcon;
            }

            // 5. PDF: "%PDF"
            if (header[0] == '%' && header[1] == 'P' && header[2] == 'D' && header[3] == 'F') {
                return host.cachedPdfIcon;
            }

            // 6. PNG Image: 0x89 'P' 'N' 'G'
            if ((header[0] & 0xFF) == 0x89 && header[1] == 'P' && header[2] == 'N' && header[3] == 'G') {
                return host.cachedImageIcon;
            }

            // 7. JPEG Image: 0xFF 0xD8 0xFF
            if ((header[0] & 0xFF) == 0xFF && (header[1] & 0xFF) == 0xD8 && (header[2] & 0xFF) == 0xFF) {
                return host.cachedImageIcon;
            }

            // 8. GIF Image: "GIF8"
            if (header[0] == 'G' && header[1] == 'I' && header[2] == 'F' && header[3] == '8') {
                return host.cachedImageIcon;
            }

            // 9. WebP: "RIFF....WEBP"
            if (header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F') {
                return host.cachedImageIcon;
            }

            // 10. Shell script: "#!"
            if (header[0] == '#' && header[1] == '!') {
                return host.cachedScriptIcon;
            }

            // 11. TTF / OTF Font: 0x00 0x01 0x00 0x00 or "OTTO"
            if ((header[0] == 0x00 && header[1] == 0x01 && header[2] == 0x00 && header[3] == 0x00)
                    || (header[0] == 'O' && header[1] == 'T' && header[2] == 'T' && header[3] == 'O')) {
                return host.cachedFontIcon;
            }

            // 12. GZIP Archive: 0x1F 0x8B
            if ((header[0] & 0xFF) == 0x1F && (header[1] & 0xFF) == 0x8B) {
                return host.cachedArchiveIcon;
            }
        } catch (Throwable ignored) {}
        return null;
    }
    public static boolean isSplitApkExt(String extWithDot) {
        return ".apks".equals(extWithDot) || ".xapk".equals(extWithDot)
                || ".apkm".equals(extWithDot) || ".aspk".equals(extWithDot);
    }
    public static Drawable cloneForView(FileIconLoader host, Drawable drawable) {
        if (drawable == null) return null;
        Drawable.ConstantState state = drawable.getConstantState();
        return state != null ? state.newDrawable(host.context.getResources()) : drawable;
    }
}
