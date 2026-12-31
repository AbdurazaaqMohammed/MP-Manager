package io.github.abdurazaaqmohammed.ui.apk;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.google.android.material.chip.Chip;
import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.feature.apk.ApkPermissionAnalysis;
import io.github.abdurazaaqmohammed.feature.apk.ApkPermissionAnalysis.Risk;

/**
 * View styling for permission risk badges, cards, titles and filter chips.
 * Pure classification and text resolution live in
 * {@link ApkPermissionAnalysis}; this adapter keeps only theming concerns.
 */
public final class ApkPermissionAnalyzer {

    private ApkPermissionAnalyzer() {
    }

    private static boolean isLightSurface(@NonNull View view) {
        int surface = MaterialColors.getColor(view, com.google.android.material.R.attr.colorSurface, 0xFF121212);
        return MaterialColors.isColorLight(surface);
    }

    private static int getRiskAccentColor(@NonNull View view, @NonNull Risk risk) {
        boolean light = isLightSurface(view);
        switch (risk) {
            case HIGH:
                return light ? 0xFFB3261E : 0xFFFF8A80;
            case MEDIUM:
                return light ? 0xFFB25900 : 0xFFFFCC80;
            default:
                return light ? 0xFF1E7E34 : 0xFF81C784;
        }
    }

    public static void applyBadgeStyle(@NonNull TextView badge, @NonNull Risk risk) {
        Context ctx = badge.getContext();
        badge.setText(risk.getLabel(ctx));
        boolean light = isLightSurface(badge);
        int fg = getRiskAccentColor(badge, risk);
        int bg = applyAlpha(fg, light ? 0x1F : 0x2E);
        int stroke = applyAlpha(fg, light ? 0x55 : 0x66);
        badge.setTextColor(fg);
        float density = ctx.getResources().getDisplayMetrics().density;
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(100f * density);
        gd.setColor(bg);
        gd.setStroke(Math.max(1, Math.round(density)), stroke);
        badge.setBackground(gd);
    }

    public static void applyTitleColor(@NonNull TextView titleView, @NonNull Risk risk) {
        titleView.setTextColor(getRiskAccentColor(titleView, risk));
    }

    public static void applyCardBackground(@NonNull View card, @NonNull Risk risk) {
        Context ctx = card.getContext();
        boolean light = isLightSurface(card);
        int accent = getRiskAccentColor(card, risk);
        int fill = applyAlpha(accent, light ? 0x0E : 0x16);
        int stroke = applyAlpha(accent, light ? 0x38 : 0x46);
        float density = ctx.getResources().getDisplayMetrics().density;
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.RECTANGLE);
        gd.setCornerRadius(10f * density);
        gd.setColor(fill);
        gd.setStroke(Math.max(1, Math.round(density)), stroke);
        card.setBackground(gd);
    }

    public static void applyFilterChipStyle(@NonNull Chip chip, @NonNull Risk risk) {
        boolean light = isLightSurface(chip);
        int accent = getRiskAccentColor(chip, risk);
        chip.setTextColor(accent);
        chip.setCheckedIconTint(ColorStateList.valueOf(accent));
        chip.setChipStrokeColor(ColorStateList.valueOf(applyAlpha(accent, light ? 0x66 : 0x77)));
        ColorStateList bgStates = new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{applyAlpha(accent, light ? 0x26 : 0x38), applyAlpha(accent, light ? 0x0C : 0x14)}
        );
        chip.setChipBackgroundColor(bgStates);
    }

    private static int applyAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}
