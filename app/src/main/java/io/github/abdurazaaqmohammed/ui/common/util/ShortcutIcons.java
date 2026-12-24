package io.github.abdurazaaqmohammed.ui.common.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Build;

import androidx.annotation.DrawableRes;
import androidx.annotation.RequiresApi;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.preference.PreferenceManager;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/**
 * Renders adaptive launcher shortcut icons with the active Material 3 theme colors
 * and an optional bottom-end app icon badge.
 */
public final class ShortcutIcons {

    public static final String PREF_APP_BADGE = "shortcut_app_badge";
    private static final int DEFAULT_BG_COLOR = 0xFF004F56;
    private static final int DEFAULT_FG_COLOR = 0xFF9DF0FB;

    private ShortcutIcons() {}

    public static boolean showAppBadge(Context context) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(context)
                    .getBoolean(PREF_APP_BADGE, true);
        } catch (Exception e) {
            return true;
        }
    }

    public static void setShowAppBadge(Context context, boolean enabled) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean(PREF_APP_BADGE, enabled).apply();
    }

    /** Resolves the shortcut icon background color from the caller's live theme. */
    public static int resolveBgColor(Context context) {
        int primaryBg = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorPrimaryContainer, DEFAULT_BG_COLOR);
        if (shouldUseSecondaryInDark(context, primaryBg)) {
            return MaterialColors.getColor(
                    context, com.google.android.material.R.attr.colorSecondaryContainer, primaryBg);
        }
        return primaryBg;
    }

    /** Resolves the shortcut icon foreground color from the caller's live theme. */
    public static int resolveFgColor(Context context) {
        int primaryBg = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorPrimaryContainer, DEFAULT_BG_COLOR);
        if (shouldUseSecondaryInDark(context, primaryBg)) {
            return MaterialColors.getColor(
                    context, com.google.android.material.R.attr.colorOnSecondaryContainer, DEFAULT_FG_COLOR);
        }
        return MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOnPrimaryContainer, DEFAULT_FG_COLOR);
    }

    private static boolean shouldUseSecondaryInDark(Context context, int bgColor) {
        return ThemeRegistry.isDarkTheme(context) && ColorUtils.calculateLuminance(bgColor) > 0.45;
    }

    @RequiresApi(Build.VERSION_CODES.O)
    public static Icon create(Context context, @DrawableRes int glyphRes, @DrawableRes int appBadgeRes) {
        return create(context, glyphRes, appBadgeRes,
                resolveBgColor(context), resolveFgColor(context), showAppBadge(context));
    }

    @RequiresApi(Build.VERSION_CODES.O)
    public static Icon create(
            Context context,
            @DrawableRes int glyphRes,
            @DrawableRes int appBadgeRes,
            int bgColor,
            int fgColor,
            boolean withAppBadge) {
        return Icon.createWithAdaptiveBitmap(
                renderBitmap(context, glyphRes, appBadgeRes, bgColor, fgColor, withAppBadge));
    }

    public static Bitmap renderBitmap(
            Context context,
            @DrawableRes int glyphRes,
            @DrawableRes int appBadgeRes,
            boolean withAppBadge) {
        return renderBitmap(context, glyphRes, appBadgeRes,
                resolveBgColor(context), resolveFgColor(context), withAppBadge);
    }

    public static Bitmap renderBitmap(
            Context context,
            @DrawableRes int glyphRes,
            @DrawableRes int appBadgeRes,
            int bgColor,
            int fgColor,
            boolean withAppBadge) {
        final int size = 324;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(bgColor);

        boolean drawBadge = withAppBadge && appBadgeRes != 0;
        Drawable glyph = ContextCompat.getDrawable(context, glyphRes);
        if (glyph != null) {
            glyph = DrawableCompat.wrap(glyph.mutate());
            DrawableCompat.setTint(glyph, fgColor);
            DrawableCompat.setTintMode(glyph, PorterDuff.Mode.SRC_IN);
            if (drawBadge) {
                glyph.setBounds(98, 98, 202, 202);
            } else {
                glyph.setBounds(104, 104, 220, 220);
            }
            glyph.draw(canvas);
        }

        if (drawBadge) {
            float cx = 212f;
            float cy = 212f;

            Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(bgColor);
            canvas.drawCircle(cx, cy, 39f, fillPaint);

            fillPaint.setColor(Color.WHITE);
            canvas.drawCircle(cx, cy, 34f, fillPaint);

            Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(1.5f);
            borderPaint.setColor(0x26000000);
            canvas.drawCircle(cx, cy, 33.25f, borderPaint);

            Drawable badge = ContextCompat.getDrawable(context, appBadgeRes);
            if (badge != null) {
                badge = badge.mutate();
                badge.setBounds(190, 190, 234, 234);
                badge.draw(canvas);
            }
        }

        return bitmap;
    }
}
