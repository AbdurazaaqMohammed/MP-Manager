package io.github.abdurazaaqmohammed.ui.common.icon;

import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.LruCache;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.drawable.DrawableCompat;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/**
 * Renders the "Modern" file icon mode with a colored rounded tile, an official
 * filled Google Material Symbol glyph, and a darker tonal extension strip.
 */
public final class FileIconModernArt {

    private static final int FG_GLYPH_COLOR = 0xFFF2F5F8;
    private static final int FG_TEXT_COLOR = 0xFFFFFFFF;
    private static final LruCache<String, Bitmap> BITMAP_CACHE = new LruCache<>(256);

    enum Hue {
        FOLDER(0xFF4E5257, 0xFF242528),
        BLUE(0xFF294B78, 0xFF294B78),
        BRONZE(0xFF6B4A31, 0xFF6B4A31),
        SAGE(0xFF245743, 0xFF245743),
        CORAL(0xFF78363B, 0xFF78363B),
        SLATE(0xFF3E4852, 0xFF3E4852);

        final int lightTile;
        final int darkTile;

        Hue(int lightTile, int darkTile) {
            this.lightTile = lightTile;
            this.darkTile = darkTile;
        }
    }

    record Recipe(@NonNull Hue hue, @DrawableRes int glyphRes, @Nullable String defaultBadge) {
    }

    private static final Recipe DEFAULT_RECIPE =
            new Recipe(Hue.SLATE, R.drawable.ic_ms_draft_24, null);
    private static final Map<FileIconSpec, Recipe> RECIPES = new IdentityHashMap<>();
    private static final Map<String, String> ALIAS_BADGES = new HashMap<>();

