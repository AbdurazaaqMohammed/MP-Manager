package io.github.abdurazaaqmohammed.ui.common.theme;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.color.utilities.Hct;
import com.google.android.material.color.utilities.SchemeMonochrome;
import com.google.android.material.color.utilities.TonalPalette;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.views.DialogScrollView;

/**
 * Picks the app's Material 3 color scheme: System wallpaper colors, achromatic
 * Monochrome, quick preset seeds, or a custom HCT hue with Soft, Tonal, or
 * Vibrant Monet style.
 */
@SuppressLint("RestrictedApi")
public final class ColorSchemeDialog {

    /** Tone samples for the preview strip, lightest to darkest. */
    private static final int[] PREVIEW_TONES = {95, 90, 80, 70, 60, 50, 40, 30, 20, 10};
    private static final float DEFAULT_CUSTOM_HUE = 195f;
    private static final double MIN_CHROMATIC_CHROMA = 8.0;
    private static final int MONOCHROME_SWATCH_COLOR = 0xFF666666;
    private static final int INDEX_SYSTEM = 0;
    private static final int INDEX_MONOCHROME = 1;
    private static final int SWATCH_COLUMNS = 4;

    private ColorSchemeDialog() { }

    /**
     * Shows the color scheme picker dialog.
     *
     * @param activity the hosting activity
     * @param onApplied callback run after a scheme is chosen and applied
     */
    public static void show(Activity activity, Runnable onApplied) {
        final boolean dynamicSupported = ThemePackPalette.supportsDynamicPalette();
        final String[][] presets = ThemeRegistry.ACCENT_PRESETS;
        final int customIndex = presets.length + 2;
        // 0 = System, 1 = Monochrome, 2..presets.length+1 = presets, customIndex = Custom (API 30+).
        final int[] current = {resolveSelected(presets, activity, dynamicSupported)};
        final String[] style = {ThemeRegistry.getMonetStyle(activity)};
        final float[] customHue = {loadCustomHue(activity)};

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context ctx = builder.getContext();

        LinearLayout dialogRoot = new LinearLayout(ctx);
        dialogRoot.setOrientation(LinearLayout.VERTICAL);
        int sidePad = UiButtons.dp(ctx, 18);

        TextView title = new TextView(ctx);
        title.setText(R.string.color_scheme_title);
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(MaterialColors.getColor(ctx,
                com.google.android.material.R.attr.colorOnSurface, 0));
        title.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_palette_wand, 0, 0, 0);
        title.setCompoundDrawablePadding(UiButtons.dp(ctx, 10));
        title.setPadding(sidePad, UiButtons.dp(ctx, 20), sidePad, UiButtons.dp(ctx, 12));
        AppFont.applyTo(title);
        dialogRoot.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        DialogScrollView scroller = new DialogScrollView(ctx);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(sidePad, UiButtons.dp(ctx, 4), sidePad, UiButtons.dp(ctx, 8));
        scroller.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dialogRoot.addView(scroller, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final LinearLayout swatchesGrid = new LinearLayout(ctx);
        swatchesGrid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams gridParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gridParams.topMargin = UiButtons.dp(ctx, 8);
        swatchesGrid.setLayoutParams(gridParams);

        final LinearLayout strip = new LinearLayout(ctx);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams stripParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiButtons.dp(ctx, 40));
        stripParams.topMargin = UiButtons.dp(ctx, 18);
        strip.setLayoutParams(stripParams);

        final MaterialButtonToggleGroup styleGroup = new MaterialButtonToggleGroup(ctx);
        styleGroup.setSingleSelection(true);
        styleGroup.setSelectionRequired(true);
        LinearLayout.LayoutParams styleParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        styleParams.topMargin = UiButtons.dp(ctx, 16);
        styleGroup.setLayoutParams(styleParams);

        int idSoft = View.generateViewId();
        int idTonal = View.generateViewId();
        int idVibrant = View.generateViewId();
        styleGroup.addView(buildStyleButton(ctx, idSoft, R.string.monet_style_soft));
        styleGroup.addView(buildStyleButton(ctx, idTonal, R.string.monet_style_tonal));
        styleGroup.addView(buildStyleButton(ctx, idVibrant, R.string.monet_style_vibrant));
        if (MonetPalette.STYLE_SOFT.equals(style[0])) {
            styleGroup.check(idSoft);
        } else if (MonetPalette.STYLE_VIBRANT.equals(style[0])) {
            styleGroup.check(idVibrant);
        } else {
            styleGroup.check(idTonal);
        }

