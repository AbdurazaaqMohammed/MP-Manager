// Split from FileSearchController: size and time filter selectors.
package io.github.abdu.ui.files;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdu.domain.files.FileSearch;
import io.github.abdu.domain.files.FileSearch.SizePreset;
import io.github.abdu.domain.files.FileSearch.TimePreset;
import io.github.abdu.domain.files.SizeUnit;
import io.github.abdu.domain.files.SizeUnitRules;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.KeyboardUtil;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;

public final class FileSearchFilterOps {

    private FileSearchFilterOps() {}

    interface SizeSelectionCallback {
        void onSelected(SizePreset preset, long minBytes, long maxBytes, boolean maxExclusive);
    }

    interface TimeSelectionCallback {
        void onSelected(TimePreset preset, long minMtimeMs, long maxMtimeMs);
    }

    public static String formatSizeSummary(MainActivity activity, SizePreset preset, long minB, long maxB, boolean maxExcl) {
        String any = activity.getString(R.string.search_any_size);
        if (preset == null || preset == SizePreset.ANY) return any;
        if (preset == SizePreset.CUSTOM) {
            return FileSearch.formatSizeRange(minB, maxB, maxExcl, any);
        }
        return FileSearch.formatSizeRange(preset.minBytes, preset.maxBytes, preset.maxExclusive, any);
    }

    public static void showSizeFilterSelector(FileSearchController host, SizePreset current, long curMin, long curMax,
            SizeSelectionCallback onPick) {
        MainActivity activity = host.activity;
        SizePreset[] presets = {
                SizePreset.ANY, SizePreset.CUSTOM, SizePreset.ZERO, SizePreset.ZERO_TO_10KB,
                SizePreset.TEN_KB_TO_1MB, SizePreset.ONE_TO_10MB, SizePreset.TEN_TO_100MB,
                SizePreset.HUNDRED_MB_TO_1GB, SizePreset.AT_LEAST_1GB
        };
        CharSequence[] labels = new CharSequence[presets.length];
        int checked = 0;
        for (int i = 0; i < presets.length; i++) {
            if (presets[i] == current) checked = i;
            if (presets[i] == SizePreset.CUSTOM) {
                labels[i] = activity.getString(R.string.customize);
            } else {
                labels[i] = formatSizeSummary(activity, presets[i], -1L, -1L, false);
            }
        }
        AlertDialog picker = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.search_filter_size)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    SizePreset chosen = presets[which];
                    d.dismiss();
                    if (chosen == SizePreset.CUSTOM) {
                        showCustomSizeDialog(activity, curMin, curMax, onPick);
                    } else {
                        onPick.onSelected(chosen, chosen.minBytes, chosen.maxBytes, chosen.maxExclusive);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        DialogUtil.applyAppFont(picker);
    }

    static void showCustomSizeDialog(MainActivity activity, long initialMin, long initialMax, SizeSelectionCallback onPick) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context ctx = builder.getContext();
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(activity, 16);
        root.setPadding(pad, UiButtons.dp(activity, 8), pad, 0);

        final CharSequence[] units = {"B", "KB", "MB", "GB"};
        // Labels above follow SizeUnit declaration order {B, KB, MB, GB}.
        final SizeUnit[] unitValues = SizeUnit.values();
        final int[] minUnitIdx = {SizeUnit.indexOf(unitValues, SizeUnitRules.defaultInstance.bestSizeUnit(initialMin))};
        final int[] maxUnitIdx = {SizeUnit.indexOf(unitValues, SizeUnitRules.defaultInstance.bestSizeUnit(initialMax))};

        TextInputLayout minField = MpFields.outlinedText(
                ctx, ctx.getString(R.string.search_size_from), null, false);
        EditText minEdit = minField.getEditText();
        if (minEdit != null) {
            minEdit.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            if (initialMin >= 0L) minEdit.setText(formatForUnit(initialMin, unitValues[minUnitIdx[0]].multiplier()));
        }
        TextInputLayout minUnitField = MpFields.exposedSelect(
                ctx, "", units, minUnitIdx[0], idx -> minUnitIdx[0] = idx);
        LinearLayout minRow = buildSizeBoundRow(activity, ctx, minField, minUnitField);
        root.addView(minRow);

        TextInputLayout maxField = MpFields.outlinedText(
                ctx, ctx.getString(R.string.search_size_to), null, false);
        EditText maxEdit = maxField.getEditText();
        if (maxEdit != null) {
            maxEdit.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            if (initialMax >= 0L) maxEdit.setText(formatForUnit(initialMax, unitValues[maxUnitIdx[0]].multiplier()));
        }
        TextInputLayout maxUnitField = MpFields.exposedSelect(
                ctx, "", units, maxUnitIdx[0], idx -> maxUnitIdx[0] = idx);
        LinearLayout maxRow = buildSizeBoundRow(activity, ctx, maxField, maxUnitField);
        root.addView(maxRow);

