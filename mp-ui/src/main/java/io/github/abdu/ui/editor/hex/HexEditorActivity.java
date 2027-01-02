package io.github.abdu.ui.editor.hex;

import io.github.abdu.ui.editor.core.EditorSaveState;
import io.github.abdu.domain.editor.hex.HexHistory;
import io.github.abdu.util.misc.HexPageCache;
import io.github.abdu.util.misc.HexViewport;
import io.github.abdu.ui.common.util.MinimizedEditors;
import io.github.abdu.app.UiPortsEditor;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.text.SpannableString;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.view.GestureDetector;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import io.github.abdu.ui.common.base.BaseActivity;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.PopupMenus;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.domain.editor.hex.HexFormatRules;










public class HexEditorActivity extends BaseActivity {

    /** Upper bound for byte ranges read for copy-as / delete, keeping the copy and digest buffers sane. */
    static final int MAX_MENU_BYTES = 4 * 1024 * 1024;
    static final String KEY_EDIT_RESULT = "hex_edit_result";
    public static final class SaveState extends EditorSaveState {
        ParkedHexState document;
        boolean localCommitted;
    }

    SaveState saveState;
    private final Runnable saveObserver = this::onSaveChanged;

    File file;
    RandomAccessFile raf;
    long size;
    boolean readOnly;
    boolean writable;
    volatile boolean busy;
    ProgressManager activeSaveProgress;
    boolean pendingRootWrite;
    HexPageCache pageCache;
    final HexViewport viewport = new HexViewport();
    private static final String[] HEX_BYTES = new String[256];
    static {
        for (int i = 0; i < HEX_BYTES.length; i++) HEX_BYTES[i] = HexPageCache.hex(new byte[]{(byte) i});
    }
    String rootOriginalPath;

    /**
     * In-place byte edits (length preserving). Kept on the fast path: saving only
     * rewrites these bytes. Once a length-changing edit happens (delete / paste of
     * a different length) everything is baked into {@link #chunks} and this stays empty.
     */
    final TreeMap<Long, Integer> mods = new TreeMap<>();
    /** True once a length-changing edit happened; all content then lives in chunks. */
    boolean structural;
    /** Size of the file when it was opened / last saved; the chunk model resets to this. */
    long originalSize;

    final HexHistory history = UiPortsEditor.hexHistory();
    // HexEditorDialogsInstrumentedTest reflects this shared ArrayDeque reference.
    private final ArrayDeque<HexHistory.EditOp> undoStack = history.undoStack();


    final List<Chunk> chunks = new ArrayList<>();
    /** Cumulative virtual start offset of every chunk, kept in sync by {@link #rebuildIndex()}. */
    long[] chunkStarts = new long[0];

    // Offsets are long: system images (.iso/.img) pass 2 GB, where int math
    // silently wraps and the editor would corrupt the wrong bytes.
    long cursorPos;
    boolean nibbleHigh = true;
    HexRowAdapter adapter;
    TextView statusText;
    LinearLayoutManager layoutManager;
    FastScrollerRecyclerView recycler;

    // Byte selection, MT-manager style: long-press a cell then drag across rows,
    // or use the long-press menu's "Select range" dialog. Offsets are inclusive.
    long selStart = -1, selEnd = -1;
    volatile boolean selectionDrag;
    boolean selectionWasEmpty;
    boolean selectionIntercepted;
    long selectionAnchor;
    /** Byte the current cell menu was opened on, so Copy works on the pressed cell. */
    long menuAnchorByte = -1;
    float lastDragX, lastDragY;
    final Handler dragHandler = AppExecutors.mainHandler();

    View lastTouchedCell;
    GestureDetector tapDetector;

