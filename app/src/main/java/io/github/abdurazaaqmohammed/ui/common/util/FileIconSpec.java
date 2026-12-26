package io.github.abdurazaaqmohammed.ui.common.util;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.icon.FileIconArt;
import io.github.abdurazaaqmohammed.ui.common.icon.FileIconModernArt;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.StoragePathChecks;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.LruCache;

import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import org.apache.commons.io.FilenameUtils;
import java.io.File;
import java.util.List;
import java.util.Locale;

/**
 * Shared file-type artwork for pane rows and configurable bookmark shortcuts.
 *
 * <p>An active theme pack may replace any icon with a bounded PNG served from
 * its own process (or a host-side local snapshot); a pack icon wins over the
 * built-in rendering, and with no pack override the usual behavior applies
 * (3D artwork when the Appearance toggle is on, flat Material otherwise).
 */
public record FileIconSpec(int glyph, int background, int foreground, int label) {
    public static final FileIconSpec FOLDER = new FileIconSpec(R.drawable.ic_folder_mt, 0xFFD4887C, Color.WHITE, R.string.folder);
    public static final FileIconSpec APK = spec(R.drawable.apk_document_24px, 0xFF2E7D32, R.string.shortcut_icon_apk);
    public static final FileIconSpec IMAGE = spec(R.drawable.image_24px, 0xFF6A1B9A, R.string.image);
    public static final FileIconSpec VIDEO = spec(R.drawable.video_24px, 0xFFC62828, R.string.shortcut_icon_video);
    public static final FileIconSpec RIVE = spec(R.drawable.ic_rive_24, 0xFFE64A19, R.string.shortcut_icon_rive);
    public static final FileIconSpec AUDIO = spec(R.drawable.music_24px, 0xFF00897B, R.string.shortcut_icon_audio);
    public static final FileIconSpec ARSC = spec(R.drawable.stacks_24px, 0xFF9A6A00, R.string.shortcut_icon_resources);
    public static final FileIconSpec DEX = spec(R.drawable.code_24px, 0xFF549395, R.string.shortcut_icon_dex);
    public static final FileIconSpec ARCHIVE = spec(R.drawable.baseline_folder_zip_24, 0xFFE65100, R.string.shortcut_icon_archive);
    public static final FileIconSpec STICKER = spec(R.drawable.ic_sticker_24px, 0xFF00897B, R.string.shortcut_icon_sticker);
    public static final FileIconSpec PDF = spec(R.drawable.pdf_24px, 0xFFAD1457, R.string.shortcut_icon_pdf);
    public static final FileIconSpec TEXT = spec(R.drawable.baseline_text_snippet_24, 0xFF1565C0, R.string.shortcut_icon_text);
    public static final FileIconSpec JAVA = spec(R.drawable.code_24px, 0xFFE65100, R.string.shortcut_icon_java);
    public static final FileIconSpec KOTLIN = spec(R.drawable.code_24px, 0xFF7F52FF, R.string.shortcut_icon_kotlin);
    public static final FileIconSpec XML = spec(R.drawable.code_24px, 0xFF0277BD, R.string.shortcut_icon_xml);
    public static final FileIconSpec JSON = spec(R.drawable.code_24px, 0xFF2E7D32, R.string.shortcut_icon_json);
    public static final FileIconSpec PYTHON = spec(R.drawable.code_24px, 0xFF306998, R.string.shortcut_icon_python);
    public static final FileIconSpec SMALI = spec(R.drawable.code_24px, 0xFF00897B, R.string.shortcut_icon_smali);
    public static final FileIconSpec JS = spec(R.drawable.code_24px, 0xFFF9A825, R.string.shortcut_icon_js);
    public static final FileIconSpec ELF = spec(R.drawable.terminal_24px, 0xFF37474F, R.string.shortcut_icon_elf);
    public static final FileIconSpec DISK = spec(R.drawable.ic_disk_drive_24px, 0xFF455A64, R.string.shortcut_icon_disk);
    public static final FileIconSpec DATABASE = spec(R.drawable.ic_database_24px, 0xFF00695C, R.string.shortcut_icon_database);
    public static final FileIconSpec FONT = spec(R.drawable.ic_font_aa_24px, 0xFFD84315, R.string.shortcut_icon_font);
    public static final FileIconSpec BINARY = spec(R.drawable.baseline_settings_24, 0xFF455A64, R.string.shortcut_icon_binary);
    public static final FileIconSpec PROTO = spec(R.drawable.ic_data_proto_24px, 0xFF4527A0, R.string.shortcut_icon_data);
    public static final FileIconSpec DOCUMENT = spec(R.drawable.ic_office_doc_24px, 0xFF1565C0, R.string.shortcut_icon_document);
    public static final FileIconSpec SHEET = spec(R.drawable.ic_office_sheet_24px, 0xFF2E7D32, R.string.shortcut_icon_sheet);
    public static final FileIconSpec SLIDE = spec(R.drawable.ic_office_slide_24px, 0xFFE65100, R.string.shortcut_icon_slide);
    public static final FileIconSpec SCRIPT = spec(R.drawable.terminal_24px, 0xFF283593, R.string.shortcut_icon_script);
    public static final FileIconSpec BACKUP = spec(R.drawable.ic_history, 0xFF5D4037, R.string.shortcut_icon_backup);
    public static final FileIconSpec CERTIFICATE = spec(R.drawable.ic_certificate_seal_24px, 0xFFF57F17, R.string.shortcut_icon_certificate);
    public static final FileIconSpec FILE = spec(R.drawable.baseline_insert_drive_file_24, 0xFF424242, R.string.file);