        AlertDialog customDialog = builder
                .setTitle(R.string.search_custom_size_title)
                .setView(KeyboardUtil.boundedScroll(ctx, root))
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        customDialog.setOnShowListener(d -> {
            KeyboardUtil.resizeForIme(customDialog);
            customDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String minStr = minEdit != null && minEdit.getText() != null
                        ? minEdit.getText().toString().trim() : "";
                String maxStr = maxEdit != null && maxEdit.getText() != null
                        ? maxEdit.getText().toString().trim() : "";
                long parsedMin = -1L;
                long parsedMax = -1L;
                if (!minStr.isEmpty()) {
                    parsedMin = parseUnitSize(minStr, unitValues[minUnitIdx[0]].multiplier());
                    if (parsedMin < 0L) {
                        minField.setError(ctx.getString(R.string.search_size_invalid));
                        return;
                    }
                }
                minField.setError(null);
                if (!maxStr.isEmpty()) {
                    parsedMax = parseUnitSize(maxStr, unitValues[maxUnitIdx[0]].multiplier());
                    if (parsedMax < 0L) {
                        maxField.setError(ctx.getString(R.string.search_size_invalid));
                        return;
                    }
                }
                maxField.setError(null);
                if (parsedMin == -1L && parsedMax == -1L) {
                    customDialog.dismiss();
                    onPick.onSelected(SizePreset.ANY, -1L, -1L, false);
                    return;
                }
                if (parsedMin != -1L && parsedMax != -1L && parsedMin > parsedMax) {
                    long tmp = parsedMin;
                    parsedMin = parsedMax;
                    parsedMax = tmp;
                }
                customDialog.dismiss();
                onPick.onSelected(SizePreset.CUSTOM, parsedMin, parsedMax, false);
            });
        });
        customDialog.show();
        DialogUtil.keepButtonsHorizontal(customDialog);
        DialogUtil.applyAppFont(customDialog);
    }

    private static LinearLayout buildSizeBoundRow(MainActivity activity, Context ctx, TextInputLayout valueField, TextInputLayout unitField) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams valLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.8f);
        valLp.setMarginEnd(UiButtons.dp(ctx, 8));
        valueField.setLayoutParams(valLp);
        LinearLayout.LayoutParams unitLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        unitField.setLayoutParams(unitLp);
        row.addView(valueField);
        row.addView(unitField);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = UiButtons.dp(ctx, 8);
        row.setLayoutParams(rowLp);
        return row;
    }

    private static String formatForUnit(long bytes, long mult) {
        if (bytes % mult == 0L) return String.valueOf(bytes / mult);
        return String.format(Locale.US, "%.2f", bytes / (double) mult);
    }

    static long parseUnitSize(String text, long mult) {
        return SizeUnitRules.defaultInstance.parseUnitSize(text, mult);
    }

    public static String formatTimeSummary(MainActivity activity, TimePreset preset, long minMs, long maxMs) {
        if (preset == null || preset == TimePreset.ANY) return activity.getString(R.string.search_any_time);
        return switch (preset) {
            case TODAY -> activity.getString(R.string.search_time_today);
            case YESTERDAY -> activity.getString(R.string.search_time_yesterday);
            case THIS_WEEK -> activity.getString(R.string.search_time_this_week);
            case LAST_WEEK -> activity.getString(R.string.search_time_last_week);
            case THIS_MONTH -> activity.getString(R.string.search_time_this_month);
            case LAST_MONTH -> activity.getString(R.string.search_time_last_month);
            case THIS_YEAR -> activity.getString(R.string.search_time_this_year);
            case CUSTOM -> formatCustomTimeRange(activity, minMs, maxMs);
            case ANY -> activity.getString(R.string.search_any_time);
        };
    }

    private static String formatCustomTimeRange(MainActivity activity, long minMs, long maxMs) {
        if (minMs <= 0L && maxMs <= 0L) return activity.getString(R.string.search_any_time);
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
        if (minMs <= 0L) return "≤ " + fmt.format(new Date(maxMs));
        if (maxMs <= 0L) return "≥ " + fmt.format(new Date(minMs));
        return fmt.format(new Date(minMs)) + " - " + fmt.format(new Date(maxMs));
    }

    public static void showTimeFilterSelector(FileSearchController host, TimePreset current, long curMin, long curMax,
            TimeSelectionCallback onPick) {
        MainActivity activity = host.activity;
        TimePreset[] presets = {
                TimePreset.ANY, TimePreset.CUSTOM, TimePreset.TODAY, TimePreset.YESTERDAY,
                TimePreset.THIS_WEEK, TimePreset.LAST_WEEK, TimePreset.THIS_MONTH,
                TimePreset.LAST_MONTH, TimePreset.THIS_YEAR
        };
        CharSequence[] labels = new CharSequence[presets.length];
        int checked = 0;
        for (int i = 0; i < presets.length; i++) {
            if (presets[i] == current) checked = i;
            labels[i] = presets[i] == TimePreset.CUSTOM
                    ? activity.getString(R.string.customize)
                    : formatTimeSummary(activity, presets[i], -1L, -1L);
        }
        AlertDialog picker = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.search_filter_time)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    TimePreset chosen = presets[which];
                    d.dismiss();
                    if (chosen == TimePreset.CUSTOM) {
                        showCustomTimeDialog(activity, curMin, curMax, onPick);
                    } else {
                        onPick.onSelected(chosen, -1L, -1L);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        DialogUtil.applyAppFont(picker);
    }

    static void showCustomTimeDialog(MainActivity activity, long initialMin, long initialMax, TimeSelectionCallback onPick) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context ctx = builder.getContext();
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(activity, 16);
        root.setPadding(pad, UiButtons.dp(activity, 8), pad, 0);

        final long[] fromMs = {initialMin};
        final long[] toMs = {initialMax};
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());

        addTimeBoundRow(activity, ctx, root, R.string.search_time_from,
                fromMs[0] > 0L ? fmt.format(new Date(fromMs[0])) : ctx.getString(R.string.search_time_not_set),
                valueView -> pickDateTime(activity, fromMs[0], true, picked -> {
                    fromMs[0] = picked;
                    valueView.setText(fmt.format(new Date(picked)));
                }),
                valueView -> {
                    fromMs[0] = -1L;
                    valueView.setText(R.string.search_time_not_set);
                });

        addTimeBoundRow(activity, ctx, root, R.string.search_time_to,
                toMs[0] > 0L ? fmt.format(new Date(toMs[0])) : ctx.getString(R.string.search_time_not_set),
                valueView -> pickDateTime(activity, toMs[0], false, picked -> {
                    toMs[0] = picked;
                    valueView.setText(fmt.format(new Date(picked)));
                }),
                valueView -> {
                    toMs[0] = -1L;
                    valueView.setText(R.string.search_time_not_set);
                });

        AlertDialog customDialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.search_custom_time_title)
                .setView(KeyboardUtil.boundedScroll(ctx, root))
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    long f = fromMs[0];
                    long t = toMs[0];
                    if (f <= 0L && t <= 0L) {
                        onPick.onSelected(TimePreset.ANY, -1L, -1L);
                    } else {
                        if (f > 0L && t > 0L && f > t) {
                            long tmp = f;
                            f = t;
                            t = tmp;
                        }
                        onPick.onSelected(TimePreset.CUSTOM, f, t);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        DialogUtil.applyAppFont(customDialog);
    }

    private static void addTimeBoundRow(MainActivity activity, Context ctx, LinearLayout parent, int labelRes, String initialText,
            java.util.function.Consumer<TextView> onPick, java.util.function.Consumer<TextView> onClear) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(UiButtons.dp(ctx, 48));

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        textCol.setPadding(0, UiButtons.dp(ctx, 6), UiButtons.dp(ctx, 8), UiButtons.dp(ctx, 6));

        TextView label = new TextView(ctx);
        label.setText(labelRes);
        label.setTextSize(14);
        AppFont.applyTo(label);
        textCol.addView(label);

        TextView value = new TextView(ctx);
        value.setText(initialText);
        value.setTextSize(12);
        value.setTextColor(MaterialColors.getColor(value, com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(value);
        textCol.addView(value);

        textCol.setOnClickListener(v -> onPick.accept(value));
        row.addView(textCol);

        MaterialButton clearBtn = UiButtons.create(ctx, R.string.clear, 0, UiButtons.Variant.TEXT);
        UiButtons.configureCompactPill(clearBtn);
        clearBtn.setOnClickListener(v -> onClear.accept(value));
        row.addView(clearBtn);

        parent.addView(row);
    }

    private static void pickDateTime(MainActivity activity, long seedMs, boolean startOfDayDefault,
            java.util.function.LongConsumer onPicked) {
        Calendar cal = Calendar.getInstance();
        if (seedMs > 0L) {
            cal.setTimeInMillis(seedMs);
        } else {
            cal.set(Calendar.HOUR_OF_DAY, startOfDayDefault ? 0 : 23);
            cal.set(Calendar.MINUTE, startOfDayDefault ? 0 : 59);
        }
        new DatePickerDialog(activity, (view, year, month, dayOfMonth) -> {
            cal.set(Calendar.YEAR, year);
            cal.set(Calendar.MONTH, month);
            cal.set(Calendar.DAY_OF_MONTH, dayOfMonth);
            new TimePickerDialog(activity, (timeView, hourOfDay, minute) -> {
                cal.set(Calendar.HOUR_OF_DAY, hourOfDay);
                cal.set(Calendar.MINUTE, minute);
                cal.set(Calendar.SECOND, startOfDayDefault ? 0 : 59);
                cal.set(Calendar.MILLISECOND, startOfDayDefault ? 0 : 999);
                onPicked.accept(cal.getTimeInMillis());
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show();
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }
}
