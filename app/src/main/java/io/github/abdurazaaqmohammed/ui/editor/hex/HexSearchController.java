package io.github.abdurazaaqmohammed.ui.editor.hex;

import android.content.Context;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;


import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.hash.BytePatternSearch;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Owns the bottom search panel. It performs debounced live highlighting on a
 * background worker and navigates among the collected match offsets.
 */
final class HexSearchController {

    private static final int MAX_LIVE_MATCHES = 10000;
    private static final long LIVE_DELAY_MS = 180L;

    private static final List<String> DATA_TYPES = Arrays.asList(
            "Hex Text", "ASCII String", "Unicode String", "UTF-8 String", "GBK String",
            "Signed Byte", "Unsigned Byte", "Signed Short", "Unsigned Short",
            "Signed Int", "Unsigned Int", "Signed Long", "Unsigned Long", "Float", "Double");

    private static final int TYPE_HEX_TEXT = 0, TYPE_ASCII = 1, TYPE_UNICODE = 2, TYPE_UTF8 = 3, TYPE_GBK = 4,
            TYPE_SBYTE = 5, TYPE_UBYTE = 6, TYPE_SSHORT = 7, TYPE_USHORT = 8,
            TYPE_SINT = 9, TYPE_UINT = 10, TYPE_SLONG = 11, TYPE_ULONG = 12, TYPE_FLOAT = 13, TYPE_DOUBLE = 14;

    private interface TypeSelectedListener {
        void onTypeSelected(int index);
    }

    private final HexEditorActivity activity;
    private final View panel;
    private final Handler mainHandler = AppExecutors.mainHandler();
    private final EditText searchValue;
    private final EditText replaceValue;
    private final AutoCompleteTextView searchType;
    private final AutoCompleteTextView replaceType;
    private final CheckBox searchBigEndian;
    private final CheckBox replaceBigEndian;
    private final TextView matchCount;

    private int searchTypeIndex;
    private int replaceTypeIndex;
    private volatile long generation;
    private volatile boolean destroyed;
    private boolean scanning;
    private boolean pendingForward;
    private boolean hasPendingNavigation;
    private Future<?> liveFuture;
    private Runnable pendingLive;
    private byte[] activePattern;
    private byte[] searchPattern;
    private volatile long[] matchStarts = new long[0];
    private volatile int patternLength;
    private int currentIndex = -1;
    private boolean truncated;

