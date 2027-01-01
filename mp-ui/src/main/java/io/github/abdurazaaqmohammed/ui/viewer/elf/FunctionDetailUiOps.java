package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import android.graphics.Color;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgBlock;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

final class FunctionDetailUiOps {
    void addTabButton(FunctionDetailActivity activity, int tabId, int titleRes, boolean selected) {
        int colorPrimary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        LinearLayout tab = new LinearLayout(activity);
        tab.setOrientation(LinearLayout.VERTICAL);
        tab.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        tab.setLayoutParams(lp);
        tab.setClickable(true);
        tab.setFocusable(true);
        tab.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        tab.setContentDescription(activity.getString(titleRes));
        tab.setTag(tabId);

        TextView btn = new TextView(activity);
        btn.setText(titleRes);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        AppFont.setBold(btn, selected);
        btn.setTextColor(selected ? colorPrimary : onSurfaceVariant);
        btn.setGravity(Gravity.CENTER);
        btn.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        AppFont.applyTo(btn);

        View underline = new View(activity);
        underline.setBackgroundColor(selected ? colorPrimary
                : MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        underline.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, activity.dp(2)));

        tab.addView(btn);
        tab.addView(underline);
        tab.setOnClickListener(v -> switchTab(activity, tabId));
        activity.tabStrip.addView(tab);
        activity.tabLabels.put(tabId, btn);
        activity.tabUnderlines.put(tabId, underline);
    }

    void switchTab(FunctionDetailActivity activity, int tabId) {
        if (tabId == activity.currentTab) return;
        activity.currentTab = tabId;
        activity.pendingScrollVa = -1;
        refreshTabStrip(activity);
        updateBottomBar(activity);
        activity.renderCurrentTab();
    }

    void refreshTabStrip(FunctionDetailActivity activity) {
        int colorPrimary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int surface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
        for (int i = 0; i < activity.tabStrip.getChildCount(); i++) {
            View child = activity.tabStrip.getChildAt(i);
            Object tag = child.getTag();
            if (!(tag instanceof Integer)) continue;
            int id = (Integer) tag;
            TextView label = activity.tabLabels.get(id);
            View underline = activity.tabUnderlines.get(id);
            boolean active = id == activity.currentTab;
            if (label != null) {
                label.setTextColor(active ? colorPrimary : onSurfaceVariant);
                AppFont.setBold(label, active);
            }
            if (underline != null) {
                underline.setBackgroundColor(active ? colorPrimary : surface);
            }
        }
    }

    // ---- Bottom action bar ----

    TextView bottomActionButton(FunctionDetailActivity activity, String label, boolean enabled,
                                        View.OnClickListener click, int color) {
        TextView btn = new TextView(activity);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        AppFont.bold(btn);
        btn.setTextColor(color);
        btn.setGravity(Gravity.CENTER);
        btn.setEnabled(enabled);
        btn.setAlpha(enabled ? 1f : 0.45f);
        btn.setMinHeight(activity.dp(48));
        btn.setMinimumHeight(activity.dp(48));
        btn.setPadding(activity.dp(8), 0, activity.dp(8), 0);
        btn.setClickable(enabled);
        btn.setFocusable(enabled);
        btn.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        btn.setOnClickListener(click);
        AppFont.applyTo(btn);
        return btn;
    }

    View dividerView(FunctionDetailActivity activity, int color) {
        View div = new View(activity);
        div.setBackgroundColor(color);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(1, activity.dp(20));
        lp.gravity = Gravity.CENTER_VERTICAL;
        div.setLayoutParams(lp);
        return div;
    }

    void updateBottomBar(FunctionDetailActivity activity) {
        int colorPrimary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        boolean canBack = !activity.backwardHistory.isEmpty();
        boolean canFwd = !activity.forwardHistory.isEmpty();
        boolean hasFunction = activity.currentFunction != null;

        activity.backwardBtn.setEnabled(canBack);
        activity.backwardBtn.setAlpha(canBack ? 1f : 0.45f);
        activity.forwardBtn.setEnabled(canFwd);
        activity.forwardBtn.setAlpha(canFwd ? 1f : 0.45f);

        if (activity.currentTab == activity.TAB_CONTROL_FLOW) {
            activity.ctxBtn.setText(R.string.so_editor_action_graph);
            activity.ctxBtn.setTag(activity.CTX_GRAPH);
        } else {
            activity.ctxBtn.setText(R.string.so_editor_action_edit);
            activity.ctxBtn.setTag(activity.CTX_EDIT);
        }
        activity.ctxBtn.setEnabled(hasFunction);
        activity.ctxBtn.setAlpha(hasFunction ? 1f : 0.45f);
        activity.xrefsBtn.setEnabled(hasFunction);
        activity.xrefsBtn.setAlpha(hasFunction ? 1f : 0.45f);
        activity.indexBtn.setEnabled(hasFunction);
        activity.indexBtn.setAlpha(hasFunction ? 1f : 0.45f);
        activity.xrefsBtn.setTextColor(colorPrimary);
        activity.indexBtn.setTextColor(colorPrimary);
        activity.ctxBtn.setTextColor(colorPrimary);
        activity.backwardBtn.setTextColor(canBack ? colorPrimary : onSurfaceVariant);
        activity.forwardBtn.setTextColor(canFwd ? colorPrimary : onSurfaceVariant);
    }

    void onContextAction(FunctionDetailActivity activity) {
        Integer code = (Integer) activity.ctxBtn.getTag();
        if (code == null) return;
        if (code == activity.CTX_EDIT) {
            activity.showEditInstructionsDialog();
        } else if (code == activity.CTX_GRAPH) {
            showCfgDialog(activity);
        }
    }

    void showCfgDialog(FunctionDetailActivity activity) {
        if (activity.currentFunction == null) return;
        if (activity.currentCfg == null || activity.currentCfg.isEmpty() || activity.widgetCfg == null) {
            MpFeedback.show(activity, activity.getString(R.string.so_editor_cfg_placeholder), null);
            return;
        }
        CfgDialog.show(activity, activity.getString(R.string.so_editor_cfg_dialog_title, activity.getDisplayName()),
                activity.widgetCfg);
    }

    void showIndexMenu(FunctionDetailActivity activity) {
        if (activity.currentFunction == null) return;
        if (activity.currentCfg == null || activity.currentCfg.isEmpty()) {
            MpFeedback.show(activity, activity.getString(R.string.so_editor_no_insns), null);
            return;
        }
        final List<CfgBlock> nodes = activity.currentCfg.nodes;
        String[] labels = new String[nodes.size()];
        for (int i = 0; i < nodes.size(); i++) {
            CfgBlock node = nodes.get(i);
            labels[i] = activity.formatHex(node.start) + " · "
                    + activity.getString(R.string.so_editor_instruction_count, node.instructions.size());
        }
        MaterialAlertDialogBuilder b = BaseDialog.builder(activity);
        b.setTitle(R.string.so_editor_action_index);
        b.setSingleChoiceItems(labels, -1, (d, which) -> {
            d.dismiss();
            activity.scrollToInstruction(nodes.get(which).start);
        });
        b.setNegativeButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        AlertDialog dialog = DialogUtil.showStyled(b);
        android.widget.ListView list = dialog.getListView();
        if (list != null) {
            list.post(() -> {
                for (int i = 0; i < list.getChildCount(); i++) {
                    View child = list.getChildAt(i);
                    if (child instanceof TextView) AppFont.applyTo((TextView) child);
                }
            });
        }
    }
}
