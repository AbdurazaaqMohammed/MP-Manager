package io.github.abdurazaaqmohammed.ui.viewer;

import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.GradientDrawable;

/** Static value-mapping and shader helpers for {@link XmlDrawable}, moved verbatim. */
final class XmlDrawableOps {

    private XmlDrawableOps() {
    }

    static GradientDrawable.Orientation angleToOrientation(float angle) {
        float a = ((angle % 360) + 360) % 360;
        if (a >= 337.5f || a < 22.5f) return GradientDrawable.Orientation.LEFT_RIGHT;
        if (a < 67.5f) return GradientDrawable.Orientation.BL_TR;
        if (a < 112.5f) return GradientDrawable.Orientation.BOTTOM_TOP;
        if (a < 157.5f) return GradientDrawable.Orientation.BR_TL;
        if (a < 202.5f) return GradientDrawable.Orientation.RIGHT_LEFT;
        if (a < 247.5f) return GradientDrawable.Orientation.TR_BL;
        if (a < 292.5f) return GradientDrawable.Orientation.TOP_BOTTOM;
        return GradientDrawable.Orientation.TL_BR;
    }

    static void applyShader(DrawableResolver res, Paint paint, XmlNode grad) {
        if (grad == null) return;
        int start = res.color(grad.attr("startColor"), Color.TRANSPARENT);
        int end = res.color(grad.attr("endColor"), Color.TRANSPARENT);
        String centerRaw = grad.attr("centerColor");
        int[] colors = centerRaw == null ? new int[]{start, end}
                : new int[]{start, res.color(centerRaw, start), end};
        float sx = res.number(grad.attr("startX"), 0f);
        float sy = res.number(grad.attr("startY"), 0f);
        float ex = res.number(grad.attr("endX"), 0f);
        float ey = res.number(grad.attr("endY"), 0f);
        float cx = res.number(grad.attr("centerX"), 0f);
        float cy = res.number(grad.attr("centerY"), 0f);
        float radius = res.number(grad.attr("gradientRadius"), 1f);
        Shader.TileMode tile = tileFor(res.text(grad.attr("tileMode", "clamp")));
        String type = res.text(grad.attr("type", "linear"));
        try {
            if ("radial".equals(type)) {
                paint.setShader(new RadialGradient(cx, cy, Math.max(radius, 0.01f),
                        colors, null, tile));
            } else if ("sweep".equals(type)) {
                paint.setShader(new SweepGradient(cx, cy, colors, null));
            } else {
                paint.setShader(new LinearGradient(sx, sy, ex, ey, colors, null, tile));
            }
        } catch (Throwable ignored) {
        }
    }

    private static Shader.TileMode tileFor(String s) {
        if ("repeat".equals(s)) return Shader.TileMode.REPEAT;
        if ("mirror".equals(s)) return Shader.TileMode.MIRROR;
        return Shader.TileMode.CLAMP;
    }

    static Paint.Cap capFor(String s) {
        if ("round".equals(s)) return Paint.Cap.ROUND;
        if ("square".equals(s)) return Paint.Cap.SQUARE;
        return Paint.Cap.BUTT;
    }

    static Paint.Join joinFor(String s) {
        if ("round".equals(s)) return Paint.Join.ROUND;
        if ("bevel".equals(s)) return Paint.Join.BEVEL;
        return Paint.Join.MITER;
    }
}