    private static FileIconSpec spec(int glyph, int color, int label) { return new FileIconSpec(glyph, color, Color.WHITE, label); }

    public static List<FileIconSpec> all() {
        return List.of(FOLDER, FILE, APK, IMAGE, VIDEO, RIVE, AUDIO, DEX, ARSC, ARCHIVE, STICKER, PDF, TEXT,
                JAVA, KOTLIN, XML, JSON, PYTHON, SMALI, JS,
                ELF, DISK, DATABASE, FONT, BINARY, PROTO, DOCUMENT, SHEET, SLIDE, SCRIPT, BACKUP, CERTIFICATE);
    }

    /** Returns the distinct code/markup FileIconSpec for a dotted lowercase extension, or null. */
    public static FileIconSpec codeSpecForExt(String extWithDot) {
        if (extWithDot == null) return null;
        return switch (extWithDot) {
            case ".java" -> JAVA;
            case ".kt", ".kts" -> KOTLIN;
            case ".xml", ".axml", ".html", ".htm", ".xhtml" -> XML;
            case ".json", ".yaml", ".yml", ".toml" -> JSON;
            case ".py", ".pyw" -> PYTHON;
            case ".smali" -> SMALI;
            case ".js", ".mjs", ".cjs", ".ts", ".mts", ".jsx", ".tsx" -> JS;
            default -> null;
        };
    }

    public static FileIconSpec forPath(String path, boolean directory) {
        return forPath(path, directory, 0);
    }

    public static FileIconSpec forPath(String path, boolean directory, int theme) {
        if (directory) return FOLDER;
        String extension = "." + FilenameUtils.getExtension(path).toLowerCase(Locale.ROOT);
        if (StoragePathChecks.isApkLikeExt(extension))
            return List.of(".apks", ".xapk", ".apkm", ".aspk").contains(extension) ? ARCHIVE : APK;
        if (FileUtils.matchExt(extension, FileUtils.IMAGE_EXTS)) return IMAGE;
        if (FileUtils.matchExt(extension, FileUtils.VIDEO_EXTS)) return VIDEO;
        if (".riv".equals(extension)) return RIVE;
        if (FileUtils.matchExt(extension, FileUtils.AUDIO_EXTS)) return AUDIO;
        if (FileUtils.matchExt(extension, FileUtils.ARCHIVE_EXTS)) return ARCHIVE;
        if (extension.equals(".pdf")) return PDF;
        if (extension.equals(".dex") || extension.equals(".mtcr") || extension.equals(".dexdiff")) return DEX;
        if (extension.equals(".arsc")) return ARSC;
        FileIconSpec codeSpec = codeSpecForExt(extension);
        if (codeSpec != null) return codeSpec;
        if (isDatabaseExt(extension)) return DATABASE;
        if (isFontExt(extension)) return FONT;
        if (isBinaryExt(extension)) return BINARY;
        if (isProtoExt(extension)) return PROTO;
        if (isWordExt(extension)) return DOCUMENT;
        if (isSheetExt(extension)) return SHEET;
        if (isSlideExt(extension)) return SLIDE;
        if (isScriptExt(extension)) return SCRIPT;
        if (isBackupExt(extension)) return BACKUP;
        if (isCertExt(extension)) return CERTIFICATE;
        if (FileUtils.matchExt(extension, FileUtils.TEXT_EXTS)) return TEXT;
        if (List.of(".img", ".iso", ".vdi", ".vhd", ".vhdx", ".vmdk", ".qcow2", ".ext4", ".wad", ".payload").contains(extension)
                || "payload.bin".equalsIgnoreCase(FilenameUtils.getName(path))) return DISK;
        if (FileUtils.isElf(path)) return ELF;
        return theme == R.style.Theme_MyApp_Light ? spec(FILE.glyph, 0xFF616161, R.string.file) : FILE;
    }

