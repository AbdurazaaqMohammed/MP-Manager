package io.github.abdurazaaqmohammed.ui.viewer.compare;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.text.Selection;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.github.difflib.text.DiffRow;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.compare.CompareTextViewMath;
import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;
import io.github.abdurazaaqmohammed.domain.compare.text.TextDiffHunk;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.diff.DiffColumnSelection;
import io.github.abdurazaaqmohammed.ui.editor.diff.DiffHorizontalScrollController;
import io.github.abdurazaaqmohammed.ui.editor.diff.DiffSelectionOverlayView;
import io.github.abdurazaaqmohammed.ui.editor.diff.DualDiffCanvasView;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareTextActivity.DiffAdapter;

/** Zoom, selection, and copy helpers extracted from {@link CompareTextActivity}. */
public final class CompareTextActivityMergeHelperSelection {

    private CompareTextActivityMergeHelperSelection() {
    }

    /** Wires canvas zoom, row selection overlay, and the shared horizontal scroll controller. */
    public static void setupDiffZoomAndSelection(CompareTextActivity host) {
        io.github.abdurazaaqmohammed.ui.editor.diff.DualDiffCanvasSelectionOverlay.attach(host.diffCanvasView);
        host.diffCanvasView.setWordWrap(host.wordWrap);
        host.diffCanvasView.setZoomScale(host.zoomScale);
        host.diffCanvasView.setOnZoomChangeListener((scale, finished) -> {
            host.zoomScale = scale;
            if (host.diffScroll != null) host.diffScroll.setZoomScale(scale);
            if (finished) {
                host.persistZoomScale(scale);
            }
        });
        host.diffCanvasView.setOnLineLongPressListener((leftPane, lineIndex, lineNumber,
                                                       lineText, hunkIndex) ->
                showSideLineActionsDialog(host, leftPane, lineIndex, lineNumber, lineText, hunkIndex));

        TypedValue highlightTv = new TypedValue();
        if (host.getTheme().resolveAttribute(android.R.attr.textColorHighlight, highlightTv, true)) {
            if (highlightTv.resourceId != 0) {
                host.selectionHighlightColor = ContextCompat.getColor(host, highlightTv.resourceId);
            } else if (highlightTv.data != 0) {
                host.selectionHighlightColor = highlightTv.data;
            }
        }
        host.selectionOverlay = host.findViewById(R.id.text_diff_selection_overlay);
        if (host.selectionOverlay != null) {
            host.selectionOverlay.attach(host.diffListView, createSelectionHost(host));
        }

        host.diffScroll = new DiffHorizontalScrollController(host, host.diffListView, true,
                new DiffHorizontalScrollController.Host() {
                    @Override
                    public void applyScrollToHolder(@NonNull RecyclerView.ViewHolder holder, int scrollX) {
                        if (holder instanceof DiffAdapter.UnifiedHolder unified) {
                            if (unified.textOld.getScrollX() != scrollX) unified.textOld.scrollTo(scrollX, 0);
                            if (unified.textNew.getScrollX() != scrollX) unified.textNew.scrollTo(scrollX, 0);
                        }
                    }

                    @Override
                    public boolean isDraggingSelection() {
                        return host.selectionOverlay != null && host.selectionOverlay.isDragging();
                    }

                    @Override
                    public void cancelSelectionGesture() {
                        if (host.selectionOverlay != null) host.selectionOverlay.cancelPendingGesture();
                    }

                    @Override
                    public void hideSelectionActionMode() {
                        if (host.selectionOverlay != null) host.selectionOverlay.hideActionModeTemporarily(2500);
                    }

                    @Override
                    public void revealSelectionActionMode() {
                        if (host.selectionOverlay != null && !host.selectionOverlay.isDragging()) {
                            host.selectionOverlay.revealActionMode();
                        }
                    }

                    @Override
                    public void onAfterScrollApplied() {
                        if (host.selectionOverlay != null) host.selectionOverlay.invalidate();
                    }

                    @Override
                    public void onZoomChanged(float scale, boolean finished) {
                        host.zoomScale = scale;
                        host.diffCanvasView.setZoomScale(scale);
                        applyZoomToVisibleUnifiedRows(host, scale);
                        if (host.selectionOverlay != null) host.selectionOverlay.invalidate();
                        if (finished) {
                            host.persistZoomScale(scale);
                            if (host.diffListView != null) host.diffListView.requestLayout();
                        }
                    }
                });
        host.diffScroll.setUnified(true);
        host.diffScroll.setZoomScale(host.zoomScale);
        host.diffScroll.setWordWrap(host.wordWrap);
    }

