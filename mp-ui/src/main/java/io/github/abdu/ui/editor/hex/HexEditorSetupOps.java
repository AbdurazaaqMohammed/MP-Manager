package io.github.abdu.ui.editor.hex;

import android.os.Bundle;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.Locale;

import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.editor.core.EditorLongPressHints;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdu.util.misc.HexPageCache;
import io.github.abdu.util.misc.HexViewport;

import io.github.abdurazaaqmohammed.MPManager.R;

// HexEditorActivity onCreate wiring, header/keypad setup, feedback and dialog chrome. Bodies move verbatim from HexEditorActivity.
public final class HexEditorSetupOps {

    private HexEditorSetupOps() {
    }

    public static void onCreate(HexEditorActivity host, Bundle savedInstanceState) {
        host.saveState = new ViewModelProvider(host).get(HexEditorActivity.SaveState.class);
        if (savedInstanceState != null) {
            host.saveState.restoreResult(savedInstanceState.getParcelable(HexEditorActivity.KEY_EDIT_RESULT));
        }
        if (host.saveState.result() != null) host.setEditorResult(757, host.saveState.result());
        host.busy = host.saveState.isSaving();
        host.setContentView(R.layout.activity_hex_editor);

        String path = host.getIntent().getStringExtra("path");
        host.file = path != null ? new File(path) : null;
        String rop = host.getIntent().getStringExtra("rootOriginalPath");
        if (rop != null && !rop.isEmpty() && host.file != null
                && !rop.equals(host.file.getAbsolutePath())) {
            host.rootOriginalPath = rop;
        }
        if (host.file == null || !host.file.isFile()) {
            feedback(host, host.getString(R.string.hex_file_not_found));
            host.finish();
            return;
        }
        try {
            try {
                host.raf = new RandomAccessFile(host.file, "rw");
                host.readOnly = false;
            } catch (Exception e) {
                host.raf = new RandomAccessFile(host.file, "r");
                host.readOnly = true;
            }
            host.size = host.raf.length();
            host.originalSize = host.size;
            host.writable = !host.readOnly;
            host.readOnly |= host.size > 32L * 1024 * 1024;
            host.pageCache = new HexPageCache(host.raf.getChannel());
            host.viewport.resize(host.size);
        } catch (Exception e) {
            new ErrorUtil(host).showError(e);
            host.finish();
            return;
        }

        ParkedHexState parked = host.saveState.document != null ? host.saveState.document
                : host.takeParkedStateCompat();
        if (parked != null && (parked == host.saveState.document || parked.originalSize == host.originalSize)) {
            HexEditorNavigationOps.restoreDocument(host, parked);
        }

        MaterialToolbar toolbar = host.findViewById(R.id.hexToolbar);
        toolbar.setTitle(R.string.hex_editor);
        toolbar.setSubtitle(host.rootOriginalPath != null
                ? new File(host.rootOriginalPath).getName() + " (root)"
                : host.file.getName());
        host.setSupportActionBar(toolbar);
        ActionBar actionBar = host.getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setHomeAsUpIndicator(R.drawable.ic_back);
        }
        toolbar.setNavigationOnClickListener(v -> HexEditorNavigationOps.handleBack(host));

