package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmFunction;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.BranchXref;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * Xrefs bottom sheet for FunctionDetailActivity.
 * Extracted from FunctionDetailActivity. W-13 pass 1.
 */
final class FunctionDetailXrefsSheet {

    static List<BranchXref> collectXrefs(FunctionDetailActivity activity) {
        return activity.port().collectBranchXrefs(activity.instructions, activity.isArm64);
    }

    void showXrefsSheet(FunctionDetailActivity activity) {
        if (activity.currentFunction == null) return;
        List<BranchXref> allXrefs = collectXrefs(activity);

        BottomSheetDialog sheet = BaseDialog.bottomSheet(activity);
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(activity.dp(16), activity.dp(16), activity.dp(16), activity.dp(16));

        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int primary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        TextView sheetTitle = new TextView(activity);
        sheetTitle.setText(activity.getDisplayName());
        sheetTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        AppFont.bold(sheetTitle);
        sheetTitle.setTextColor(onSurface);
        AppFont.applyTo(sheetTitle);
        container.addView(sheetTitle);

        TextView sheetSub = new TextView(activity);
        sheetSub.setText(activity.getString(R.string.so_editor_xrefs_title) + " · VA "
                + activity.formatHex(activity.functionVa));
        sheetSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sheetSub.setTextColor(onSurfaceVariant);
        AppFont.applyTo(sheetSub);
        container.addView(sheetSub);

        LinearLayout filterTabs = new LinearLayout(activity);
        filterTabs.setOrientation(LinearLayout.HORIZONTAL);
        filterTabs.setPadding(0, activity.dp(10), 0, activity.dp(10));

        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        TextView count = new TextView(activity);
        count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        count.setTextColor(onSurfaceVariant);
        count.setPadding(0, activity.dp(8), 0, 0);
        AppFont.applyTo(count);

        int[] selectedKind = {-1};
        Runnable refresh = () -> {
            list.removeAllViews();
            List<BranchXref> filtered = new ArrayList<>();
            for (BranchXref x : allXrefs) {
                if (selectedKind[0] < 0 || x.kind == selectedKind[0]) filtered.add(x);
            }
            if (filtered.isEmpty()) {
                TextView empty = new TextView(activity);
                empty.setText(activity.getString(R.string.so_editor_no_xrefs));
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                empty.setTextColor(onSurfaceVariant);
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(0, activity.dp(24), 0, activity.dp(24));
                AppFont.applyTo(empty);
                list.addView(empty);
            } else {
                for (BranchXref x : filtered) {
                    TextView row = new TextView(activity);
                    StringBuilder label = new StringBuilder();
                    label.append("VA ").append(activity.formatHex(x.from))
                            .append(" → VA ").append(activity.formatHex(x.to))
                            .append(" · ").append(xrefKindLabel(activity, x.kind));
                    ArmFunction target = activity.functionByVa.get(x.to);
                    if (target != null) {
                        label.append(" · ").append(target.getDisplayName());
                    }
                    row.setText(label.toString());
                    row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                    row.setTextColor(onSurface);
                    row.setMinHeight(activity.dp(48));
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(activity.dp(4), activity.dp(4), activity.dp(4), activity.dp(4));
                    AppFont.applyTo(row);
                    row.setClickable(true);
                    row.setFocusable(true);
                    row.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
                    row.setOnClickListener(v -> {
                        sheet.dismiss();
                        activity.navigateToAddress(x.to);
                    });
                    list.addView(row);
                }
            }
            count.setText(activity.getString(R.string.so_editor_xrefs_found, filtered.size()));
        };

        String[] tabs = {
                activity.getString(R.string.so_editor_xrefs_tab_all),
                activity.getString(R.string.so_editor_xrefs_tab_call),
                activity.getString(R.string.so_editor_xrefs_tab_jump),
                activity.getString(R.string.so_editor_xrefs_tab_data)
        };
        int[] kinds = {-1, FunctionDetailActivity.XREF_CALL, FunctionDetailActivity.XREF_JUMP, FunctionDetailActivity.XREF_DATA};
        for (int ti = 0; ti < tabs.length; ti++) {
            final int tabIndex = ti;
            final int kind = kinds[ti];
            TextView t = new TextView(activity);
            t.setText(tabs[ti]);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            AppFont.setBold(t, ti == 0);
            t.setTextColor(ti == 0 ? primary : onSurfaceVariant);
            t.setMinHeight(activity.dp(48));
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setPadding(activity.dp(10), 0, activity.dp(10), 0);
            AppFont.applyTo(t);
            t.setClickable(true);
            t.setFocusable(true);
            t.setOnClickListener(v -> {
                selectedKind[0] = kind;
                for (int j = 0; j < filterTabs.getChildCount(); j++) {
                    TextView tabView = (TextView) filterTabs.getChildAt(j);
                    boolean active = j == tabIndex;
                    AppFont.setBold(tabView, active);
                    tabView.setTextColor(active ? primary : onSurfaceVariant);
                }
                refresh.run();
            });
            filterTabs.addView(t);
        }
        container.addView(filterTabs);
        container.addView(list);
        container.addView(count);
        refresh.run();

        sheet.setContentView(container);
        sheet.show();
    }

    static String xrefKindLabel(FunctionDetailActivity activity, int kind) {
        if (kind == FunctionDetailActivity.XREF_CALL) return activity.getString(R.string.so_editor_xrefs_tab_call)
                .toLowerCase(Locale.ROOT);
        if (kind == FunctionDetailActivity.XREF_JUMP) return activity.getString(R.string.so_editor_xrefs_tab_jump)
                .toLowerCase(Locale.ROOT);
        return activity.getString(R.string.so_editor_xrefs_tab_data).toLowerCase(Locale.ROOT);
    }

    static void copyToClipboard(FunctionDetailActivity activity, String text, String label) {
        ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            MpFeedback.show(activity, activity.getString(R.string.so_editor_copied, label), null);
        }
    }
}
