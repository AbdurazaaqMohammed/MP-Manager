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
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.preference.PreferenceManager;

import com.google.android.material.color.MaterialColors;

/**
 * Renders adaptive launcher shortcut icons with the active Material 3 theme colors
 * and an optional bottom-end app icon badge.
 */
public final class ShortcutIcons {

    public static final String PREF_APP_BADGE = "shortcut_app_badge";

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

    @RequiresApi(Build.VERSION_CODES.O)
    public static Icon create(Context context, @DrawableRes int glyphRes, @DrawableRes int appBadgeRes) {
        return Icon.createWithAdaptiveBitmap(
                renderBitmap(context, glyphRes, appBadgeRes, showAppBadge(context)));
    }

    public static Bitmap renderBitmap(
            Context context,
            @DrawableRes int glyphRes,
            @DrawableRes int appBadgeRes,
            boolean withAppBadge) {
        final int size = 324;
        int bgColor = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorPrimaryContainer, 0xFF004F56);
        int fgColor = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOnPrimaryContainer, 0xFF9DF0FB);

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