    static {
        RECIPES.put(FileIconSpec.FOLDER, new Recipe(Hue.FOLDER, R.drawable.ic_ms_folder_24, null));
        RECIPES.put(FileIconSpec.TEXT, new Recipe(Hue.BLUE, R.drawable.ic_ms_description_24, "TXT"));
        RECIPES.put(FileIconSpec.DOCUMENT, new Recipe(Hue.BLUE, R.drawable.ic_ms_article_24, "DOC"));
        RECIPES.put(FileIconSpec.XML, new Recipe(Hue.BLUE, R.drawable.ic_ms_code_24, "XML"));
        RECIPES.put(FileIconSpec.KOTLIN, new Recipe(Hue.BLUE, R.drawable.ic_ms_sdk_24, "KT"));
        RECIPES.put(FileIconSpec.PYTHON, new Recipe(Hue.BLUE, R.drawable.ic_ms_code_24, "PY"));
        RECIPES.put(FileIconSpec.JS, new Recipe(Hue.BLUE, R.drawable.ic_ms_code_24, "JS"));
        RECIPES.put(FileIconSpec.SCRIPT, new Recipe(Hue.BLUE, R.drawable.ic_ms_terminal_24, "SH"));
        RECIPES.put(FileIconSpec.PROTO, new Recipe(Hue.BLUE, R.drawable.ic_ms_hub_24, "PB"));
        RECIPES.put(FileIconSpec.ARCHIVE, new Recipe(Hue.BRONZE, R.drawable.ic_ms_folder_zip_24, "ZIP"));
        RECIPES.put(FileIconSpec.JAVA, new Recipe(Hue.BRONZE, R.drawable.ic_ms_deployed_code_24, "JAVA"));
        RECIPES.put(FileIconSpec.BACKUP, new Recipe(Hue.BRONZE, R.drawable.ic_ms_history_24, "BAK"));
        RECIPES.put(FileIconSpec.ARSC, new Recipe(Hue.BRONZE, R.drawable.ic_ms_layers_24, "ARSC"));
        RECIPES.put(FileIconSpec.CERTIFICATE, new Recipe(Hue.BRONZE, R.drawable.ic_ms_verified_24, "CERT"));
        RECIPES.put(FileIconSpec.APK, new Recipe(Hue.SAGE, R.drawable.ic_ms_android_24, "APK"));
        RECIPES.put(FileIconSpec.SHEET, new Recipe(Hue.SAGE, R.drawable.ic_ms_grid_view_24, "XLS"));
        RECIPES.put(FileIconSpec.JSON, new Recipe(Hue.SAGE, R.drawable.ic_ms_data_object_24, "JSON"));
        RECIPES.put(FileIconSpec.AUDIO, new Recipe(Hue.SAGE, R.drawable.ic_ms_music_note_24, "AUD"));
        RECIPES.put(FileIconSpec.DATABASE, new Recipe(Hue.SAGE, R.drawable.ic_ms_database_24, "DB"));
        RECIPES.put(FileIconSpec.SMALI, new Recipe(Hue.SAGE, R.drawable.ic_ms_sdk_24, "SML"));
        RECIPES.put(FileIconSpec.DEX, new Recipe(Hue.SAGE, R.drawable.ic_ms_deployed_code_24, "DEX"));
        RECIPES.put(FileIconSpec.STICKER, new Recipe(Hue.SAGE, R.drawable.ic_ms_star_24, "STK"));
        RECIPES.put(FileIconSpec.PDF, new Recipe(Hue.CORAL, R.drawable.ic_ms_article_24, "PDF"));
        RECIPES.put(FileIconSpec.VIDEO, new Recipe(Hue.CORAL, R.drawable.ic_ms_play_circle_24, "VID"));
        RECIPES.put(FileIconSpec.IMAGE, new Recipe(Hue.CORAL, R.drawable.ic_ms_image_24, "IMG"));
        RECIPES.put(FileIconSpec.SLIDE, new Recipe(Hue.CORAL, R.drawable.ic_ms_slideshow_24, "PPT"));
        RECIPES.put(FileIconSpec.FONT, new Recipe(Hue.CORAL, R.drawable.ic_ms_font_download_24, "FONT"));
        RECIPES.put(FileIconSpec.RIVE, new Recipe(Hue.CORAL, R.drawable.ic_ms_play_circle_24, "RIV"));
        RECIPES.put(FileIconSpec.DISK, new Recipe(Hue.SLATE, R.drawable.ic_ms_hard_drive_24, "IMG"));
        RECIPES.put(FileIconSpec.BINARY, new Recipe(Hue.SLATE, R.drawable.ic_ms_memory_24, "BIN"));
        RECIPES.put(FileIconSpec.ELF, new Recipe(Hue.SLATE, R.drawable.ic_ms_terminal_24, "ELF"));
        RECIPES.put(FileIconSpec.FILE, DEFAULT_RECIPE);

        ALIAS_BADGES.put("smali", "SML");
        ALIAS_BADGES.put("kotlin", "KT");
        ALIAS_BADGES.put("sqlite", "SQL");
        ALIAS_BADGES.put("sqlite3", "SQL");
        ALIAS_BADGES.put("torrent", "TOR");
        ALIAS_BADGES.put("backup", "BAK");
        ALIAS_BADGES.put("gradle", "GRDL");
        ALIAS_BADGES.put("properties", "PROP");
        ALIAS_BADGES.put("keystore", "KEY");
        ALIAS_BADGES.put("proto", "PB");
        ALIAS_BADGES.put("preferences_pb", "PB");
        ALIAS_BADGES.put("patch", "DIFF");
        ALIAS_BADGES.put("swift", "SWFT");
        ALIAS_BADGES.put("class", "CLS");
        ALIAS_BADGES.put("shell", "SH");
        ALIAS_BADGES.put("python", "PY");
        ALIAS_BADGES.put("javascript", "JS");
        ALIAS_BADGES.put("typescript", "TS");
        ALIAS_BADGES.put("markdown", "MD");
        ALIAS_BADGES.put("desktop", "DSK");
        ALIAS_BADGES.put("appimage", "APP");
        ALIAS_BADGES.put("unitypackage", "UPKG");
        ALIAS_BADGES.put("squashfs", "SQFS");
        ALIAS_BADGES.put("payload", "IMG");
        ALIAS_BADGES.put("dexdiff", "DEX");
        ALIAS_BADGES.put("crypt14", "CRPT");
        ALIAS_BADGES.put("crypt15", "CRPT");
        ALIAS_BADGES.put("pcapng", "PCAP");
        ALIAS_BADGES.put("xhtml", "HTML");
        ALIAS_BADGES.put("jpeg", "JPG");
        ALIAS_BADGES.put("tiff", "TIF");
        ALIAS_BADGES.put("mpeg", "MPG");
        ALIAS_BADGES.put("woff2", "WOF2");
    }

    private FileIconModernArt() {
    }

    /** Clears cached Modern bitmaps when icon style or theme changes. */
    public static void clearCache() {
        BITMAP_CACHE.evictAll();
    }

    /** Returns the Modern recipe for {@code spec}, or {@link FileIconSpec#FILE} if absent. */
    @NonNull
    static Recipe recipeFor(@Nullable FileIconSpec spec) {
        if (spec == null) {
            return DEFAULT_RECIPE;
        }
        Recipe recipe = RECIPES.get(spec);
        return recipe != null ? recipe : DEFAULT_RECIPE;
    }