    public static boolean isDatabaseExt(String ext) {
        return ".db".equals(ext) || ".sqlite".equals(ext) || ".sqlite3".equals(ext)
                || ".db-wal".equals(ext) || ".db-shm".equals(ext) || ".db-journal".equals(ext)
                || ".workdb".equals(ext) || ".workdb-wal".equals(ext) || ".workdb-shm".equals(ext)
                || ".ldb".equals(ext) || ".dbf".equals(ext) || ".mdb".equals(ext) || ".accdb".equals(ext)
                || ".rdb".equals(ext) || ".realm".equals(ext) || ".kdbx".equals(ext)
                || ".wallet".equals(ext) || ".keychain".equals(ext);
    }

    public static boolean isFontExt(String ext) {
        return ".ttf".equals(ext) || ".otf".equals(ext) || ".woff".equals(ext) || ".woff2".equals(ext) || ".ttc".equals(ext);
    }

    public static boolean isBinaryExt(String ext) {
        return ".so".equals(ext) || ".bin".equals(ext) || ".dat".equals(ext) || ".vdex".equals(ext)
                || ".odex".equals(ext) || ".art".equals(ext) || ".o".equals(ext) || ".dylib".equals(ext) || ".dll".equals(ext)
                || ".binproto".equals(ext) || ".binwalk".equals(ext) || ".bios".equals(ext) || ".rom".equals(ext)
                || ".dtbo".equals(ext) || ".vbmeta".equals(ext) || ".sparse".equals(ext) || ".chd".equals(ext)
                || ".cso".equals(ext) || ".pbp".equals(ext) || ".gb".equals(ext) || ".gba".equals(ext)
                || ".gbc".equals(ext) || ".nds".equals(ext) || ".nes".equals(ext) || ".n64".equals(ext)
                || ".z64".equals(ext) || ".sfc".equals(ext) || ".smc".equals(ext) || ".oat".equals(ext)
                || ".pyc".equals(ext) || ".wasm".equals(ext) || ".tflite".equals(ext) || ".onnx".equals(ext)
                || ".h5".equals(ext) || ".mat".equals(ext) || ".msgpack".equals(ext) || ".pcap".equals(ext)
                || ".pcapng".equals(ext) || ".cap".equals(ext) || ".snoop".equals(ext) || ".trace".equals(ext)
                || ".hprof".equals(ext) || ".shm".equals(ext) || ".wal".equals(ext) || ".seed".equals(ext)
                || ".xpo".equals(ext) || ".crypt14".equals(ext) || ".crypt15".equals(ext);
    }

    public static boolean isProtoExt(String ext) {
        return ".pb".equals(ext) || ".proto".equals(ext) || ".preferences_pb".equals(ext) || ".pma".equals(ext) || ".bson".equals(ext)
                || ".parquet".equals(ext) || ".arrow".equals(ext) || ".avro".equals(ext);
    }

    public static boolean isWordExt(String ext) {
        return ".doc".equals(ext) || ".docx".equals(ext) || ".odt".equals(ext) || ".rtf".equals(ext)
                || ".fb2".equals(ext) || ".mobi".equals(ext) || ".azw3".equals(ext);
    }

    public static boolean isSheetExt(String ext) {
        return ".xls".equals(ext) || ".xlsx".equals(ext) || ".csv".equals(ext) || ".ods".equals(ext) || ".tsv".equals(ext);
    }

    public static boolean isSlideExt(String ext) {
        return ".ppt".equals(ext) || ".pptx".equals(ext) || ".odp".equals(ext);
    }

