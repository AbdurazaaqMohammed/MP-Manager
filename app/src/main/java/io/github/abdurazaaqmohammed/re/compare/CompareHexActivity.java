package io.github.abdurazaaqmohammed.re.compare;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.text.SpannableString;
import android.text.style.BackgroundColorSpan;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.StandardOpenOption;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.diff.FileHexSource;
import io.github.abdurazaaqmohammed.re.diff.HexDiffEngine;
import io.github.abdurazaaqmohammed.re.diff.HexSource;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.HexPageCache;

/**
 * Side-by-side hex comparator. Reads two files, aligns them at byte level and
 * shows the result as 8-byte rows with one line per side. Rows that belong to
 * a changed run carry a red left tint and a green right tint; individual
 * differing bytes inside a replacement get a stronger tint.
 *
 * <p>The view is read-only. Alignment is produced by {@link HexDiffEngine},
 * which anchors content-defined chunks and refines the gaps between them.
 */
public class CompareHexActivity extends BaseActivity {

    private static final String EXTRA_FILE1 = "file1";
    private static final String EXTRA_FILE2 = "file2";
    private static final String EXTRA_NAME1 = "name1";
    private static final String EXTRA_NAME2 = "name2";

    private static final String KEY_DIFF_ONLY = "hexcmp_diff_only";
    private static final String KEY_SCROLL_POS = "hexcmp_scroll_pos";
    private static final String KEY_SCROLL_OFFSET = "hexcmp_scroll_offset";

    private static final int BYTES_PER_ROW = 8;
    private static final int MAX_FILTER_ROWS = 3_000_000;

    private static final int FALLBACK_ERROR_BASE = 0xFFF44336;
    private static final int FALLBACK_DIFF_ADDED_BASE = 0xFF34A853;

    private int tintLeft;
    private int tintRight;
    private int tintLeftSoft;
    private int tintRightSoft;

    private static final String[] HEX_BYTES = new String[256];

    static {
        for (int i = 0; i < HEX_BYTES.length; i++) {
            HEX_BYTES[i] = String.format(Locale.US, "%02X", i);
        }
    }

    private String path1 = "";
    private String path2 = "";
    private String name1 = "";
    private String name2 = "";

    private MaterialToolbar toolbar;
    private TextView summaryView;
    private TextView detailView;
    private TextView emptyView;
    private ProgressBar progressBar;
    private RecyclerView listView;
    private LinearLayoutManager layoutManager;
    private HexDiffAdapter adapter;

    private FileChannel leftChannel;
    private FileChannel rightChannel;
    private HexPageCache leftCache;
    private HexPageCache rightCache;

    private HexDiffEngine.Result result;
    private List<HexDiffEngine.Run> runs = Collections.emptyList();
    private long[] runFirstRow = new long[0];
    private long totalRows;
    private int[] filteredRows;
    private boolean differencesOnly;
    private int restoredScrollPosition = -1;
    private int restoredScrollOffset;
    private int offsetWidth = 8;

