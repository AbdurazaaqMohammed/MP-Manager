package io.github.abdurazaaqmohammed.re.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.cfg.CfgGraph;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/**
 * Full-screen mobile-optimized control-flow graph viewer. Uses a vertical
 * top-to-bottom Sugiyama layout filling the entire screen with floating
 * toolbar actions (Fit, Copy DOT, Close) and a slide-up block detail card.
 */
public final class CfgDialog {

    private CfgDialog() {
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0xFFFFFF) | (alpha << 24);
    }

    public static void show(Context activity, NativeAnalyzer.Function function) {
        if (activity == null || function == null) return;
        CfgGraph graph = CfgGraph.fromFunction(function);
        show(activity, function.displayName + " · CFG", graph);
    }

    public static void show(Context activity, String title, CfgGraph graph) {
        if (activity == null || (activity instanceof BaseActivity base
                && (base.isFinishing() || base.isDestroyed()))) return;
        float density = activity.getResources().getDisplayMetrics().density;

        // BaseDialog facade owns dialog construction (UI_STANDARD rule 3).
        // The window keeps the full-screen, flat look of the former raw
        // Theme_DeviceDefault_NoActionBar dialog.
        MaterialAlertDialogBuilder b = BaseDialog.builder(activity);

        int bg = MaterialColors.getColor(activity, android.R.attr.colorBackground, 0xFF0F1117);
        int surface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, 0xFF1A1D26);
        int onSurface = MaterialColors.getColor(activity, android.R.attr.textColorPrimary, 0xFFF1F5F9);
        int secondary = MaterialColors.getColor(activity, android.R.attr.textColorSecondary, 0xFF94A3B8);
        int primary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, 0xFF22C55E);

        FrameLayout root = new FrameLayout(activity);
        root.setBackgroundColor(bg);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Main vertical container: top bar + full-screen CFG canvas + collapsible detail panel
        LinearLayout col = new LinearLayout(activity);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Top toolbar
        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(surface);
        bar.setPadding(dp(density, 4), dp(density, 6), dp(density, 6), dp(density, 6));
        bar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(density, 56)));

        ImageButton closeBtn = new ImageButton(activity);
        closeBtn.setImageResource(R.drawable.ic_close);
        closeBtn.setContentDescription(activity.getString(R.string.native_re_close));
        closeBtn.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        closeBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(density, 44), dp(density, 44)));
        DrawableCompat.setTint(closeBtn.getDrawable(), onSurface);

        LinearLayout titleCol = new LinearLayout(activity);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleCol.setPadding(dp(density, 4), 0, dp(density, 4), 0);

        TextView heading = new TextView(activity);
        heading.setText(title == null
                ? activity.getString(R.string.native_re_cfg_title_fallback) : title);
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        heading.setTextColor(onSurface);
        heading.setSingleLine(true);
        heading.setEllipsize(TextUtils.TruncateAt.START);

        TextView summary = new TextView(activity);
        summary.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        summary.setTextColor(secondary);
        summary.setSingleLine(true);
        AppFont.applyTo(summary);
        summary.setText(graph == null
                ? activity.getString(R.string.native_re_cfg_no_graph)
                : cfgSummary(activity, graph)
                + (graph.truncated ? activity.getString(
                        R.string.native_re_cfg_capped_suffix, CfgGraph.MAX_BLOCKS) : ""));

        titleCol.addView(heading);
        titleCol.addView(summary);

        CfgView cfgView = new CfgView(activity);
        cfgView.setGraph(graph);

        TextView findBtn = makeActionChip(activity, activity.getString(R.string.native_re_cfg_find),
                onSurface, density, () -> showFindDialog(activity, cfgView));
        TextView fitBtn = makeActionChip(activity, activity.getString(R.string.native_re_cfg_fit),
                primary, density, cfgView::fit);
        TextView dotBtn = makeActionChip(activity, activity.getString(R.string.native_re_cfg_dot),
                onSurface, density, () -> {
                    if (graph == null) return;
                    copy(activity, graph.toDot(title));
                });

        bar.addView(closeBtn);
        bar.addView(titleCol);
        bar.addView(findBtn);
        bar.addView(fitBtn);
        bar.addView(dotBtn);
        col.addView(bar);

        View topDiv = new View(activity);
        topDiv.setBackgroundColor(withAlpha(onSurface, 0x28));
        topDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        col.addView(topDiv);

        // Edge-to-edge vertical CFG canvas fills remaining screen
        col.addView(cfgView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Collapsible block detail card at bottom (shown when a node is tapped)
        LinearLayout detailCard = new LinearLayout(activity);
        detailCard.setOrientation(LinearLayout.VERTICAL);
        detailCard.setBackgroundColor(surface);
        detailCard.setVisibility(View.GONE);
        detailCard.setPadding(dp(density, 14), dp(density, 8), dp(density, 14), dp(density, 10));

        LinearLayout detailHead = new LinearLayout(activity);
        detailHead.setOrientation(LinearLayout.HORIZONTAL);
        detailHead.setGravity(Gravity.CENTER_VERTICAL);

        TextView detailTitle = new TextView(activity);
        detailTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        detailTitle.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        detailTitle.setTextColor(primary);
        detailTitle.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageButton hideDetail = new ImageButton(activity);
        hideDetail.setImageResource(R.drawable.ic_close);
        hideDetail.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        hideDetail.setLayoutParams(new LinearLayout.LayoutParams(dp(density, 32), dp(density, 32)));
        DrawableCompat.setTint(hideDetail.getDrawable(), secondary);
        hideDetail.setOnClickListener(v -> {
            detailCard.setVisibility(View.GONE);
            cfgView.selectNode(null);
            summary.setText(graph == null ? "" : cfgSummary(activity, graph));
        });

        detailHead.addView(detailTitle);
        detailHead.addView(hideDetail);
        detailCard.addView(detailHead);

        ScrollView detailScroll = new ScrollView(activity);
        TextView detail = new TextView(activity);
        detail.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        detail.setTypeface(Typeface.MONOSPACE);
        detail.setTextIsSelectable(true);
        detail.setTextColor(onSurface);
        detailScroll.addView(detail);
        detailCard.addView(detailScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(density, 150)));

        col.addView(detailCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        cfgView.setOnNodeSelected(node -> {
            detailTitle.setText(node.label() + " · "
                    + activity.getString(R.string.native_re_cfg_insn_meta, node.instructions.size()));
            detail.setText(CfgView.describeBlock(activity, node));
            detailCard.setVisibility(View.VISIBLE);
            summary.setText(graph == null ? "" : cfgSummary(activity, graph) + " · " + node.label());
        });

        root.addView(col);
        b.setView(root);
        var dialog = b.create();
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        Window win = dialog.getWindow();
        if (win != null) {
            win.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT);
            win.setBackgroundDrawable(new ColorDrawable(0xFF0F1117));
        }
        dialog.show();
        if (win != null) {
            win.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT);
        }
    }

    private static void showFindDialog(Context activity, CfgView cfgView) {
        MaterialAlertDialogBuilder b = BaseDialog.builder(activity);
        b.setTitle(activity.getString(R.string.native_re_cfg_find_title));
        Context dialogContext = b.getContext();
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.native_re_cfg_find_hint), null, false);
        TextInputEditText input = (TextInputEditText) field.getEditText();
        if (input != null) input.setSingleLine(true);
        b.setView(field);
        b.setNegativeButton(activity.getString(R.string.cancel), (d, w) -> d.dismiss());
        b.setPositiveButton(activity.getString(R.string.native_re_cfg_find_go), null);
        var dialog = b.create();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
        dialog.show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            String query = input == null || input.getText() == null
                    ? "" : input.getText().toString().trim();
            if (cfgView.focusQuery(query)) {
                dialog.dismiss();
            } else {
                MpFeedback.show(activity,
                        activity.getString(R.string.native_re_cfg_find_not_found), null);
            }
        });
    }

    private static TextView makeActionChip(Context ctx, String label, int color,
                                           float density, Runnable onClick) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(color);
        tv.setPadding(dp(density, 10), dp(density, 8), dp(density, 10), dp(density, 8));
        tv.setBackground(ContextCompat.getDrawable(ctx, R.drawable.bg_ripple));
        tv.setClickable(true);
        tv.setFocusable(true);
        AppFont.applyTo(tv);
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private static String cfgSummary(Context context, CfgGraph graph) {
        return context.getString(R.string.native_re_cfg_summary, graph.nodes.size(),
                graph.edgeCount(), graph.backEdgeCount);
    }

    private static void copy(Context context, String text) {
        if (TextUtils.isEmpty(text)) return;
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("MP Manager", text));
            feedback(context, R.string.copied);
        }
    }

    private static void feedback(Context context, @androidx.annotation.StringRes int messageRes) {
        BaseActivity activity = asActivity(context);
        if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
            MpFeedback.show(activity, activity.getString(messageRes),
                    activity.findViewById(R.id.bottomBar));
        }
    }

    private static BaseActivity asActivity(Context context) {
        Context current = context;
        while (current instanceof android.content.ContextWrapper wrapper) {
            if (current instanceof BaseActivity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return null;
    }

    private static int dp(float density, int value) {
        return Math.round(value * density);
    }
}