        host.tapDetector = new GestureDetector(host, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                View v = host.lastTouchedCell;
                if (v != null && v.getTag() instanceof Number) {
                    HexEditorSelectionOps.clearSelection(host);
                    HexEditorSelectionOps.setCursor(host, ((Number) v.getTag()).longValue(), false);
                }
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                View v = host.lastTouchedCell;
                if (v == null || !(v.getTag() instanceof Number)) return;
                host.selectionAnchor = ((Number) v.getTag()).longValue();
                host.menuAnchorByte = host.selectionAnchor;
                host.selectionWasEmpty = host.selStart < 0;
                host.selectionIntercepted = false;
                // Highlight the pressed byte immediately; it becomes the drag
                // anchor as soon as the finger moves, or the menu opens on release.
                if (host.selectionWasEmpty) HexEditorSelectionOps.setSelectionRange(host, host.selectionAnchor, host.selectionAnchor);
                host.selectionDrag = true;
            }
        });

        setupHeader(host);

        host.statusText = host.findViewById(R.id.statusText);
        host.recycler = host.findViewById(R.id.hexRecycler);
        host.layoutManager = new LinearLayoutManager(host);
        host.recycler.setLayoutManager(host.layoutManager);
        host.recycler.addOnItemTouchListener(host.dragInterceptor);
        host.adapter = host.new HexRowAdapter();
        host.recycler.setAdapter(host.adapter);
        host.recycler.setHasFixedSize(true);
        host.recycler.setItemAnimator(null);
        host.recycler.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView view, int dx, int dy) {
                if (dy == 0 || host.busy) return;
                int first = host.layoutManager.findFirstVisibleItemPosition();
                int last = host.layoutManager.findLastVisibleItemPosition();
                if (first < 0) return;
                boolean previous = dy < 0 && first < 16 && host.viewport.firstRow() > 0;
                boolean next = dy > 0 && last >= host.viewport.rowCount() - 16 && host.viewport.hasNextWindow();
                if (!previous && !next) return;
                long offset = host.viewport.offset(first);
                View row = host.layoutManager.findViewByPosition(first);
                int top = row != null ? row.getTop() : 0;
                if (host.viewport.shift((previous ? -1 : 1) * HexViewport.MAX_ROWS / 2)) {
                    host.adapter.notifyDataSetChanged();
                    host.layoutManager.scrollToPositionWithOffset(host.viewport.position(offset), top);
                }
            }
        });

        setupKeypad(host);

        View keypad = host.findViewById(R.id.hexKeypad);
        keypad.setVisibility(host.readOnly ? View.GONE : View.VISIBLE);
        host.findViewById(R.id.btnToggleKeypad).setOnClickListener(v -> {
            if (host.readOnly) HexEditorNavigationOps.enableEditing(host);
            else keypad.setVisibility(keypad.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        });

        host.searchPanel = host.findViewById(R.id.searchPanel);
        host.inspectorPanel = host.findViewById(R.id.inspectorPanel);
        host.searchController = new HexSearchController(host, host.searchPanel);
        HexEditorInspectorOps.setupInspector(host);

        HexEditorSelectionOps.updateStatus(host);

        if (parked != null) {
            host.adapter.notifyDataSetChanged();
            long target = Math.min(Math.max(0, parked.cursorPos), Math.max(0, host.size - 1));
            boolean restoredNibble = parked.nibbleHigh;
            host.recycler.post(() -> {
                HexEditorSelectionOps.setCursor(host, target, true);
                host.nibbleHigh = restoredNibble;
            });
        } else {
            long initialOffset = host.getIntent().getLongExtra("offset", -1);
            if (host.readOnly && host.writable) feedback(host, R.string.editor_large_read_only);
            if (initialOffset >= 0) {
                host.recycler.post(() -> HexEditorSelectionOps.setCursor(host, Math.min(initialOffset, Math.max(0, host.size - 1)), true));
            }
        }
        EditorLongPressHints.showIfNeeded(host, "hex_editor", R.string.hex_editor,
                EditorLongPressHints.minimizeHint(),
                EditorLongPressHints.hint(R.string.lp_target_hex_byte, R.string.lp_action_hex_select));
    }

    public static void setupHeader(HexEditorActivity host) {
        View header = host.findViewById(R.id.hexHeader);
        int[] cellIds = {R.id.cell0, R.id.cell1, R.id.cell2, R.id.cell3, R.id.cell4, R.id.cell5, R.id.cell6, R.id.cell7};
        for (int i = 0; i < cellIds.length; i++) {
            TextView cell = header.findViewById(cellIds[i]);
            cell.setText(String.format(Locale.US, "%X", i));
            cell.setClickable(false);
        }
        TextView asciiHeader = header.findViewById(R.id.asciiCell);
        asciiHeader.setText("01234567");
    }

    public static void setupKeypad(HexEditorActivity host) {
        LinearLayout keypad = host.findViewById(R.id.hexKeypad);
        char[] digits = "0123456789ABCDEF".toCharArray();
        int digitIndex = 0;
        for (int row = 0; row < keypad.getChildCount(); row++) {
            LinearLayout keyRow = (LinearLayout) keypad.getChildAt(row);
            for (int i = 0; i < keyRow.getChildCount(); i++) {
                View key = keyRow.getChildAt(i);
                if (!(key instanceof TextView)) continue;
                int d = Character.digit(digits[digitIndex++], 16);
                key.setEnabled(!host.readOnly);
                key.setOnClickListener(v -> HexEditorContentModelOps.inputNibble(host, d));
            }
        }
    }

    public static void feedback(HexEditorActivity host, CharSequence message) {
        if (host.isFinishing() || host.isDestroyed()) return;
        MpFeedback.show(host, message, host.findViewById(R.id.bottomBar));
    }

    static void feedback(HexEditorActivity host, @androidx.annotation.StringRes int resId) {
        feedback(host, host.getString(resId));
    }

    public static void applyDialogChrome(AlertDialog dialog) {
        DialogUtil.applyAppFont(dialog);
    }

    /** Tap anywhere outside an open side panel dismisses it along with the keyboard. */
    public static boolean isTouchInside(View view, MotionEvent ev) {
        android.graphics.Rect bounds = new android.graphics.Rect();
        view.getGlobalVisibleRect(bounds);
        return bounds.contains((int) ev.getRawX(), (int) ev.getRawY());
    }
}
