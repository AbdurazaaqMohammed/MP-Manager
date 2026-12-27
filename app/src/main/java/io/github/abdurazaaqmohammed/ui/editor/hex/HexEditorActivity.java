package io.github.abdurazaaqmohammed.ui.editor.hex;

import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorSaveState;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;


import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.misc.HexPageCache;
import io.github.abdurazaaqmohammed.util.misc.HexViewport;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.util.Base64;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.color.MaterialColors;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Future;
import java.util.zip.CRC32;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.hash.BytePatternSearch;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.editor.dex.views.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;


public class HexEditorActivity extends BaseActivity {

    /** Upper bound for byte ranges read for copy-as / delete, keeping the copy and digest buffers sane. */
    private static final int MAX_MENU_BYTES = 4 * 1024 * 1024;
    private static final String KEY_EDIT_RESULT = "hex_edit_result";
    public static final class SaveState extends EditorSaveState {
        ParkedHexState document;
        boolean localCommitted;
    }

    private SaveState saveState;
    private final Runnable saveObserver = this::onSaveChanged;

    private File file;
    private RandomAccessFile raf;
    private long size;
    private boolean readOnly;
    private boolean writable;
    private volatile boolean busy;
    private ProgressManager activeSaveProgress;
    private boolean pendingRootWrite;
    private HexPageCache pageCache;
    private final HexViewport viewport = new HexViewport();
    private static final String[] HEX_BYTES = new String[256];
    static {
        for (int i = 0; i < HEX_BYTES.length; i++) HEX_BYTES[i] = HexPageCache.hex(new byte[]{(byte) i});
    }
    private String rootOriginalPath;

    /**
     * In-place byte edits (length preserving). Kept on the fast path: saving only
     * rewrites these bytes. Once a length-changing edit happens (delete / paste of
     * a different length) everything is baked into {@link #chunks} and this stays empty.
     */
    private final TreeMap<Long, Integer> mods = new TreeMap<>();
    /** True once a length-changing edit happened; all content then lives in chunks. */
    private boolean structural;
    /** Size of the file when it was opened / last saved; the chunk model resets to this. */
    private long originalSize;

    /** One applied content change; before/after may differ in length (insert/delete). */
    private static final class EditOp {
        final long pos;
        final byte[] before;
        byte[] after;

        EditOp(long pos, byte[] before, byte[] after) {
            this.pos = pos;
            this.before = before;
            this.after = after;
        }
    }

    private final ArrayDeque<EditOp> undoStack = new ArrayDeque<>();
    private final ArrayDeque<EditOp> redoStack = new ArrayDeque<>();

    /**
     * Virtual file model used after structural edits: the content is a sequence of
     * chunks, each either a range of the original file or an in-memory byte array.
     * A deletion removes chunks, a paste of any length splices a memory chunk in,
     * so the virtual size can grow and shrink freely.
     */
    private static final class Chunk {
        final boolean memory;
        long origOffset;   // file chunk: offset in the original file
        long length;
        byte[] data;       // memory chunk
        int dataOffset;

        Chunk(long origOffset, long length) {
            this.memory = false;
            this.origOffset = origOffset;
            this.length = length;
        }

        Chunk(byte[] data) {
            this.memory = true;
            this.data = data;
            this.length = data.length;
        }
    }

    private final List<Chunk> chunks = new ArrayList<>();
    /** Cumulative virtual start offset of every chunk, kept in sync by {@link #rebuildIndex()}. */
    private long[] chunkStarts = new long[0];

    // Offsets are long: system images (.iso/.img) pass 2 GB, where int math
    // silently wraps and the editor would corrupt the wrong bytes.
    private long cursorPos;
    private boolean nibbleHigh = true;
    private HexRowAdapter adapter;
    private TextView statusText;
    private LinearLayoutManager layoutManager;
    private FastScrollerRecyclerView recycler;

    // Byte selection, MT-manager style: long-press a cell then drag across rows,
    // or use the long-press menu's "Select range" dialog. Offsets are inclusive.
    private long selStart = -1, selEnd = -1;
    private volatile boolean selectionDrag;
    private boolean selectionWasEmpty;
    private boolean selectionIntercepted;
    private long selectionAnchor;
    /** Byte the current cell menu was opened on, so Copy works on the pressed cell. */
    private long menuAnchorByte = -1;
    private float lastDragX, lastDragY;
    private final Handler dragHandler = AppExecutors.mainHandler();

