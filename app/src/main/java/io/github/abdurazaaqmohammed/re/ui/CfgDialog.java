package io.github.abdurazaaqmohammed.re.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.TextUtils;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.cfg.CfgGraph;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.GraphDialogFrame;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/**
 * Full-screen mobile-optimized control-flow graph viewer. Uses a vertical
 * top-to-bottom Sugiyama layout filling the entire screen with floating
 * toolbar actions (Fit, Copy DOT, Close) and a slide-up block detail card.
 */
public final class CfgDialog {

    private CfgDialog() {
    }

    public static void show(Activity activity, NativeAnalyzer.Function function) {
        if (activity == null || function == null) return;
        CfgGraph graph = CfgGraph.fromFunction(function);
        show(activity, function.displayName + " \u00B7 CFG", graph);
    }

    public static void show(Activity activity, String title, CfgGraph graph) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        GraphDialogFrame frame =
                new GraphDialogFrame(activity,
                        title == null ? activity.getString(R.string.native_re_cfg_title_fallback) : title,
                        activity.getString(R.string.native_re_close));
        CfgView cfgView = new CfgView(frame.context);
        cfgView.setGraph(graph);
        frame.setCanvas(cfgView);
        frame.summary.setText(graph == null ? activity.getString(R.string.native_re_cfg_no_graph)
                : cfgSummary(activity, graph) + (graph.truncated ? activity.getString(
                        R.string.native_re_cfg_capped_suffix, CfgGraph.MAX_BLOCKS) : ""));
        frame.addAction(activity.getString(R.string.native_re_cfg_find), () -> showFindDialog(activity, cfgView));
        frame.addAction(activity.getString(R.string.native_re_cfg_fit), cfgView::fit);
        frame.addAction(activity.getString(R.string.native_re_cfg_dot), () -> {
            if (graph != null) copy(activity, graph.toDot(title));
        });
        frame.setHideDetailAction(activity.getString(R.string.native_re_close), () -> {
            cfgView.selectNode(null);
            frame.summary.setText(graph == null ? "" : cfgSummary(activity, graph));
        });
        cfgView.setOnNodeSelected(node -> {
            frame.showDetail(node.label() + " · " + activity.getString(
                    R.string.native_re_cfg_insn_meta, node.instructions.size()), CfgView.describeBlock(activity, node));
            frame.summary.setText(graph == null ? "" : cfgSummary(activity, graph) + " · " + node.label());
        });
        frame.show();
    }

    private static void showFindDialog(Activity activity, CfgView cfgView) {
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
        AlertDialog dialog = b.create();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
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
        Activity activity = asActivity(context);
        if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
            MpFeedback.show(activity, activity.getString(messageRes),
                    activity.findViewById(R.id.bottomBar));
        }
    }

    private static Activity asActivity(Context context) {
        Context current = context;
        while (current instanceof android.content.ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return null;
    }

}
