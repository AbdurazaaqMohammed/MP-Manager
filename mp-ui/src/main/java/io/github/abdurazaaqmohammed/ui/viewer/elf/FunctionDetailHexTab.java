package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.google.android.material.color.MaterialColors;

import java.io.File;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.HexWindow;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.Exceptions;

/**
 * Hex tab renderer for FunctionDetailActivity.
 * Extracted from FunctionDetailActivity. W-13 pass 1.
 */
final class FunctionDetailHexTab {

    void renderHexTab(FunctionDetailActivity activity, int onSurface, int onSurfaceVariant) {
        if (activity.currentFunction == null || activity.functionSize <= 0 || activity.functionOffset < 0 || activity.soPath == null) {
            activity.renderPlaceholderTab(activity.getString(R.string.so_editor_no_insns), onSurfaceVariant);
            return;
        }

        final HexWindow window;
        try {
            window = activity.port().readHexWindow(new File(activity.soPath), activity.currentFunction.fileOffset,
                    activity.functionSize, FunctionDetailActivity.MAX_HEX_BYTES);
        } catch (Exception e) {
            activity.renderPlaceholderTab(Exceptions.briefMessage(e), onSurfaceVariant);
            return;
        }
        if (window == null || window.isEmpty()) {
            activity.renderPlaceholderTab(activity.getString(R.string.so_editor_no_insns), onSurfaceVariant);
            return;
        }
        long baseAligned = window.baseOffset;
        long fnStart = window.functionStart;
        long fnEnd = window.functionEnd;
        byte[] buf = window.data;
        int read = window.length;

        int surface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT);
        int dividerCol = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT);
        int secondary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSecondary, Color.TRANSPARENT);
        int onSecondary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSecondary, Color.TRANSPARENT);
        int gutterCol = FunctionDetailActivity.withAlpha(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT), 0x28);
        int dimCol = FunctionDetailActivity.withAlpha(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT), 0x33);
        int selBg = FunctionDetailActivity.withAlpha(secondary, 0x99);
        int searchBg = FunctionDetailActivity.withAlpha(MaterialColors.getColor(activity,
                com.google.android.material.R.attr.colorTertiary, Color.TRANSPARENT), 0x44);
        int currentSearchBg = FunctionDetailActivity.withAlpha(MaterialColors.getColor(activity,
                com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT), 0x88);

        // Status bar text showing currently selected byte offset (e.g. "OFF 00AD435C").
        TextView offStatus = new TextView(activity);
        offStatus.setText(String.format(Locale.US, "OFF %08X", fnStart & 0xFFFFFFFFL));
        offStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        offStatus.setTypeface(Typeface.MONOSPACE);
        offStatus.setTextColor(onSurface);
        offStatus.setPadding(activity.dp(12), activity.dp(8), activity.dp(14), activity.dp(8));
        offStatus.setClickable(true);
        offStatus.setFocusable(true);
        offStatus.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));

        // 16-byte-per-row Canvas Hex + ASCII grid (matches MT Manager layout).
        MtHexGridView grid = new MtHexGridView(activity, buf, read, baseAligned, fnStart, fnEnd,
                onSurface, onSurfaceVariant, dividerCol, gutterCol, dimCol, selBg, onSecondary,
                searchBg, currentSearchBg);
        grid.setOnOffsetSelected(selOff -> {
            offStatus.setText(String.format(Locale.US, "OFF %08X", selOff & 0xFFFFFFFFL));
        });
        activity.searchOps.noteHexWindow(baseAligned, buf, read, grid);
        offStatus.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                String txt = offStatus.getText().toString();
                cm.setPrimaryClip(ClipData.newPlainText("OFF", txt));
                MpFeedback.show(activity, "Copied " + txt, activity.bottomBar);
            }
        });

        // Fixed column header:  0 1 2 3 4 5 6 7 8 9 A B C D E F | 0123456789ABCDEF
        MtHexHeaderView header = new MtHexHeaderView(activity, onSurfaceVariant, surface, dividerCol);
        header.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, activity.dp(22)));
        activity.contentContainer.addView(header);

        View topRule = new View(activity);
        topRule.setBackgroundColor(dividerCol);
        topRule.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        activity.contentContainer.addView(topRule);

        activity.contentContainer.addView(grid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Status strip: keyboard/edit icon on left, "OFF 00AD435C" on right.
        LinearLayout statusBar = new LinearLayout(activity);
        statusBar.setOrientation(LinearLayout.HORIZONTAL);
        statusBar.setGravity(Gravity.CENTER_VERTICAL);
        statusBar.setBackgroundColor(surface);
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = activity.dp(4);
        statusBar.setLayoutParams(sbLp);

        ImageButton editHexBtn = new ImageButton(activity);
        editHexBtn.setImageResource(R.drawable.hex_keyboard_24px);
        editHexBtn.setContentDescription(activity.getString(R.string.cd_edit_bytes));
        editHexBtn.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        editHexBtn.setLayoutParams(new LinearLayout.LayoutParams(activity.dp(44), activity.dp(38)));
        DrawableCompat.setTint(editHexBtn.getDrawable(), onSurfaceVariant);
        editHexBtn.setOnClickListener(v -> activity.showEditInstructionsDialog());

        View spacer = new View(activity);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));

        statusBar.addView(editHexBtn);
        statusBar.addView(spacer);
        statusBar.addView(offStatus);
        activity.contentContainer.addView(statusBar);
    }
}