    HexSearchController(HexEditorActivity activity, View panel) {
        this.activity = activity;
        this.panel = panel;
        searchValue = panel.findViewById(R.id.searchValue);
        searchType = panel.findViewById(R.id.searchType);
        searchBigEndian = panel.findViewById(R.id.searchBigEndian);
        replaceValue = panel.findViewById(R.id.replaceValue);
        replaceType = panel.findViewById(R.id.replaceType);
        replaceBigEndian = panel.findViewById(R.id.replaceBigEndian);
        matchCount = panel.findViewById(R.id.searchMatchCount);
        setupDropdown(searchType, false, idx -> {
            searchTypeIndex = idx;
            searchBigEndian.setEnabled(endianApplies(idx));
            hasPendingNavigation = false;
            scheduleLiveScan(0L);
        });
        searchBigEndian.setEnabled(endianApplies(searchTypeIndex));
        setupDropdown(replaceType, true, idx -> {
            replaceTypeIndex = idx;
            replaceBigEndian.setEnabled(endianApplies(idx));
        });
        replaceBigEndian.setEnabled(endianApplies(replaceTypeIndex));
        View closeBtn = panel.findViewById(R.id.btnCloseSearch);
        if (closeBtn != null) closeBtn.setOnClickListener(v -> closePanel());
        panel.findViewById(R.id.btnSearchNext).setOnClickListener(v -> navigate(true));
        panel.findViewById(R.id.btnSearchPrev).setOnClickListener(v -> navigate(false));
        panel.findViewById(R.id.btnDoReplace).setOnClickListener(v -> replaceCurrentMatch());
        searchValue.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                hasPendingNavigation = false;
                scheduleLiveScan(LIVE_DELAY_MS);
            }
        });
        searchValue.setOnEditorActionListener((v, actionId, event) -> {
            boolean enterDown = event != null
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE
                    || enterDown) {
                navigate(true);
                return true;
            }
            return false;
        });
        searchBigEndian.setOnCheckedChangeListener((buttonView, isChecked) -> {
            hasPendingNavigation = false;
            scheduleLiveScan(0L);
        });
        View headerRow = panel.findViewById(R.id.replaceHeaderRow);
        View replaceArea = panel.findViewById(R.id.replaceArea);
        TextView arrow = panel.findViewById(R.id.replaceExpandArrow);
        headerRow.setOnClickListener(v -> {
            boolean expanding = replaceArea.getVisibility() != View.VISIBLE;
            replaceArea.setVisibility(expanding ? View.VISIBLE : View.GONE);
            arrow.setText(expanding ? "▾" : "▸");
        });
    }

    void togglePanel() {
        if (panel.getVisibility() == View.VISIBLE) closePanel();
        else showPanel();
    }

    boolean isPanelVisible() {
        return panel.getVisibility() == View.VISIBLE;
    }

    void showPanel() {
        panel.setVisibility(View.VISIBLE);
        searchValue.requestFocus();
        searchValue.setSelection(searchValue.getText().length());
        searchValue.post(() -> {
            InputMethodManager imm = (InputMethodManager) activity.getSystemService(
                    Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(searchValue, InputMethodManager.SHOW_IMPLICIT);
        });
        if (searchPattern != null && activePattern == null) scheduleLiveScan(0L);
    }

    void closePanel() {
        panel.setVisibility(View.GONE);
        cancelLiveScan();
        activePattern = null;
        searchPattern = null;
        hasPendingNavigation = false;
        setMatches(new long[0], 0, false, false);
        matchCount.setText("");
        activity.notifySearchHighlightsChanged();
        if (!searchValue.getText().toString().isEmpty()) searchValue.setText("");
        View focus = activity.getCurrentFocus();
        if (focus != null) focus.clearFocus();
        InputMethodManager imm = (InputMethodManager) activity.getSystemService(
                Context.INPUT_METHOD_SERVICE);
        if (imm != null && focus != null) {
            imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        }
    }

    void destroy() {
        destroyed = true;
        cancelLiveScan();
    }

    void onDocumentChanged() {
        if (destroyed || panel.getVisibility() != View.VISIBLE) return;
        hasPendingNavigation = false;
        byte[] pattern = parseCurrentPattern(false);
        if (pattern == null) {
            cancelLiveScan();
            searchPattern = null;
            activePattern = null;
            setMatches(new long[0], 0, false, true);
            matchCount.setText("");
            activity.notifySearchHighlightsChanged();
            return;
        }
        // Remove stale highlights at once, then rescan the edited document.
        setMatches(new long[0], pattern.length, false, true);
        activePattern = null;
        activity.notifySearchHighlightsChanged();
        scheduleLiveScan(0L);
    }

    boolean isHighlighted(long offset) {
        long[] starts = matchStarts;
        int length = patternLength;
        if (starts.length == 0 || length <= 0) return false;
        int lo = 0, hi = starts.length - 1, floor = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (starts[mid] <= offset) {
                floor = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return floor >= 0 && offset < starts[floor] + length;
    }

    boolean isCurrentMatch(long offset) {
        long[] starts = matchStarts;
        if (currentIndex < 0 || currentIndex >= starts.length || patternLength <= 0) return false;
        long start = starts[currentIndex];
        return offset >= start && offset < start + patternLength;
    }

    private void cancelLiveScan() {
        generation++;
        if (pendingLive != null) {
            mainHandler.removeCallbacks(pendingLive);
            pendingLive = null;
        }
        if (liveFuture != null) {
            liveFuture.cancel(true);
            liveFuture = null;
        }
        scanning = false;
    }

    private byte[] parseCurrentPattern(boolean reportError) {
        try {
            return buildPattern(searchTypeIndex, searchValue.getText().toString(),
                    searchBigEndian.isChecked());
        } catch (Exception e) {
            if (reportError) {
                activity.feedback(activity.getString(R.string.hex_invalid_search,
                        DATA_TYPES.get(searchTypeIndex)));
            }
            return null;
        }
    }

    private void scheduleLiveScan(long delayMs) {
        if (destroyed) return;
        cancelLiveScan();
        if (panel.getVisibility() != View.VISIBLE) return;
        final byte[] pattern = parseCurrentPattern(false);
        if (pattern == null) {
            searchPattern = null;
            activePattern = null;
            setMatches(new long[0], 0, false, true);
            matchCount.setText("");
            activity.notifySearchHighlightsChanged();
            return;
        }
        searchPattern = pattern;
        if (!Arrays.equals(pattern, activePattern)) {
            activePattern = null;
            setMatches(new long[0], pattern.length, false, true);
            activity.notifySearchHighlightsChanged();
        }
        scanning = true;
        if (matchCount != null) matchCount.setText(R.string.hex_search_scanning);
        final long myGeneration = generation;
        pendingLive = () -> {
            pendingLive = null;
            if (destroyed || myGeneration != generation) return;
            final long docSize = activity.searchDocumentSize();
            liveFuture = AppExecutors.io().submit(() -> {
                BytePatternSearch.MatchResult result = BytePatternSearch.findAll(
                        activity::readRange, docSize, pattern, 0L, MAX_LIVE_MATCHES,
                        () -> myGeneration != generation || destroyed
                                || activity.isFinishing() || activity.isDestroyed());
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (destroyed || myGeneration != generation) return;
                    liveFuture = null;
                    if (result.aborted) {
                        scanning = false;
                        return;
                    }
                    scanning = false;
                    activePattern = pattern;
                    setMatches(result.starts, pattern.length, result.truncated, true);
                    updateCountLabel();
                    activity.notifySearchHighlightsChanged();
                    if (hasPendingNavigation) {
                        hasPendingNavigation = false;
                        boolean forward = pendingForward;
                        if (result.starts.length == 0) activity.feedback(activity.getString(R.string.hex_not_found));
                        else navigateFromMatches(forward);
                    }
                });
            });
        };
        mainHandler.postDelayed(pendingLive, Math.max(0L, delayMs));
    }

    private void setMatches(long[] starts, int length, boolean capped, boolean resetIndex) {
        matchStarts = starts;
        patternLength = length;
        truncated = capped;
        if (resetIndex) currentIndex = -1;
        if (currentIndex >= starts.length) currentIndex = -1;
    }

    private void updateCountLabel() {
        if (matchCount == null) return;
        long[] starts = matchStarts;
        if (starts.length == 0) {
            matchCount.setText(R.string.hex_search_no_matches);
        } else if (truncated) {
            matchCount.setText(activity.getString(R.string.hex_search_matches_capped, starts.length));
        } else if (currentIndex >= 0) {
            matchCount.setText(activity.getString(R.string.hex_search_match_position,
                    currentIndex + 1, starts.length));
        } else {
            matchCount.setText(activity.getString(R.string.hex_search_matches, starts.length));
        }
    }

    private void navigate(boolean forward) {
        if (activity.searchBusy()) return;
        byte[] pattern = parseCurrentPattern(true);
        if (pattern == null) return;
        searchPattern = pattern;
        if (scanning || !Arrays.equals(pattern, activePattern)) {
            pendingForward = forward;
            hasPendingNavigation = true;
            if (!scanning) scheduleLiveScan(0L);
            return;
        }
        if (matchStarts.length == 0) {
            activity.feedback(activity.getString(R.string.hex_not_found));
            return;
        }
        navigateFromMatches(forward);
    }

    private void navigateFromMatches(boolean forward) {
        long[] starts = matchStarts;
        if (starts.length == 0) return;
        int next;
        if (currentIndex < 0) {
            long cursor = activity.searchCursor();
            if (forward) {
                int idx = lowerBound(starts, cursor);
                next = idx >= starts.length ? 0 : idx;
            } else {
                int idx = lowerBound(starts, cursor + 1) - 1;
                next = idx < 0 ? starts.length - 1 : idx;
            }
        } else {
            next = forward ? (currentIndex + 1) % starts.length
                    : (currentIndex - 1 + starts.length) % starts.length;
        }
        currentIndex = next;
        updateCountLabel();
        activity.searchJumpTo(starts[next]);
    }

    private static int lowerBound(long[] values, long key) {
        int lo = 0, hi = values.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (values[mid] < key) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }

    private void replaceCurrentMatch() {
        if (activity.searchReadOnly() || activity.searchBusy()) {
            activity.feedback(activity.getString(R.string.hex_read_only));
            return;
        }
        byte[] pattern = parseCurrentPattern(true);
        if (pattern == null) return;
        byte[] replacement;
        try {
            replacement = buildPattern(replaceTypeIndex, replaceValue.getText().toString(),
                    replaceBigEndian.isChecked());
        } catch (Exception e) {
            activity.feedback(activity.getString(R.string.hex_invalid_replace,
                    DATA_TYPES.get(replaceTypeIndex)));
            return;
        }
        long[] starts = matchStarts;
        long target = currentIndex >= 0 && currentIndex < starts.length
                ? starts[currentIndex] : activity.searchCursor();
        if (currentIndex < 0 && !Arrays.equals(pattern, activePattern)) target = -1L;
        if (target < 0 || target + pattern.length > activity.searchDocumentSize()) {
            activity.feedback(activity.getString(R.string.hex_not_found));
            return;
        }
        if (!Arrays.equals(activity.readRange(target, target + pattern.length), pattern)) {
            activity.feedback(activity.getString(R.string.hex_not_found));
            return;
        }
        activity.replaceBytesAt(target, pattern.length, replacement);
        pendingForward = true;
        hasPendingNavigation = true;
        scheduleLiveScan(0L);
    }

    private void setupDropdown(AutoCompleteTextView dropdown, boolean isReplace,
                               TypeSelectedListener listener) {
        int initialIdx = isReplace ? replaceTypeIndex : searchTypeIndex;
        dropdown.setText(DATA_TYPES.get(initialIdx), false);
        dropdown.setInputType(android.text.InputType.TYPE_NULL);
        dropdown.setFocusable(false);
        dropdown.setFocusableInTouchMode(false);
        dropdown.setLongClickable(false);
        dropdown.setClickable(true);
        dropdown.setOnClickListener(v -> {
            int currentIdx = isReplace ? replaceTypeIndex : searchTypeIndex;
            AlertDialog shownDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                    .setTitle(isReplace ? R.string.replace_data_type : R.string.data_type)
                    .setSingleChoiceItems(DATA_TYPES.toArray(new CharSequence[0]), currentIdx,
                            (dialog, which) -> {
                                dropdown.setText(DATA_TYPES.get(which), false);
                                listener.onTypeSelected(which);
                                dialog.dismiss();
                            })
                    .setNegativeButton(android.R.string.cancel, null));
            HexEditorActivity.applyDialogChrome(shownDialog);
        });
    }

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

    private static byte[] buildPattern(int type, String text, boolean bigEndian) throws Exception {
        if (text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException("Empty search value");
        }
        switch (type) {
            case TYPE_HEX_TEXT: {
                String hex = text.replaceAll("[^0-9a-fA-F]", "");
                if (hex.isEmpty() || hex.length() % 2 != 0) {
                    throw new IllegalArgumentException("Invalid hex");
                }
                byte[] out = new byte[hex.length() / 2];
                for (int i = 0; i < out.length; i++) {
                    out[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
                }
                return out;
            }
            case TYPE_ASCII: return text.getBytes(StandardCharsets.ISO_8859_1);
            case TYPE_UNICODE:
                return text.getBytes(bigEndian ? StandardCharsets.UTF_16BE : StandardCharsets.UTF_16LE);
            case TYPE_UTF8: return text.getBytes(StandardCharsets.UTF_8);
            case TYPE_GBK:
                try {
                    return text.getBytes("GBK");
                } catch (Exception e) {
                    return text.getBytes(StandardCharsets.UTF_8);
                }
            default: {
                long value = parseNumberForType(type, text);
                int len = typeSize(type);
                byte[] out = new byte[len];
                for (int i = 0; i < len; i++) {
                    out[i] = (byte) ((value >> (8 * (bigEndian ? len - 1 - i : i))) & 0xFF);
                }
                return out;
            }
        }
    }

    private static long parseNumberForType(int type, String text) throws NumberFormatException {
        String t = text.trim();
        switch (type) {
            case TYPE_SBYTE: return Byte.parseByte(t);
            case TYPE_UBYTE: {
                long v = Long.parseLong(t);
                if (v < 0 || v > 255) throw new NumberFormatException();
                return v;
            }
            case TYPE_SSHORT: return Short.parseShort(t);
            case TYPE_USHORT: {
                long v = Long.parseLong(t);
                if (v < 0 || v > 65535) throw new NumberFormatException();
                return v;
            }
            case TYPE_SINT: return Integer.parseInt(t);
            case TYPE_UINT: {
                BigInteger bi = new BigInteger(t);
                if (bi.signum() < 0 || bi.compareTo(BigInteger.valueOf(4294967295L)) > 0) {
                    throw new NumberFormatException();
                }
                return bi.longValue();
            }
            case TYPE_SLONG: return Long.parseLong(t);
            case TYPE_ULONG: {
                BigInteger bi = new BigInteger(t);
                BigInteger max = new BigInteger("18446744073709551615");
                if (bi.signum() < 0 || bi.compareTo(max) > 0) throw new NumberFormatException();
                return bi.longValue();
            }
            case TYPE_FLOAT: return Float.floatToIntBits(Float.parseFloat(t));
            case TYPE_DOUBLE: return Double.doubleToLongBits(Double.parseDouble(t));
            default: throw new IllegalArgumentException("Not a numeric type");
        }
    }
}