    public static boolean isScriptExt(String ext) {
        return ".sh".equals(ext) || ".bash".equals(ext) || ".py".equals(ext) || ".c".equals(ext)
                || ".cpp".equals(ext) || ".h".equals(ext) || ".hpp".equals(ext) || ".cs".equals(ext)
                || ".rs".equals(ext) || ".go".equals(ext) || ".lua".equals(ext);
    }

    public static boolean isBackupExt(String ext) {
        return ".bak".equals(ext) || ".backup".equals(ext) || ".old".equals(ext) || ".orig".equals(ext) || ".save".equals(ext);
    }

    public static boolean isCertExt(String ext) {
        return ".pem".equals(ext) || ".crt".equals(ext) || ".cer".equals(ext) || ".key".equals(ext)
                || ".keystore".equals(ext) || ".jks".equals(ext) || ".bks".equals(ext) || ".der".equals(ext) || ".p12".equals(ext) || ".pfx".equals(ext)
                || ".asc".equals(ext) || ".gpg".equals(ext) || ".csr".equals(ext) || ".crl".equals(ext)
                || ".sig".equals(ext) || ".idsig".equals(ext) || ".pub".equals(ext) || ".p8".equals(ext) || ".pk8".equals(ext);
    }

    /** Semantic key used by theme packs to override this icon. Every
     *  {@link #all()} entry resolves to a distinct
     *  {@link ThemePackContracts#ICON_KINDS} key; only FILE intentionally
     *  doubles as the generic fallback. */
    public String iconKey() {
        if (this == FOLDER) return "folder";
        if (this == APK) return "apk";
        if (this == IMAGE) return "image";
        if (this == VIDEO) return "video";
        if (this == RIVE) return "rive";
        if (this == AUDIO) return "audio";
        if (this == ARSC) return "arsc";
        if (this == DEX) return "dex";
        if (this == ARCHIVE) return "archive";
        if (this == STICKER) return "sticker";
        if (this == PDF) return "pdf";
        if (this == TEXT) return "text";
        if (this == JAVA) return "java";
        if (this == KOTLIN) return "kotlin";
        if (this == XML) return "xml";
        if (this == JSON) return "json";
        if (this == PYTHON) return "python";
        if (this == SMALI) return "smali";
        if (this == JS) return "js";
        if (this == ELF) return "elf";
        if (this == DISK) return "disk";
        if (this == DATABASE) return "database";
        if (this == FONT) return "font";
        if (this == BINARY) return "binary";
        if (this == PROTO) return "proto";
        if (this == DOCUMENT) return "document";
        if (this == SHEET) return "sheet";
        if (this == SLIDE) return "slide";
        if (this == SCRIPT) return "script";
        if (this == BACKUP) return "backup";
        if (this == CERTIFICATE) return "certificate";
        return "file";
    }

    /**
     * Resolves an optional pack icon for {@code key}, preferring the
     * current dark/light variant and falling back to the base key. Returns
     * null when no active pack supplies it (or the file is unusable).
     */
    public static File packIconFile(Context context, String key) {
        if (context == null || key == null) return null;
        ThemePacks.Snapshot pack = ThemePacks.active(context);
        if (pack == null || pack.iconFiles == null || pack.iconFiles.isEmpty()) return null;
        String variant = ThemeRegistry.isDarkTheme(context) ? key + "_dark" : key + "_light";
        File file = pack.iconFiles.get(variant);
        if (file == null) file = pack.iconFiles.get(key);
        return file != null && file.isFile() ? file : null;
    }

    /** Cached immutable pack bitmaps keyed by absolute path + mtime. Never recycled. */
    private static final LruCache<String, Bitmap> PACK_BITMAPS = new LruCache<>(24);