        final LinearLayout customPanel = new LinearLayout(ctx);
        customPanel.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams customParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        customParams.topMargin = UiButtons.dp(ctx, 16);
        customPanel.setLayoutParams(customParams);

        LinearLayout hueHeader = new LinearLayout(ctx);
        hueHeader.setOrientation(LinearLayout.HORIZONTAL);
        hueHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView hueLabel = new TextView(ctx);
        hueLabel.setText(R.string.monet_hue_label);
        hueLabel.setTextSize(13f);
        hueLabel.setTextColor(MaterialColors.getColor(ctx,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
        AppFont.applyTo(hueLabel);
        hueHeader.addView(hueLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView hueValue = new TextView(ctx);
        hueValue.setTextSize(13f);
        hueValue.setTypeface(Typeface.DEFAULT_BOLD);
        hueValue.setTextColor(MaterialColors.getColor(ctx,
                com.google.android.material.R.attr.colorOnSurface, 0));
        AppFont.applyTo(hueValue);
        hueHeader.addView(hueValue, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        customPanel.addView(hueHeader, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final HctHueBarView hueBar = new HctHueBarView(ctx);
        hueBar.setPreviewChroma(MonetPalette.displayChroma(style[0]));
        hueBar.setHue(customHue[0]);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiButtons.dp(ctx, 48));
        barParams.topMargin = UiButtons.dp(ctx, 6);
        customPanel.addView(hueBar, barParams);

        final List<Float> historyHues = loadHistoryHues(ctx);
        final LinearLayout historyRow = new LinearLayout(ctx);
        historyRow.setOrientation(LinearLayout.HORIZONTAL);
        historyRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams histParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        histParams.gravity = Gravity.CENTER_HORIZONTAL;
        histParams.topMargin = UiButtons.dp(ctx, 8);
        if (!historyHues.isEmpty()) {
            customPanel.addView(historyRow, histParams);
        }

        int totalSwatches = dynamicSupported ? (presets.length + 3) : (presets.length + 2);
        final LinearLayout[] swatchCells = new LinearLayout[totalSwatches];

        final Runnable updateHueReadout = () ->
                hueValue.setText(String.format(Locale.US, "%d\u00B0", Math.round(customHue[0])));

        final Runnable refreshAll = () -> {
            boolean showStyle = dynamicSupported
                    && current[0] != INDEX_SYSTEM && current[0] != INDEX_MONOCHROME;
            styleGroup.setVisibility(showStyle ? View.VISIBLE : View.GONE);
            customPanel.setVisibility(
                    dynamicSupported && current[0] == customIndex ? View.VISIBLE : View.GONE);
            String effectiveStyle = dynamicSupported ? style[0] : MonetPalette.STYLE_TONAL;
            int liveCustomSeed = MonetPalette.canonicalSeedForHue(customHue[0], effectiveStyle);
            if (dynamicSupported) {
                hueBar.setPreviewChroma(MonetPalette.displayChroma(effectiveStyle));
                updateHueReadout.run();
                refreshHistoryDots(historyRow, historyHues, effectiveStyle, pickedHue -> {
                    customHue[0] = pickedHue;
                    hueBar.setHue(pickedHue);
                    updateHueReadout.run();
                    int seed = MonetPalette.canonicalSeedForHue(customHue[0], effectiveStyle);
                    refreshSwatches(swatchCells, presets, current[0], seed);
                    refreshStrip(strip, presets, current[0], seed, effectiveStyle);
                });
            }
            refreshSwatches(swatchCells, presets, current[0], liveCustomSeed);
            refreshStrip(strip, presets, current[0], liveCustomSeed, effectiveStyle);
        };

        hueBar.setOnHueChangedListener(() -> {
            customHue[0] = hueBar.getHue();
            updateHueReadout.run();
            if (current[0] == customIndex) {
                int liveCustomSeed = MonetPalette.canonicalSeedForHue(customHue[0], style[0]);
                refreshSwatches(swatchCells, presets, current[0], liveCustomSeed);
                refreshStrip(strip, presets, current[0], liveCustomSeed, style[0]);
            }
        });

        styleGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            if (checkedId == idSoft) {
                style[0] = MonetPalette.STYLE_SOFT;
            } else if (checkedId == idVibrant) {
                style[0] = MonetPalette.STYLE_VIBRANT;
            } else {
                style[0] = MonetPalette.STYLE_TONAL;
            }
            refreshAll.run();
        });

        LinearLayout currentRow = null;
        int rowSpacing = UiButtons.dp(ctx, 8);
        for (int i = 0; i < totalSwatches; i++) {
            if (i % SWATCH_COLUMNS == 0) {
                currentRow = new LinearLayout(ctx);
                currentRow.setOrientation(LinearLayout.HORIZONTAL);
                currentRow.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) rp.topMargin = rowSpacing;
                swatchesGrid.addView(currentRow, rp);
            }
            boolean isSystem = i == INDEX_SYSTEM;
            boolean isMono = i == INDEX_MONOCHROME;
            boolean isCustom = i == customIndex;
            String labelText = isSystem
                    ? ctx.getString(R.string.accent_follow_system)
                    : (isMono
                        ? ctx.getString(R.string.accent_monochrome)
                        : (isCustom
                            ? ctx.getString(R.string.accent_custom)
                            : ThemeRegistry.accentPresetLabel(ctx, presets[i - 2][0])));

            LinearLayout cell = new LinearLayout(ctx);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setFocusable(true);
            cell.setMinimumHeight(UiButtons.dp(ctx, 48));
            cell.setContentDescription(labelText);

            FrameLayout dotWrap = new FrameLayout(ctx);
            dotWrap.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, UiButtons.dp(ctx, 40)));
            cell.addView(dotWrap);

