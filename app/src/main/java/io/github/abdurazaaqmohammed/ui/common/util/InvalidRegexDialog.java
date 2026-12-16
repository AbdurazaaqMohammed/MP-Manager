package io.github.abdurazaaqmohammed.ui.common.util;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

/**
 * Shows an invalid regex error with a copyable stack trace.
 * The summary shows the error description and the error position.
 * The excerpt shows a caret at the error position in the pattern.
 * The details button toggles the full stack trace.
 * The copy button copies the stack trace for a bug report.
 */
public final class InvalidRegexDialog {

    private static final int MAX_STACK_TRACE_CHARS = 65536;
    private static final int EXCERPT_BEFORE = 80;
    private static final int EXCERPT_AFTER = 121;

    private InvalidRegexDialog() {
    }

    /** Shows the regex error dialog for the given activity. */
    public static void show(Activity activity, PatternSyntaxException e) {
        if (activity == null || e == null) return;
        if (activity.isFinishing() || activity.isDestroyed()) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        float density = dialogContext.getResources().getDisplayMetrics().density;
        int padH = Math.round(16 * density);
        int padV = Math.round(8 * density);
        LinearLayout content = new LinearLayout(dialogContext);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(padH, padV, padH, padV);

        TextView summary = new TextView(dialogContext);
        summary.setText(buildSummary(activity, e));
        summary.setTextIsSelectable(true);
        AppFont.applyTo(summary);
        content.addView(summary);

        String excerpt = buildExcerpt(e);
        if (!excerpt.isEmpty()) {
            TextView excerptView = new TextView(dialogContext);
            excerptView.setText(excerpt);
            excerptView.setTypeface(Typeface.MONOSPACE);
            excerptView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            excerptView.setTextIsSelectable(true);
            LinearLayout.LayoutParams excerptParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            excerptParams.topMargin = Math.round(8 * density);
            excerptView.setLayoutParams(excerptParams);
            content.addView(excerptView);
        }

        MaterialButton detailsButton = UiButtons.create(dialogContext, R.string.details,
                UiButtons.Variant.TEXT);
        content.addView(detailsButton);

        TextView stackView = new TextView(dialogContext);
        stackView.setText(buildStackTraceText(e));
        stackView.setTypeface(Typeface.MONOSPACE);
        stackView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        stackView.setTextIsSelectable(true);
        ScrollView stackScroll = new ScrollView(dialogContext);
        stackScroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(240 * density)));
        stackScroll.addView(stackView);
        stackScroll.setVisibility(View.GONE);
        content.addView(stackScroll);
        detailsButton.setOnClickListener(v -> {
            boolean show = stackScroll.getVisibility() != View.VISIBLE;
            stackScroll.setVisibility(show ? View.VISIBLE : View.GONE);
            detailsButton.setText(show ? R.string.hide_details : R.string.details);
        });

        builder.setTitle(R.string.invalid_regex)
                .setView(content)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.copy_log, (dialog, which) ->
                        copyStackTraceText(activity, buildStackTraceText(e)));
        AlertDialog dialog = builder.create();
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    /** Builds the one-line error description and its position. */
    private static String buildSummary(Activity activity, PatternSyntaxException e) {
        StringBuilder sb = new StringBuilder();
        String description = e.getDescription();
        if (description != null && !description.isEmpty()) sb.append(description);
        if (e.getIndex() >= 0) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(activity.getString(R.string.invalid_regex_at_index, e.getIndex()));
        }
        if (sb.length() == 0) sb.append(activity.getString(R.string.invalid_regex));
        return sb.toString();
    }

    /** Builds a short pattern excerpt with a caret at the error index. */
    private static String buildExcerpt(PatternSyntaxException e) {
        String pattern = e.getPattern();
        int index = e.getIndex();
        if (pattern == null || pattern.isEmpty() || index < 0) return "";
        int clamped = Math.min(index, pattern.length());
        int start = Math.max(0, clamped - EXCERPT_BEFORE);
        int end = Math.min(pattern.length(), clamped + EXCERPT_AFTER);
        String prefix = start > 0 ? "\u2026 " : "";
        String suffix = end < pattern.length() ? " \u2026" : "";
        StringBuilder sb = new StringBuilder();
        sb.append(prefix).append(pattern, start, end).append(suffix).append('\n');
        int caret = prefix.length() + (clamped - start);
        for (int i = 0; i < caret; i++) sb.append(' ');
        sb.append('^');
        return sb.toString();
    }

    /** Renders the full stack trace and caps the length for the clipboard. */
    private static String buildStackTraceText(PatternSyntaxException e) {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        e.printStackTrace(pw);
        pw.flush();
        String text = sw.toString();
        if (text.length() > MAX_STACK_TRACE_CHARS) {
            text = text.substring(0, MAX_STACK_TRACE_CHARS) + "\n... [truncated]";
        }
        return text;
    }

    /** Copies the stack trace to the clipboard and confirms the copy. */
    private static void copyStackTraceText(Activity activity, String text) {
        ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) {
            MpFeedback.show(activity, activity.getString(R.string.failed), null);
            return;
        }
        cm.setPrimaryClip(ClipData.newPlainText("log", text));
        MpFeedback.show(activity, activity.getString(R.string.copied), null);
    }
}
