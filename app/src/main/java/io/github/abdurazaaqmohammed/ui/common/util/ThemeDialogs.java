package io.github.abdurazaaqmohammed.ui.common.util;

import android.R;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemePlugin;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.views.ColorWheelView;

import java.util.List;
import java.util.Locale;

/**
 * Example of extracted common UI: theme switching previously required
 * touching every activity; now one dialog + BaseActivity handles it.
 */
public final class ThemeDialogs {

    private ThemeDialogs() {
    }

    public static void showThemeChooser(final Context context) {
        List<ThemePlugin> themes = ThemeRegistry.getAll();
        String[] names = new String[themes.size()];
        for (int i = 0; i < themes.size(); i++) names[i] = themes.get(i).displayName();
        String current = ThemeRegistry.getCurrentId(context);
        int checked = 0;
        for (int i = 0; i < themes.size(); i++) {
            if (themes.get(i).id().equals(current)) {
                checked = i;
                break;
            }
        }
        final int[] selected = {checked};
        DialogUtil.showHorizontal(BaseDialog.builder(context)
                .setTitle(io.github.abdurazaaqmohammed.MPManager.R.string.theme)
                .setSingleChoiceItems(names, checked, (d, which) -> selected[0] = which)
                .setPositiveButton(R.string.ok, (d, which) -> {
                    io.github.abdurazaaqmohammed.plugins.themes.ThemePacks.deactivate(context);
                    ThemeRegistry.setCurrentId(context, themes.get(selected[0]).id());
                    ThemeRegistry.reload(context);
                })
                .setNegativeButton(R.string.cancel, null));
    }

