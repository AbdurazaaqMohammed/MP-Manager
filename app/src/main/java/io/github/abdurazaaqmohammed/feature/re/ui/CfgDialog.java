package io.github.abdurazaaqmohammed.feature.re.ui;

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
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.re.cfg.CfgGraph;
import io.github.abdurazaaqmohammed.feature.re.disasm.NativeAnalyzer;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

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
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(density, 6), pad, 0);

        TextView heading = new TextView(activity);
        heading.setText(title == null ? "Control flow graph" : title);
        heading.setTextSize(15);
        heading.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        heading.setTextColor(MaterialColors.getColor(heading, android.R.attr.textColorPrimary,
                0xFFFFFFFF));
        root.addView(heading);

        TextView summary = new TextView(activity);
        summary.setTextSize(10);
        summary.setTextColor(MaterialColors.getColor(summary, android.R.attr.textColorSecondary,
                0xFF9E9E9E));
        summary.setText(graph == null ? "No graph" : graph.summary()
                + (graph.truncated ? " · capped at " + CfgGraph.MAX_BLOCKS + " blocks" : ""));
        root.addView(summary);

        FrameLayout frame = new FrameLayout(activity);
        CfgView view = new CfgView(activity);
        view.setGraph(graph);
        frame.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(frame, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        ScrollView detailScroll = new ScrollView(activity);
        detailScroll.setVisibility(View.GONE);
        TextView detail = new TextView(activity);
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
            detail.setText(CfgView.describeBlock(node));
            detailScroll.setVisibility(View.VISIBLE);
            summary.setText(graph == null ? "" : graph.summary() + " · " + node.label());
        });

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        actions.setPadding(0, dp(density, 2), 0, 0);
        MaterialButton fit = action(activity, activity.getString(R.string.native_re_cfg_fit),
                view::fit);
        MaterialButton dot = action(activity, activity.getString(R.string.native_re_cfg_dot), () -> {
            if (graph == null) return;
            copy(activity, graph.toDot(title));
        });
        MaterialButton close = action(activity, activity.getString(R.string.native_re_close), null);
        actions.addView(fit);
        actions.addView(dot);
        actions.addView(close);
        root.addView(actions);

        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setView(root)
                .create();
        close.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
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
            Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show();
        }
    }

    private static int dp(float density, int value) {
        return Math.round(value * density);
    }
}
