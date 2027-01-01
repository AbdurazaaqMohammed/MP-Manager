package io.github.abdurazaaqmohammed.ui.files;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;
import io.github.abdurazaaqmohammed.ui.common.views.FileNameTextView;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Parcelable;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.views.DialogScrollView;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.domain.files.ContentHit;
import io.github.abdurazaaqmohammed.domain.files.FileSearch;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.NameMatchMode;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.SearchCriteria;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.SizePreset;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.TimePreset;
import io.github.abdurazaaqmohammed.domain.files.SizeFilter;
import io.github.abdurazaaqmohammed.domain.files.XmlSearchOptions;
import io.github.abdurazaaqmohammed.domain.files.XmlSearchOptions.XmlSearchType;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.util.io.ArchiveLocationDisplay;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.codehasan.colorpicker.extensions.Extensions;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.files.FileGlobRules;
import io.github.abdurazaaqmohammed.domain.files.SizeUnit;
import io.github.abdurazaaqmohammed.domain.files.SizeUnitRules;
import io.github.abdurazaaqmohammed.domain.files.SearchHistoryRules;

/** Name mode, size and time criteria pickers for the file search dialogs. */
class FileSearchCriteriaDialogs {

    private final FileSearchController ctrl;

    FileSearchCriteriaDialogs(FileSearchController ctrl) {
        this.ctrl = ctrl;
    }

    interface SizeSelectionCallback {
        void onSelected(SizePreset preset, long minBytes, long maxBytes, boolean maxExclusive);
    }

    interface TimeSelectionCallback {
        void onSelected(TimePreset preset, long minMtimeMs, long maxMtimeMs);
    }

    static int nameModeHeaderRes(NameMatchMode mode) {
        if (mode == null) return R.string.search_header_contains;
        return switch (mode) {
            case PREFIX -> R.string.search_header_prefix;
            case SUFFIX -> R.string.search_header_suffix;
            case EXACT -> R.string.search_header_exact;
            case WILDCARD -> R.string.search_header_wildcard;
            case REGEX -> R.string.search_header_regex;
            case CONTAINS -> R.string.search_header_contains;
        };
    }