    /** Decodes (and caches) an optional pack icon as a shared, immutable Bitmap, or null.
     *  Public: bookmark-shortcut rendering lives in {@code feature.files}. */
    public static Bitmap packBitmap(Context context, String key) {
        File file = packIconFile(context, key);
        if (file == null) return null;
        String cacheKey = file.getAbsolutePath() + '@' + file.lastModified();
        Bitmap cached = PACK_BITMAPS.get(cacheKey);
        if (cached != null) return cached;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
            if (bitmap == null) return null;
            PACK_BITMAPS.put(cacheKey, bitmap);
            return bitmap;
        } catch (Exception | OutOfMemoryError ignored) {
            return null;
        }
    }

    /**
     * Returns a fresh drawable from an active pack for {@code key}, or
     * {@code fallback} when no pack supplies it. Consumers keep their exact
     * built-in appearance by default while allowing an optional override.
     * Each call creates a new drawable so shared bitmap state is never
     * mutated.
     */
    public static Drawable packOverlay(Context context, String key, Drawable fallback) {
        Bitmap bitmap = packBitmap(context, key);
        return bitmap != null ? new BitmapDrawable(context.getResources(), bitmap) : fallback;
    }

    /** Convenience overlay for a resource id fallback, resolved with the current theme. */
    public static Drawable packOverlay(Context context, String key, int fallbackRes) {
        Drawable fallback = ResourcesCompat.getDrawable(context.getResources(), fallbackRes, context.getTheme());
        return packOverlay(context, key, fallback);
    }

    /** Drawable for this spec: a pack PNG when the active pack overrides this
     *  key, otherwise the built-in Classic/Modern/3D rendering (preference-driven). */
    public Drawable drawable(Context context) {
        Bitmap pack = packBitmap(context, iconKey());
        if (pack != null) return new BitmapDrawable(context.getResources(), pack);
        return FileIconArt.drawable(context, this);
    }

    /** Drawable for this spec with an optional dotted extension used in Modern mode. */
    public Drawable drawable(Context context, @Nullable String extWithDot) {
        Bitmap pack = packBitmap(context, iconKey());
        if (pack != null) return new BitmapDrawable(context.getResources(), pack);
        if (this != FOLDER && UiPrefs.ICON_STYLE_MODERN.equals(UiPrefs.fileIconStyle(context))) {
            return FileIconModernArt.drawableForExtension(context, this, extWithDot);
        }
        return FileIconArt.drawable(context, this);
    }

    /** Resolves {@link #forPath(String, boolean, int)} and renders it with its extension badge in Modern mode. */
    public static Drawable drawableForPath(Context context, @Nullable String path, boolean directory, int theme) {
        FileIconSpec spec = forPath(path, directory, theme);
        if (directory || path == null) return spec.drawable(context);
        String ext = FilenameUtils.getExtension(path);
        String extWithDot = (ext == null || ext.isEmpty()) ? null : "." + ext.toLowerCase(Locale.ROOT);
        return spec.drawable(context, extWithDot);
    }

    /**
     * Parent ("..") row icon: a pack may override with the "parent_folder"
     * key; otherwise the built-in parent folder rendering applies.
     */
    public static Drawable parentDrawable(Context context) {
        Bitmap pack = packBitmap(context, "parent_folder");
        if (pack != null) return new BitmapDrawable(context.getResources(), pack);
        return FileIconArt.parentFolderDrawable(context);
    }

    /** Classic flat vector tile drawable used when 3D icons preference is disabled. */
    public Drawable flatDrawable(Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        // PDF keeps its own white-page artwork: tinting the old glyph white on
        // the crimson tile erased the "PDF" cutout and read as a white square.
        if (this == PDF) return new PdfIconDrawable(density);
        GradientDrawable backgroundDrawable = new GradientDrawable();
        backgroundDrawable.setCornerRadius(6 * density);
        int tile = background;
        if (glyph == R.drawable.ic_folder_mt) {
            tile = ThemeRegistry.packColor(context, "folder_icon_bg", 0xFF252525);
        } else if (glyph == R.drawable.baseline_insert_drive_file_24) {
            tile = ThemeRegistry.packColor(context, "file_icon_bg", tile);
        }
        backgroundDrawable.setColor(tile);
        Drawable raw = ResourcesCompat.getDrawable(context.getResources(), glyph, context.getTheme());
        if (raw == null) return backgroundDrawable;
        Drawable icon = raw.mutate();
        DrawableCompat.setTint(icon, foreground);
        LayerDrawable layer = new LayerDrawable(new Drawable[]{backgroundDrawable, icon});
        int inset = Math.round(6 * density);
        layer.setLayerInset(1, inset, inset, inset, inset);
        return layer;
    }

    /** Classic flat parent folder ("..") drawable. */
    public static Drawable flatParentDrawable(Context context) {
        return FOLDER.flatDrawable(context);
    }
}
