package io.github.abdurazaaqmohammed.ui.common.theme;

import android.app.Activity;
import androidx.appcompat.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.preference.PreferenceManager;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.color.utilities.Hct;
import com.google.android.material.color.utilities.TonalPalette;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/**
 * The single entry point for choosing the app's color scheme. One row of
 * seed swatches (Automatic plus the five fixed M3 seeds) and a live 10-step
 * tonal palette generated from the selected seed. Picking a swatch stores an
 * accent marker only; the rendered colors always come from the matching
 * precomputed static M3 overlay, so there is no runtime color injection and
 * no ResourcesLoader. The confirm/cancel interaction is intentionally kept
 * identical to the other theme dialogs.
 */
public final class ColorSchemeDialog {

    /** Tone samples for the preview strip, lightest to darkest. */
    private static final int[] PREVIEW_TONES = {95, 90, 80, 70, 60, 50, 40, 30, 20, 10};

    /** Chroma of the TonalSpot primary palette; matching it makes the preview
     *  strip identical to the primary role in the applied static overlay. */
    private static final double PRIMARY_CHROMA = 36.0;

    private ColorSchemeDialog() { }

    /**
     * Shows the color scheme picker.
     *
     * @param activity the hosting activity
     * @param onApplied callback run after a scheme is chosen and applied
     */
    public static void show(Activity activity, Runnable onApplied) {
        final String[][] presets = ThemeRegistry.ACCENT_PRESETS;
        // Index 0 is "Automatic"; seeds start at index 1.
        final int[] current = {resolveSelected(presets, activity)};

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context ctx = builder.getContext();

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int sidePad = UiButtons.dp(ctx, 24);
        root.setPadding(sidePad, UiButtons.dp(ctx, 20), sidePad, UiButtons.dp(ctx, 8));

        TextView title = new TextView(ctx);
        title.setText(R.string.color_scheme_title);
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(MaterialColors.getColor(ctx,
                com.google.android.material.R.attr.colorOnSurface, 0));
        title.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_palette_wand, 0, 0, 0);
        title.setCompoundDrawablePadding(UiButtons.dp(ctx, 10));
        root.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Declared before the swatch callbacks so a tap can refresh it.
        final LinearLayout strip = new LinearLayout(ctx);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        int stripH = UiButtons.dp(ctx, 44);
        LinearLayout.LayoutParams stripParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, stripH);
        stripParams.topMargin = UiButtons.dp(ctx, 26);
        strip.setLayoutParams(stripParams);

        LinearLayout swatches = new LinearLayout(ctx);
        swatches.setOrientation(LinearLayout.HORIZONTAL);
        swatches.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = UiButtons.dp(ctx, 24);
        swatches.setLayoutParams(rowParams);

        // Evenly share the row width so all six swatches stay inside the dialog.
        for (int i = 0; i <= presets.length; i++) {
            boolean automatic = i == 0;
            LinearLayout cell = new LinearLayout(ctx);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setFocusable(true);

            FrameLayout dotWrap = new FrameLayout(ctx);
            dotWrap.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            dotWrap.addView(new View(ctx));

            TextView label = new TextView(ctx);
            label.setText(automatic
                    ? ctx.getString(R.string.accent_follow_system)
                    : ThemeRegistry.accentPresetLabel(ctx, presets[i - 1][0]));
            label.setTextSize(11);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setTextColor(MaterialColors.getColor(ctx,
                    com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
            AppFont.applyTo(label);

            cell.addView(dotWrap);
            cell.addView(label, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            final int index = i;
            cell.setOnClickListener(v -> {
                current[0] = index;
                refreshSwatches(swatches, presets, current[0]);
                refreshStrip(strip, presets, current[0]);
            });
            // weight=1 gives every swatch an equal slice; minimum width keeps the dot round.
            LinearLayout.LayoutParams cellParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            cell.setMinimumWidth(UiButtons.dp(ctx, 44));
            swatches.addView(cell, cellParams);
        }
        root.addView(swatches);
        root.addView(strip);

        refreshSwatches(swatches, presets, current[0]);
        refreshStrip(strip, presets, current[0]);

        builder.setTitle(null).setView(root)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    applySelection(activity, presets, current[0]);
                    if (onApplied != null) onApplied.run();
                })
                .setNegativeButton(android.R.string.cancel, null);
        AlertDialog dialog = builder.create();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
    }

    /** Applies the chosen scheme: automatic clears the marker, a seed stores
     *  "preset:<Name>". No color table is written. */
    private static void applySelection(Context context, String[][] presets, int index) {
        String mode = index == 0 ? null : "preset:" + presets[index - 1][0];
        ThemeRegistry.applyAccentToPalette(context, mode, 0);
    }

    private static int resolveSelected(String[][] presets, Context context) {
        String current = null;
        try {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
            current = prefs.getString(ThemeRegistry.ACCENT_PREF_KEY, null);
        } catch (Exception ignored) {
        }
        if (current == null || current.isEmpty() || "follow".equals(current)) return 0;
        for (int i = 0; i < presets.length; i++) {
            if (("preset:" + presets[i][0]).equalsIgnoreCase(current)
                    || presets[i][0].equalsIgnoreCase(current)) return i + 1;
        }
        return 0;
    }

    /** Rebuilds the swatch selection rings / check marks. */
    private static void refreshSwatches(LinearLayout row, String[][] presets, int selected) {
        int outline = MaterialColors.getColor(row.getContext(),
                com.google.android.material.R.attr.colorOutline, 0x66808080);
        for (int i = 0; i < row.getChildCount(); i++) {
            LinearLayout cell = (LinearLayout) row.getChildAt(i);
            FrameLayout wrap = (FrameLayout) cell.getChildAt(0);
            boolean automatic = i == 0;
            int argb = automatic ? 0 : parseArgb(presets[i - 1][1]);
            wrap.removeAllViews();

            View dot = new View(row.getContext());
            int dotSize = UiButtons.dp(row.getContext(), 42);
            dot.setLayoutParams(new FrameLayout.LayoutParams(dotSize, dotSize, Gravity.CENTER));
            GradientDrawable d = swatchDrawable(row.getContext(), argb, automatic);
            if (i == selected) {
                int ring = automatic ? outline : argb;
                d.setStroke(UiButtons.dp(row.getContext(), 3), ring);
            }
            dot.setBackground(d);
            wrap.addView(dot);

            if (i == selected) {
                View check = new View(row.getContext());
                int m = UiButtons.dp(row.getContext(), 26);
                FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(m, m, Gravity.CENTER);
                check.setBackgroundResource(R.drawable.ic_scheme_check);
                wrap.addView(check, cp);
            }
        }
    }

    /** Rebuilds the 10-step tonal strip from the selected seed. */
    private static void refreshStrip(LinearLayout strip, String[][] presets, int selected) {
        strip.removeAllViews();
        TonalPalette palette;
        if (selected == 0) {
            palette = TonalPalette.fromInt(0xFF9E9E9E);
        } else {
            int seed = parseArgb(presets[selected - 1][1]);
            palette = TonalPalette.fromHueAndChroma(Hct.fromInt(seed).getHue(), PRIMARY_CHROMA);
        }
        fillStrip(strip, palette, PREVIEW_TONES);
    }

    private static void fillStrip(LinearLayout strip, TonalPalette palette, int[] tones) {
        Context ctx = strip.getContext();
        int h = UiButtons.dp(ctx, 44);
        float radius = UiButtons.dp(ctx, 22);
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
        // "#FFRRGGBB": keep the leading FF alpha byte.
        return (int) Long.parseLong(hex.substring(1), 16);
    }

    private static GradientDrawable swatchDrawable(Context ctx, int argb, boolean automatic) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(automatic
                ? MaterialColors.getColor(ctx,
                        com.google.android.material.R.attr.colorSurfaceVariant, 0xFFE0E0E0)
                : argb);
        return d;
    }
}