    void showNameModeSelector(NameMatchMode current, java.util.function.Consumer<NameMatchMode> onPick) {
        NameMatchMode[] modes = NameMatchMode.values();
        CharSequence[] labels = new CharSequence[modes.length];
        int checked = 0;
        for (int i = 0; i < modes.length; i++) {
            if (modes[i] == current) checked = i;
            labels[i] = switch (modes[i]) {
                case CONTAINS -> ctrl.activity.getString(R.string.search_mode_contains);
                case PREFIX -> ctrl.activity.getString(R.string.search_mode_prefix);
                case SUFFIX -> ctrl.activity.getString(R.string.search_mode_suffix);
                case EXACT -> ctrl.activity.getString(R.string.exactly_match);
                case WILDCARD -> ctrl.activity.getString(R.string.search_mode_wildcard);
                case REGEX -> ctrl.activity.getString(R.string.search_mode_regex);
            };
        }
        AlertDialog picker = DialogUtil.showStyled(BaseDialog.builder(ctrl.activity)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    onPick.accept(modes[which]);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    String formatSizeSummary(SizePreset preset, long minB, long maxB, boolean maxExcl) {
        String any = ctrl.activity.getString(R.string.search_any_size);
        if (preset == null || preset == SizePreset.ANY) return any;
        if (preset == SizePreset.CUSTOM) {
            return FileSearch.formatSizeRange(minB, maxB, maxExcl, any);
        }
        return FileSearch.formatSizeRange(preset.minBytes, preset.maxBytes, preset.maxExclusive, any);
    }

    void showSizeFilterSelector(SizePreset current, long curMin, long curMax,
            SizeSelectionCallback onPick) {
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
                labels[i] = ctrl.activity.getString(R.string.customize);
            } else {
                labels[i] = formatSizeSummary(presets[i], -1L, -1L, false);
            }
        }
        AlertDialog picker = DialogUtil.showStyled(BaseDialog.builder(ctrl.activity)
                .setTitle(R.string.search_filter_size)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    SizePreset chosen = presets[which];
                    d.dismiss();
                    if (chosen == SizePreset.CUSTOM) {
                        showCustomSizeDialog(curMin, curMax, onPick);
                    } else {
                        onPick.onSelected(chosen, chosen.minBytes, chosen.maxBytes, chosen.maxExclusive);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void showCustomSizeDialog(long initialMin, long initialMax, SizeSelectionCallback onPick) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(ctrl.activity);
        Context ctx = builder.getContext();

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
        LinearLayout minRow = buildSizeBoundRow(ctx, minField, minUnitField);

        TextInputLayout maxField = MpFields.outlinedText(
                ctx, ctx.getString(R.string.search_size_to), null, false);
        EditText maxEdit = maxField.getEditText();
        if (maxEdit != null) {
            maxEdit.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            if (initialMax >= 0L) maxEdit.setText(formatForUnit(initialMax, unitValues[maxUnitIdx[0]].multiplier()));
        }
        TextInputLayout maxUnitField = MpFields.exposedSelect(
                ctx, "", units, maxUnitIdx[0], idx -> maxUnitIdx[0] = idx);
        LinearLayout maxRow = buildSizeBoundRow(ctx, maxField, maxUnitField);

        List<View> rows = new ArrayList<>(2);
        rows.add(minRow);
        rows.add(maxRow);
        DialogUtil.formShell(builder, ctrl.activity.getString(R.string.search_custom_size_title),
                rows, (d, w) -> {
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
                        d.dismiss();
                        onPick.onSelected(SizePreset.ANY, -1L, -1L, false);
                        return;
                    }
                    if (parsedMin != -1L && parsedMax != -1L && parsedMin > parsedMax) {
                        long tmp = parsedMin;
                        parsedMin = parsedMax;
                        parsedMax = tmp;
                    }
                    d.dismiss();
                    onPick.onSelected(SizePreset.CUSTOM, parsedMin, parsedMax, false);
                });
    }

    private LinearLayout buildSizeBoundRow(Context ctx, TextInputLayout valueField, TextInputLayout unitField) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams valLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.8f);
        valLp.setMarginEnd(ctrl.dp(8));
        valueField.setLayoutParams(valLp);
        LinearLayout.LayoutParams unitLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        unitField.setLayoutParams(unitLp);
        row.addView(valueField);
        row.addView(unitField);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = ctrl.dp(8);
        row.setLayoutParams(rowLp);
        return row;
    }

    private static String formatForUnit(long bytes, long mult) {
        if (bytes % mult == 0L) return String.valueOf(bytes / mult);
        return String.format(Locale.US, "%.2f", bytes / (double) mult);
    }

    private static long parseUnitSize(String text, long mult) {
        return SizeUnitRules.defaultInstance.parseUnitSize(text, mult);
    }
    String formatTimeSummary(TimePreset preset, long minMs, long maxMs) {
        if (preset == null || preset == TimePreset.ANY) return ctrl.activity.getString(R.string.search_any_time);
        return switch (preset) {
            case TODAY -> ctrl.activity.getString(R.string.search_time_today);
            case YESTERDAY -> ctrl.activity.getString(R.string.search_time_yesterday);
            case THIS_WEEK -> ctrl.activity.getString(R.string.search_time_this_week);
            case LAST_WEEK -> ctrl.activity.getString(R.string.search_time_last_week);
            case THIS_MONTH -> ctrl.activity.getString(R.string.search_time_this_month);
            case LAST_MONTH -> ctrl.activity.getString(R.string.search_time_last_month);
            case THIS_YEAR -> ctrl.activity.getString(R.string.search_time_this_year);
            case CUSTOM -> formatCustomTimeRange(minMs, maxMs);
            case ANY -> ctrl.activity.getString(R.string.search_any_time);
        };
    }

    private String formatCustomTimeRange(long minMs, long maxMs) {
        if (minMs <= 0L && maxMs <= 0L) return ctrl.activity.getString(R.string.search_any_time);
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
        if (minMs <= 0L) return "≤ " + fmt.format(new Date(maxMs));
        if (maxMs <= 0L) return "≥ " + fmt.format(new Date(minMs));
        return fmt.format(new Date(minMs)) + " - " + fmt.format(new Date(maxMs));
    }

    void showTimeFilterSelector(TimePreset current, long curMin, long curMax,
            TimeSelectionCallback onPick) {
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
                    ? ctrl.activity.getString(R.string.customize)
                    : formatTimeSummary(presets[i], -1L, -1L);
        }
        AlertDialog picker = DialogUtil.showStyled(BaseDialog.builder(ctrl.activity)
                .setTitle(R.string.search_filter_time)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    TimePreset chosen = presets[which];
                    d.dismiss();
                    if (chosen == TimePreset.CUSTOM) {
                        showCustomTimeDialog(curMin, curMax, onPick);
                    } else {
                        onPick.onSelected(chosen, -1L, -1L);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void showCustomTimeDialog(long initialMin, long initialMax, TimeSelectionCallback onPick) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(ctrl.activity);
        Context ctx = builder.getContext();
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = ctrl.dp(16);
        root.setPadding(pad, ctrl.dp(8), pad, 0);

        final long[] fromMs = {initialMin};
        final long[] toMs = {initialMax};
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());

        addTimeBoundRow(ctx, root, R.string.search_time_from,
                fromMs[0] > 0L ? fmt.format(new Date(fromMs[0])) : ctx.getString(R.string.search_time_not_set),
                valueView -> pickDateTime(fromMs[0], true, picked -> {
                    fromMs[0] = picked;
                    valueView.setText(fmt.format(new Date(picked)));
                }),
                valueView -> {
                    fromMs[0] = -1L;
                    valueView.setText(R.string.search_time_not_set);
                });

        addTimeBoundRow(ctx, root, R.string.search_time_to,
                toMs[0] > 0L ? fmt.format(new Date(toMs[0])) : ctx.getString(R.string.search_time_not_set),
                valueView -> pickDateTime(toMs[0], false, picked -> {
                    toMs[0] = picked;
                    valueView.setText(fmt.format(new Date(picked)));
                }),
                valueView -> {
                    toMs[0] = -1L;
                    valueView.setText(R.string.search_time_not_set);
                });

        AlertDialog customDialog = DialogUtil.showStyled(builder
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
    }

    private void addTimeBoundRow(Context ctx, LinearLayout parent, int labelRes, String initialText,
            java.util.function.Consumer<TextView> onPick, java.util.function.Consumer<TextView> onClear) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(ctrl.dp(48));

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        textCol.setPadding(0, ctrl.dp(6), ctrl.dp(8), ctrl.dp(6));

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

    private void pickDateTime(long seedMs, boolean startOfDayDefault,
            java.util.function.LongConsumer onPicked) {
        Calendar cal = Calendar.getInstance();
        if (seedMs > 0L) {
            cal.setTimeInMillis(seedMs);
        } else {
            cal.set(Calendar.HOUR_OF_DAY, startOfDayDefault ? 0 : 23);
            cal.set(Calendar.MINUTE, startOfDayDefault ? 0 : 59);
        }
        new DatePickerDialog(ctrl.activity, (view, year, month, dayOfMonth) -> {
            cal.set(Calendar.YEAR, year);
            cal.set(Calendar.MONTH, month);
            cal.set(Calendar.DAY_OF_MONTH, dayOfMonth);
            new TimePickerDialog(ctrl.activity, (timeView, hourOfDay, minute) -> {
                cal.set(Calendar.HOUR_OF_DAY, hourOfDay);
                cal.set(Calendar.MINUTE, minute);
                cal.set(Calendar.SECOND, startOfDayDefault ? 0 : 59);
                cal.set(Calendar.MILLISECOND, startOfDayDefault ? 0 : 999);
                onPicked.accept(cal.getTimeInMillis());
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show();
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }
}
