package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.content.Context;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.re.api.ElfPatch;
import io.github.abdurazaaqmohammed.re.api.ElfStructureData;
import io.github.abdurazaaqmohammed.re.api.ElfStructureReader;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/**
 * Shared row builders and entry/detail dialogs for the SOEditorActivity structure tab.
 * Extracted from SOEditorActivity. W-13 pass 2.
 */
final class SOEditorStructureRows {

    private SOEditorStructureRows() {
    }

    static LinearLayout makePatchRow(SOEditorActivity activity, ElfPatch p, int onSurface, int onSurfaceVariant) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setMinimumHeight(activity.dp(48));
        row.setPadding(activity.dp(56), activity.dp(8), activity.dp(16), activity.dp(8));
        row.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> activity.patchDialogs.showPatchActions(activity, p));

        TextView name = new TextView(activity);
        name.setText(p.label);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        AppFont.bold(name);
        name.setTextColor(onSurface);
        AppFont.applyTo(name);
        row.addView(name);

        TextView sub = new TextView(activity);
        sub.setText(activity.getString(R.string.so_editor_patch_subtitle,
                String.format(Locale.US, "0x%X", p.offset),
                p.replacement.length,
                activity.getString(p.enabled
                        ? R.string.so_editor_patch_state_enabled
                        : R.string.so_editor_patch_state_disabled),
                UiPortsEditor.soHexCodec().formatHexPreview(p.original, 8), UiPortsEditor.soHexCodec().formatHexPreview(p.replacement, 8)));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setTextColor(onSurfaceVariant);
        AppFont.applyTo(sub);
        row.addView(sub);
        return row;
    }

    static LinearLayout makeSectionHeaderRow(SOEditorActivity activity, int iconRes, String title, String trailing,
                                              boolean expanded, int onSurface, int onSurfaceVariant,
                                              View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(activity.dp(56));
        row.setPadding(activity.dp(16), activity.dp(8), activity.dp(12), activity.dp(8));
        row.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(onClick);

        ImageView icon = new ImageView(activity);
        icon.setImageResource(iconRes);
        DrawableCompat.setTint(icon.getDrawable(), onSurfaceVariant);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(activity.dp(24), activity.dp(24));
        iconLp.setMarginEnd(activity.dp(16));
        row.addView(icon, iconLp);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(title);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        tvTitle.setTextColor(onSurface);
        AppFont.applyTo(tvTitle);
        row.addView(tvTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tvTrailing = new TextView(activity);
        tvTrailing.setText(trailing == null ? "" : trailing);
        tvTrailing.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvTrailing.setTextColor(onSurfaceVariant);
        AppFont.applyTo(tvTrailing);
        LinearLayout.LayoutParams trailingLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trailingLp.setMarginEnd(activity.dp(10));
        row.addView(tvTrailing, trailingLp);

        ImageView chevron = new ImageView(activity);
        chevron.setImageResource(expanded
                ? R.drawable.arrow_drop_up_24px : R.drawable.arrow_drop_down_24px);
        DrawableCompat.setTint(chevron.getDrawable(), onSurfaceVariant);
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(chevron, new LinearLayout.LayoutParams(activity.dp(24), activity.dp(24)));
        return row;
    }

    static LinearLayout makeEntryRow(SOEditorActivity activity, ElfStructureData.Entry e, int onSurface, int onSurfaceVariant) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setMinimumHeight(activity.dp(48));
        row.setPadding(activity.dp(56), activity.dp(8), activity.dp(16), activity.dp(8));
        row.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> showEntryDetail(activity, e));

        TextView tvName = new TextView(activity);
        tvName.setText(e.name == null ? "" : e.name);
        tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        AppFont.bold(tvName);
        tvName.setTextColor(onSurface);
        AppFont.applyTo(tvName);
        row.addView(tvName);

        TextView tvSub = new TextView(activity);
        tvSub.setText(entrySubtitle(activity, e));
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvSub.setTextColor(onSurfaceVariant);
        AppFont.applyTo(tvSub);
        row.addView(tvSub);
        return row;
    }

    static String entrySubtitle(SOEditorActivity activity, ElfStructureData.Entry e) {
        if (e.subtitle != null && !e.subtitle.isEmpty()) return e.subtitle;
        StringBuilder sb = new StringBuilder();
        if (e.section != null && !e.section.isEmpty()) sb.append(e.section);
        if (e.hasVa) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("VA ").append(ElfStructureReader.formatHex(e.va));
        }
        if (e.hasOffset) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("OFF ").append(ElfStructureReader.formatHex(e.offset));
        }
        if (e.size > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(e.size).append(" B");
        }
        return sb.toString();
    }

    static LinearLayout makeShowMoreRow(SOEditorActivity activity, int remaining, int onSurfaceVariant,
                                         View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(activity.dp(48));
        row.setPadding(activity.dp(56), activity.dp(8), activity.dp(16), activity.dp(8));
        row.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(onClick);
        TextView tv = new TextView(activity);
        tv.setText(activity.getString(R.string.so_editor_show_more, remaining));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        AppFont.bold(tv);
        tv.setTextColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT));
        AppFont.applyTo(tv);
        row.addView(tv);
        return row;
    }

    static ProgressBar makeSmallProgress(SOEditorActivity activity) {
        ProgressBar progress = new ProgressBar(activity, null, android.R.attr.progressBarStyleSmall);
        progress.setIndeterminate(true);
        progress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return progress;
    }

    static void addStatusRow(SOEditorActivity activity, LinearLayout parent, String text, boolean withProgress,
                              int onSurfaceVariant) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(activity.dp(48));
        row.setPadding(activity.dp(56), activity.dp(12), activity.dp(16), activity.dp(12));
        if (withProgress) {
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(activity.dp(20), activity.dp(20));
            plp.setMarginEnd(activity.dp(12));
            row.addView(makeSmallProgress(activity), plp);
        }
        TextView tv = new TextView(activity);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setTextColor(onSurfaceVariant);
        AppFont.applyTo(tv);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        parent.addView(row);
    }

    static void addLoadingRow(SOEditorActivity activity, LinearLayout parent, int onSurfaceVariant, String text) {
        addStatusRow(activity, parent, text, true, onSurfaceVariant);
    }

    static void addInfoRow(SOEditorActivity activity, LinearLayout parent, String text, int onSurfaceVariant) {
        addStatusRow(activity, parent, text, false, onSurfaceVariant);
    }

    static AlertDialog showDialog(SOEditorActivity activity, MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showStyled(builder);
        android.widget.ListView list = dialog.getListView();
        if (list != null) {
            list.post(() -> {
                for (int i = 0; i < list.getChildCount(); i++) {
                    View child = list.getChildAt(i);
                    if (child instanceof TextView) AppFont.applyTo((TextView) child);
                }
            });
        }
        return dialog;
    }

    static void showEntryDetail(SOEditorActivity activity, ElfStructureData.Entry e) {
        MaterialAlertDialogBuilder b = BaseDialog.builder(activity);
        b.setTitle(e.name == null || e.name.isEmpty() ? e.section : e.name);
        Context ctx = b.getContext();
        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(activity.dp(20), activity.dp(12), activity.dp(20), activity.dp(8));

        Map<String, String> details = e.details;
        if (details == null || details.isEmpty()) {
            details = new LinkedHashMap<>();
            if (e.section != null && !e.section.isEmpty()) {
                details.put(activity.getString(R.string.so_editor_field_name_location), e.section);
            }
            if (e.hasVa) details.put(activity.getString(R.string.so_editor_field_virtual_address),
                    "0x" + Long.toHexString(e.va));
            if (e.hasOffset) details.put(activity.getString(R.string.so_editor_field_file_offset),
                    "0x" + Long.toHexString(e.offset));
            if (e.size > 0) details.put(activity.getString(R.string.so_editor_field_size),
                    e.size + " B");
        }
        for (Map.Entry<String, String> pair : details.entrySet()) {
            LinearLayout kv = new LinearLayout(ctx);
            kv.setOrientation(LinearLayout.HORIZONTAL);
            kv.setPadding(0, activity.dp(4), 0, activity.dp(4));

            TextView key = new TextView(ctx);
            key.setText(pair.getKey());
            key.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            key.setTextColor(onSurfaceVariant);
            AppFont.applyTo(key);

            TextView value = new TextView(ctx);
            value.setText(pair.getValue() == null ? "" : pair.getValue());
            value.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            value.setTextColor(onSurface);
            value.setTextIsSelectable(true);
            AppFont.applyTo(value);

            LinearLayout.LayoutParams keyLp = new LinearLayout.LayoutParams(
                    activity.dp(124), ViewGroup.LayoutParams.WRAP_CONTENT);
            keyLp.setMarginEnd(activity.dp(12));
            kv.addView(key, keyLp);
            kv.addView(value, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            content.addView(kv);
        }

        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(content);
        b.setView(scroll);
        if (activity.soPath != null && e != null
                && (e.category == ElfStructureData.CAT_LIBRARIES
                || e.category == 100 + ElfStructureData.EXTRA_DYNAMIC)) {
            b.setNeutralButton(R.string.so_editor_action_edit, (d, w) -> {
                d.dismiss();
                SoDynamicEditDialogs.open(activity, new File(activity.soPath), e,
                        activity::queueDynamicPatch);
            });
        }
        b.setPositiveButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        showDialog(activity, b);
    }
}