    private View lastTouchedCell;
    private GestureDetector tapDetector;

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
    private final RecyclerView.SimpleOnItemTouchListener dragInterceptor = new RecyclerView.SimpleOnItemTouchListener() {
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

    private final Runnable dragAutoScroll = new Runnable() {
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

    // Search panel state
    private void closeSearchPanel() {
        if (searchValue != null) searchValue.setText("");
        lastPattern = null;
        lastMatchPos = -1;
        View focus = getCurrentFocus();
        if (focus != null) focus.clearFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && focus != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
    }

    /** Tap anywhere outside an open side panel dismisses it along with the keyboard. */
    private static boolean isTouchInside(View view, MotionEvent ev) {
        android.graphics.Rect bounds = new android.graphics.Rect();
        view.getGlobalVisibleRect(bounds);
        return bounds.contains((int) ev.getRawX(), (int) ev.getRawY());
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && inspectorPanel != null) {
            if (inspectorPanel.getVisibility() == View.VISIBLE && !isTouchInside(inspectorPanel, event)) {
                inspectorPanel.setVisibility(View.GONE);
            }
        }
        return super.dispatchTouchEvent(event);
    }

    private View searchPanel, inspectorPanel;
    private EditText searchValue, replaceValue;
    private AutoCompleteTextView searchType, replaceType;
    private CheckBox searchBigEndian, replaceBigEndian, inspectorBigEndian;
    private int searchTypeIndex, replaceTypeIndex;
    private byte[] lastPattern;
    private long lastMatchPos = -1;
    private TextView[] inspectorValues;
    private TextView inspectorRawHex;

    private static final List<String> DATA_TYPES = Arrays.asList(
            "Hex Text", "ASCII String", "Unicode String", "UTF-8 String", "GBK String",
            "Signed Byte", "Unsigned Byte", "Signed Short", "Unsigned Short",
            "Signed Int", "Unsigned Int", "Signed Long", "Unsigned Long", "Float", "Double");

    private static final int TYPE_HEX_TEXT = 0, TYPE_ASCII = 1, TYPE_UNICODE = 2, TYPE_UTF8 = 3, TYPE_GBK = 4,
            TYPE_SBYTE = 5, TYPE_UBYTE = 6, TYPE_SSHORT = 7, TYPE_USHORT = 8,
            TYPE_SINT = 9, TYPE_UINT = 10, TYPE_SLONG = 11, TYPE_ULONG = 12, TYPE_FLOAT = 13, TYPE_DOUBLE = 14;

    private static boolean endianApplies(int type) {
        return switch (type) {
            case TYPE_UNICODE, TYPE_SSHORT, TYPE_USHORT, TYPE_SINT, TYPE_UINT,
                 TYPE_SLONG, TYPE_ULONG, TYPE_FLOAT, TYPE_DOUBLE -> true;
            default -> false;
        };
    }

    private static int typeSize(int type) {
        return switch (type) {
            case TYPE_SSHORT, TYPE_USHORT, TYPE_UNICODE -> 2;
            case TYPE_SINT, TYPE_UINT, TYPE_FLOAT -> 4;
            case TYPE_SLONG, TYPE_ULONG, TYPE_DOUBLE -> 8;
            default -> 1;
        };
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        saveState = new ViewModelProvider(this).get(SaveState.class);
        if (savedInstanceState != null) {
            saveState.restoreResult(savedInstanceState.getParcelable(KEY_EDIT_RESULT));
        }
        if (saveState.result() != null) setEditorResult(757, saveState.result());
        busy = saveState.isSaving();
        setContentView(R.layout.activity_hex_editor);

        String path = getIntent().getStringExtra("path");
        file = path != null ? new File(path) : null;
        String rop = getIntent().getStringExtra("rootOriginalPath");
        if (rop != null && !rop.isEmpty() && file != null
                && !rop.equals(file.getAbsolutePath())) {
            rootOriginalPath = rop;
        }
        if (file == null || !file.isFile()) {
            feedback(getString(R.string.hex_file_not_found));
            finish();
            return;
        }
        try {
            try {
                raf = new RandomAccessFile(file, "rw");
                readOnly = false;
            } catch (Exception e) {
                raf = new RandomAccessFile(file, "r");
                readOnly = true;
            }
            size = raf.length();
            originalSize = size;
            writable = !readOnly;
            readOnly |= size > 32L * 1024 * 1024;
            pageCache = new HexPageCache(raf.getChannel());
            viewport.resize(size);
        } catch (Exception e) {
            new ErrorUtil(this).showError(e);
            finish();
            return;
        }

        ParkedHexState parked = saveState.document != null ? saveState.document
                : takeParkedState(ParkedHexState.class);
        if (parked != null && (parked == saveState.document || parked.originalSize == originalSize)) {
            restoreDocument(parked);
        }

        MaterialToolbar toolbar = findViewById(R.id.hexToolbar);
        toolbar.setTitle(R.string.hex_editor);
        toolbar.setSubtitle(rootOriginalPath != null
                ? new File(rootOriginalPath).getName() + " (root)"
                : file.getName());
        setSupportActionBar(toolbar);
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setHomeAsUpIndicator(R.drawable.ic_back);
        }
        toolbar.setNavigationOnClickListener(v -> handleBack());

        tapDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                View v = lastTouchedCell;
                if (v != null && v.getTag() instanceof Number) {
                    clearSelection();
                    setCursor(((Number) v.getTag()).longValue(), false);
                }
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                View v = lastTouchedCell;
                if (v == null || !(v.getTag() instanceof Number)) return;
                selectionAnchor = ((Number) v.getTag()).longValue();
                menuAnchorByte = selectionAnchor;
                selectionWasEmpty = selStart < 0;
                selectionIntercepted = false;
                // Highlight the pressed byte immediately; it becomes the drag
                // anchor as soon as the finger moves, or the menu opens on release.
                if (selectionWasEmpty) setSelectionRange(selectionAnchor, selectionAnchor);
                selectionDrag = true;
            }
        });

        setupHeader();

        statusText = findViewById(R.id.statusText);
        recycler = findViewById(R.id.hexRecycler);
        layoutManager = new LinearLayoutManager(this);
        recycler.setLayoutManager(layoutManager);
        recycler.addOnItemTouchListener(dragInterceptor);
        adapter = new HexRowAdapter();
        recycler.setAdapter(adapter);
        recycler.setHasFixedSize(true);
        recycler.setItemAnimator(null);
        recycler.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView view, int dx, int dy) {
                if (dy == 0 || busy) return;
                int first = layoutManager.findFirstVisibleItemPosition();
                int last = layoutManager.findLastVisibleItemPosition();
                if (first < 0) return;
                boolean previous = dy < 0 && first < 16 && viewport.firstRow() > 0;
                boolean next = dy > 0 && last >= viewport.rowCount() - 16 && viewport.hasNextWindow();
                if (!previous && !next) return;
                long offset = viewport.offset(first);
                View row = layoutManager.findViewByPosition(first);
                int top = row != null ? row.getTop() : 0;
                if (viewport.shift((previous ? -1 : 1) * HexViewport.MAX_ROWS / 2)) {
                    adapter.notifyDataSetChanged();
                    layoutManager.scrollToPositionWithOffset(viewport.position(offset), top);
                }
            }
        });

        setupKeypad();

        View keypad = findViewById(R.id.hexKeypad);
        keypad.setVisibility(readOnly ? View.GONE : View.VISIBLE);
        findViewById(R.id.btnToggleKeypad).setOnClickListener(v -> {
            if (readOnly) enableEditing();
            else keypad.setVisibility(keypad.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
        });

        searchPanel = findViewById(R.id.searchPanel);
        inspectorPanel = findViewById(R.id.inspectorPanel);
        setupSearch();
        setupInspector();

        updateStatus();

        if (parked != null) {
            adapter.notifyDataSetChanged();
            long target = Math.min(Math.max(0, parked.cursorPos), Math.max(0, size - 1));
            boolean restoredNibble = parked.nibbleHigh;
            recycler.post(() -> {
                setCursor(target, true);
                nibbleHigh = restoredNibble;
            });
        } else {
            long initialOffset = getIntent().getLongExtra("offset", -1);
            if (readOnly && writable) feedback(R.string.editor_large_read_only);
            if (initialOffset >= 0) {
                recycler.post(() -> setCursor(Math.min(initialOffset, Math.max(0, size - 1)), true));
            }
        }
        EditorLongPressHints.showIfNeeded(this, "hex_editor", R.string.hex_editor,
                EditorLongPressHints.minimizeHint(),
                EditorLongPressHints.hint(R.string.lp_target_hex_byte, R.string.lp_action_hex_select));
    }

    private void setupSearch() {
        searchValue = searchPanel.findViewById(R.id.searchValue);
        searchType = searchPanel.findViewById(R.id.searchType);
        searchBigEndian = searchPanel.findViewById(R.id.searchBigEndian);
        replaceValue = searchPanel.findViewById(R.id.replaceValue);
        replaceType = searchPanel.findViewById(R.id.replaceType);
        replaceBigEndian = searchPanel.findViewById(R.id.replaceBigEndian);

        setupDropdown(searchType, false, idx -> {
            searchTypeIndex = idx;
            searchBigEndian.setEnabled(endianApplies(idx));
        });
        searchBigEndian.setEnabled(endianApplies(searchTypeIndex));
        setupDropdown(replaceType, true, idx -> {
            replaceTypeIndex = idx;
            replaceBigEndian.setEnabled(endianApplies(idx));
        });
        replaceBigEndian.setEnabled(endianApplies(replaceTypeIndex));

        View closeBtn = searchPanel.findViewById(R.id.btnCloseSearch);
        if (closeBtn != null) closeBtn.setOnClickListener(v -> closeSearchPanel());
        searchPanel.findViewById(R.id.btnSearchNext).setOnClickListener(v -> findNext());
        searchPanel.findViewById(R.id.btnSearchPrev).setOnClickListener(v -> findPrev());
        searchPanel.findViewById(R.id.btnDoReplace).setOnClickListener(v -> replaceCurrentMatch());

        searchValue.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN)) {
                findNext();
                return true;
            }
            return false;
        });

        View headerRow = searchPanel.findViewById(R.id.replaceHeaderRow);
        View replaceArea = searchPanel.findViewById(R.id.replaceArea);
        TextView arrow = searchPanel.findViewById(R.id.replaceExpandArrow);
        headerRow.setOnClickListener(v -> {
            boolean expanding = replaceArea.getVisibility() != View.VISIBLE;
            replaceArea.setVisibility(expanding ? View.VISIBLE : View.GONE);
            arrow.setText(expanding ? "▾" : "▸");
        });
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

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private interface TypeSelectedListener {
        void onTypeSelected(int index);
    }

    private void setupDropdown(AutoCompleteTextView dropdown, boolean isReplace, TypeSelectedListener listener) {
        int initialIdx = isReplace ? replaceTypeIndex : searchTypeIndex;
        dropdown.setText(DATA_TYPES.get(initialIdx), false);
        dropdown.setInputType(android.text.InputType.TYPE_NULL);
        dropdown.setFocusable(false);
        dropdown.setFocusableInTouchMode(false);
        dropdown.setLongClickable(false);
        dropdown.setClickable(true);
        dropdown.setOnClickListener(v -> {
            int currentIdx = isReplace ? replaceTypeIndex : searchTypeIndex;
            AlertDialog shownDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(isReplace ? R.string.replace_data_type : R.string.data_type)
                    .setSingleChoiceItems(DATA_TYPES.toArray(new CharSequence[0]), currentIdx, (dialog, which) -> {
                        dropdown.setText(DATA_TYPES.get(which), false);
                        listener.onTypeSelected(which);
                        dialog.dismiss();
                    })
                    .setNegativeButton(android.R.string.cancel, null));
            applyDialogChrome(shownDialog);
        });
    }

    private void setupHeader() {
        View header = findViewById(R.id.hexHeader);
        int[] cellIds = {R.id.cell0, R.id.cell1, R.id.cell2, R.id.cell3, R.id.cell4, R.id.cell5, R.id.cell6, R.id.cell7};
        for (int i = 0; i < cellIds.length; i++) {
            TextView cell = header.findViewById(cellIds[i]);
            cell.setText(String.format(Locale.US, "%X", i));
            cell.setClickable(false);
        }
        TextView asciiHeader = header.findViewById(R.id.asciiCell);
        asciiHeader.setText("01234567");
    }

    private void setupKeypad() {
        LinearLayout keypad = findViewById(R.id.hexKeypad);
        char[] digits = "0123456789ABCDEF".toCharArray();
        int digitIndex = 0;
        for (int row = 0; row < keypad.getChildCount(); row++) {
            LinearLayout keyRow = (LinearLayout) keypad.getChildAt(row);
            for (int i = 0; i < keyRow.getChildCount(); i++) {
                View key = keyRow.getChildAt(i);
                if (!(key instanceof TextView)) continue;
                int d = Character.digit(digits[digitIndex++], 16);
                key.setEnabled(!readOnly);
                key.setOnClickListener(v -> inputNibble(d));
            }
        }
    }

    // ==========================================
    // Virtual content model
    // ==========================================

    /** Rebuilds the cumulative chunk index and the virtual size. */
    private void rebuildIndex() {
        chunkStarts = new long[chunks.size()];
        long acc = 0;
        for (int i = 0; i < chunks.size(); i++) {
            chunkStarts[i] = acc;
            acc += chunks.get(i).length;
        }
        size = acc;
        viewport.resize(size);
    }

    /** Resets the content view to the original file (open / after save / revert). */
    private void resetChunks() {
        chunks.clear();
        mods.clear();
        structural = false;
        size = originalSize;
        if (size > 0) chunks.add(new Chunk(0, size));
        rebuildIndex();
    }

    /** Index of the chunk containing {@code vpos} (or the last chunk when at the end). */
    private int findChunkIndex(long vpos) {
        int lo = 0, hi = chunkStarts.length - 1, ans = 0;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (chunkStarts[mid] <= vpos) {
                ans = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return ans;
    }

    private Chunk sliceChunk(Chunk c, long from, long len) {
        if (c.memory) {
            Chunk slice = new Chunk(c.data);
            slice.dataOffset = c.dataOffset + (int) from;
            slice.length = len;
            return slice;
        }
        return new Chunk(c.origOffset + from, len);
    }

    /** Splits the chunk containing {@code vpos} so a splice can start/end there. */
    private void splitAt(long vpos) {
        if (vpos <= 0 || vpos >= size || chunks.isEmpty()) return;
        int idx = findChunkIndex(vpos);
        if (idx >= chunks.size()) return;
        Chunk c = chunks.get(idx);
        long off = vpos - chunkStarts[idx];
        if (off <= 0 || off >= c.length) return;
        Chunk right = sliceChunk(c, off, c.length - off);
        c.length = off;
        chunks.add(idx + 1, right);
        rebuildIndex();
    }

    private void applyDeleteChunks(long pos, long end) {
        if (end <= pos || pos >= size) return;
        end = Math.min(end, size);
        splitAt(pos);
        splitAt(end);
        List<Chunk> out = new ArrayList<>(chunks.size());
        long start = 0;
        for (Chunk c : chunks) {
            long cStart = start;
            long cEnd = start + c.length;
            start = cEnd;
            if (cEnd <= pos || cStart >= end) {
                out.add(c);
                continue;
            }
            if (cStart < pos) out.add(sliceChunk(c, 0, pos - cStart));
            if (cEnd > end) out.add(sliceChunk(c, end - cStart, c.length - (end - cStart)));
        }
        chunks.clear();
        chunks.addAll(out);
        rebuildIndex();
    }

    private void applyInsertChunks(long pos, byte[] data) {
        if (data.length == 0) return;
        if (pos >= size || chunks.isEmpty()) {
            chunks.add(new Chunk(data.clone()));
            rebuildIndex();
            return;
        }
        splitAt(pos);
        int idx = findChunkIndex(pos);
        if (idx >= chunks.size()) chunks.add(new Chunk(data.clone()));
        else chunks.add(idx, new Chunk(data.clone()));
        rebuildIndex();
    }

    /**
     * Replaces {@code oldLen} virtual bytes at {@code pos} with {@code data} (any
     * length, including empty for a deletion). Length-preserving edits on the
     * un-structural path stay in the fast {@link #mods} map; anything else bakes
     * the state into chunks once and splices there.
     */
    private void splice(long pos, long oldLen, byte[] data) {
        if (oldLen < 0) oldLen = 0;
        pos = Math.max(0, Math.min(pos, size));
        long end = Math.min(pos + oldLen, size);
        oldLen = end - pos;
        if (!structural) {
            if (data.length == oldLen && oldLen > 0 && data.length <= 64 * 1024) {
                for (int i = 0; i < data.length; i++) {
                    int value = data[i] & 0xFF;
                    try {
                        if (pageCache.read(pos + i) == value) mods.remove(pos + i);
                        else mods.put(pos + i, value);
                    } catch (IOException error) { mods.put(pos + i, value); }
                }
                return;
            }
            bakeStructural();
        }
        // Chunk fast path: same-length write fully inside one memory chunk.
        if (data.length == oldLen && oldLen > 0 && !chunks.isEmpty()) {
            int idx = findChunkIndex(pos);
            if (idx < chunks.size()) {
                Chunk c = chunks.get(idx);
                long off = pos - chunkStarts[idx];
                if (c.memory && off + oldLen <= c.length) {
                    System.arraycopy(data, 0, c.data, c.dataOffset + (int) off, data.length);
                    return;
                }
            }
        }
        if (oldLen > 0) applyDeleteChunks(pos, pos + oldLen);
        applyInsertChunks(pos, data);
    }

    /** Moves all fast-path edits into the chunk model; from here on everything splices. */
    private void bakeStructural() {
        if (structural) return;
        structural = true;
        chunks.clear();
        long position = 0;
        ByteArrayOutputStream run = new ByteArrayOutputStream();
        for (Map.Entry<Long, Integer> e : mods.entrySet()) {
            if (e.getKey() != position) {
                if (run.size() > 0) { chunks.add(new Chunk(run.toByteArray())); run.reset(); }
                if (e.getKey() > position) chunks.add(new Chunk(position, e.getKey() - position));
            }
            run.write(e.getValue());
            position = e.getKey() + 1;
        }
        if (run.size() > 0) chunks.add(new Chunk(run.toByteArray()));
        if (position < size) chunks.add(new Chunk(position, size - position));
        mods.clear();
        rebuildIndex();
    }

    private int readByte(long pos) {
        if (pos < 0 || pos >= size) return -1;
        if (!structural) {
            Integer modded = mods.get(pos);
            if (modded != null) return modded;
            try {
                return pageCache.read(pos);
            } catch (IOException e) {
                return -1;
            }
        }
        if (chunks.isEmpty()) return -1;
        int idx = findChunkIndex(pos);
        if (idx >= chunks.size()) return -1;
        Chunk c = chunks.get(idx);
        long off = pos - chunkStarts[idx];
        if (c.memory) return c.data[c.dataOffset + (int) off] & 0xFF;
        try {
            return pageCache.read(c.origOffset + off);
        } catch (IOException e) {
            return -1;
        }
    }

    /** Reads [start, end) efficiently: bulk reads per chunk, byte-wise only where needed. */
    private byte[] readRange(long start, long end) {
        start = Math.max(0, start);
        end = Math.min(end, size);
        if (end <= start) return new byte[0];
        byte[] out = new byte[(int) (end - start)];
        int filled = 0;
        long vpos = start;
        while (vpos < end) {
            if (structural && chunks.isEmpty()) break;
            int idx = structural ? findChunkIndex(vpos) : -1;
            Chunk c = structural && idx < chunks.size() ? chunks.get(idx) : null;
            long take;
            if (c == null) {
                // Un-structural: a plain span of the original file + sparse in-place mods.
                take = end - vpos;
                try {
                    synchronized (raf) {
                        raf.seek(vpos);
                        int done = 0;
                        while (done < take) {
                            int r = raf.read(out, filled + done, (int) (take - done));
                            if (r <= 0) return Arrays.copyOf(out, filled + done);
                            done += r;
                        }
                    }
                } catch (IOException e) {
                    return Arrays.copyOf(out, filled);
                }
                for (Map.Entry<Long, Integer> e : mods.tailMap(vpos).entrySet()) {
                    if (e.getKey() >= vpos + take) break;
                    out[filled + (int) (e.getKey() - vpos)] = e.getValue().byteValue();
                }
            } else if (c.memory) {
                long inOff = vpos - chunkStarts[idx];
                take = Math.min(c.length - inOff, end - vpos);
                System.arraycopy(c.data, c.dataOffset + (int) inOff, out, filled, (int) take);
            } else {
                long inOff = vpos - chunkStarts[idx];
                take = Math.min(c.length - inOff, end - vpos);
                try {
                    synchronized (raf) {
                        raf.seek(c.origOffset + inOff);
                        int done = 0;
                        while (done < take) {
                            int r = raf.read(out, filled + done, (int) (take - done));
                            if (r <= 0) return Arrays.copyOf(out, filled + done);
                            done += r;
                        }
                    }
                } catch (IOException e) {
                    return Arrays.copyOf(out, filled);
                }
            }
            filled += (int) take;
            vpos += take;
        }
        return out;
    }

    private void inputNibble(int digit) {
        if (readOnly || busy || cursorPos >= size) return;
        int oldVal = readByte(cursorPos);
        if (oldVal == -1) return;
        boolean wasHigh = nibbleHigh;
        int newVal = wasHigh ? ((digit << 4) | (oldVal & 0x0F)) : ((oldVal & 0xF0) | digit);

        if (wasHigh) {
            undoStack.push(new EditOp(cursorPos, new byte[]{(byte) oldVal}, new byte[]{(byte) newVal}));
            redoStack.clear();
        } else {
            EditOp top = undoStack.peek();
            if (top != null && top.pos == cursorPos && top.after.length == 1) {
                top.after = new byte[]{(byte) newVal};
            } else {
                undoStack.push(new EditOp(cursorPos, new byte[]{(byte) oldVal}, new byte[]{(byte) newVal}));
            }
        }
        splice(cursorPos, 1, new byte[]{(byte) newVal});
        nibbleHigh = !nibbleHigh;
        refreshRows(cursorPos, cursorPos);
        // Advance to the next byte only after the low (2nd) character was entered so both characters of the current byte can be edited
        if (!wasHigh && cursorPos + 1 < size) setCursor(cursorPos + 1, false);
        updateStatus();
    }

    private void undo() {
        if (readOnly || busy || undoStack.isEmpty()) return;
        EditOp e = undoStack.pop();
        splice(e.pos, e.after.length, e.before);
        redoStack.push(e);
        if (undoStack.isEmpty() && !pendingRootWrite) resetChunks();
        nibbleHigh = true;
        if (adapter != null) adapter.notifyDataSetChanged();
        setCursor(e.pos, true);
    }

    private void redo() {
        if (readOnly || busy || redoStack.isEmpty()) return;
        EditOp e = redoStack.pop();
        splice(e.pos, e.before.length, e.after);
        undoStack.push(e);
        nibbleHigh = true;
        if (adapter != null) adapter.notifyDataSetChanged();
        setCursor(e.pos, true);
    }

    private void setCursor(long pos, boolean scroll) {
        long old = cursorPos;
        cursorPos = Math.max(0, Math.min(pos, Math.max(0, size - 1)));
        nibbleHigh = true;
        boolean windowChanged = viewport.ensureVisible(cursorPos);
        if (windowChanged) adapter.notifyDataSetChanged();
        refreshRows(old, cursorPos);
        if (scroll || windowChanged) layoutManager.scrollToPositionWithOffset(viewport.position(cursorPos), (int) (getResources().getDisplayMetrics().density * 80));
        updateStatus();
    }

    private void refreshRows(long... positions) {
        for (long p : positions) {
            long index = p / 8 - viewport.firstRow();
            if (index < 0 || index >= adapter.getItemCount()) continue;
            int row = (int) index;
            if (row >= 0 && row < adapter.getItemCount()) adapter.notifyItemChanged(row);
        }
        updateStatus();
    }

    // ==========================================
    // Selection (drag multi-select + range dialog)
    // ==========================================

    private boolean isByteSelected(long offset) {
        return selStart >= 0 && offset >= selStart && offset <= selEnd;
    }

    private void setSelectionRange(long start, long end) {
        start = Math.max(0, Math.min(start, size - 1));
        end = Math.max(0, Math.min(end, size - 1));
        if (start > end) {
            long t = start;
            start = end;
            end = t;
        }
        long oldStart = selStart, oldEnd = selEnd;
        selStart = start;
        selEnd = end;
        if (adapter != null) refreshRange(oldStart, oldEnd, start, end);
        updateStatus();
    }

    private void clearSelection() {
        if (selStart < 0) return;
        long s = selStart, e = selEnd;
        selStart = selEnd = -1;
        if (adapter != null) refreshRange(s, e, -1, -1);
        updateStatus();
    }

    /** Repaints every row covered by either the previous or the new selection. */
    private void refreshRange(long aStart, long aEnd, long bStart, long bEnd) {
        long lo = -1, hi = -1;
        if (aStart >= 0) {
            lo = Math.min(aStart, aEnd);
            hi = Math.max(aStart, aEnd);
        }
        if (bStart >= 0) {
            lo = lo < 0 ? Math.min(bStart, bEnd) : Math.min(lo, Math.min(bStart, bEnd));
            hi = hi < 0 ? Math.max(bStart, bEnd) : Math.max(hi, Math.max(bStart, bEnd));
        }
        if (hi < 0 || adapter == null) return;
        // Off-screen rows bind the current selection when scrolled into view.
        long firstRow = Math.max(layoutManager.findFirstVisibleItemPosition(), lo / 8 - viewport.firstRow());
        long lastRow = Math.min(layoutManager.findLastVisibleItemPosition(), hi / 8 - viewport.firstRow());
        if (firstRow >= 0 && lastRow >= firstRow && firstRow < adapter.getItemCount())
            adapter.notifyItemRangeChanged((int) firstRow, (int) (lastRow - firstRow + 1));
    }

    private void endSelectionDrag(boolean menuIfNoDrag) {
        dragHandler.removeCallbacks(dragAutoScroll);
        if (!selectionDrag) return;
        selectionDrag = false;
        if (menuIfNoDrag && !selectionIntercepted) {
            // Long press released without dragging: restore the previous
            // selection state and open the cell menu.
            if (selectionWasEmpty) clearSelection();
            showCellMenu();
        }
        selectionIntercepted = false;
    }

    private void updateDragFocus() {
        long focus = byteAt(recycler, lastDragX, lastDragY);
        if (focus < 0) return;
        setSelectionRange(selectionAnchor, focus);
    }

    private void startAutoScrollIfNeeded() {
        int height = recycler.getHeight();
        if (height == 0) return;
        int edge = dp(28);
        boolean inEdge = lastDragY < edge || lastDragY > height - edge;
        if (inEdge) dragHandler.removeCallbacks(dragAutoScroll);
        if (inEdge) dragHandler.postDelayed(dragAutoScroll, 40);
    }

    /** Maps recycler-local coordinates to the byte offset under the pointer. */
    private long byteAt(RecyclerView rv, float x, float y) {
        if (rv == null) return -1;
        View row = rv.findChildViewUnder(x, y);
        if (row == null) return -1;
        int pos = rv.getChildAdapterPosition(row);
        if (pos == RecyclerView.NO_POSITION) return -1;
        long rowStart = viewport.offset(pos);
        int[] rvLoc = new int[2];
        rv.getLocationOnScreen(rvLoc);
        int[] rowLoc = new int[2];
        row.getLocationOnScreen(rowLoc);
        float rowX = x + rvLoc[0] - rowLoc[0];

        View ascii = row.findViewById(R.id.asciiCell);
        if (ascii != null && ascii.getWidth() > 0 && rowX >= ascii.getLeft() && rowX < ascii.getRight()) {
            int col = (int) (((rowX - ascii.getLeft()) * 8) / ascii.getWidth());
            col = Math.max(0, Math.min(7, col));
            return Math.min(rowStart + col, size - 1);
        }
        long best = -1;
        long bestDist = Long.MAX_VALUE;
        int slop = dp(4);
        if (!(row instanceof ViewGroup rowGroup)) return -1;
        for (int i = 0; i < rowGroup.getChildCount(); i++) {
            View child = rowGroup.getChildAt(i);
            if (!(child instanceof TextView) || !(child.getTag() instanceof Number)) continue;
            long dist = (long) Math.abs(rowX - (child.getLeft() + child.getRight()) / 2);
            if (rowX >= child.getLeft() - slop && rowX < child.getRight() + slop) dist = 0;
            if (dist < bestDist) {
                bestDist = dist;
                best = ((Number) child.getTag()).longValue();
            }
        }
        return best >= 0 ? Math.min(best, size - 1) : -1;
    }

    private int getSelectionColor() {
        return (getPrimaryColor() & 0x00FFFFFF) | 0x55000000;
    }

    /** Long-press menu: copy, copy-as formats, delete, paste and the range dialog. */
    private void showCellMenu() {
        boolean hasSelection = selStart >= 0;
        List<String> items = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        items.add(getString(hasSelection ? R.string.hex_copy_selection : R.string.hex_copy));
        actions.add(this::copySelectionOrByte);
        items.add(getString(R.string.hex_copy_as));
        actions.add(this::showCopyAsDialog);
        items.add(getString(R.string.hex_paste));
        actions.add(this::pasteClipboardHex);
        items.add(getString(R.string.delete));
        actions.add(this::deleteSelectionOrByte);
        items.add(getString(R.string.select));
        actions.add(this::showSelectRangeDialog);
        if (hasSelection) {
            items.add(getString(R.string.hex_clear_selection));
            actions.add(this::clearSelection);
        }
        CharSequence[] labels = items.toArray(new CharSequence[0]);
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.select))
                .setItems(labels, (d, w) -> actions.get(w).run()));
        applyDialogChrome(dialog);
    }

    /** Start of the byte range the cell menu operates on. */
    private long menuRangeStart() {
        return selStart >= 0 ? selStart : (menuAnchorByte >= 0 ? menuAnchorByte : cursorPos);
    }

    private long menuRangeEnd() {
        return selStart >= 0 ? selEnd : menuRangeStart();
    }

    /** Reads the menu range; null (with a message) when it exceeds the copy cap. */
    private byte[] readMenuRangeBytes() {
        long start = menuRangeStart();
        long end = menuRangeEnd();
        if (end - start + 1 > MAX_MENU_BYTES) {
            feedback(getString(R.string.hex_selection_too_large, MAX_MENU_BYTES / (1024 * 1024)));
            return null;
        }
        byte[] out = readRange(start, end + 1);
        return out.length == 0 ? null : out;
    }

    private void copySelectionOrByte() {
        byte[] data = readMenuRangeBytes();
        if (data == null || data.length == 0) return;
        copyFormatted(data, 0);
    }

    private void showCopyAsDialog() {
        byte[] data = readMenuRangeBytes();
        if (data == null || data.length == 0) return;
        String[] formats = {
                getString(R.string.hex_copy_hex),
                getString(R.string.hex_copy_dec),
                getString(R.string.hex_copy_bin),
                getString(R.string.hex_copy_ascii),
                getString(R.string.hex_copy_b64),
                getString(R.string.hex_copy_sha1),
                getString(R.string.hex_copy_md5),
                getString(R.string.hex_copy_crc32)
        };
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.hex_copy_as))
                .setItems(formats, (d, w) -> {
                    copyFormatted(data, w);
                }));
        applyDialogChrome(dialog);
    }

    private static String formatBytesAs(byte[] data, int format) {
        return formatBytesAs(data, format, null, null);
    }

    private static String formatBytesAs(
            byte[] data,
            int format,
            java.util.function.IntConsumer onProgress,
            java.util.function.BooleanSupplier cancelled) {
        switch (format) {
            case 0: { // Hex text
                if (onProgress == null && cancelled == null) return HexPageCache.hex(data);
                StringBuilder sb = new StringBuilder(data.length * 3);
                for (int i = 0; i < data.length; i++) {
                    if ((i & 4095) == 0) {
                        if (cancelled != null && cancelled.getAsBoolean()) throw new TransferCancelledException();
                        if (onProgress != null) onProgress.accept(i);
                    }
                    if (i > 0) sb.append(' ');
                    int v = data[i] & 0xFF;
                    sb.append(Character.forDigit((v >>> 4) & 0xF, 16))
                            .append(Character.forDigit(v & 0xF, 16));
                }
                if (onProgress != null) onProgress.accept(data.length);
                return sb.toString().toUpperCase(Locale.ROOT);
            }
            case 1: { // Decimal text
                StringBuilder sb = new StringBuilder(data.length * 4);
                for (int i = 0; i < data.length; i++) {
                    if ((i & 4095) == 0) {
                        if (cancelled != null && cancelled.getAsBoolean()) throw new TransferCancelledException();
                        if (onProgress != null) onProgress.accept(i);
                    }
                    if (i > 0) sb.append(' ');
                    sb.append(data[i] & 0xFF);
                }
                if (onProgress != null) onProgress.accept(data.length);
                return sb.toString();
            }
            case 2: { // Binary text
                StringBuilder sb = new StringBuilder(data.length * 9);
                for (int i = 0; i < data.length; i++) {
                    if ((i & 4095) == 0) {
                        if (cancelled != null && cancelled.getAsBoolean()) throw new TransferCancelledException();
                        if (onProgress != null) onProgress.accept(i);
                    }
                    if (i > 0) sb.append(' ');
                    for (int bit = 7; bit >= 0; bit--) sb.append((data[i] >>> bit) & 1);
                }
                if (onProgress != null) onProgress.accept(data.length);
                return sb.toString();
            }
            case 3: { // ASCII
                StringBuilder sb = new StringBuilder(data.length);
                for (int i = 0; i < data.length; i++) {
                    if ((i & 4095) == 0) {
                        if (cancelled != null && cancelled.getAsBoolean()) throw new TransferCancelledException();
                        if (onProgress != null) onProgress.accept(i);
                    }
                    int v = data[i] & 0xFF;
                    sb.append(v >= 0x20 && v <= 0x7E ? (char) v : '.');
                }
                if (onProgress != null) onProgress.accept(data.length);
                return sb.toString();
            }
            case 4: // Base64
                if (onProgress != null) onProgress.accept(data.length);
                return Base64.encodeToString(data, Base64.NO_WRAP);
            case 5: // SHA1
                if (onProgress != null) onProgress.accept(data.length);
                return digestHex("SHA-1", data);
            case 6: // MD5
                if (onProgress != null) onProgress.accept(data.length);
                return digestHex("MD5", data);
            case 7: { // CRC32
                CRC32 crc = new CRC32();
                crc.update(data);
                if (onProgress != null) onProgress.accept(data.length);
                return String.format(Locale.US, "%08X", crc.getValue());
            }
            default:
                return "";
        }
    }

    private static String digestHex(String algorithm, byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance(algorithm);
            byte[] digest = md.digest(data);
            return HexPageCache.hex(digest);
        } catch (Exception e) {
            return "";
        }
    }

    private void pasteClipboardHex() {
        if (readOnly || busy) {
            feedback(getString(R.string.hex_read_only));
            return;
        }
        byte[] data;
        try {
            data = parsePastedBytes(0, getClipboardText());
        } catch (IllegalArgumentException e) {
            feedback(e.getMessage());
            return;
        }
        if (data == null || data.length == 0) {
            feedback(getString(R.string.hex_nothing_to_paste));
            return;
        }
        writeBytesAt(menuRangeStart(), data, null);
        clearSelection();
        feedback(getString(R.string.hex_pasted_n, data.length));
    }

    /**
     * Removes the menu range from the file entirely: the file shrinks by the
     * deleted byte count and everything after shifts forward. Undoable.
     */
    private void deleteSelectionOrByte() {
        if (readOnly || busy) {
            feedback(getString(R.string.hex_read_only));
            return;
        }
        long start = menuRangeStart();
        long count = menuRangeEnd() - start + 1;
        if (count <= 0) return;
        if (count > MAX_MENU_BYTES) {
            feedback(getString(R.string.hex_selection_too_large, MAX_MENU_BYTES / (1024 * 1024)));
            return;
        }
        byte[] before = readRange(start, start + count);
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.delete))
                .setMessage(getString(R.string.hex_delete_selection_msg, (int) count))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    splice(start, count, new byte[0]);
                    undoStack.push(new EditOp(start, before, new byte[0]));
                    redoStack.clear();
                    nibbleHigh = true;
                    clearSelection();
                    if (adapter != null) adapter.notifyDataSetChanged();
                    setCursor(Math.min(start, Math.max(0, size - 1)), false);
                    updateStatus();
                }));
        applyDialogChrome(dialog);
    }

    private boolean copyToClipboard(String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm == null) return false;
            cm.setPrimaryClip(ClipData.newPlainText("hex", text));
            return true;
        } catch (RuntimeException e) {
            new ErrorUtil(this).showError(e);
            return false;
        }
    }

    /**
     * MT-style quick select: start address plus either a length or an end
     * address ("Use Start address + Length" unchecked switches the field),
     * each field interpreted in hex or decimal.
     */
    private void showSelectRangeDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dc = builder.getContext();
        LinearLayout container = new LinearLayout(dc);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        container.setPadding(pad, pad, pad, 0);

        final EditText etStart = new EditText(dc);
        etStart.setHint(getString(R.string.hex_start_offset));
        AppFont.applyTo(etStart);
        final EditText etLength = new EditText(dc);
        etLength.setHint(getString(R.string.hex_length));
        AppFont.applyTo(etLength);

        final CheckBox cbStartLen = new CheckBox(dc);
        cbStartLen.setText(R.string.hex_use_start_plus_length);
        cbStartLen.setChecked(true);
        final CheckBox cbHex = new CheckBox(dc);
        cbHex.setText(R.string.hex_hexadecimal);
        cbHex.setChecked(true);

        container.addView(UiFields.wrap(dc, etStart, null, 0));
        container.addView(UiFields.wrap(dc, etLength, null, 0));
        container.addView(cbStartLen);
        container.addView(cbHex);

        final boolean[] reformatting = {false};
        etStart.setText(formatOffset(cursorPos, true));
        etLength.setText("1");

        // Reformat both fields when the number base changes so a half-typed
        // address survives the toggle.
        cbHex.setOnCheckedChangeListener((b, hex) -> {
            if (reformatting[0]) return;
            try {
                long start = parseOffset(etStart.getText().toString(), !hex);
                long len = parseOffset(etLength.getText().toString(), !hex);
                reformatting[0] = true;
                etStart.setText(formatOffset(start, hex));
                etLength.setText(formatOffset(len, hex));
                reformatting[0] = false;
            } catch (Exception ignored) {
            }
        });

        // Switching between length and end converts the value so the visible
        // range stays the same (start=100, len=8 becomes end=107).
        cbStartLen.setOnCheckedChangeListener((b, useLength) -> {
            if (reformatting[0]) return;
            try {
                boolean hex = cbHex.isChecked();
                long start = parseOffset(etStart.getText().toString(), hex);
                long value = parseOffset(etLength.getText().toString(), hex);
                long converted = useLength ? value - start + 1 : start + value - 1;
                if (converted < 0) converted = 0;
                reformatting[0] = true;
                etLength.setText(formatOffset(converted, hex));
                etLength.setHint(getString(useLength ? R.string.hex_length : R.string.hex_end_offset));
                reformatting[0] = false;
            } catch (Exception ignored) {
            }
        });

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(getString(R.string.hex_select_range))
                .setView(container)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        boolean hex = cbHex.isChecked();
                        long start = parseOffset(etStart.getText().toString(), hex);
                        long end = cbStartLen.isChecked()
                                ? start + parseOffset(etLength.getText().toString(), hex) - 1
                                : parseOffset(etLength.getText().toString(), hex);
                        if (start < 0 || end < start) {
                            feedback(getString(R.string.hex_invalid_range));
                            return;
                        }
                        setSelectionRange(start, end);
                        setCursor(start, true);
                    } catch (Exception e) {
                        feedback(getString(R.string.hex_invalid_range));
                    }
                }));
        applyDialogChrome(dialog);
    }

    private static String formatOffset(long value, boolean hex) {
        return hex ? String.format(Locale.US, "%X", value) : String.valueOf(value);
    }

    private static long parseOffset(String text, boolean hex) throws NumberFormatException {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) throw new NumberFormatException("empty");
        return hex ? Long.parseLong(t, 16) : Long.parseLong(t);
    }

    private void updateStatus() {
        int val = readByte(cursorPos);
        String text = String.format(Locale.US, "Val: %02Xh  Pos: %Xh  Size: %Xh [HEX]",
                val == -1 ? 0 : val, cursorPos, size);
        if (selStart >= 0) {
            text += String.format(Locale.US, "  Sel: %Xh-%Xh (%d)", selStart, selEnd, selEnd - selStart + 1);
        }
        statusText.setText(text);
        if (readOnly) statusText.append("  " + getString(R.string.read_only));
        updateInspector();
    }

    private void setupInspector() {
        inspectorRawHex = inspectorPanel.findViewById(R.id.inspectorRawHex);
        LinearLayout rows = inspectorPanel.findViewById(R.id.inspectorRows);
        inspectorBigEndian = inspectorPanel.findViewById(R.id.inspectorBigEndian);
        inspectorBigEndian.setOnCheckedChangeListener((b, checked) -> updateInspector());

        String[] labels = {"Int8 (Signed)", "UInt8 (Unsigned)", "Int16", "UInt16", "Int16 LE",
                "Int32", "UInt32", "Int32 LE", "Int64", "UInt64", "Float32", "Double", "Binary (8-bit)", "ASCII"};
        inspectorValues = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            TextView label = new TextView(this);
            label.setText(labels[i]);
            label.setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.WHITE));
            label.setTextSize(16);
            label.setPadding(0, dp(8), 0, dp(2));
            rows.addView(label);

            TextView value = new TextView(this);
            value.setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
            value.setTextDirection(View.TEXT_DIRECTION_LTR);
            value.setTextSize(14);
            value.setTextIsSelectable(true);
            value.setPadding(0, 0, 0, dp(4));
            rows.addView(value);
            inspectorValues[i] = value;
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void updateInspector() {
        if (inspectorValues == null || inspectorPanel == null || inspectorPanel.getVisibility() != View.VISIBLE) return;
        boolean be = inspectorBigEndian.isChecked();
        int[] b = new int[8];
        for (int i = 0; i < 8; i++) b[i] = readByte(cursorPos + i);

        HexDataDecoder.DecodedValues d = HexDataDecoder.decode(cursorPos, b, be);
        inspectorRawHex.setText(d.offsetHexAndDec);
        setInspectorValue(0, d.int8);
        setInspectorValue(1, d.uint8);
        setInspectorValue(2, d.int16);
        setInspectorValue(3, d.uint16);
        setInspectorValue(4, d.int16Le);
        setInspectorValue(5, d.int32);
        setInspectorValue(6, d.uint32);
        setInspectorValue(7, d.int32Le);
        setInspectorValue(8, d.int64);
        setInspectorValue(9, d.uint64);
        setInspectorValue(10, d.float32);
        setInspectorValue(11, d.float64);
        setInspectorValue(12, d.binary8);
        setInspectorValue(13, d.ascii);
    }

    private void setInspectorValue(int index, String value) {
        inspectorValues[index].setText(value != null ? value : "—");
    }

    private static long unsigned(int[] b, int off, int len, boolean bigEndian) {
        long v = 0;
        for (int i = 0; i < len; i++) {
            int by = b[off + i];
            if (by < 0) return v;
            v |= (by & 0xFFL) << (8 * (bigEndian ? len - 1 - i : i));
        }
        return v;
    }

    private byte[] buildPattern(int type, String text, boolean bigEndian) throws Exception {
        if (text == null || TextUtils.isEmpty(text.trim())) throw new IllegalArgumentException("Empty search value");
        switch (type) {
            case TYPE_HEX_TEXT: {
                String hex = text.replaceAll("[^0-9a-fA-F]", "");
                if (hex.isEmpty() || hex.length() % 2 != 0) throw new IllegalArgumentException("Invalid hex");
                return toBytes(hex);
            }
            case TYPE_ASCII: return text.getBytes(StandardCharsets.ISO_8859_1);
            case TYPE_UNICODE: return text.getBytes(bigEndian ? StandardCharsets.UTF_16BE : StandardCharsets.UTF_16LE);
            case TYPE_UTF8: return text.getBytes(StandardCharsets.UTF_8);
            case TYPE_GBK: try {return text.getBytes("GBK");} catch (Exception e) {return text.getBytes(StandardCharsets.UTF_8);}
            default: {
                long v = parseNumberForType(type, text);
                int len = typeSize(type);
                byte[] out = new byte[len];
                putValue(out, 0, v, len, bigEndian);
                return out;
            }
        }
    }

    private static void putValue(byte[] out, int off, long val, int len, boolean bigEndian) {
        for (int i = 0; i < len; i++)
            out[off + i] = (byte) ((val >> (8 * (bigEndian ? len - 1 - i : i))) & 0xFF);
    }

    private long parseNumberForType(int type, String text) throws NumberFormatException {
        String t = text.trim();
        switch (type) {
            case TYPE_SBYTE: return Byte.parseByte(t);
            case TYPE_UBYTE: {long v = Long.parseLong(t); if (v < 0 || v > 255) throw new NumberFormatException(); return v;}
            case TYPE_SSHORT: return Short.parseShort(t);
            case TYPE_USHORT: {long v = Long.parseLong(t); if (v < 0 || v > 65535) throw new NumberFormatException(); return v;}
            case TYPE_SINT: return Integer.parseInt(t);
            case TYPE_UINT: {BigInteger bi = new BigInteger(t); BigInteger max = BigInteger.valueOf(4294967295L); if (bi.signum() < 0 || bi.compareTo(max) > 0) throw new NumberFormatException(); return bi.longValue();}
            case TYPE_SLONG: return Long.parseLong(t);
            case TYPE_ULONG: {BigInteger bi = new BigInteger(t); BigInteger max = new BigInteger("18446744073709551615"); if (bi.signum() < 0 || bi.compareTo(max) > 0) throw new NumberFormatException(); return bi.longValue();}
            case TYPE_FLOAT: return Float.floatToIntBits(Float.parseFloat(t));
            case TYPE_DOUBLE: return Double.doubleToLongBits(Double.parseDouble(t));
            default: throw new IllegalArgumentException("Not a numeric type");
        }
    }

    private boolean ensureSearchPattern() {
        lastPattern = null;
        try {
            lastPattern = buildPattern(searchTypeIndex, searchValue.getText().toString(), searchBigEndian.isChecked());
            return true;
        } catch (Exception e) {
            feedback(getString(R.string.hex_invalid_search, DATA_TYPES.get(searchTypeIndex)));
            return false;
        }
    }

    private void findNext() {
        if (!ensureSearchPattern()) return;
        scan(cursorPos + 1, true);
    }

    private void findPrev() {
        if (!ensureSearchPattern()) return;
        scan(cursorPos - 1, false);
    }

    private void scan(long start, boolean forward) {
        if (busy) return;
        busy = true;
        final byte[] pattern = lastPattern;
        final long startPos = start < 0 ? (forward ? 0 : Math.max(0, size - pattern.length)) : start;
        final long totalToScan = Math.max(1L, forward ? (size - startPos) : startPos);
        final ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.search)
                .setText(getString(R.string.search) + "…")
                .setCancellable(true)
                .setHideable(false)
                .setBytes(0L, totalToScan)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            long found = -1L;
            Throwable error = null;
            try {
                found = BytePatternSearch.find(this::readRange, size, pattern, startPos,
                        forward, () -> pm.isCancelling() || isDestroyed(),
                        scanned -> pm.setBytes(Math.min(scanned, totalToScan), totalToScan));
            } catch (Throwable t) {
                error = t;
            }
            final long f = found;
            final Throwable finalError = error;
            pm.onFinished();
            pm.dismiss();
            AppExecutors.runOnUiIfAlive(HexEditorActivity.this, () -> {
                busy = false;
                if (pm.isCancelling() || isFinishing() || isDestroyed()) return;
                if (finalError != null) {
                    new ErrorUtil(this).showError(finalError instanceof Exception ex ? ex : new RuntimeException(finalError));
                    return;
                }
                if (f >= 0) {
                    lastMatchPos = f;
                    setCursor(f, true);
                } else {
                    feedback(getString(R.string.hex_not_found));
                }
            });
        });
        pm.bindFuture(future);
    }

    private void replaceCurrentMatch() {
        if (readOnly || busy) { feedback(R.string.hex_read_only); return; }
        if (!ensureSearchPattern()) return;
        long target = lastMatchPos >= 0 ? lastMatchPos : cursorPos;
        if (target + lastPattern.length > size) {
            feedback(getString(R.string.hex_not_found));
            return;
        }
        byte[] repl;
        try {
            repl = buildPattern(replaceTypeIndex, replaceValue.getText().toString(), replaceBigEndian.isChecked());
        } catch (Exception e) {
            feedback(getString(R.string.hex_invalid_replace, DATA_TYPES.get(replaceTypeIndex)));
            return;
        }
        byte[] before = readRange(target, target + lastPattern.length);
        if (!Arrays.equals(before, lastPattern)) { feedback(R.string.hex_not_found); return; }
        replaceBytesAt(target, lastPattern.length, repl);
        lastMatchPos = target;
        findNext();
    }

    /**
     * Replaces the bytes starting at {@code pos} with {@code data} of any length:
     * shorter data shrinks the file, longer data grows it. The change is undoable
     * as a single operation.
     */
    private void writeBytesAt(long pos, byte[] data, Runnable extraUndoAction) {
        replaceBytesAt(pos, Math.min(data.length, Math.max(0, size - pos)), data);
    }

    private void replaceBytesAt(long pos, long oldLength, byte[] data) {
        if (readOnly || busy) { feedback(R.string.hex_read_only); return; }
        if (data.length > MAX_MENU_BYTES || oldLength > MAX_MENU_BYTES) {
            feedback(getString(R.string.hex_selection_too_large, MAX_MENU_BYTES / (1024 * 1024)));
            return;
        }
        if (data.length == 0 && oldLength == 0) return;
        pos = Math.max(0, Math.min(pos, size));
        byte[] before = readRange(pos, pos + oldLength);
        splice(pos, before.length, data);
        undoStack.push(new EditOp(pos, before, data.clone()));
        redoStack.clear();
        nibbleHigh = true;
        if (adapter != null) {
            if (before.length != data.length) {
                adapter.notifyDataSetChanged();
            } else {
                refreshRange(pos, pos + data.length - 1, -1, -1);
            }
        }
        setCursor(Math.min(pos + data.length, Math.max(0, size - 1)), false);
        updateStatus();
    }

    private void showPasteFromDialog() {
        if (readOnly) {
            feedback(getString(R.string.hex_read_only));
            return;
        }
        String[] options = {getString(R.string.hex_paste_hex), getString(R.string.hex_paste_dec), getString(R.string.hex_paste_bin),
                getString(R.string.hex_paste_ascii), getString(R.string.hex_paste_b64)};
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.hex_paste_from))
                .setItems(options, (d, w) -> promptPasteInput(w))
                .setNegativeButton(android.R.string.cancel, null));
        applyDialogChrome(dialog);
    }

    private void promptPasteInput(int formatIndex) {
        String[] formats = {"hex", "decimal", "binary", "ASCII", "Base64"};
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dc = builder.getContext();
        EditText input = new EditText(dc);
        input.setMinLines(3);
        input.setGravity(Gravity.TOP);
        input.setText(getClipboardText());
        AppFont.applyTo(input);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(getString(R.string.hex_paste_from_x, formats[formatIndex]))
                .setView(UiFields.wrap(dc, input, getString(R.string.hex_paste_bytes), 16))
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        CharSequence pastedCs = input.getText();
                        byte[] data = parsePastedBytes(formatIndex, pastedCs == null ? "" : pastedCs.toString());
                        if (data == null || data.length == 0) {
                            feedback(getString(R.string.hex_nothing_to_paste));
                            return;
                        }
                        writeBytesAt(cursorPos, data, null);
                        feedback(getString(R.string.hex_pasted_n, data.length));
                    } catch (IllegalArgumentException e) {
                        feedback(e.getMessage());
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyDialogChrome(dialog);
    }

    private String getClipboardText() {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        ClipData cd = cm != null ? cm.getPrimaryClip() : null;
        return cd != null && cd.getItemCount() > 0 && cd.getItemAt(0).getText() != null
                ? String.valueOf(cd.getItemAt(0).getText()) : "";
    }

    private byte[] parsePastedBytes(int format, String text) {
        if (TextUtils.isEmpty(text)) return new byte[0];
        switch (format) {
            case 0: { // Hex text
                String hex = text.replaceAll("[^0-9a-fA-F]", "").toLowerCase(Locale.ROOT);
                if (hex.length() % 2 != 0) throw new IllegalArgumentException(getString(R.string.hex_even));
                byte[] out = new byte[hex.length() / 2];
                for (int i = 0; i < out.length; i++)
                    out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
                return out;
            }
            case 1: { // Decimal text
                String[] parts = text.trim().split("[,\\s]+");
                byte[] out = new byte[parts.length];
                for (int i = 0; i < parts.length; i++) out[i] = (byte) Integer.parseInt(parts[i].trim());
                return out;
            }
            case 2: { // Binary text
                String bits = text.replaceAll("[^01]", "");
                if (bits.isEmpty() || bits.length() % 8 != 0)
                    throw new IllegalArgumentException(getString(R.string.hex_bin8));
                byte[] out = new byte[bits.length() / 8];
                for (int i = 0; i < out.length; i++)
                    out[i] = (byte) Integer.parseInt(bits.substring(i * 8, i * 8 + 8), 2);
                return out;
            }
            case 3: return text.getBytes(StandardCharsets.ISO_8859_1); // ASCII
            case 4:
                return Base64.decode(text.trim(), Base64.DEFAULT); // Base64
            default: return new byte[0];
        }
    }

    private static byte[] toBytes(String upperHex) {
        byte[] out = new byte[upperHex.length() / 2];
        for (int i = 0; i < out.length; i++)
            out[i] = (byte) Integer.parseInt(upperHex.substring(i * 2, i * 2 + 2), 16);
        return out;
    }


    private void saveChanges() {
        saveChanges(false);
    }

    private void saveChanges(boolean finishAfterSave) {
        if (busy) return;
        if (!hasUnsavedChanges()) {
            if (finishAfterSave) finish();
            return;
        }
        if (readOnly) {
            if (!finishAfterSave) feedback(getString(R.string.hex_read_only));
            else finish();
            return;
        }
        boolean needsConfirm = PrivilegeManager.Staging.needsWriteConfirm(rootOriginalPath);
        String target = rootOriginalPath != null ? rootOriginalPath
                : (file != null ? file.getAbsolutePath() : null);
        if (DeadManWarningDialog.guardSystemWrite(this, target, needsConfirm,
                () -> saveChangesRoot(null, finishAfterSave))) {
            return;
        }
        saveChangesRoot(null, finishAfterSave);
    }

    private boolean hasUnsavedChanges() {
        return !mods.isEmpty() || structural || pendingRootWrite;
    }

    private void saveChangesRoot(Runnable onSaved) {
        saveChangesRoot(onSaved, false);
    }

    private void saveChangesRoot(Runnable onSaved, boolean finishAfterSave) {
        if (busy || !AppExecutors.isActivityAlive(this)) return;
        SaveState owner = saveState;
        ParkedHexState document = (ParkedHexState) createParkedStateForMinimize();
        owner.document = document;
        owner.localCommitted = false;
        Context context = getApplicationContext();
        File target = file;
        String original = rootOriginalPath;
        String atomicSaveError = getString(R.string.hex_atomic_save_failed);
        Intent result = new Intent().setData(Uri.fromFile(target));
        String archive = getIntent().getStringExtra("zipFilePath");
        if (archive == null) archive = getIntent().getStringExtra("zf");
        String entry = getIntent().getStringExtra("zipEntryPath");
        if (archive != null) result.putExtra("zipFilePath", archive);
        if (entry != null) result.putExtra("zipEntryPath", entry);
        owner.start(() -> {
            if (owner.isCancelled() || Thread.currentThread().isInterrupted()) {
                throw new TransferCancelledException("Hex save cancelled");
            }
            backupForSave(context, target, original);
            if (owner.isCancelled() || Thread.currentThread().isInterrupted()) {
                throw new TransferCancelledException("Hex save cancelled");
            }
            if (document.structural) {
                rebuildFileFromChunks(target, document.chunks, atomicSaveError, owner::isCancelled);
            } else {
                try (RandomAccessFile w = new RandomAccessFile(target, "rw")) {
                    for (Map.Entry<Long, Integer> change : document.mods.entrySet()) {
                        w.seek(change.getKey());
                        w.writeByte(change.getValue());
                    }
                }
            }
            if (owner.isCancelled() || Thread.currentThread().isInterrupted()) {
                throw new TransferCancelledException("Hex save cancelled");
            }
            owner.localCommitted = true;
            if (original != null) PrivilegeManager.Staging.writeBack(context, target, original);
            return result;
        }, onSaved, finishAfterSave);
    }

    private void onSaveChanged() {
        if (!AppExecutors.isActivityAlive(this)) return;
        if (saveState.result() != null) setEditorResult(757, saveState.result());
        if (saveState.isSaving()) {
            busy = true;
            if (activeSaveProgress == null) {
                activeSaveProgress = new ProgressManager(this, true)
                        .setOperation(R.string.saving)
                        .setText(getString(R.string.saving))
                        .setCancellable(true)
                        .onCancel(saveState::cancel)
                        .setHideable(false)
                        .show();
            }
            return;
        }
        EditorSaveState.Completion completion = saveState.takeCompletion();
        if (completion == null) return;
        busy = false;
        dismissSaveProgress(activeSaveProgress);
        try {
            if (completion.error == null || saveState.localCommitted) {
                // Structural saves replace the inode; the recreated editor may
                // have opened its read handle before the worker committed it.
                if (raf != null) raf.close();
                raf = new RandomAccessFile(file, writable ? "rw" : "r");
                pageCache = new HexPageCache(raf.getChannel());
                originalSize = raf.length();
                resetChunks();
                pendingRootWrite = completion.error != null && rootOriginalPath != null;
                undoStack.clear();
                redoStack.clear();
            }
            if (adapter != null) adapter.notifyDataSetChanged();
            updateStatus();
            if (completion.error != null) {
                if (TransferCancelledException.isCancellation(completion.error)) {
                    feedback(R.string.cancelled);
                } else {
                    new ErrorUtil(this).showError(completion.error);
                }
            } else {
                feedback(R.string.saved);
                completion.notifySaved();
                if (completion.finishAfterSave) finish();
            }
        } catch (IOException error) {
            new ErrorUtil(this).showError(error);
        }
        saveState.document = null;
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putParcelable(KEY_EDIT_RESULT, saveState.result());
        saveState.detach(saveObserver);
    }

    private void dismissSaveProgress(ProgressManager pm) {
        if (activeSaveProgress == pm) activeSaveProgress = null;
        if (pm != null) {
            try {
                pm.onFinished();
                pm.dismiss();
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Streams the chunk model into a fresh file and swaps it in, so a crash
     * mid-write cannot corrupt the original. Only used once a length-changing
     * edit happened; plain byte edits keep the fast in-place save path.
     */
    private static void rebuildFileFromChunks(File file, List<Chunk> chunks, String atomicSaveError,
                                              java.util.function.BooleanSupplier cancelled)
            throws IOException {
        File temp = File.createTempFile("mp-hex-", ".tmp", file.getParentFile());
        try (RandomAccessFile source = new RandomAccessFile(file, "r");
             RandomAccessFile out = new RandomAccessFile(temp, "rw")) {
            out.setLength(0);
            byte[] buf = new byte[64 * 1024];
            for (Chunk c : chunks) {
                if ((cancelled != null && cancelled.getAsBoolean()) || Thread.currentThread().isInterrupted()) {
                    throw new TransferCancelledException("Hex save cancelled");
                }
                if (c.memory) {
                    out.write(c.data, c.dataOffset, (int) c.length);
                    continue;
                }
                long remaining = c.length;
                long src = c.origOffset;
                while (remaining > 0) {
                    if ((cancelled != null && cancelled.getAsBoolean()) || Thread.currentThread().isInterrupted()) {
                        throw new TransferCancelledException("Hex save cancelled");
                    }
                    source.seek(src);
                    int n = source.read(buf, 0, (int) Math.min(buf.length, remaining));
                    if (n <= 0) throw new IOException("Unexpected end of source file");
                    out.write(buf, 0, n);
                    src += n;
                    remaining -= n;
                }
            }
            if ((cancelled != null && cancelled.getAsBoolean()) || Thread.currentThread().isInterrupted()) {
                throw new TransferCancelledException("Hex save cancelled");
            }
        } catch (Throwable error) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw error;
        }
        if ((cancelled != null && cancelled.getAsBoolean()) || Thread.currentThread().isInterrupted()) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw new TransferCancelledException("Hex save cancelled");
        }
        if (!temp.renameTo(file)) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw new IOException(atomicSaveError);
        }
    }

    private static void backupForSave(Context context, File file, String rootOriginalPath) {
        try {
            if (!UiPrefs.genBackup(context)) return;
            if (rootOriginalPath != null) {
                if (PrivilegeManager.Files.fileOpsOn(context) && PrivilegeManager.Files.exists(context, rootOriginalPath)) {
                    if (!PrivilegeManager.Files.exists(context, rootOriginalPath + ".bak")) {
                        PrivilegeManager.Files.copyFile(context, rootOriginalPath, rootOriginalPath + ".bak", true);
                        PrivilegeManager.Files.preserveTime(context, rootOriginalPath, rootOriginalPath + ".bak");
                    }
                }
            } else if (file != null && file.isFile()) {
                FileUtils.backupOnce(file);
            }
        } catch (Exception ignored) {
        }
    }

    private void revertChanges() {
        if (busy) return;
        if (!hasUnsavedChanges()) return;
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.hex_revert))
                .setMessage(getString(R.string.hex_revert_msg))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    resetChunks();
                    undoStack.clear();
                    redoStack.clear();
                    nibbleHigh = true;
                    clearSelection();
                    if (adapter != null) adapter.notifyDataSetChanged();
                    setCursor(Math.min(cursorPos, Math.max(0, size - 1)), false);
                    updateStatus();
                }));
        applyDialogChrome(dialog);
    }

    private void showGotoDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        EditText input = new EditText(dialogContext);
        input.setHint(getString(R.string.hex_offset_hint));
        input.setText(String.format(Locale.US, "%X", cursorPos));
        AppFont.applyTo(input);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(getString(R.string.hex_go_offset))
                .setView(UiFields.wrap(dialogContext, input, null, 16))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        long target = Long.parseLong(input.getText().toString().trim(), 16);
                        setCursor(Math.min(target, Math.max(0, size - 1)), true);
                    } catch (NumberFormatException ignored) {
                        feedback(getString(R.string.hex_invalid_offset));
                    }
                }));
        applyDialogChrome(dialog);
    }

    private void confirmDiscardAndFinish() {
        if (busy) return;
        if (!hasUnsavedChanges()) {
            finish();
            return;
        }
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(getString(R.string.hex_unsaved))
                .setMessage(getString(R.string.hex_discard_unsaved))
                .setNegativeButton(R.string.minimize, (d, w) ->
                        MinimizedEditors.minimize(this, R.string.hex_editor, getHexMinimizeTitle()))
                .setPositiveButton(R.string.save, (d, w) -> saveChanges(true))
                .setNeutralButton(R.string.delete, (d, w) -> finish()));
        applyDialogChrome(dialog);
    }

    @Override
    protected String getMinimizeTitle() {
        return MinimizedEditors.composeLabel(this, R.string.hex_editor, getHexMinimizeTitle());
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        return new ParkedHexState(
                new TreeMap<>(mods),
                structural,
                size,
                originalSize,
                new ArrayList<>(chunks),
                new ArrayDeque<>(undoStack),
                new ArrayDeque<>(redoStack),
                cursorPos,
                nibbleHigh,
                selStart,
                selEnd,
                pendingRootWrite,
                readOnly);
    }

    private void restoreDocument(ParkedHexState parked) {
        mods.clear();
        mods.putAll(parked.mods);
        structural = parked.structural;
        originalSize = parked.originalSize;
        size = parked.size;
        chunks.clear();
        chunks.addAll(parked.chunks);
        if (structural) rebuildIndex();
        undoStack.clear();
        undoStack.addAll(parked.undoStack);
        redoStack.clear();
        redoStack.addAll(parked.redoStack);
        cursorPos = parked.cursorPos;
        nibbleHigh = parked.nibbleHigh;
        selStart = parked.selStart;
        selEnd = parked.selEnd;
        pendingRootWrite = parked.pendingRootWrite;
        readOnly = parked.readOnly;
        viewport.resize(size);
    }

    private static final class ParkedHexState implements MinimizedEditors.ParkedState {
        final TreeMap<Long, Integer> mods;
        final boolean structural;
        final long size;
        final long originalSize;
        final List<Chunk> chunks;
        final ArrayDeque<EditOp> undoStack;
        final ArrayDeque<EditOp> redoStack;
        final long cursorPos;
        final boolean nibbleHigh;
        final long selStart;
        final long selEnd;
        final boolean pendingRootWrite;
        final boolean readOnly;

        ParkedHexState(TreeMap<Long, Integer> mods, boolean structural, long size, long originalSize,
                       List<Chunk> chunks, ArrayDeque<EditOp> undoStack, ArrayDeque<EditOp> redoStack,
                       long cursorPos, boolean nibbleHigh, long selStart, long selEnd,
                       boolean pendingRootWrite, boolean readOnly) {
            this.mods = mods;
            this.structural = structural;
            this.size = size;
            this.originalSize = originalSize;
            this.chunks = chunks;
            this.undoStack = undoStack;
            this.redoStack = redoStack;
            this.cursorPos = cursorPos;
            this.nibbleHigh = nibbleHigh;
            this.selStart = selStart;
            this.selEnd = selEnd;
            this.pendingRootWrite = pendingRootWrite;
            this.readOnly = readOnly;
        }

        @Override
        public void discard() {
            mods.clear();
            chunks.clear();
            undoStack.clear();
            redoStack.clear();
        }
    }

    private String getHexMinimizeTitle() {
        if (file == null) return null;
        String name = file.getName();
        String parent = null;
        Intent intent = getIntent();
        if (intent != null) {
            String zf = intent.getStringExtra("zf");
            if (zf == null) zf = intent.getStringExtra("zipFilePath");
            if (zf == null) zf = intent.getStringExtra("apkPath");
            if (zf != null && !zf.isEmpty()) parent = new File(zf).getName();
        }
        if (parent == null) {
            if (rootOriginalPath != null && !rootOriginalPath.isEmpty()) {
                File rParent = new File(rootOriginalPath).getParentFile();
                if (rParent != null && !TextUtils.isEmpty(rParent.getName())) parent = rParent.getName();
            } else if (file.getParentFile() != null && !TextUtils.isEmpty(file.getParentFile().getName())) {
                parent = file.getParentFile().getName();
            }
        }
        return MinimizedEditors.formatTitle(name, parent);
    }

    /** Shared by the toolbar up-arrow and the system back gesture. */
    private void handleBack() {
        onBackPressed();
    }

    @Override
    public boolean onSupportNavigateUp() {
        handleBack();
        return true;
    }

    @Override
    public void onBackPressed() {
        if (inspectorPanel != null && inspectorPanel.getVisibility() == View.VISIBLE) inspectorPanel.setVisibility(View.GONE);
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

    private void enableEditing() {
        if (busy) return;
        if (!writable) { feedback(R.string.hex_read_only); return; }
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.editor_enable_editing)
                .setMessage(R.string.editor_enable_large_editing_warning)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    readOnly = false;
                    setupKeypad();
                    findViewById(R.id.hexKeypad).setVisibility(View.VISIBLE);
                    invalidateOptionsMenu();
                    updateStatus();
                }));
        applyDialogChrome(dialog);
    }

    private void copyFormatted(byte[] data, int format) {
        if (data.length < 64 * 1024) {
            if (copyToClipboard(formatBytesAs(data, format))) {
                feedback(getString(R.string.hex_copied_n, data.length));
            }
            return;
        }
        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.hex_copy)
                .setText(getString(R.string.hex_copy))
                .setProgress(0, Math.max(1, data.length))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            String value = null;
            Throwable error = null;
            try {
                value = formatBytesAs(data, format,
                        done -> pm.setProgress(done, Math.max(1, data.length)),
                        () -> pm.isCancelling() || isDestroyed());
            } catch (Throwable t) {
                error = t;
            }
            final String finalValue = value;
            final Throwable finalError = error;
            pm.onFinished();
            pm.dismiss();
            AppExecutors.runOnUiIfAlive(HexEditorActivity.this, () -> {
                if (pm.isCancelling() || isFinishing() || isDestroyed()) return;
                if (finalError != null) {
                    new ErrorUtil(this).showError(finalError instanceof Exception ex ? ex : new RuntimeException(finalError));
                    return;
                }
                if (copyToClipboard(finalValue)) {
                    feedback(getString(R.string.hex_copied_n, data.length));
                }
            });
        });
        pm.bindFuture(future);
    }

    @Override
    protected void onDestroy() {
        saveState.detach(saveObserver);
        dismissSaveProgress(activeSaveProgress);
        super.onDestroy();
        dragHandler.removeCallbacks(dragAutoScroll);
        if (raf != null) try {
            raf.close();
        } catch (IOException ignored) {
        }
    }

    private int getPrimaryColor() {
        return MaterialColors.getColor(this, android.R.attr.colorPrimary, Color.BLUE);
    }

    private int getOnPrimaryColor() {
        return MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnPrimary, Color.WHITE);
    }

    private int getPrimaryContainerColor() {
        return MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimaryContainer, Color.LTGRAY);
    }

    private class HexRowAdapter extends RecyclerView.Adapter<HexRowAdapter.ViewHolder> {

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

            holder.offsetCell.setText(String.format(Locale.US, "%04X", rowStart));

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
                if (i == selCol) {
                    cell.setBackgroundColor(getPrimaryContainerColor());
                } else if (isByteSelected(rowStart + i)) {
                    cell.setBackgroundColor(getSelectionColor());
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
            // Selection spans first so the cursor span (set below) stays on top
            // where both cover the same character.
            if (selStart >= 0 && selEnd >= rowStart && selStart <= rowStart + 7) {
                int from = (int) Math.max(0, selStart - rowStart);
                int to = (int) Math.min(8, selEnd - rowStart + 1);
                ascii.setSpan(new BackgroundColorSpan(getSelectionColor()), from, to, 0);
                ascii.setSpan(new ForegroundColorSpan(getOnPrimaryColor()), from, to, 0);
            }
            if (selCol >= 0 && selCol < 8) {
                ascii.setSpan(new BackgroundColorSpan(getPrimaryColor()), (int) selCol, (int) selCol + 1, 0);
                ascii.setSpan(new ForegroundColorSpan(getOnPrimaryColor()), (int) selCol, (int) selCol + 1, 0);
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
