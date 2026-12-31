package io.github.abdurazaaqmohammed.ui.viewer.compare;

import android.content.Intent;
import android.graphics.Typeface;
import android.text.Selection;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.github.difflib.text.DiffRow;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.diff.DiffColumnSelection;
import io.github.abdurazaaqmohammed.ui.editor.diff.DiffSelectionOverlayView;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareDexActivity.DiffAdapter;

/** Rendering helpers for the diff screen of {@link CompareDexActivity}. */
final class CompareDexDiffRenderHelper {

    private CompareDexDiffRenderHelper() {
    }

    static void showSelectableDiffDialog(CompareDexActivity host) {
        if (host.diffLines.isEmpty()) return;
        SpannableStringBuilder sb = new SpannableStringBuilder();
        for (LineDiff line : host.diffLines) {
            switch (line.tag) {
                case DELETE -> host.appendDiffSpanLine(sb, "- " + line.oldLine, host.bgDeletedColor);
                case INSERT -> host.appendDiffSpanLine(sb, "+ " + line.newLine, host.bgInsertedColor);
                case CHANGE -> {
                    host.appendDiffSpanLine(sb, "- " + line.oldLine, host.bgDeletedColor);
                    host.appendDiffSpanLine(sb, "+ " + line.newLine, host.bgInsertedColor);
                }
                default -> host.appendDiffSpanLine(sb, "  " + line.oldLine, 0);
            }
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        android.content.Context dialogContext = builder.getContext();
        TextView tv = new TextView(dialogContext);
        int pad = Math.round(12 * host.getResources().getDisplayMetrics().density);
        tv.setPadding(pad, pad, pad, pad);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(11f);
        tv.setTextColor(MaterialColors.getColor(host,
                com.google.android.material.R.attr.colorOnSurface, 0xFFFFFFFF));
        tv.setTextIsSelectable(true);
        tv.setText(sb, TextView.BufferType.SPANNABLE);

        HorizontalScrollView hScroll = new HorizontalScrollView(dialogContext);
        hScroll.setFillViewport(true);
        hScroll.addView(tv);
        ScrollView vScroll = new ScrollView(dialogContext);
        vScroll.addView(hScroll);

        String title = host.currentType != null
                ? host.entryDisplayName(host.currentType)
                : host.getString(R.string.select_copy_text);

        AlertDialog dialog = builder
                .setTitle(title)
                .setView(vScroll)
                .setNeutralButton(R.string.translation_select_all, null)
                .setPositiveButton(android.R.string.copy, (d, w) -> {
                    int start = tv.getSelectionStart();
                    int end = tv.getSelectionEnd();
                    CharSequence content = tv.getText();
                    String toCopy = (start >= 0 && end > start && content != null)
                            ? content.subSequence(start, end).toString()
                            : (content != null ? content.toString() : "");
                    host.copyTextWithNotice(toCopy, host.getString(R.string.copied_to_clipboard, host.getString(android.R.string.copy)));
                })
                .setNegativeButton(R.string.close, null)
                .show();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            tv.requestFocus();
            CharSequence content = tv.getText();
            if (content instanceof Spannable sp) {
                Selection.selectAll(sp);
            }
        });
    }

    static DiffSelectionOverlayView.Host createSelectionHost(CompareDexActivity host) {
        return new DiffSelectionOverlayView.Host() {
            @Override
            public int getRowCount() {
                return host.diffLines.size();
            }

            @Override
            public boolean isUnifiedMode() {
                return host.isUnified();
            }

            @Override
            public boolean isLineAvailable(int row, int side, int subLine) {
                if (row < 0 || row >= host.diffLines.size()) return false;
                LineDiff line = host.diffLines.get(row);
                if (side == DiffColumnSelection.SIDE_LEFT) {
                    return line.tag != DiffRow.Tag.INSERT;
                }
                if (side == DiffColumnSelection.SIDE_RIGHT) {
                    return line.tag != DiffRow.Tag.DELETE;
                }
                if (side == DiffColumnSelection.SIDE_UNIFIED) {
                    if (line.tag == DiffRow.Tag.EQUAL || line.tag == DiffRow.Tag.DELETE) return subLine == 0;
                    if (line.tag == DiffRow.Tag.INSERT) return subLine == 1;
                    return subLine == 0 || subLine == 1;
                }
                return false;
            }

            @NonNull
            @Override
            public String getLineText(int row, int side, int subLine) {
                if (row < 0 || row >= host.diffLines.size()) return "";
                LineDiff line = host.diffLines.get(row);
                if (side == DiffColumnSelection.SIDE_LEFT) {
                    return line.oldLine == null ? "" : line.oldLine;
                }
                if (side == DiffColumnSelection.SIDE_RIGHT) {
                    return line.newLine == null ? "" : line.newLine;
                }
                String txt = subLine == 1 ? line.newLine : line.oldLine;
                return txt == null ? "" : txt;
            }

            @Nullable
            @Override
            public TextView findRowTextView(@NonNull RecyclerView.ViewHolder holder, int side, int subLine) {
                if (holder instanceof DiffAdapter.SideHolder sideHolder) {
                    return side == DiffColumnSelection.SIDE_RIGHT ? sideHolder.newText : sideHolder.old;
                }
                if (holder instanceof DiffAdapter.UnifiedHolder unifiedHolder) {
                    return subLine == 1 ? unifiedHolder.textNew : unifiedHolder.textOld;
                }
                return null;
            }

            @Override
            public int detectSideAt(@NonNull RecyclerView.ViewHolder holder, float xInRecycler) {
                if (host.isUnified()) return DiffColumnSelection.SIDE_UNIFIED;
                if (holder instanceof DiffAdapter.SideHolder sideHolder) {
                    float dividerX = sideHolder.old.getWidth() > 0
                            ? sideHolder.itemView.getLeft() + sideHolder.old.getRight()
                            : holder.itemView.getLeft() + holder.itemView.getWidth() * 0.5f;
                    return xInRecycler <= dividerX
                            ? DiffColumnSelection.SIDE_LEFT
                            : DiffColumnSelection.SIDE_RIGHT;
                }
                return DiffColumnSelection.SIDE_NONE;
            }

            @Override
            public int detectSubLineAt(@NonNull RecyclerView.ViewHolder holder, int side, float yInRecycler) {
                if (!host.isUnified()) return 0;
                if (holder instanceof DiffAdapter.UnifiedHolder unifiedHolder) {
                    if (unifiedHolder.rowNew.getVisibility() != View.VISIBLE) return 0;
                    if (unifiedHolder.rowOld.getVisibility() != View.VISIBLE) return 1;
                    float splitY = unifiedHolder.itemView.getTop() + unifiedHolder.rowOld.getBottom();
                    return yInRecycler <= splitY ? 0 : 1;
                }
                return 0;
            }

            @Override
            public void refreshVisibleSelection() {
                host.diffAdapter.refreshVisibleSelection(host.diffListView);
            }

            @Override
            public void onCopySelected(@NonNull String text) {
                host.copyTextWithNotice(text, host.getString(R.string.copied_to_clipboard, host.getString(android.R.string.copy)));
            }

            @Override
            public void onShareSelected(@NonNull String text) {
                Intent share = new Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, text);
                host.startActivity(Intent.createChooser(share, host.getString(R.string.share)));
            }
        };
    }
}