    private volatile boolean compareStarted;
    /** Owned by this activity so destruction can dismiss and cancel it. */
    private ProgressManager progressManager;
    private volatile boolean destroyed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            differencesOnly = savedInstanceState.getBoolean(KEY_DIFF_ONLY, false);
            restoredScrollPosition = savedInstanceState.getInt(KEY_SCROLL_POS, -1);
            restoredScrollOffset = savedInstanceState.getInt(KEY_SCROLL_OFFSET, 0);
        }
        setContentView(R.layout.activity_compare_hex);

        toolbar = findViewById(R.id.compare_hex_toolbar);
        setSupportActionBar(toolbar);
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setHomeAsUpIndicator(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        summaryView = findViewById(R.id.hex_diff_summary);
        detailView = findViewById(R.id.hex_diff_detail);
        emptyView = findViewById(R.id.hex_diff_empty);
        progressBar = findViewById(R.id.hex_diff_progress);
        listView = findViewById(R.id.hex_diff_list);

        int errorColor = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorError, FALLBACK_ERROR_BASE);
        int addedColor = MaterialColors.getColor(this, R.attr.diffAdded,
                FALLBACK_DIFF_ADDED_BASE);
        tintLeft = ColorUtils.setAlphaComponent(errorColor, 0x55);
        tintLeftSoft = ColorUtils.setAlphaComponent(errorColor, 0x22);
        tintRight = ColorUtils.setAlphaComponent(addedColor, 0x55);
        tintRightSoft = ColorUtils.setAlphaComponent(addedColor, 0x22);

        layoutManager = new LinearLayoutManager(this);
        listView.setLayoutManager(layoutManager);
        listView.setHasFixedSize(true);
        listView.setItemAnimator(null);
        adapter = new HexDiffAdapter();
        listView.setAdapter(adapter);

        Intent intent = getIntent();
        path1 = stringExtra(intent, EXTRA_FILE1);
        path2 = stringExtra(intent, EXTRA_FILE2);
        name1 = displayName(stringExtra(intent, EXTRA_NAME1), path1);
        name2 = displayName(stringExtra(intent, EXTRA_NAME2), path2);

        if (actionBar != null) {
            actionBar.setTitle(R.string.compare_hex);
            String subtitle = name1;
            if (!name2.isEmpty()) subtitle = name1 + "  \u27F7  " + name2;
            actionBar.setSubtitle(subtitle);
        }

        startCompare();
    }

    private static String stringExtra(Intent intent, String key) {
        if (intent == null) return "";
        String value = intent.getStringExtra(key);
        return value == null ? "" : value;
    }

    private static String displayName(String provided, String path) {
        if (provided != null && !provided.isEmpty()) return provided;
        if (path == null || path.isEmpty()) return "";
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return slash >= 0 && slash + 1 < path.length() ? path.substring(slash + 1) : path;
    }

    // ------------------------------------------------------------------ loading

    private void startCompare() {
        if (compareStarted) return;
        compareStarted = true;
        if (path1.isEmpty() || path2.isEmpty()) {
            progressBar.setVisibility(View.GONE);
            emptyView.setVisibility(View.VISIBLE);
            emptyView.setText(R.string.hex_diff_nothing_to_show);
            return;
        }
        progressBar.setVisibility(View.VISIBLE);
        final ProgressManager progress = new ProgressManager(this, false);
        // The engine checkpoints this control, so pause/cancel are real.
        progress.setControllable(true);
        progress.setText(getString(R.string.hex_diff_loading));
        progressManager = progress;
        progress.show();

        Future<?> future = AppExecutors.io().submit(() -> {
            try (HexSource left = FileHexSource.open(new File(path1));
                 HexSource right = FileHexSource.open(new File(path2))) {
                HexDiffEngine.Result compared = HexDiffEngine.compare(left, right, progress.control(), progress::setBytes);
                AppExecutors.runOnUiIfAlive(this, () -> install(compared));
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(this, () -> {
                    dismissProgress(progress);
                    progressBar.setVisibility(View.GONE);
                    if (TransferCancelledException.isCancellation(e)) {
                        emptyView.setText(R.string.hex_diff_cancelled);
                        emptyView.setVisibility(View.VISIBLE);
                    } else {
                        new ErrorUtil(this).showError(e);
                    }
                });
            }
        });
        progress.bindFuture(future);
    }

    private void dismissProgress(ProgressManager progress) {
        if (progressManager == progress) progressManager = null;
        progress.onFinished();
        progress.dismiss();
    }

    private void install(HexDiffEngine.Result compared) {
        if (progressManager != null) dismissProgress(progressManager);
        if (destroyed) return;
        progressBar.setVisibility(View.GONE);
        try {
            leftChannel = FileChannel.open(new File(path1).toPath(), StandardOpenOption.READ);
            rightChannel = FileChannel.open(new File(path2).toPath(), StandardOpenOption.READ);
            leftCache = new HexPageCache(leftChannel);
            rightCache = new HexPageCache(rightChannel);
        } catch (IOException e) {
            new ErrorUtil(this).showError(e);
            return;
        }

        result = compared;
        runs = compared.runs();
        runFirstRow = new long[runs.size()];
        long row = 0;
        for (int i = 0; i < runs.size(); i++) {
            runFirstRow[i] = row;
            row += rowsFor(runs.get(i));
        }
        totalRows = row;

        long largestOffset = Math.max(1, Math.max(compared.leftSize(), compared.rightSize()) - 1);
        offsetWidth = Math.min(8, Math.max(4, Long.toHexString(largestOffset).length()));

        updateSummary();
        boolean empty = totalRows == 0;
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        listView.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (empty) emptyView.setText(R.string.hex_diff_both_empty);
        adapter.notifyDataSetChanged();
        if (differencesOnly) {
            setDifferencesOnly(true);
            if (filteredRows == null) differencesOnly = false;
        }
        if (restoredScrollPosition >= 0) {
            int count = adapter.getItemCount();
            if (count > 0) {
                layoutManager.scrollToPositionWithOffset(
                        Math.min(restoredScrollPosition, count - 1), restoredScrollOffset);
            }
            restoredScrollPosition = -1;
        }
        invalidateOptionsMenu();
    }

    private static long rowsFor(HexDiffEngine.Run run) {
        long left = (run.aLength + BYTES_PER_ROW - 1) / BYTES_PER_ROW;
        long right = (run.bLength + BYTES_PER_ROW - 1) / BYTES_PER_ROW;
        return Math.max(left, right);
    }

    private void updateSummary() {
        if (result == null) return;
        long bytes = Math.max(result.leftSize(), result.rightSize());
        if (result.identical()) {
            summaryView.setText(R.string.hex_diff_identical);
            detailView.setText(getString(R.string.hex_diff_identical_detail,
                    Formatter.formatShortFileSize(this, bytes), totalRows));
            return;
        }
        long changed = result.changedBytes();
        double ratio = bytes == 0 ? 0 : changed * 100.0 / bytes;
        String percent;
        if (ratio <= 0) percent = "0";
        else if (ratio < 0.1) percent = "<0.1";
        else if (ratio < 10) percent = String.format(Locale.US, "%.1f", ratio);
        else percent = String.valueOf(Math.round(ratio));
        summaryView.setText(getString(R.string.hex_diff_summary,
                Formatter.formatShortFileSize(this, changed),
                Formatter.formatShortFileSize(this, bytes),
                percent));
        detailView.setText(getString(R.string.hex_diff_detail,
                result.changedRegions(),
                Formatter.formatShortFileSize(this, result.insertedBytes()),
                Formatter.formatShortFileSize(this, result.removedBytes())));
    }

    // ------------------------------------------------------------------ menu

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_compare_hex, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem filter = menu.findItem(R.id.action_hex_diff_only);
        if (filter != null) filter.setChecked(differencesOnly);
        boolean ready = result != null && !runs.isEmpty();
        setEnabled(menu, R.id.action_hex_previous, ready);
        setEnabled(menu, R.id.action_hex_next, ready);
        setEnabled(menu, R.id.action_hex_diff_only, ready);
        setEnabled(menu, R.id.action_hex_goto, ready);
        return super.onPrepareOptionsMenu(menu);
    }

    private static void setEnabled(Menu menu, int id, boolean enabled) {
        MenuItem item = menu.findItem(id);
        if (item != null) item.setEnabled(enabled);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_hex_previous) {
            jumpToDifference(false);
            return true;
        }
        if (id == R.id.action_hex_next) {
            jumpToDifference(true);
            return true;
        }
        if (id == R.id.action_hex_diff_only) {
            setDifferencesOnly(!differencesOnly);
            return true;
        }
        if (id == R.id.action_hex_goto) {
            showGotoDialog();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // ------------------------------------------------------------------ navigation

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    private void setDifferencesOnly(boolean only) {
        if (result == null) return;
        if (!only) {
            differencesOnly = false;
            filteredRows = null;
            adapter.notifyDataSetChanged();
            invalidateOptionsMenu();
            return;
        }
        long count = 0;
        for (HexDiffEngine.Run run : runs) {
            if (run.type != HexDiffEngine.TYPE_EQUAL) count += rowsFor(run);
        }
        if (count > MAX_FILTER_ROWS) {
            feedback(R.string.hex_diff_too_many_rows);
            return;
        }
        int[] rows = new int[(int) count];
        int cursor = 0;
        for (int i = 0; i < runs.size(); i++) {
            HexDiffEngine.Run run = runs.get(i);
            if (run.type == HexDiffEngine.TYPE_EQUAL) continue;
            long runRows = rowsFor(run);
            for (long r = 0; r < runRows; r++) rows[cursor++] = (int) (runFirstRow[i] + r);
        }
        filteredRows = rows;
        differencesOnly = true;
        adapter.notifyDataSetChanged();
        if (rows.length > 0) layoutManager.scrollToPositionWithOffset(0, 0);
        invalidateOptionsMenu();
    }

    private void jumpToDifference(boolean forward) {
        if (result == null || runs.isEmpty()) return;
        long topRow = currentTopRow();
        int runIndex = topRow < 0 ? -1 : findRun(topRow);
        int target = -1;
        if (forward) {
            int start = runIndex < 0 ? 0 : runIndex;
            if (runIndex >= 0 && runs.get(runIndex).type != HexDiffEngine.TYPE_EQUAL) start = runIndex + 1;
            for (int i = start; i < runs.size(); i++) {
                if (runs.get(i).type != HexDiffEngine.TYPE_EQUAL) {
                    target = i;
                    break;
                }
            }
            if (target < 0) {
                for (int i = 0; i <= runIndex && i < runs.size(); i++) {
                    if (runs.get(i).type != HexDiffEngine.TYPE_EQUAL) {
                        target = i;
                        break;
                    }
                }
            }
        } else {
            int start = runIndex < 0 ? runs.size() - 1 : runIndex - 1;
            for (int i = start; i >= 0; i--) {
                if (runs.get(i).type != HexDiffEngine.TYPE_EQUAL) {
                    target = i;
                    break;
                }
            }
            if (target < 0) {
                for (int i = runs.size() - 1; i >= 0; i--) {
                    if (runs.get(i).type != HexDiffEngine.TYPE_EQUAL) {
                        target = i;
                        break;
                    }
                }
            }
        }
        if (target >= 0) scrollToRow(runFirstRow[target]);
    }

    private long currentTopRow() {
        int first = layoutManager.findFirstVisibleItemPosition();
        if (first < 0) return -1;
        return visibleRow(first);
    }

    private long visibleRow(int position) {
        if (filteredRows != null) {
            if (position < 0 || position >= filteredRows.length) return -1;
            return filteredRows[position] & 0xFFFFFFFFL;
        }
        return position;
    }

    private void scrollToRow(long row) {
        if (row < 0 || row >= totalRows) return;
        if (filteredRows == null) {
            layoutManager.scrollToPositionWithOffset((int) row, 0);
            return;
        }
        int low = 0;
        int high = filteredRows.length - 1;
        int found = filteredRows.length;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            if ((filteredRows[mid] & 0xFFFFFFFFL) < row) low = mid + 1;
            else {
                found = mid;
                high = mid - 1;
            }
        }
        if (found >= filteredRows.length) found = Math.max(0, filteredRows.length - 1);
        layoutManager.scrollToPositionWithOffset(found, 0);
    }

    private void showGotoDialog() {
        if (result == null) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(dialogContext);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);

        EditText leftInput = new EditText(dialogContext);
        leftInput.setHint(R.string.hex_diff_offset_left);
        leftInput.setSingleLine(true);
        leftInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        EditText rightInput = new EditText(dialogContext);
        rightInput.setHint(R.string.hex_diff_offset_right);
        rightInput.setSingleLine(true);
        rightInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        // Shared outlined fields and horizontal dialog buttons, matching the
        // hex editor's goto dialog instead of bare EditTexts.
        box.addView(UiFields.wrap(dialogContext, leftInput, getString(R.string.hex_diff_offset_left), 0));
        TextInputLayout rightField =
                UiFields.wrap(dialogContext, rightInput, getString(R.string.hex_diff_offset_right), 0);
        LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rightParams.topMargin = pad / 2;
        rightField.setLayoutParams(rightParams);
        box.addView(rightField);

        androidx.appcompat.app.AlertDialog gotoDialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.hex_diff_goto)
                .setView(KeyboardUtil.boundedScroll(dialogContext, box))
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    long left = parseHex(leftInput.getText().toString());
                    long right = parseHex(rightInput.getText().toString());
                    long row = left >= 0 ? rowForOffset(true, left) : -1;
                    if (row < 0 && right >= 0) row = rowForOffset(false, right);
                    if (row < 0) {
                        feedback(R.string.hex_diff_offset_invalid);
                        return;
                    }
                    scrollToRow(row);
                })
                .setNegativeButton(android.R.string.cancel, null));
        KeyboardUtil.resizeForIme(gotoDialog);
    }

    private static long parseHex(String raw) {
        if (raw == null) return -1;
        String text = raw.trim();
        if (text.isEmpty()) return -1;
        if (text.startsWith("0x") || text.startsWith("0X")) text = text.substring(2);
        text = text.replace(" ", "");
        if (text.isEmpty()) return -1;
        try {
            return Long.parseUnsignedLong(text, 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private long rowForOffset(boolean leftSide, long offset) {
        for (int i = 0; i < runs.size(); i++) {
            HexDiffEngine.Run run = runs.get(i);
            long start = leftSide ? run.aStart : run.bStart;
            long length = leftSide ? run.aLength : run.bLength;
            if (length > 0 && offset >= start && offset < start + length) {
                return runFirstRow[i] + (offset - start) / BYTES_PER_ROW;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------ rows

    private int findRun(long row) {
        int low = 0;
        int high = runFirstRow.length - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            long start = runFirstRow[mid];
            long end = mid + 1 < runFirstRow.length ? runFirstRow[mid + 1] : totalRows;
            if (row < start) high = mid - 1;
            else if (row >= end) low = mid + 1;
            else return mid;
        }
        return -1;
    }

    private int readByte(HexPageCache cache, long offset) {
        if (cache == null || offset < 0) return -1;
        try {
            return cache.read(offset);
        } catch (IOException e) {
            return -1;
        }
    }

    private int visibleCount() {
        if (filteredRows != null) return filteredRows.length;
        return (int) Math.min(Integer.MAX_VALUE, totalRows);
    }

    private final class HexDiffAdapter extends RecyclerView.Adapter<HexDiffAdapter.RowHolder> {

        @NonNull
        @Override
        public RowHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(CompareHexActivity.this)
                    .inflate(R.layout.item_hex_diff_row, parent, false);
            return new RowHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RowHolder holder, int position) {
            bindRow(holder, position);
        }

        @Override
        public int getItemCount() {
            return result == null ? 0 : visibleCount();
        }

        final class RowHolder extends RecyclerView.ViewHolder {
            final View leftLine;
            final View rightLine;
            final TextView leftOffset;
            final TextView rightOffset;
            final TextView leftAscii;
            final TextView rightAscii;
            final TextView[] leftCells = new TextView[BYTES_PER_ROW];
            final TextView[] rightCells = new TextView[BYTES_PER_ROW];

            RowHolder(@NonNull View itemView) {
                super(itemView);
                leftLine = itemView.findViewById(R.id.hex_diff_left_line);
                rightLine = itemView.findViewById(R.id.hex_diff_right_line);
                leftOffset = itemView.findViewById(R.id.hex_diff_left_offset);
                rightOffset = itemView.findViewById(R.id.hex_diff_right_offset);
                leftAscii = itemView.findViewById(R.id.hex_diff_left_ascii);
                rightAscii = itemView.findViewById(R.id.hex_diff_right_ascii);
                int[] leftIds = {R.id.hex_diff_lcell0, R.id.hex_diff_lcell1, R.id.hex_diff_lcell2,
                        R.id.hex_diff_lcell3, R.id.hex_diff_lcell4, R.id.hex_diff_lcell5,
                        R.id.hex_diff_lcell6, R.id.hex_diff_lcell7};
                int[] rightIds = {R.id.hex_diff_rcell0, R.id.hex_diff_rcell1, R.id.hex_diff_rcell2,
                        R.id.hex_diff_rcell3, R.id.hex_diff_rcell4, R.id.hex_diff_rcell5,
                        R.id.hex_diff_rcell6, R.id.hex_diff_rcell7};
                for (int i = 0; i < BYTES_PER_ROW; i++) {
                    leftCells[i] = itemView.findViewById(leftIds[i]);
                    rightCells[i] = itemView.findViewById(rightIds[i]);
                }
                leftOffset.setTypeface(Typeface.MONOSPACE);
                rightOffset.setTypeface(Typeface.MONOSPACE);
                leftAscii.setTypeface(Typeface.MONOSPACE);
                rightAscii.setTypeface(Typeface.MONOSPACE);
            }
        }
    }

    private void bindRow(@NonNull HexDiffAdapter.RowHolder holder, int position) {
        long row = filteredRows != null ? (filteredRows[position] & 0xFFFFFFFFL) : position;
        int runIndex = findRun(row);
        if (runIndex < 0) {
            holder.leftLine.setVisibility(View.GONE);
            holder.rightLine.setVisibility(View.GONE);
            return;
        }
        HexDiffEngine.Run run = runs.get(runIndex);
        long local = row - runFirstRow[runIndex];
        long leftOffset = run.aStart + local * BYTES_PER_ROW;
        long rightOffset = run.bStart + local * BYTES_PER_ROW;
        int leftCount = run.type == HexDiffEngine.TYPE_INSERT ? 0
                : (int) Math.max(0, Math.min(BYTES_PER_ROW, run.aLength - local * BYTES_PER_ROW));
        int rightCount = run.type == HexDiffEngine.TYPE_DELETE ? 0
                : (int) Math.max(0, Math.min(BYTES_PER_ROW, run.bLength - local * BYTES_PER_ROW));

        holder.leftLine.setVisibility(leftCount > 0 ? View.VISIBLE : View.GONE);
        holder.rightLine.setVisibility(rightCount > 0 ? View.VISIBLE : View.GONE);

        int[] leftBytes = new int[BYTES_PER_ROW];
        int[] rightBytes = new int[BYTES_PER_ROW];
        for (int i = 0; i < leftCount; i++) leftBytes[i] = readByte(leftCache, leftOffset + i);
        for (int i = 0; i < rightCount; i++) rightBytes[i] = readByte(rightCache, rightOffset + i);

        int[] leftTint = new int[BYTES_PER_ROW];
        int[] rightTint = new int[BYTES_PER_ROW];
        if (run.type == HexDiffEngine.TYPE_DELETE) {
            for (int i = 0; i < leftCount; i++) leftTint[i] = tintLeftSoft;
        } else if (run.type == HexDiffEngine.TYPE_INSERT) {
            for (int i = 0; i < rightCount; i++) rightTint[i] = tintRightSoft;
        } else if (run.type == HexDiffEngine.TYPE_MODIFIED) {
            for (int i = 0; i < BYTES_PER_ROW; i++) {
                boolean hasLeft = i < leftCount && leftBytes[i] >= 0;
                boolean hasRight = i < rightCount && rightBytes[i] >= 0;
                if (hasLeft && hasRight) {
                    if (leftBytes[i] != rightBytes[i]) {
                        leftTint[i] = tintLeft;
                        rightTint[i] = tintRight;
                    }
                } else if (hasLeft) {
                    leftTint[i] = tintLeftSoft;
                } else if (hasRight) {
                    rightTint[i] = tintRightSoft;
                }
            }
        }

        bindPane(holder.leftOffset, holder.leftCells, holder.leftAscii,
                leftOffset, leftBytes, leftTint, leftCount);
        bindPane(holder.rightOffset, holder.rightCells, holder.rightAscii,
                rightOffset, rightBytes, rightTint, rightCount);
    }

    private void bindPane(TextView offsetView, TextView[] cells, TextView asciiView,
                          long offset, int[] bytes, int[] tints, int count) {
        if (count <= 0) {
            offsetView.setText("");
            for (TextView cell : cells) {
                cell.setText("");
                cell.setBackground(null);
            }
            asciiView.setText("");
            return;
        }
        offsetView.setText(String.format(Locale.US, "%0" + offsetWidth + "X", offset));

        StringBuilder text = new StringBuilder(BYTES_PER_ROW);
        for (int i = 0; i < BYTES_PER_ROW; i++) {
            TextView cell = cells[i];
            if (i >= count || bytes[i] < 0) {
                cell.setText("");
                cell.setBackground(null);
                text.append(' ');
                continue;
            }
            int value = bytes[i];
            cell.setText(HEX_BYTES[value]);
            if (tints[i] != 0) cell.setBackgroundColor(tints[i]);
            else cell.setBackground(null);
            text.append(value >= 0x20 && value <= 0x7E ? (char) value : '.');
        }

        SpannableString ascii = new SpannableString(text.toString());
        for (int i = 0; i < BYTES_PER_ROW && i < count; i++) {
            if (tints[i] != 0) {
                ascii.setSpan(new BackgroundColorSpan(tints[i]), i, i + 1, 0);
            }
        }
        asciiView.setText(ascii);
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        // Explicit keys because install is async and positions live in
        // filtered space when the filter is on; RecyclerView hierarchy
        // state alone cannot restore this reliably.
        outState.putBoolean(KEY_DIFF_ONLY, differencesOnly);
        int pos = layoutManager == null ? -1 : layoutManager.findFirstVisibleItemPosition();
        outState.putInt(KEY_SCROLL_POS, pos);
        int offset = 0;
        if (pos >= 0 && layoutManager != null && listView != null
                && layoutManager.getChildAt(0) != null) {
            offset = layoutManager.getChildAt(0).getTop() - listView.getPaddingTop();
        }
        outState.putInt(KEY_SCROLL_OFFSET, offset);
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        if (progressManager != null) {
            // Cancel first so the worker unwinds at its next checkpoint
            // instead of finishing a comparison nobody will see, then
            // dismiss so the ticker and static live-instance registration
            // stop retaining this activity.
            progressManager.control().cancel();
            dismissProgress(progressManager);
        }
        closeQuietly(leftChannel);
        closeQuietly(rightChannel);
        leftChannel = null;
        rightChannel = null;
        if (leftCache != null) {
            leftCache.clear();
            leftCache = null;
        }
        if (rightCache != null) {
            rightCache.clear();
            rightCache = null;
        }
        super.onDestroy();
    }

    private static void closeQuietly(FileChannel channel) {
        if (channel == null) return;
        try {
            channel.close();
        } catch (IOException ignored) {
        }
    }
}