    private final View.OnTouchListener cellTouchListener = (v, ev) -> {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) lastTouchedCell = v;
        if (tapDetector != null) tapDetector.onTouchEvent(ev);
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_UP) {
            // The stream stayed with the cell, so no drag interception happened:
            // a long-press without movement ends here and opens the cell menu.
            endSelectionDrag(true);
        } else if (action == MotionEvent.ACTION_CANCEL && !selectionDrag) {
            // Canceled without an armed drag (parent scroll etc.) - nothing to keep.
            endSelectionDrag(false);
        }
        // Consumed: cursor moves and selection drags are driven here instead of
        // the TextView's own (single-cell) text selection.
        return true;
    };

    /** Receives the touch stream once a selection drag is intercepted. */
    final RecyclerView.SimpleOnItemTouchListener dragInterceptor = new RecyclerView.SimpleOnItemTouchListener() {
        @Override
        public boolean onInterceptTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent ev) {
            if (selectionDrag && ev.getActionMasked() == MotionEvent.ACTION_MOVE) {
                selectionIntercepted = true;
                return true;
            }
            return false;
        }

        @Override
        public void onTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent ev) {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_MOVE) {
                lastDragX = ev.getX();
                lastDragY = ev.getY();
                updateDragFocus();
                startAutoScrollIfNeeded();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                endSelectionDrag(false);
            }
        }
    };

    final Runnable dragAutoScroll = new Runnable() {
        @Override
        public void run() {
            if (!selectionDrag || recycler == null) return;
            int height = recycler.getHeight();
            if (height == 0) return;
            int edge = dp(28);
            int direction;
            if (lastDragY < edge) direction = -1;
            else if (lastDragY > height - edge) direction = 1;
            else return;
            recycler.scrollBy(0, direction * dp(28));
            updateDragFocus();
            dragHandler.postDelayed(this, 40);
        }
    };

    private static boolean isTouchInside(View view, MotionEvent ev) { return HexEditorSetupOps.isTouchInside(view, ev); }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && inspectorPanel != null) {
            if (inspectorPanel.getVisibility() == View.VISIBLE && !isTouchInside(inspectorPanel, event)) {
                inspectorPanel.setVisibility(View.GONE);
            }
        }
        return super.dispatchTouchEvent(event);
    }

    View searchPanel, inspectorPanel;
    CheckBox inspectorBigEndian;
    HexSearchController searchController;
    TextView[] inspectorValues;
    TextView inspectorRawHex;

    ParkedHexState takeParkedStateCompat() { return takeParkedState(ParkedHexState.class); }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        HexEditorSetupOps.onCreate(this, savedInstanceState);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (adapter != null) saveState.attach(saveObserver);
    }

    @Override
    protected void onStop() {
        saveState.detach(saveObserver);
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Keep overlays, but discard pages that another tool may have changed.
        if (pageCache != null && adapter != null && statusText != null && !busy) {
            pageCache.clear();
            adapter.notifyDataSetChanged();
            updateStatus();
        }
    }

    void feedback(CharSequence message) { HexEditorSetupOps.feedback(this, message); }
    private void feedback(@androidx.annotation.StringRes int resId) { HexEditorSetupOps.feedback(this, resId); }

    static void applyDialogChrome(AlertDialog dialog) { HexEditorSetupOps.applyDialogChrome(dialog); }



    // ==========================================
    // Virtual content model
    // ==========================================

    /** Rebuilds the cumulative chunk index and the virtual size. */
    private void rebuildIndex() { HexEditorContentModelOps.rebuildIndex(this); }

    /** Resets the content view to the original file (open / after save / revert). */
    private void resetChunks() { HexEditorContentModelOps.resetChunks(this); }

    /** Index of the chunk containing {@code vpos} (or the last chunk when at the end). */
    private int findChunkIndex(long vpos) { return HexEditorContentModelOps.findChunkIndex(this, vpos); }
    private Chunk sliceChunk(Chunk c, long from, long len) { return HexEditorContentModelOps.sliceChunk(this, c, from, len); }

    /** Splits the chunk containing {@code vpos} so a splice can start/end there. */
    private void splitAt(long vpos) { HexEditorContentModelOps.splitAt(this, vpos); }
    private void applyDeleteChunks(long pos, long end) { HexEditorContentModelOps.applyDeleteChunks(this, pos, end); }
    private void applyInsertChunks(long pos, byte[] data) { HexEditorContentModelOps.applyInsertChunks(this, pos, data); }

    /**
     * Replaces {@code oldLen} virtual bytes at {@code pos} with {@code data} (any
     * length, including empty for a deletion). Length-preserving edits on the
     * un-structural path stay in the fast {@link #mods} map; anything else bakes
     * the state into chunks once and splices there.
     */
    private synchronized void splice(long pos, long oldLen, byte[] data) { HexEditorContentModelOps.splice(this, pos, oldLen, data); }

    /** Moves all fast-path edits into the chunk model; from here on everything splices. */
    private void bakeStructural() { HexEditorContentModelOps.bakeStructural(this); }
    private int readByte(long pos) { return HexEditorContentModelOps.readByte(this, pos); }

    /** Reads [start, end) efficiently: bulk reads per chunk, byte-wise only where needed. */
    synchronized byte[] readRange(long start, long end) {
        return HexEditorContentModelOps.readRange(this, start, end);
    }

    private void inputNibble(int digit) { HexEditorContentModelOps.inputNibble(this, digit); }
    private void undo() { HexEditorEditOps.undo(this); }
    private void redo() { HexEditorEditOps.redo(this); }
    void setCursor(long pos, boolean scroll) { HexEditorSelectionOps.setCursor(this, pos, scroll); }
    private void refreshRows(long... positions) { HexEditorSelectionOps.refreshRows(this, positions); }

    // ==========================================
    // Selection (drag multi-select + range dialog)
    // ==========================================

    private boolean isByteSelected(long offset) { return HexEditorSelectionOps.isByteSelected(this, offset); }
    void setSelectionRange(long start, long end) { HexEditorSelectionOps.setSelectionRange(this, start, end); }
    private void clearSelection() { HexEditorSelectionOps.clearSelection(this); }

    /** Repaints every row covered by either the previous or the new selection. */
    private void refreshRange(long aStart, long aEnd, long bStart, long bEnd) { HexEditorSelectionOps.refreshRange(this, aStart, aEnd, bStart, bEnd); }
    private void endSelectionDrag(boolean menuIfNoDrag) { HexEditorSelectionOps.endSelectionDrag(this, menuIfNoDrag); }
    private void updateDragFocus() { HexEditorSelectionOps.updateDragFocus(this); }
    private void startAutoScrollIfNeeded() { HexEditorSelectionOps.startAutoScrollIfNeeded(this); }

    /** Maps recycler-local coordinates to the byte offset under the pointer. */
    private long byteAt(RecyclerView rv, float x, float y) { return HexEditorSelectionOps.byteAt(this, rv, x, y); }
    private int getSelectionColor() { return HexEditorSelectionOps.getSelectionColor(this); }
    private void showCellMenu() { HexEditorCellMenuOps.showCellMenu(this); }
    private long menuRangeStart() { return HexEditorCellMenuOps.menuRangeStart(this); }
    private long menuRangeEnd() { return HexEditorCellMenuOps.menuRangeEnd(this); }
    private byte[] readMenuRangeBytes() { return HexEditorCellMenuOps.readMenuRangeBytes(this); }
    private void copySelectionOrByte() { HexEditorCellMenuOps.copySelectionOrByte(this); }
    private void showCopyAsDialog() { HexEditorCellMenuOps.showCopyAsDialog(this); }

    private static String formatBytesAs(byte[] data, int format) {
        return HexEditorFormatOps.formatBytesAs(data, format);
    }

    private static String formatBytesAs(
            byte[] data,
            int format,
            java.util.function.IntConsumer onProgress,
            java.util.function.BooleanSupplier cancelled) {
        return HexEditorFormatOps.formatBytesAs(data, format, onProgress, cancelled);
    }

    private static String digestHex(String algorithm, byte[] data) {
        return HexEditorFormatOps.digestHex(algorithm, data);
    }

    private void pasteClipboardHex() { HexEditorCellMenuOps.pasteClipboardHex(this); }
    private void deleteSelectionOrByte() { HexEditorCellMenuOps.deleteSelectionOrByte(this); }
    private boolean copyToClipboard(String text) { return HexEditorCellMenuOps.copyToClipboard(this, text); }

    /**
     * MT-style quick select: start address plus either a length or an end
     * address ("Use Start address + Length" unchecked switches the field),
     * each field interpreted in hex or decimal.
     */
    private void showSelectRangeDialog() { HexEditorRangeDialogOps.showSelectRangeDialog(this); }

    static String formatOffset(long value, boolean hex) {
        return HexEditorRangeDialogOps.formatOffset(value, hex);
    }

    static long parseOffset(String text, boolean hex) throws NumberFormatException {
        return HexEditorRangeDialogOps.parseOffset(text, hex);
    }

    private void updateStatus() { HexEditorSelectionOps.updateStatus(this); }
    private void setupInspector() { HexEditorInspectorOps.setupInspector(this); }
    int dp(int v) { return HexEditorInspectorOps.dp(this, v); }
    private void updateInspector() { HexEditorInspectorOps.updateInspector(this); }
    private void setInspectorValue(int index, String value) { HexEditorInspectorOps.setInspectorValue(this, index, value); }

    private static long unsigned(int[] b, int off, int len, boolean bigEndian) {
        return HexEditorInspectorOps.unsigned(b, off, len, bigEndian);
    }

    private void writeBytesAt(long pos, byte[] data, Runnable extraUndoAction) { HexEditorEditOps.writeBytesAt(this, pos, data, extraUndoAction); }
    void replaceBytesAt(long pos, long oldLength, byte[] data) { HexEditorEditOps.replaceBytesAt(this, pos, oldLength, data); }
    private void showPasteFromDialog() { HexEditorCellMenuOps.showPasteFromDialog(this); }
    private void promptPasteInput(int formatIndex) { HexEditorCellMenuOps.promptPasteInput(this, formatIndex); }
    private String getClipboardText() { return HexEditorCellMenuOps.getClipboardText(this); }



    private void saveChanges() { HexEditorSaveOps.saveChanges(this); }
    private void saveChanges(boolean finishAfterSave) { HexEditorSaveOps.saveChanges(this, finishAfterSave); }


    private void saveChangesRoot(Runnable onSaved) { HexEditorSaveOps.saveChangesRoot(this, onSaved); }
    private void saveChangesRoot(Runnable onSaved, boolean finishAfterSave) { HexEditorSaveOps.saveChangesRoot(this, onSaved, finishAfterSave); }
    private void onSaveChanged() { HexEditorSaveOps.onSaveChanged(this); }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putParcelable(KEY_EDIT_RESULT, saveState.result());
        saveState.detach(saveObserver);
    }

    private void dismissSaveProgress(ProgressManager pm) { HexEditorSaveOps.dismissSaveProgress(this, pm); }
    private void revertChanges() { HexEditorSaveOps.revertChanges(this); }
    private void showGotoDialog() { HexEditorNavigationOps.showGotoDialog(this); }
    private void confirmDiscardAndFinish() { HexEditorNavigationOps.confirmDiscardAndFinish(this); }

    @Override
    protected String getMinimizeTitle() { return MinimizedEditors.composeLabel(this, R.string.hex_editor, getHexMinimizeTitle()); }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        return new ParkedHexState(
                new TreeMap<>(mods),
                structural,
                size,
                originalSize,
                new ArrayList<>(chunks),
                history.snapshot(),
                cursorPos,
                nibbleHigh,
                selStart,
                selEnd,
                pendingRootWrite,
                readOnly);
    }



    long searchDocumentSize() { return HexEditorNavigationOps.searchDocumentSize(this); }
    long searchCursor() { return HexEditorNavigationOps.searchCursor(this); }
    boolean searchReadOnly() { return HexEditorNavigationOps.searchReadOnly(this); }
    boolean searchBusy() { return HexEditorNavigationOps.searchBusy(this); }
    void notifySearchHighlightsChanged() { HexEditorNavigationOps.notifySearchHighlightsChanged(this); }
    void searchJumpTo(long pos) { HexEditorNavigationOps.searchJumpTo(this, pos); }



    private String getHexMinimizeTitle() { return HexEditorNavigationOps.getHexMinimizeTitle(this); }
    private void handleBack() { HexEditorNavigationOps.handleBack(this); }

    @Override
    public boolean onSupportNavigateUp() {
        handleBack();
        return true;
    }

    @Override
    public void onBackPressed() {
        if (searchController != null && searchController.isPanelVisible()) searchController.closePanel();
        else if (inspectorPanel != null && inspectorPanel.getVisibility() == View.VISIBLE) inspectorPanel.setVisibility(View.GONE);
        else confirmDiscardAndFinish();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_hex_editor, menu);
        menu.findItem(R.id.action_undo).setEnabled(!readOnly);
        menu.findItem(R.id.action_redo).setEnabled(!readOnly);
        menu.findItem(R.id.action_save).setVisible(!readOnly);
        menu.add(Menu.NONE, 0x4d5045, Menu.NONE, R.string.editor_enable_editing).setVisible(readOnly && writable);
        MaterialToolbar toolbar = findViewById(R.id.hexToolbar);
        if (toolbar != null) {
            PopupMenus.installOverflowButtonLongClick(toolbar,
                    () -> MinimizedEditors.minimize(this, R.string.hex_editor, getHexMinimizeTitle()));
        }
        ThemeRegistry.tintMenuIcons(this, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == 0x4d5045) enableEditing();
        else if (id == R.id.action_search) searchController.togglePanel();
        else if (id == R.id.action_undo) undo();
        else if (id == R.id.action_redo) redo();
        else if (id == R.id.action_save) saveChanges();
        else if (id == R.id.action_goto) showGotoDialog();
        else if (id == R.id.action_revert) revertChanges();
        else if (id == R.id.action_inspector) {
            inspectorPanel.setVisibility(inspectorPanel.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            updateInspector();
        } else if (id == R.id.action_paste_from) showPasteFromDialog();
        else if (id == R.id.action_exit) confirmDiscardAndFinish();
        else return super.onOptionsItemSelected(item);
        return true;
    }

    private void enableEditing() { HexEditorNavigationOps.enableEditing(this); }


    @Override
    protected void onDestroy() {
        if (searchController != null) searchController.destroy();
        saveState.detach(saveObserver);
        dismissSaveProgress(activeSaveProgress);
        super.onDestroy();
        dragHandler.removeCallbacks(dragAutoScroll);
        if (raf != null) try {
            raf.close();
        } catch (IOException ignored) {
        }
    }




    class HexRowAdapter extends RecyclerView.Adapter<HexRowAdapter.ViewHolder> {

        HexRowAdapter() {
            setHasStableIds(true);
        }

        @Override
        public long getItemId(int position) {
            return viewport.offset(position) / 8;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new ViewHolder(LayoutInflater.from(HexEditorActivity.this).inflate(R.layout.item_hex_row, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            long rowStart = viewport.offset(position);
            int[] values = new int[8];
            for (int i = 0; i < 8; i++) values[i] = readByte(rowStart + i);

            holder.offsetCell.setText(HexFormatRules.defaultInstance.formatRowOffsetHex(rowStart));
            int textColor = MaterialColors.getColor(HexEditorActivity.this,
                    com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
            int matchColor = HexEditorNavigationOps.getSearchMatchColor(HexEditorActivity.this);
            int onMatchColor = HexEditorNavigationOps.getOnSearchMatchColor(HexEditorActivity.this);

            long selCol = cursorPos - rowStart;
            for (int i = 0; i < 8; i++) {
                TextView cell = holder.cells[i];
                // Tag every cell (even past EOF) so hit-testing during a
                // selection drag never reads a recycled tag from another row.
                cell.setTag(rowStart + i);
                cell.setOnTouchListener(cellTouchListener);
                if (values[i] == -1) {
                    cell.setText("");
                    cell.setBackground(null);
                    continue;
                }
                cell.setText(HEX_BYTES[values[i]]);
                cell.setTextColor(textColor);
                long byteOffset = rowStart + i;
                boolean currentMatch = searchController != null
                        && searchController.isCurrentMatch(byteOffset);
                boolean match = searchController != null
                        && searchController.isHighlighted(byteOffset);
                if (i == selCol) {
                    cell.setBackgroundColor(HexEditorNavigationOps.getPrimaryContainerColor(HexEditorActivity.this));
                } else if (isByteSelected(byteOffset)) {
                    cell.setBackgroundColor(getSelectionColor());
                } else if (currentMatch) {
                    cell.setBackgroundColor(HexEditorNavigationOps.getPrimaryColor(HexEditorActivity.this));
                    cell.setTextColor(HexEditorNavigationOps.getOnPrimaryColor(HexEditorActivity.this));
                } else if (match) {
                    cell.setBackgroundColor(matchColor);
                } else {
                    cell.setBackground(null);
                }
            }

            StringBuilder asciiBuilder = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                int v = values[i];
                asciiBuilder.append(v >= 0x20 && v <= 0x7E ? (char) v : '.');
            }
            SpannableString ascii = new SpannableString(asciiBuilder.toString());
            // Highlight matches below selection and cursor spans.
            for (int i = 0; i < 8; i++) {
                if (values[i] == -1 || searchController == null) continue;
                long byteOffset = rowStart + i;
                if (searchController.isHighlighted(byteOffset)) {
                    boolean current = searchController.isCurrentMatch(byteOffset);
                    ascii.setSpan(new BackgroundColorSpan(current ? HexEditorNavigationOps.getPrimaryColor(HexEditorActivity.this) : matchColor),
                            i, i + 1, 0);
                    ascii.setSpan(new ForegroundColorSpan(current ? HexEditorNavigationOps.getOnPrimaryColor(HexEditorActivity.this) : onMatchColor),
                            i, i + 1, 0);
                }
            }
            if (selStart >= 0 && selEnd >= rowStart && selStart <= rowStart + 7) {
                int from = (int) Math.max(0, selStart - rowStart);
                int to = (int) Math.min(8, selEnd - rowStart + 1);
                ascii.setSpan(new BackgroundColorSpan(getSelectionColor()), from, to, 0);
                ascii.setSpan(new ForegroundColorSpan(HexEditorNavigationOps.getOnPrimaryColor(HexEditorActivity.this)), from, to, 0);
            }
            if (selCol >= 0 && selCol < 8) {
                ascii.setSpan(new BackgroundColorSpan(HexEditorNavigationOps.getPrimaryColor(HexEditorActivity.this)), (int) selCol, (int) selCol + 1, 0);
                ascii.setSpan(new ForegroundColorSpan(HexEditorNavigationOps.getOnPrimaryColor(HexEditorActivity.this)), (int) selCol, (int) selCol + 1, 0);
            }
            holder.asciiCell.setText(ascii);
        }

        @Override
        public int getItemCount() {
            return viewport.rowCount();
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            final TextView offsetCell, asciiCell;
            final TextView[] cells = new TextView[8];

            ViewHolder(@NonNull View itemView) {
                super(itemView);
                offsetCell = itemView.findViewById(R.id.offsetCell);
                asciiCell = itemView.findViewById(R.id.asciiCell);
                cells[0] = itemView.findViewById(R.id.cell0);
                cells[1] = itemView.findViewById(R.id.cell1);
                cells[2] = itemView.findViewById(R.id.cell2);
                cells[3] = itemView.findViewById(R.id.cell3);
                cells[4] = itemView.findViewById(R.id.cell4);
                cells[5] = itemView.findViewById(R.id.cell5);
                cells[6] = itemView.findViewById(R.id.cell6);
                cells[7] = itemView.findViewById(R.id.cell7);
            }
        }
    }
}
