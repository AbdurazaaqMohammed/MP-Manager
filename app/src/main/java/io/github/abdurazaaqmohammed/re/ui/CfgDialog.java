package io.github.abdurazaaqmohammed.re.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.re.cfg.CfgGraph;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer;import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/**
 * Control-flow graph dialog with pan/zoom canvas, block detail strip and DOT
 * export. The graph is derived from decoded block terminators, never guessed.
 */
public final class CfgDialog {

    private CfgDialog() {
    }

    public static void show(Activity activity, NativeAnalyzer.Function function) {
        if (activity == null || function == null) return;
        CfgGraph graph = CfgGraph.fromFunction(function);
        show(activity, function.displayName + " · CFG", graph);
    }

    public static void show(Activity activity, String title, CfgGraph graph) {
        if (activity == null) return;
        float density = activity.getResources().getDisplayMetrics().density;
        int pad = dp(density, 16);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(density, 6), pad, 0);

        TextView heading = new TextView(dialogContext);
        heading.setText(title == null
                ? dialogContext.getString(R.string.native_re_cfg_title_fallback) : title);
        heading.setTextSize(15);
        heading.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        heading.setTextColor(MaterialColors.getColor(heading, android.R.attr.textColorPrimary,
                0xFFFFFFFF));
        root.addView(heading);

        TextView summary = new TextView(dialogContext);
        summary.setTextSize(10);
        AppFont.applyTo(summary);
        summary.setTextColor(MaterialColors.getColor(summary, android.R.attr.textColorSecondary,
                0xFF9E9E9E));
        summary.setText(graph == null
                ? dialogContext.getString(R.string.native_re_cfg_no_graph)
                : cfgSummary(dialogContext, graph)
                        + (graph.truncated ? dialogContext.getString(
                                R.string.native_re_cfg_capped_suffix, CfgGraph.MAX_BLOCKS)
                                : ""));
        root.addView(summary);

        // AppCompat replaces custom-view LayoutParams during attachment. Bound
        // measurement instead, respecting the space left by the actions.
        FrameLayout frame = new FrameLayout(dialogContext) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        // AlertDialogLayout reserves only the footer minimum
                        // before measuring us. Leave room for its full height,
                        // including the shared action bar's stacked fallback.
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                // Never let panel/inset accounting collapse the viewport to
                // nothing: keep a 48dp minimum, still within the 55% cap.
                int minViewport = Math.min(dp(getResources().getDisplayMetrics().density, 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        CfgView view = new CfgView(dialogContext);
        view.setGraph(graph);
        frame.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(frame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        ScrollView detailScroll = new ScrollView(dialogContext);
        detailScroll.setVisibility(View.GONE);
        TextView detail = new TextView(dialogContext);
        detail.setTextSize(10);
        detail.setTypeface(Typeface.MONOSPACE);
        detail.setTextIsSelectable(true);
        detail.setTextColor(MaterialColors.getColor(detail, android.R.attr.textColorPrimary,
                0xFFFFFFFF));
        detail.setPadding(0, dp(density, 4), 0, dp(density, 4));
        detailScroll.addView(detail);
        root.addView(detailScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(density, 132)));

        view.setOnNodeSelected(node -> {
            detail.setText(CfgView.describeBlock(dialogContext, node));
            detailScroll.setVisibility(View.VISIBLE);
            summary.setText(graph == null ? "" : cfgSummary(dialogContext, graph)
                    + " · " + node.label());
        });

        LinearLayout actions = new LinearLayout(dialogContext);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        actions.setPadding(0, dp(density, 2), 0, 0);
        MaterialButton fit = action(dialogContext, activity.getString(R.string.native_re_cfg_fit),
                view::fit);
        MaterialButton dot = action(dialogContext, activity.getString(R.string.native_re_cfg_dot), () -> {
            if (graph == null) return;
            copy(activity, graph.toDot(title));
        });
        actions.addView(fit);
        actions.addView(dot);
        HorizontalScrollView actionsScroll = new HorizontalScrollView(dialogContext);
        actionsScroll.setHorizontalScrollBarEnabled(false);
        actionsScroll.addView(actions, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(actionsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setView(root)
                .setPositiveButton(R.string.native_re_close, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
    }

    private static String cfgSummary(Context context, CfgGraph graph) {
        return context.getString(R.string.native_re_cfg_summary, graph.nodes.size(),
                graph.edgeCount(), graph.backEdgeCount);
    }

    private static MaterialButton action(Context context, String text, Runnable run) {
        MaterialButton button = UiButtons.create(context, text, UiButtons.Variant.TEXT);
        button.setAllCaps(false);
        if (run != null) button.setOnClickListener(v -> run.run());
        return button;
    }

    private static void copy(Context context, String text) {
        if (TextUtils.isEmpty(text)) return;
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("MP Manager", text));
            feedback(context, R.string.copied);
        }
    }

    // Copy callers pass the hosting activity; route through MpFeedback
    // anchored at its bottom bar when present, keeping the Toast
    // fallback for non-activity contexts.
    private static void feedback(Context context, @androidx.annotation.StringRes int messageRes) {
        Activity activity = asActivity(context);
        if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
            MpFeedback.show(activity, activity.getString(messageRes),
                    activity.findViewById(R.id.bottomBar));
        } else {
            Toast.makeText(context, messageRes, Toast.LENGTH_SHORT).show();
        }
    }

    private static Activity asActivity(Context context) {
        Context current = context;
        while (current instanceof android.content.ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return current instanceof Activity activity ? activity : null;
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static int dp(float density, int value) {
        return Math.round(value * density);
    }
}
