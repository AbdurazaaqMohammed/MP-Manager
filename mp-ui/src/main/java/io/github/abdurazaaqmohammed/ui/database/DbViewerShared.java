package io.github.abdurazaaqmohammed.ui.database;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;

import java.io.File;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.IntConsumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.database.DatabaseFiles;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

/** Shared static helpers for the database viewer activities. Keep the moved bodies identical. */
public final class DbViewerShared {

    private DbViewerShared() {
    }

    /** Leave dialog for a dirty viewer. Pass the close, save, and discard actions. */
    public static void attemptFinish(Context context, boolean busy, boolean dirty,
                                      Runnable closeAndFinish, Runnable saveAndFinish,
                                      Runnable discardAndFinish) {
        if (busy) return;
        if (!dirty) {
            closeAndFinish.run();
            return;
        }
        DialogUtil.showStyled(BaseDialog.builder(context)
                .setTitle(R.string.sqlite_leave_title)
                .setMessage(R.string.sqlite_leave_message)
                .setPositiveButton(R.string.save, (d, w) -> saveAndFinish.run())
                .setNegativeButton(R.string.sqlite_discard, (d, w) -> discardAndFinish.run())
                .setNeutralButton(R.string.sqlite_keep_editing, null));
    }

    /** Deletes viewer work directories older than two days. */
    public static void cleanupStaleCopies(Context context, String workDir) {
        File dir = new File(context.getCacheDir(), workDir);
        File[] children = dir.listFiles();
        if (children == null) return;
        long cutoff = System.currentTimeMillis() - 2L * 24L * 60L * 60L * 1000L;
        for (File child : children) {
            if (child.lastModified() < cutoff) DatabaseFiles.deleteTree(child);
        }
    }

    /** Restores the saved grid scroll position. Wait for the rebuilt table measurement. */
    public static void restoreScroll(int restoreX, int restoreY,
                                     ScrollView verticalScroll, HorizontalScrollView dataScroll) {
        // Defer until the rebuilt table has been measured, otherwise the
        // scroll views clamp against the not-yet-measured content width.
        Runnable restoreScroll = new Runnable() {
            int attempts;
            @Override public void run() {
                boolean measured = verticalScroll.getWidth() > 0
                        && dataScroll.getChildCount() > 0
                        && dataScroll.getChildAt(0).getWidth() > dataScroll.getWidth();
                if (!measured && ++attempts < 60) {
                    verticalScroll.post(this);
                    return;
                }
                dataScroll.scrollTo(restoreX, 0);
                verticalScroll.scrollTo(0, restoreY);
            }
        };
        verticalScroll.post(restoreScroll);
    }

    /** Renders one page as a grid table. Pass viewer labels and row actions as parameters. */
    public static void renderGrid(Context context, TableLayout headerTable, TableLayout dataTable,
                                  TextView emptyView, int textColor, List<String> columnNames,
                                  List<String[]> rows, String emptyColumnsMessage,
                                  String nullValueLabel, BiConsumer<Integer, String[]> rowClick,
                                  IntConsumer rowLongClick) {
        headerTable.removeAllViews();
        dataTable.removeAllViews();
        if (columnNames.isEmpty()) {
            emptyView.setText(emptyColumnsMessage);
            emptyView.setVisibility(View.VISIBLE);
            headerTable.removeAllViews();
            dataTable.removeAllViews();
            return;
        }
        emptyView.setVisibility(View.GONE);
        int[] widths = columnWidths(context, columnNames, rows);
        TableRow header = new TableRow(context);
        for (int i = 0; i < columnNames.size(); i++) {
            TextView cell = new TextView(context);
            cell.setText(columnNames.get(i));
            AppFont.bold(cell);
            AppFont.applyTo(cell);
            cell.setTextColor(textColor);
            cell.setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10));
            cell.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            header.addView(cell, new TableRow.LayoutParams(widths[i],
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        headerTable.addView(header);
        if (rows.isEmpty()) {
            emptyView.setVisibility(View.VISIBLE);
            emptyView.setText(R.string.database_no_rows);
        }
        for (int r = 0; r < rows.size(); r++) {
            final int rowIndex = r;
            TableRow row = new TableRow(context);
            String[] values = rows.get(r);
            for (int c = 0; c < values.length; c++) {
                TextView cell = new TextView(context);
                String value = values[c];
                cell.setText(value == null ? nullValueLabel : value);
                if (value == null) cell.setAlpha(0.5f);
                cell.setTextColor(textColor);
                cell.setTypeface(Typeface.MONOSPACE);
                cell.setMaxLines(3);
                cell.setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10));
                cell.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                cell.setOnClickListener(v -> rowClick.accept(rowIndex, values));
                row.addView(cell, new TableRow.LayoutParams(widths[c],
                        ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            row.setOnLongClickListener(v -> {
                rowLongClick.accept(rowIndex);
                return true;
            });
            row.setFocusable(true);
            StringBuilder description = new StringBuilder();
            for (int c = 0; c < row.getChildCount(); c++) {
                if (c > 0) description.append(", ");
                description.append(((TextView) row.getChildAt(c)).getText());
            }
            row.setContentDescription(description);
            dataTable.addView(row);
        }
    }

    /** Reads the text of an input field. Returns an empty string when the text is null. */
    public static String text(EditText input) {
        return input.getText() == null ? "" : input.getText().toString();
    }

    /** Returns the parent folder name of a database path. Returns an empty string when missing. */
    public static String folder(String dbPath) {
        File parent = new File(dbPath).getParentFile();
        return parent == null ? "" : parent.getName();
    }

    /** Shows feedback in the bottom bar while the activity is alive. */
    public static void feedback(Activity activity, CharSequence message) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    /** Shows feedback from a string resource. */
    public static void feedback(Activity activity, @androidx.annotation.StringRes int resId) {
        feedback(activity, activity.getString(resId));
    }

    /** Shows an error dialog with the given title resource. */
    public static void showError(Context context, @androidx.annotation.StringRes int titleRes,
                                 String message) {
        DialogUtil.showStyled(BaseDialog.builder(context)
                .setTitle(titleRes)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null));
    }

    /** Shows the empty state and clears both tables. */
    public static void showEmpty(TextView emptyView, TableLayout headerTable, TableLayout dataTable,
                                 String message) {
        emptyView.setText(message);
        emptyView.setVisibility(View.VISIBLE);
        headerTable.removeAllViews();
        dataTable.removeAllViews();
    }

    /** Returns the MATCH_PARENT layout constant. */
    public static int match() {
        return ViewGroup.LayoutParams.MATCH_PARENT;
    }

    /** Returns the WRAP_CONTENT layout constant. */
    public static int wrap() {
        return ViewGroup.LayoutParams.WRAP_CONTENT;
    }

    /** Builds row LayoutParams with a bottom margin. Body verbatim from KeyValueViewerActivity.layoutParams. */
    public static LinearLayout.LayoutParams layoutParams(int bottomMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(match(), wrap());
        lp.bottomMargin = bottomMargin;
        return lp;
    }

    private static int[] columnWidths(Context context, List<String> columnNames,
                                      List<String[]> rows) {
        int[] widths = new int[columnNames.size()];
        for (int i = 0; i < widths.length; i++) {
            int longest = columnNames.get(i).length();
            for (String[] row : rows) {
                if (row[i] != null) longest = Math.max(longest, Math.min(row[i].length(), 46));
            }
            widths[i] = dp(context, Math.max(88, Math.min(236, 20 + longest * 7)));
        }
        return widths;
    }

    public static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