    private static void applyZoomToVisibleUnifiedRows(CompareTextActivity host, float scale) {
        if (host.diffListView == null) return;
        int containerW = host.diffListView.getWidth();
        int count = host.diffListView.getChildCount();
        for (int i = 0; i < count; i++) {
            RecyclerView.ViewHolder holder = host.diffListView.getChildViewHolder(host.diffListView.getChildAt(i));
            if (holder instanceof DiffAdapter.UnifiedHolder u) {
                DiffHorizontalScrollController.applyUnifiedZoom(
                        u.numOld, u.markerOld, u.textOld,
                        u.numNew, u.markerNew, u.textNew,
                        scale, containerW, host.maxUnifiedLineNumber);
            }
        }
    }

    public static DiffSelectionOverlayView.Host createSelectionHost(CompareTextActivity host) {
        return new DiffSelectionOverlayView.Host() {
            @Override
            public int getRowCount() {
                return host.visibleLines.size();
            }

            @Override
            public boolean isUnifiedMode() {
                return true;
            }

            @Override
            public boolean isLineAvailable(int row, int side, int subLine) {
                if (row < 0 || row >= host.visibleLines.size() || side != DiffColumnSelection.SIDE_UNIFIED) {
                    return false;
                }
                return CompareTextViewMath.defaultInstance.isUnifiedSubLineAvailable(
                        host.visibleLines.get(row).tag, subLine);
            }

            @NonNull
            @Override
            public String getLineText(int row, int side, int subLine) {
                if (row < 0 || row >= host.visibleLines.size()) return "";
                LineDiff line = host.visibleLines.get(row);
                String txt = subLine == 1 ? line.newLine : line.oldLine;
                return DualDiffCanvasView.sanitizeDisplayText(txt);
            }

            @Nullable
            @Override
            public TextView findRowTextView(@NonNull RecyclerView.ViewHolder holder, int side, int subLine) {
                if (holder instanceof DiffAdapter.UnifiedHolder u) {
                    return subLine == 1 ? u.textNew : u.textOld;
                }
                return null;
            }

            @Override
            public int detectSideAt(@NonNull RecyclerView.ViewHolder holder, float xInRecycler) {
                return DiffColumnSelection.SIDE_UNIFIED;
            }

            @Override
            public int detectSubLineAt(@NonNull RecyclerView.ViewHolder holder, int side, float yInRecycler) {
                if (holder instanceof DiffAdapter.UnifiedHolder u) {
                    return CompareTextViewMath.defaultInstance.detectUnifiedSubLine(
                            yInRecycler, u.itemView.getTop(), u.rowOld.getBottom(),
                            u.rowNew.getVisibility() == View.VISIBLE,
                            u.rowOld.getVisibility() == View.VISIBLE);
                }
                return 0;
            }

            @Override
            public void refreshVisibleSelection() {
                host.diffAdapter.refreshVisibleSelection(host.diffListView);
            }

            @Override
            public void onCopySelected(@NonNull String text) {
                copyTextWithNotice(host, text, host.getString(
                        R.string.copied_to_clipboard, host.getString(android.R.string.copy)));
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

    public static void showSideLineActionsDialog(CompareTextActivity host, boolean leftPane,
                                                 int lineIndex, int lineNumber,
                                                 @NonNull String sanitizedLine, int hunkIndex) {
        if (host.isFinishing() || host.isDestroyed()) return;
        List<String> sideLines = leftPane ? host.rawLeftPaneLines : host.rawRightPaneLines;
        String exactLine = (lineIndex >= 0 && lineIndex < sideLines.size())
                ? sideLines.get(lineIndex) : sanitizedLine;
        TextDiffHunk hunk = (hunkIndex >= 0 && hunkIndex < host.visibleHunks.size())
                ? host.visibleHunks.get(hunkIndex) : null;
        boolean hasDiffBlock = hunk != null && hunk.tag != DiffRow.Tag.EQUAL;
        String blockText = exactLine;
        if (hasDiffBlock) {
            String slice = CompareTextViewMath.defaultInstance.blockTextSlice(
                    sideLines, leftPane ? hunk.leftStart : hunk.rightStart,
                    leftPane ? hunk.leftEnd : hunk.rightEnd);
            if (slice != null) {
                blockText = slice;
            } else {
                hasDiffBlock = false;
            }
        }
        String sideLabel = leftPane ? host.names1 : host.names2;
        String title = TextUtils.isEmpty(sideLabel) ? host.getString(R.string.compare_text) : sideLabel;
        final boolean showBlockOption = hasDiffBlock;
        final String finalBlockText = blockText;
        List<String> labels = new ArrayList<>(3);
        labels.add(host.getString(R.string.copy_line));
        if (showBlockOption) {
            labels.add(host.getString(R.string.copy_diff));
        }
        labels.add(host.getString(R.string.select_copy_text));

        AlertDialog dialog = BaseDialog.builder(host)
                .setTitle(title)
                .setItems(labels.toArray(new CharSequence[0]), (d, which) -> {
                    if (which == 0) {
                        copyTextWithNotice(host, exactLine,
                                host.getString(R.string.copied_to_clipboard, host.getString(R.string.copy_line)));
                    } else if (showBlockOption && which == 1) {
                        copyTextWithNotice(host, finalBlockText,
                                host.getString(R.string.copied_to_clipboard, host.getString(R.string.copy_diff)));
                    } else {
                        showSelectableTextDialog(host, showBlockOption ? finalBlockText : exactLine, title);
                    }
                })
                .show();
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
    }

    private static void showSelectableTextDialog(CompareTextActivity host,
                                                 @NonNull String content, @NonNull String title) {
        if (host.isFinishing() || host.isDestroyed()) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dialogContext = builder.getContext();
        TextView tv = new TextView(dialogContext);
        int pad = Math.round(12 * host.getResources().getDisplayMetrics().density);
        tv.setPadding(pad, pad, pad, pad);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(11f);
        tv.setTextColor(MaterialColors.getColor(host,
                com.google.android.material.R.attr.colorOnSurface, 0xFFFFFFFF));
        tv.setTextIsSelectable(true);
        tv.setText(new SpannableString(content), TextView.BufferType.SPANNABLE);

        HorizontalScrollView hScroll = new HorizontalScrollView(dialogContext);
        hScroll.setFillViewport(true);
        hScroll.addView(tv);
        ScrollView vScroll = new ScrollView(dialogContext);
        vScroll.addView(hScroll);

        AlertDialog dialog = builder
                .setTitle(title)
                .setView(vScroll)
                .setNeutralButton(R.string.translation_select_all, null)
                .setPositiveButton(android.R.string.copy, (d, w) -> {
                    int start = tv.getSelectionStart();
                    int end = tv.getSelectionEnd();
                    CharSequence text = tv.getText();
                    String toCopy = (start >= 0 && end > start && text != null)
                            ? text.subSequence(start, end).toString()
                            : (text != null ? text.toString() : "");
                    copyTextWithNotice(host, toCopy,
                            host.getString(R.string.copied_to_clipboard, host.getString(android.R.string.copy)));
                })
                .setNegativeButton(R.string.close, null)
                .show();
        DialogUtil.keepButtonsHorizontal(dialog);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            tv.requestFocus();
            CharSequence text = tv.getText();
            if (text instanceof Spannable sp) {
                Selection.selectAll(sp);
            }
        });
    }

    private static void copyTextWithNotice(CompareTextActivity host,
                                           @NonNull String text, @NonNull String notice) {
        ClipboardManager cm = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("text_compare", text));
        }
        host.feedback(notice);
    }
}