    /**
     * Resolves the uppercase extension strip label for a Modern icon.
     * Returns {@code null} for folders or when no readable badge applies.
     */
    @Nullable
    public static String badgeFor(@Nullable FileIconSpec spec, @Nullable String extWithDot) {
        if (spec == FileIconSpec.FOLDER) {
            return null;
        }
        Recipe recipe = recipeFor(spec);
        String ext = normalizeExt(extWithDot);
        if (!ext.isEmpty()) {
            String alias = ALIAS_BADGES.get(ext);
            if (alias != null) {
                return alias;
            }
            if (ext.length() <= 4 && isAsciiAlnum(ext)) {
                return ext.toUpperCase(Locale.ROOT);
            }
        }
        return recipe.defaultBadge();
    }

    /** Returns a Modern drawable for {@code spec} (with optional parent folder arrow). */
    public static Drawable drawable(Context context, FileIconSpec spec, boolean parentUp) {
        return renderCached(context, spec, parentUp, badgeFor(spec, null));
    }

    /** Returns a Modern drawable for {@code spec} with an extension strip for {@code extWithDot}. */
    public static Drawable drawableForExtension(Context context, FileIconSpec spec, @Nullable String extWithDot) {
        return renderCached(context, spec, false, badgeFor(spec, extWithDot));
    }

    /** Draws a Modern icon directly onto {@code canvas} within {@code sizePx}. */
    public static void drawToCanvas(Context context, Canvas canvas, FileIconSpec spec,
                                    boolean parentUp, float sizePx,
                                    boolean includeCardBg, int customCardBg) {
        if (canvas == null || spec == null || sizePx <= 0f) {
            return;
        }
        boolean dark = ThemeRegistry.isDarkTheme(context);
        Integer packFolder = ThemeRegistry.packColorOrNull(context, "folder_icon_bg");
        Integer packFile = ThemeRegistry.packColorOrNull(context, "file_icon_bg");
        String badge = badgeFor(spec, null);

        int save = canvas.save();
        if (includeCardBg && customCardBg != spec.background()) {
            float rad = sizePx * 0.20f;
            canvas.drawRoundRect(new RectF(sizePx * 0.02f, sizePx * 0.02f,
                    sizePx * 0.98f, sizePx * 0.98f), rad, rad, fillPaint(customCardBg));
            canvas.translate(sizePx * 0.10f, sizePx * 0.10f);
            canvas.scale(0.8f, 0.8f);
        }
        render(context, canvas, sizePx, spec, parentUp, badge, dark, packFolder, packFile);
        canvas.restoreToCount(save);
    }

    private static Drawable renderCached(Context context, FileIconSpec spec, boolean parentUp, @Nullable String badge) {
        Resources res = context.getResources();
        float density = Math.max(1f, res.getDisplayMetrics().density);
        int sizePx = Math.min(192, Math.max(96, Math.round(48f * density)));
        boolean dark = ThemeRegistry.isDarkTheme(context);
        Integer packFolder = ThemeRegistry.packColorOrNull(context, "folder_icon_bg");
        Integer packFile = ThemeRegistry.packColorOrNull(context, "file_icon_bg");

        String key = (spec == null ? "file" : spec.iconKey())
                + '|' + (parentUp ? 'U' : '-')
                + '|' + (badge == null ? "" : badge)
                + '|' + (dark ? 'D' : 'L')
                + '|' + sizePx
                + '|' + (packFolder == null ? "-" : Integer.toHexString(packFolder))
                + '|' + (packFile == null ? "-" : Integer.toHexString(packFile));

        Bitmap bitmap = BITMAP_CACHE.get(key);
        if (bitmap == null || bitmap.isRecycled()) {
            bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
            bitmap.setDensity(res.getDisplayMetrics().densityDpi);
            Canvas canvas = new Canvas(bitmap);
            render(context, canvas, sizePx, spec, parentUp, badge, dark, packFolder, packFile);
            BITMAP_CACHE.put(key, bitmap);
        }
        return new BitmapDrawable(res, bitmap);
    }