    /** Accent color palette dialog: preset color swatches plus a system-color
     *  option and a custom color wheel. Tapping any swatch applies the accent
     *  immediately; there are no confirm/cancel buttons. */
    public static void showAccentChooser(final Context context) {
        final String[][] presets = ThemeRegistry.ACCENT_PRESETS;
        final int followIndex = presets.length;
        final int customIndex = presets.length + 1;

        String current = null;
        int currentCustomColor = 0;
        try {
            SharedPreferences prefs =
                    PreferenceManager.getDefaultSharedPreferences(context);
            current = prefs.getString(ThemeRegistry.ACCENT_PREF_KEY, null);
            currentCustomColor = prefs.getInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0);
        } catch (Exception ignored) {
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        int selected = -1;
        if (current == null || current.isEmpty() || "follow".equals(current)) {
            selected = followIndex;
        } else if ("custom".equals(current)) {
            selected = customIndex;
        } else {
            for (int i = 0; i < presets.length; i++) {
                // Accept both "preset:Blue" and legacy bare "Blue".
                if (("preset:" + presets[i][0]).equalsIgnoreCase(current)
                        || presets[i][0].equalsIgnoreCase(current)) {
                    selected = i;
                    break;
                }
            }
        }
        final int selectedIndex = selected;
        final int customColor = currentCustomColor;

        Context dialogContext = builder.getContext();
        RecyclerView grid = new RecyclerView(dialogContext);
        grid.setLayoutManager(new GridLayoutManager(dialogContext, 4));
        int gridPad = UiButtons.dp(dialogContext, 12);
        grid.setPadding(gridPad, gridPad, gridPad, gridPad);
        grid.setClipToPadding(false);

        final AlertDialog[] dialogHolder = new AlertDialog[1];
        grid.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
                Context themed = parent.getContext();
                LinearLayout cell = new LinearLayout(themed);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setFocusable(true);
                cell.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
                int swatchSize = UiButtons.dp(themed, 48);
                View dot = new View(themed);
                dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                cell.addView(dot, swatchSize, swatchSize);
                TextView label = new TextView(themed);
                label.setGravity(Gravity.CENTER);
                label.setTextSize(12);
                label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                int labelTop = UiButtons.dp(themed, 6);
                LinearLayout.LayoutParams labelParams =
                        new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT);
                labelParams.topMargin = labelTop;
                cell.addView(label, labelParams);
                RecyclerView.ViewHolder holder = new RecyclerView.ViewHolder(cell) {
                };
                cell.setOnClickListener(v -> {
                    int position = holder.getAdapterPosition();
                    if (position == RecyclerView.NO_POSITION) return;
                    AlertDialog dialog = dialogHolder[0];
                    if (dialog != null) dialog.dismiss();
                    if (position == customIndex) {
                        showCustomAccentPicker(context);
                    } else if (position == followIndex) {
                        applyAccentMode(context, null);
                    } else {
                        applyAccentMode(context, "preset:" + presets[position][0]);
                    }
                });
                return holder;
            }

            @Override
            public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
                LinearLayout cell = (LinearLayout) holder.itemView;
                Context themed = cell.getContext();
                View dot = cell.getChildAt(0);
                TextView label = (TextView) cell.getChildAt(1);

                boolean isFollow = position == followIndex;
                boolean isCustom = position == customIndex;
                GradientDrawable swatch = new GradientDrawable();
                swatch.setShape(GradientDrawable.OVAL);
                if (isFollow) {
                    swatch.setColor(MaterialColors.getColor(themed,
                            com.google.android.material.R.attr.colorSurfaceVariant, 0));
                } else if (isCustom) {
                    swatch.setColor(customColor != 0 ? customColor : MaterialColors.getColor(themed,
                            com.google.android.material.R.attr.colorSurface, 0));
                } else {
                    swatch.setColor((int) Long.parseLong(presets[position][1].substring(1), 16));
                }
                if (position == selectedIndex) {
                    swatch.setStroke(UiButtons.dp(themed, 3), MaterialColors.getColor(
                            themed, com.google.android.material.R.attr.colorOnSurface, 0));
                } else {
                    swatch.setStroke(UiButtons.dp(themed, 1), MaterialColors.getColor(
                            themed, com.google.android.material.R.attr.colorOutline, 0));
                }
                dot.setBackground(swatch);

                String text;
                if (isFollow) {
                    text = themed.getString(
                            io.github.abdurazaaqmohammed.MPManager.R.string.accent_follow_system);
                } else if (isCustom) {
                    // The swatch already shows the color; the label carries
                    // the exact value so the user can compare or re-enter it.
                    text = customColor != 0
                            ? themed.getString(
                                    io.github.abdurazaaqmohammed.MPManager.R.string.accent_custom_value,
                                    String.format(Locale.US, "#%06X", customColor & 0xFFFFFF))
                            : themed.getString(
                                    io.github.abdurazaaqmohammed.MPManager.R.string.accent_custom);
                } else {
                    text = ThemeRegistry.accentPresetLabel(themed, presets[position][0]);
                }
                label.setTextColor(MaterialColors.getColor(themed,
                        com.google.android.material.R.attr.colorOnSurface, 0));
                label.setText(text);
                label.setTypeface(Typeface.DEFAULT,
                        position == selectedIndex ? Typeface.BOLD : Typeface.NORMAL);
                AppFont.applyTo(label);
                cell.setContentDescription(text);
            }

            @Override
            public int getItemCount() {
                return presets.length + 2;
            }
        });

        dialogHolder[0] = DialogUtil.showHorizontal(builder
                .setTitle(io.github.abdurazaaqmohammed.MPManager.R.string.accent_color)
                .setView(grid));
    }

    private static void applyAccentMode(Context context, String mode) {
        ThemeRegistry.applyAccentToPalette(context, mode, 0);
    }

    /** Custom accent picker: the app's color wheel with hex input and the
     *  last-used color as the starting point. */
    private static void showCustomAccentPicker(final Context context) {
        final int initial;
        try {
            initial = PreferenceManager.getDefaultSharedPreferences(context)
                    .getInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0xFF6750A4);
        } catch (Exception e) {
            return;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * context.getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad / 2, pad, 0);

        ColorWheelView wheel =
                new ColorWheelView(dialogContext);
        root.addView(wheel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) (300 * context.getResources().getDisplayMetrics().density)));

        LinearLayout previewRow = new LinearLayout(dialogContext);
        previewRow.setOrientation(LinearLayout.HORIZONTAL);
        previewRow.setGravity(Gravity.CENTER_VERTICAL);
        View previewSwatch = new View(dialogContext);
        LinearLayout.LayoutParams swatchParams = new LinearLayout.LayoutParams(
                (int) (48 * context.getResources().getDisplayMetrics().density),
                (int) (48 * context.getResources().getDisplayMetrics().density));
        swatchParams.setMarginEnd(pad / 2);
        previewRow.addView(previewSwatch, swatchParams);
        TextInputLayout hexField = MpFields.outlinedText(dialogContext, "#RRGGBB", null, false);
        final EditText hexInput = hexField.getEditText();
        previewRow.addView(hexField, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(previewRow);

        final int[] chosen = {initial};
        Runnable sync = () -> {
            int color = wheel.getColor(255);
            chosen[0] = color;
            previewSwatch.setBackgroundColor(color);
            String hex = String.format(Locale.US, "#%06X", color & 0xFFFFFF);
            if (!hex.equalsIgnoreCase(String.valueOf(hexInput.getText()))) {
                hexInput.setText(hex);
            }
        };
        wheel.setListener(sync);
        hexInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                String hex = s.toString().trim();
                if (!hex.startsWith("#")) hex = "#" + hex;
                if (hex.matches("#[0-9a-fA-F]{6}")) {
                    try {
                        int parsed = (int) Long.parseLong(hex.substring(1), 16) | 0xFF000000;
                        if ((parsed & 0xFFFFFF) != (wheel.getColor(255) & 0xFFFFFF)) {
                            wheel.setColor(parsed);
                        }
                    } catch (Exception ignored) {
                    }
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        wheel.setColor(initial);

        DialogUtil.showHorizontal(builder
                .setTitle(io.github.abdurazaaqmohammed.MPManager.R.string.custom_color)
                .setView(root)
                .setPositiveButton(R.string.ok, (d, w) -> {
                    int color = chosen[0] | 0xFF000000;
                    ThemeRegistry.pushAccentHistory(context, color);
                    ThemeRegistry.applyAccentToPalette(context, "custom", color);
                })
                .setNegativeButton(R.string.cancel, null));
    }
}
