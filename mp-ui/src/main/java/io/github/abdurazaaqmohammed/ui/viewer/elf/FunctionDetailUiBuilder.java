package io.github.abdurazaaqmohammed.ui.viewer.elf;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import android.graphics.Color;
import com.google.android.material.color.MaterialColors;


import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

final class FunctionDetailUiBuilder {

    void buildUi(FunctionDetailActivity activity) {
        int surface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(surface);
        activity.setContentView(root);

        // ---- Toolbar ----
        activity.toolbar = new Toolbar(activity);
        activity.toolbar.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, activity.dp(56)));
        activity.toolbar.setBackgroundColor(surface);

        LinearLayout toolbarRow = new LinearLayout(activity);
        toolbarRow.setOrientation(LinearLayout.HORIZONTAL);
        toolbarRow.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        toolbarRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageButton back = new ImageButton(activity);
        back.setImageResource(R.drawable.chevron_left_24px);
        back.setContentDescription(activity.getString(R.string.so_editor_toolbar_back));
        back.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        LinearLayout.LayoutParams backLp = new LinearLayout.LayoutParams(activity.dp(48), activity.dp(48));
        backLp.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        backLp.setMarginStart(activity.dp(4));
        backLp.setMarginEnd(activity.dp(4));
        back.setLayoutParams(backLp);
        DrawableCompat.setTint(back.getDrawable(), onSurface);
        back.setOnClickListener(v -> activity.finish());

        LinearLayout titleBlock = new LinearLayout(activity);
        titleBlock.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        titleBlock.setLayoutParams(titleLp);

        TextView title = new TextView(activity);
        title.setText(R.string.so_editor_title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        AppFont.bold(title);
        title.setTextColor(onSurface);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(title);

        activity.subtitleView = new TextView(activity);
        activity.subtitleView.setTextColor(onSurfaceVariant);
        activity.subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        activity.subtitleView.setSingleLine(true);
        activity.subtitleView.setEllipsize(TextUtils.TruncateAt.START);
        activity.subtitleView.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(activity.subtitleView);

        titleBlock.addView(title);
        titleBlock.addView(activity.subtitleView);

        toolbarRow.addView(back);
        toolbarRow.addView(titleBlock);

        activity.saveBtn = new ImageButton(activity);
        activity.saveBtn.setImageResource(R.drawable.save_24px);
        activity.saveBtn.setContentDescription(activity.getString(R.string.so_editor_save));
        activity.saveBtn.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(activity.dp(48), activity.dp(48));
        saveLp.gravity = Gravity.CENTER_VERTICAL;
        activity.saveBtn.setLayoutParams(saveLp);
        activity.saveBtn.setOnClickListener(v -> activity.confirmApplyPatches());
        toolbarRow.addView(activity.saveBtn);

        activity.overflowBtn = new ImageButton(activity);
        activity.overflowBtn.setImageResource(R.drawable.baseline_more_vert_24);
        activity.overflowBtn.setContentDescription(activity.getString(R.string.so_editor_toolbar_more));
        activity.overflowBtn.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        LinearLayout.LayoutParams moreLp = new LinearLayout.LayoutParams(activity.dp(48), activity.dp(48));
        moreLp.gravity = Gravity.CENTER_VERTICAL;
        moreLp.setMarginEnd(activity.dp(4));
        activity.overflowBtn.setLayoutParams(moreLp);
        DrawableCompat.setTint(activity.overflowBtn.getDrawable(), onSurface);
        activity.overflowBtn.setOnClickListener(activity::showDetailOverflowMenu);
        toolbarRow.addView(activity.overflowBtn);

        activity.toolbar.addView(toolbarRow);

        root.addView(activity.toolbar);

        // ---- Tab strip (4 sub-tabs) ----
        activity.tabStrip = new LinearLayout(activity);
        activity.tabStrip.setOrientation(LinearLayout.HORIZONTAL);
        activity.tabStrip.setBackgroundColor(surface);
        activity.tabStrip.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, activity.dp(48)));

        activity.addTabButton(activity.TAB_HEX, R.string.so_editor_detail_hex, false);
        activity.addTabButton(activity.TAB_DISASSEMBLY, R.string.so_editor_detail_disassembly, true);
        activity.addTabButton(activity.TAB_DECOMPILE, R.string.so_editor_detail_decompile, false);
        activity.addTabButton(activity.TAB_CONTROL_FLOW, R.string.so_editor_detail_control_flow, false);

        root.addView(activity.tabStrip);

        // ---- Inline search bar (Hex / Disassembly tabs) ----
        root.addView(activity.searchOps.createBar(activity));

        // ---- Content area ----
        activity.contentScroll = new ScrollView(activity);
        activity.contentScroll.setFillViewport(true);
        activity.contentScroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        activity.contentContainer = new LinearLayout(activity);
        activity.contentContainer.setOrientation(LinearLayout.VERTICAL);
        activity.contentContainer.setPadding(activity.dp(16), activity.dp(12), activity.dp(16), activity.dp(12));
        activity.contentScroll.addView(activity.contentContainer);
        root.addView(activity.contentScroll);

        // ---- Bottom action bar ----
        activity.bottomBar = new LinearLayout(activity);
        activity.bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        activity.bottomBar.setBackgroundColor(surface);
        activity.bottomBar.setPadding(activity.dp(8), activity.dp(4), activity.dp(8), activity.dp(4));
        activity.bottomBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int colorPrimary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        activity.backwardBtn = activity.bottomActionButton(activity.getString(R.string.so_editor_action_backward), false,
                v -> activity.navigateBackward(), onSurfaceVariant);
        activity.forwardBtn = activity.bottomActionButton(activity.getString(R.string.so_editor_action_forward), false,
                v -> activity.navigateForward(), onSurfaceVariant);

        View sep1 = activity.dividerView(onSurfaceVariant);
        activity.ctxBtn = activity.bottomActionButton(activity.getString(R.string.so_editor_action_edit), true,
                v -> activity.onContextAction(), colorPrimary);

        View sep2 = activity.dividerView(onSurfaceVariant);
        activity.xrefsBtn = activity.bottomActionButton(activity.getString(R.string.so_editor_action_xrefs), true,
                v -> activity.showXrefsSheet(), colorPrimary);

        View sep3 = activity.dividerView(onSurfaceVariant);
        activity.indexBtn = activity.bottomActionButton(activity.getString(R.string.so_editor_action_index), true,
                v -> activity.showIndexMenu(), colorPrimary);

        activity.bottomBar.addView(activity.backwardBtn);
        activity.bottomBar.addView(sep1);
        activity.bottomBar.addView(activity.forwardBtn);
        activity.bottomBar.addView(sep2);
        activity.bottomBar.addView(activity.ctxBtn);
        activity.bottomBar.addView(sep3);
        activity.bottomBar.addView(activity.xrefsBtn);
        View sep4 = activity.dividerView(onSurfaceVariant);
        activity.bottomBar.addView(sep4);
        activity.bottomBar.addView(activity.indexBtn);

        activity.updateBottomBar();
        root.addView(activity.bottomBar);

        activity.updateSaveButtonState();
        activity.refreshTabStrip();
        activity.updateToolbarSubtitle();
        activity.renderCurrentTab();
    }
}