    private static void render(Context context, Canvas canvas, float sizePx,
                               @Nullable FileIconSpec spec, boolean parentUp, @Nullable String badge,
                               boolean dark, @Nullable Integer packFolder, @Nullable Integer packFile) {
        Recipe recipe = recipeFor(spec);
        int tileColor;
        if (spec == FileIconSpec.FOLDER && packFolder != null) {
            tileColor = packFolder | 0xFF000000;
        } else if (spec == FileIconSpec.FILE && packFile != null) {
            tileColor = packFile | 0xFF000000;
        } else {
            tileColor = dark ? recipe.hue().darkTile : recipe.hue().lightTile;
        }

        float inset = 0f;
        RectF tileRect = new RectF(inset, inset, sizePx - inset, sizePx - inset);
        float tileSize = tileRect.width();
        float radius = tileSize * 0.1875f;

        Path clipPath = new Path();
        clipPath.addRoundRect(tileRect, radius, radius, Path.Direction.CW);

        int save = canvas.save();
        canvas.clipPath(clipPath);
        canvas.drawRect(tileRect, fillPaint(tileColor));

        @DrawableRes int glyphRes = (spec == FileIconSpec.FOLDER && parentUp)
                ? R.drawable.ic_ms_folder_up_24
                : recipe.glyphRes();
        Drawable glyph = ResourcesCompat.getDrawable(context.getResources(), glyphRes, context.getTheme());

        boolean hasBadge = badge != null && !badge.isEmpty();
        if (!hasBadge) {
            drawCenteredGlyph(canvas, glyph, tileRect.centerX(), tileRect.centerY(),
                    Math.round(tileSize * 0.76f));
        } else {
            float stripTop = tileRect.top + tileSize * 0.709f;
            float upperCenterY = (tileRect.top + stripTop) * 0.50f;
            drawCenteredGlyph(canvas, glyph, tileRect.centerX(), upperCenterY,
                    Math.round(tileSize * 0.697f));

            int stripColor = ColorUtils.blendARGB(tileColor, Color.BLACK, 0.28f);
            int dividerColor = ColorUtils.blendARGB(tileColor, Color.BLACK, 0.38f);
            canvas.drawRect(tileRect.left, stripTop, tileRect.right, tileRect.bottom, fillPaint(stripColor));
            float dividerH = Math.max(1f, sizePx * 0.008f);
            canvas.drawRect(tileRect.left, stripTop, tileRect.right, stripTop + dividerH, fillPaint(dividerColor));

            Paint text = fillPaint(FG_TEXT_COLOR);
            text.setTypeface(Typeface.DEFAULT_BOLD);
            text.setTextAlign(Paint.Align.CENTER);
            text.setLetterSpacing(0.10f);
            float initialSize = tileSize * (badge.length() >= 4 ? 0.189f : 0.221f);
            text.setTextSize(initialSize);
            float maxWidth = tileSize * 0.80f;
            float measured = text.measureText(badge);
            if (measured > maxWidth) {
                text.setTextSize(initialSize * (maxWidth / measured));
            }
            Paint.FontMetrics fm = text.getFontMetrics();
            float stripCenterY = (stripTop + tileRect.bottom) * 0.5f;
            float baseline = stripCenterY - (fm.ascent + fm.descent) * 0.5f;
            // Offset half of the trailing letter spacing so glyphs stay centered.
            float xOffset = text.getLetterSpacing() * text.getTextSize() * 0.5f;
            canvas.drawText(badge, tileRect.centerX() + xOffset, baseline, text);
        }
        canvas.restoreToCount(save);

        if (spec == FileIconSpec.FOLDER && dark && packFolder == null) {
            float strokeW = Math.max(1f, sizePx * 0.008f);
            float half = strokeW * 0.5f;
            RectF rimRect = new RectF(tileRect.left + half, tileRect.top + half,
                    tileRect.right - half, tileRect.bottom - half);
            canvas.drawRoundRect(rimRect, Math.max(0f, radius - half), Math.max(0f, radius - half),
                    strokePaint(0x0EFFFFFF, strokeW));
        }
    }

    private static void drawCenteredGlyph(Canvas canvas, @Nullable Drawable raw,
                                          float cx, float cy, int sizePx) {
        if (raw == null || sizePx <= 0) {
            return;
        }
        Drawable icon = raw.mutate();
        DrawableCompat.setTint(icon, FG_GLYPH_COLOR);
        int left = Math.round(cx - sizePx * 0.5f);
        int top = Math.round(cy - sizePx * 0.5f);
        icon.setBounds(left, top, left + sizePx, top + sizePx);
        icon.draw(canvas);
    }

    private static String normalizeExt(@Nullable String extWithDot) {
        if (extWithDot == null) {
            return "";
        }
        String clean = extWithDot.trim().toLowerCase(Locale.ROOT);
        while (clean.startsWith(".")) {
            clean = clean.substring(1);
        }
        return clean;
    }

    private static boolean isAsciiAlnum(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean alnum = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
            if (!alnum) {
                return false;
            }
        }
        return true;
    }

    private static Paint fillPaint(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        return p;
    }

    private static Paint strokePaint(int color, float width) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        p.setColor(color);
        return p;
    }
}