            TextView label = new TextView(ctx);
            label.setText(labelText);
            label.setTextSize(11f);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setTextColor(MaterialColors.getColor(ctx,
                    com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            AppFont.applyTo(label);
            cell.addView(label, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            final int index = i;
            cell.setOnClickListener(v -> {
                current[0] = index;
                refreshAll.run();
            });
            swatchCells[i] = cell;
            currentRow.addView(cell, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        int remainder = totalSwatches % SWATCH_COLUMNS;
        if (remainder != 0 && currentRow != null) {
            for (int s = remainder; s < SWATCH_COLUMNS; s++) {
                View spacer = new View(ctx);
                spacer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                currentRow.addView(spacer, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
        }

        root.addView(swatchesGrid);
        root.addView(strip);
        root.addView(styleGroup);
        root.addView(customPanel);

        refreshAll.run();

        builder.setTitle(null).setView(dialogRoot)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    int seed = dynamicSupported
                            ? MonetPalette.canonicalSeedForHue(customHue[0], style[0]) : 0;
                    applySelection(activity, presets, current[0], seed,
                            dynamicSupported ? style[0] : null);
                    if (onApplied != null) onApplied.run();
                })
                .setNegativeButton(android.R.string.cancel, null);
        AlertDialog dialog = builder.create();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
    }

    private interface HueCallback {
        void onHuePicked(float hue);
    }

    private static MaterialButton buildStyleButton(Context ctx, int id, int textRes) {
        MaterialButton btn = new MaterialButton(
                ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btn.setId(id);
        btn.setText(textRes);
        btn.setAllCaps(false);
        btn.setSingleLine(true);
        btn.setEllipsize(TextUtils.TruncateAt.END);
        btn.setMinimumHeight(UiButtons.dp(ctx, 48));
        btn.setMinHeight(UiButtons.dp(ctx, 48));
        btn.setInsetTop(0);
        btn.setInsetBottom(0);
        btn.setCornerRadius(UiButtons.dp(ctx, 24));
        int padH = UiButtons.dp(ctx, 8);
        btn.setPadding(padH, 0, padH, 0);
        btn.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        AppFont.applyTo(btn);
        return btn;
    }

    private static void applySelection(
            Context context, String[][] presets, int index, int customSeed, String monetStyle) {
        int customIndex = presets.length + 2;
        if (index == INDEX_SYSTEM) {
            ThemeRegistry.applyAccentToPalette(context, null, 0, monetStyle);
        } else if (index == INDEX_MONOCHROME) {
            ThemeRegistry.applyAccentToPalette(context, ThemeRegistry.ACCENT_MONOCHROME, 0, monetStyle);
        } else if (index == customIndex) {
            int opaque = customSeed | 0xFF000000;
            ThemeRegistry.pushAccentHistory(context, opaque);
            ThemeRegistry.applyAccentToPalette(context, "custom", opaque, monetStyle);
        } else {
            ThemeRegistry.applyAccentToPalette(context, "preset:" + presets[index - 2][0], 0, monetStyle);
        }
    }

    private static float loadCustomHue(Context context) {
        try {
            int saved = PreferenceManager.getDefaultSharedPreferences(context)
                    .getInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0);
            if (saved != 0) {
                Hct hct = Hct.fromInt(saved | 0xFF000000);
                if (hct.getChroma() >= MIN_CHROMATIC_CHROMA) {
                    return (float) hct.getHue();
                }
            }
        } catch (Exception ignored) {
        }
        return DEFAULT_CUSTOM_HUE;
    }

    private static List<Float> loadHistoryHues(Context context) {
        List<Float> hues = new ArrayList<>();
        for (int pastColor : ThemeRegistry.getAccentHistory(context)) {
            Hct hct = Hct.fromInt(pastColor | 0xFF000000);
            if (hct.getChroma() < MIN_CHROMATIC_CHROMA) continue;
            hues.add((float) hct.getHue());
        }
        return hues;
    }

    private static void refreshHistoryDots(
            LinearLayout row, List<Float> hues, String style, HueCallback onPick) {
        row.removeAllViews();
        if (hues.isEmpty()) return;
        Context ctx = row.getContext();
        int touchSz = UiButtons.dp(ctx, 48);
        int dotSz = UiButtons.dp(ctx, 28);
        for (float h : hues) {
            int seed = MonetPalette.canonicalSeedForHue(h, style);
            FrameLayout wrap = new FrameLayout(ctx);
            View dot = new View(ctx);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(seed);
            dot.setBackground(bg);
            dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            wrap.addView(dot, new FrameLayout.LayoutParams(dotSz, dotSz, Gravity.CENTER));
            wrap.setContentDescription(String.format(Locale.US, "%d\u00B0", Math.round(h)));
            wrap.setOnClickListener(v -> onPick.onHuePicked(h));
            row.addView(wrap, new LinearLayout.LayoutParams(touchSz, touchSz));
        }
    }

    private static int resolveSelected(String[][] presets, Context context, boolean dynamicSupported) {
        String current = null;
        try {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
            current = prefs.getString(ThemeRegistry.ACCENT_PREF_KEY, null);
        } catch (Exception ignored) {
        }
        if (current == null || current.isEmpty() || "follow".equals(current)) return INDEX_SYSTEM;
        if (ThemeRegistry.ACCENT_MONOCHROME.equalsIgnoreCase(current)) return INDEX_MONOCHROME;
        if ("custom".equalsIgnoreCase(current)) {
            if (dynamicSupported) return presets.length + 2;
            int saved = 0;
            try {
                saved = PreferenceManager.getDefaultSharedPreferences(context)
                        .getInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0);
            } catch (Exception ignored) {
            }
            return saved != 0 ? (ThemeRegistry.closestPresetIndex(saved) + 2) : INDEX_SYSTEM;
        }
        for (int i = 0; i < presets.length; i++) {
            if (("preset:" + presets[i][0]).equalsIgnoreCase(current)
                    || presets[i][0].equalsIgnoreCase(current)) return i + 2;
        }
        return INDEX_SYSTEM;
    }

    /** Rebuilds the swatch dots, selection rings, and check marks. */
    private static void refreshSwatches(LinearLayout[] cells, String[][] presets,
                                        int selected, int customArgb) {
        if (cells.length == 0) return;
        Context ctx = cells[0].getContext();
        int outline = MaterialColors.getColor(ctx,
                com.google.android.material.R.attr.colorOutline, 0x66808080);
        int onSurface = MaterialColors.getColor(ctx,
                com.google.android.material.R.attr.colorOnSurface, 0xFFFFFFFF);
        int customIndex = presets.length + 2;
        int dotSize = UiButtons.dp(ctx, 36);
        int checkSize = UiButtons.dp(ctx, 20);
        for (int i = 0; i < cells.length; i++) {
            FrameLayout wrap = (FrameLayout) cells[i].getChildAt(0);
            boolean isSystem = i == INDEX_SYSTEM;
            boolean isMono = i == INDEX_MONOCHROME;
            boolean isCustom = i == customIndex;
            int argb = isSystem ? 0
                    : (isMono ? MONOCHROME_SWATCH_COLOR
                    : (isCustom ? (customArgb | 0xFF000000) : parseArgb(presets[i - 2][1])));
            wrap.removeAllViews();

            View dot = new View(ctx);
            dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            GradientDrawable d = swatchDrawable(ctx, argb, isSystem);
            if (i == selected) {
                int ring = isSystem ? outline : (isMono ? onSurface : argb);
                d.setStroke(UiButtons.dp(ctx, 3), ring);
            } else if (isMono) {
                d.setStroke(UiButtons.dp(ctx, 1), outline);
            }
            dot.setBackground(d);
            wrap.addView(dot, new FrameLayout.LayoutParams(dotSize, dotSize, Gravity.CENTER));

            if (i == selected) {
                View check = new View(ctx);
                check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                check.setBackgroundResource(R.drawable.ic_scheme_check);
                wrap.addView(check, new FrameLayout.LayoutParams(checkSize, checkSize, Gravity.CENTER));
            }
        }
    }

    /** Rebuilds the 10-step tonal strip from the system, monochrome, or chosen seed and style. */
    private static void refreshStrip(LinearLayout strip, String[][] presets,
                                     int selected, int customArgb, String monetStyle) {
        strip.removeAllViews();
        Context ctx = strip.getContext();
        TonalPalette palette;
        if (selected == INDEX_MONOCHROME) {
            palette = new SchemeMonochrome(Hct.fromInt(0xFF000000), false, 0.0).primaryPalette;
        } else if (selected == INDEX_SYSTEM) {
            palette = MonetPalette.previewPrimaryPalette(resolveSystemSeed(ctx), MonetPalette.STYLE_TONAL);
        } else {
            int seed = selected == presets.length + 2
                    ? (customArgb | 0xFF000000)
                    : parseArgb(presets[selected - 2][1]);
            palette = MonetPalette.previewPrimaryPalette(seed, monetStyle);
        }
        fillStrip(strip, palette, PREVIEW_TONES);
    }

    private static int resolveSystemSeed(Context ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                return ContextCompat.getColor(ctx, android.R.color.system_accent1_500);
            } catch (Exception ignored) {
            }
        }
        return MaterialColors.getColor(ctx, androidx.appcompat.R.attr.colorPrimary,
                MonetPalette.canonicalSeedForHue(DEFAULT_CUSTOM_HUE, MonetPalette.STYLE_TONAL));
    }

    private static void fillStrip(LinearLayout strip, TonalPalette palette, int[] tones) {
        Context ctx = strip.getContext();
        int h = UiButtons.dp(ctx, 40);
        float radius = UiButtons.dp(ctx, 20);
        for (int i = 0; i < tones.length; i++) {
            View step = new View(ctx);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setColor(palette.tone(tones[i]));
            if (i == 0) {
                bg.setCornerRadii(new float[]{radius, radius, 0, 0, 0, 0, radius, radius});
            } else if (i == tones.length - 1) {
                bg.setCornerRadii(new float[]{0, 0, radius, radius, radius, radius, 0, 0});
            }
            step.setBackground(bg);
            strip.addView(step, new LinearLayout.LayoutParams(0, h, 1f));
        }
    }

    private static int parseArgb(String hex) {
        return (int) Long.parseLong(hex.substring(1), 16);
    }

    private static GradientDrawable swatchDrawable(Context ctx, int argb, boolean automatic) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(automatic ? resolveSystemSeed(ctx) : argb);
        return d;
    }
}
