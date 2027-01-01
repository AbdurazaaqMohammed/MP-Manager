package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.graphics.Color;
import android.os.Handler;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.BackgroundColorSpan;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.google.android.material.color.MaterialColors;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsViewer;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmInstruction;
import io.github.abdurazaaqmohammed.re.search.FunctionSearchEngine;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Search subsystem for the Function detail Hex and Disassembly tabs:
 * debounced query handling, byte-pattern highlights in the hex grid,
 * row highlighting in the disassembly list, and prev/next navigation.
 * Ported from upstream FunctionDetailActivity search section.
 */
final class FunctionDetailSearchOps {

    /** Cached row view references so search visuals can refresh in place. */
    static final class InsnRowRefs {
        final TextView addr;
        final TextView asm;
        final String addrText;
        final String displayText;

        InsnRowRefs(TextView addr, TextView asm, String addrText, String displayText) {
            this.addr = addr;
            this.asm = asm;
            this.addrText = addrText;
            this.displayText = displayText;
        }
    }

    FunctionSearchBar searchBar;
    private Runnable pendingSearch;
    private MtHexGridView hexGridView;
    private long hexWindowBase = -1L;
    private byte[] hexWindowData;
    private int hexWindowLength;
    private long[] hexMatchStarts = new long[0];
    private int hexMatchLength;
    private int[] disasmMatches = new int[0];
    private final Set<Long> disasmMatchVas = new HashSet<>();
    private int searchCurrent = -1;
    private long hexCurrentStart = -1L;
    private long disasmCurrentVa = -1L;

    /** Builds the inline search bar. The caller inserts it into the root. */
    FunctionSearchBar createBar(FunctionDetailActivity activity) {
        searchBar = new FunctionSearchBar(activity, new FunctionSearchBar.Listener() {
            @Override
            public void onQueryChanged(String query) {
                scheduleSearch(activity);
            }

            @Override
            public void onPrevious() {
                navigateSearch(activity, -1);
            }

            @Override
            public void onNext() {
                navigateSearch(activity, 1);
            }
        });
        searchBar.setVisibility(View.GONE);
        return searchBar;
    }

    /** Records the hex window shown by the Hex tab so searches can scan it. */
    void noteHexWindow(long base, byte[] data, int length, MtHexGridView grid) {
        hexWindowBase = base;
        hexWindowData = data;
        hexWindowLength = length;
        hexGridView = grid;
    }

    /** Clears cached hex render state before a tab re-render. */
    void onRenderStart() {
        hexGridView = null;
        hexWindowBase = -1L;
        hexWindowData = null;
        hexWindowLength = 0;
    }

    /** Removes pending search callbacks. Called from onDestroy. */
    void destroy() {
        if (pendingSearch != null) {
            AppExecutors.mainHandler().removeCallbacks(pendingSearch);
            pendingSearch = null;
        }
    }

    void scheduleSearch(FunctionDetailActivity activity) {
        Handler handler = AppExecutors.mainHandler();
        if (pendingSearch != null) handler.removeCallbacks(pendingSearch);
        pendingSearch = () -> {
            pendingSearch = null;
            performSearch(activity, true);
        };
        handler.postDelayed(pendingSearch, 120L);
    }

    void resetSearchNavigation() {
        searchCurrent = -1;
        hexCurrentStart = -1L;
        disasmCurrentVa = -1L;
    }

    void updateSearchBarVisibility(FunctionDetailActivity activity) {
        if (searchBar == null) return;
        boolean show = (activity.currentTab == FunctionDetailActivity.TAB_HEX
                || activity.currentTab == FunctionDetailActivity.TAB_DISASSEMBLY)
                && activity.currentFunction != null && !activity.analyzing;
        searchBar.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            searchBar.setHint(activity.currentTab == FunctionDetailActivity.TAB_HEX
                    ? R.string.so_editor_search_function_hex_hint
                    : R.string.so_editor_search_function_disasm_hint);
        }
    }

    private void clearSearchResults(FunctionDetailActivity activity) {
        hexMatchStarts = new long[0];
        hexMatchLength = 0;
        disasmMatches = new int[0];
        disasmMatchVas.clear();
        searchCurrent = -1;
        hexCurrentStart = -1L;
        disasmCurrentVa = -1L;
        if (hexGridView != null) hexGridView.setSearchHighlights(null, 0, -1L);
        refreshDisasmSearchVisuals(activity);
        if (searchBar != null) {
            searchBar.setStatus("");
            searchBar.setNavigationEnabled(false);
        }
    }

    private void updateSearchStatus(FunctionDetailActivity activity, int count) {
        if (searchBar == null) return;
        if (activity.currentTab == FunctionDetailActivity.TAB_DISASSEMBLY
                && (activity.instructionsLoading || activity.analyzing)) {
            searchBar.setStatus("");
            searchBar.setNavigationEnabled(false);
            return;
        }
        if (count <= 0) {
            searchBar.setStatus(activity.getString(R.string.hex_search_no_matches));
            searchBar.setNavigationEnabled(false);
            return;
        }
        String status = searchCurrent >= 0 && searchCurrent < count
                ? activity.getString(R.string.hex_search_match_position, searchCurrent + 1, count)
                : activity.getString(R.string.hex_search_matches, count);
        searchBar.setStatus(status);
        searchBar.setNavigationEnabled(true);
    }

    void performSearch(FunctionDetailActivity activity, boolean resetCurrent) {
        if (searchBar == null) return;
        String query = searchBar.getQuery().trim();
        if (resetCurrent) resetSearchNavigation();
        if (query.isEmpty()) {
            clearSearchResults(activity);
            return;
        }
        if (activity.currentTab == FunctionDetailActivity.TAB_HEX) {
            performHexSearch(activity, query);
        } else if (activity.currentTab == FunctionDetailActivity.TAB_DISASSEMBLY) {
            performDisasmSearch(activity, query);
        } else {
            clearSearchResults(activity);
        }
    }

    private void performHexSearch(FunctionDetailActivity activity, String query) {
        FunctionSearchEngine.HexQuery hq = FunctionSearchEngine.resolveHexQuery(query);
        hexMatchStarts = new long[0];
        hexMatchLength = 0;
        if (hq.kind == FunctionSearchEngine.HexQuery.Kind.INVALID_HEX) {
            searchCurrent = -1;
            hexCurrentStart = -1L;
            if (hexGridView != null) hexGridView.setSearchHighlights(null, 0, -1L);
            searchBar.setStatus(activity.getString(R.string.so_editor_search_invalid_hex));
            searchBar.setNavigationEnabled(false);
            return;
        }
        if (hexWindowData != null && hexWindowLength > 0 && hq.pattern != null) {
            int[] rel = FunctionSearchEngine.findByteMatches(
                    hexWindowData, hexWindowLength, hq.pattern);
            long[] abs = new long[rel.length];
            for (int i = 0; i < rel.length; i++) abs[i] = hexWindowBase + rel[i];
            hexMatchStarts = abs;
            hexMatchLength = hq.pattern.length;
            searchCurrent = -1;
            if (hexCurrentStart >= 0) {
                for (int i = 0; i < abs.length; i++) {
                    if (abs[i] == hexCurrentStart) {
                        searchCurrent = i;
                        break;
                    }
                }
                if (searchCurrent < 0) hexCurrentStart = -1L;
            }
        } else {
            searchCurrent = -1;
            hexCurrentStart = -1L;
        }
        if (hexGridView != null) {
            hexGridView.setSearchHighlights(hexMatchStarts, hexMatchLength, hexCurrentStart);
        }
        updateSearchStatus(activity, hexMatchStarts.length);
    }

    private void performDisasmSearch(FunctionDetailActivity activity, String query) {
        disasmMatchVas.clear();
        disasmMatches = new int[0];
        if (activity.instructionsLoading || activity.analyzing || activity.instructions.isEmpty()) {
            searchCurrent = -1;
            disasmCurrentVa = -1L;
            refreshDisasmSearchVisuals(activity);
            updateSearchStatus(activity, 0);
            return;
        }
        String[] display = new String[activity.instructions.size()];
        for (int i = 0; i < activity.instructions.size(); i++) {
            display[i] = buildInsnDisplay(activity, activity.instructions.get(i)).displayText;
        }
        disasmMatches = FunctionSearchEngine.findInstructionMatches(
                activity.instructions, Arrays.asList(display), query);
        for (int idx : disasmMatches) {
            disasmMatchVas.add(activity.instructions.get(idx).address);
        }
        searchCurrent = -1;
        if (disasmCurrentVa >= 0) {
            for (int i = 0; i < disasmMatches.length; i++) {
                if (activity.instructions.get(disasmMatches[i]).address == disasmCurrentVa) {
                    searchCurrent = i;
                    break;
                }
            }
            if (searchCurrent < 0) disasmCurrentVa = -1L;
        }
        refreshDisasmSearchVisuals(activity);
        updateSearchStatus(activity, disasmMatches.length);
    }

    private void navigateSearch(FunctionDetailActivity activity, int delta) {
        if (searchBar == null) return;
        if (pendingSearch != null) {
            AppExecutors.mainHandler().removeCallbacks(pendingSearch);
            pendingSearch = null;
            performSearch(activity, true);
        }
        if (activity.currentTab == FunctionDetailActivity.TAB_HEX) {
            int count = hexMatchStarts.length;
            if (count == 0) return;
            int next = searchCurrent < 0
                    ? (delta > 0 ? 0 : count - 1)
                    : ((searchCurrent + delta) % count + count) % count;
            searchCurrent = next;
            hexCurrentStart = hexMatchStarts[next];
            if (hexGridView != null) {
                hexGridView.setSearchHighlights(hexMatchStarts, hexMatchLength,
                        hexCurrentStart);
                smoothScrollToHexOffset(activity, hexCurrentStart);
            }
            updateSearchStatus(activity, count);
        } else if (activity.currentTab == FunctionDetailActivity.TAB_DISASSEMBLY) {
            int count = disasmMatches.length;
            if (count == 0) return;
            int next = searchCurrent < 0
                    ? (delta > 0 ? 0 : count - 1)
                    : ((searchCurrent + delta) % count + count) % count;
            ArmInstruction inst = activity.instructions.get(disasmMatches[next]);
            searchCurrent = next;
            disasmCurrentVa = inst.address;
            if (next >= activity.visibleInstructionCount) {
                activity.visibleInstructionCount =
                        Math.min(activity.instructions.size(), next + 1);
                activity.pendingScrollVa = inst.address;
                activity.renderCurrentTab();
                return;
            }
            refreshDisasmSearchVisuals(activity);
            updateSearchStatus(activity, count);
            smoothScrollToView(activity, activity.renderedInstructionRows.get(inst.address),
                    activity.dp(12));
        }
    }

    FunctionInsnDisplay.Result buildInsnDisplay(FunctionDetailActivity activity, ArmInstruction inst) {
        return FunctionInsnDisplay.build(inst, port(), activity.isArm64, activity.functionIsDart,
                activity.currentFunction != null ? activity.currentFunction.vaddr : -1L,
                activity.functionByVa, activity.dartPoolNotes, activity.dartFuncNames);
    }

    private static io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeInspectPort port() {
        return UiPortsViewer.viewerReNativeInspectPort();
    }

    SpannableStringBuilder styleInsnText(FunctionDetailActivity activity, String text) {
        SpannableStringBuilder sb = activity.highlightAsmSyntax(text);
        String query = searchBar == null ? "" : searchBar.getQuery().trim();
        if (!query.isEmpty()) {
            int color = FunctionDetailActivity.withAlpha(resolveColor(activity,
                    com.google.android.material.R.attr.colorTertiary), 0x99);
            int[] hits = FunctionSearchEngine.findOccurrencesIgnoreCase(text, query);
            for (int hit : hits) {
                sb.setSpan(new BackgroundColorSpan(color), hit, hit + query.length(),
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return sb;
    }

    CharSequence styleAddrText(FunctionDetailActivity activity, String addrText) {
        String query = searchBar == null ? "" : searchBar.getQuery().trim();
        if (FunctionSearchEngine.findAddressOccurrences(addrText, query).length == 0) {
            return addrText;
        }
        SpannableStringBuilder sb = new SpannableStringBuilder(addrText);
        int color = FunctionDetailActivity.withAlpha(resolveColor(activity,
                com.google.android.material.R.attr.colorPrimary), 0x99);
        sb.setSpan(new BackgroundColorSpan(color), 0, addrText.length(),
                Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    private void refreshDisasmSearchVisuals(FunctionDetailActivity activity) {
        for (Map.Entry<Long, View> entry : activity.renderedInstructionRows.entrySet()) {
            View row = entry.getValue();
            Object tag = row.getTag();
            if (!(tag instanceof InsnRowRefs)) continue;
            InsnRowRefs refs = (InsnRowRefs) tag;
            refs.addr.setText(styleAddrText(activity, refs.addrText));
            refs.asm.setText(styleInsnText(activity, refs.displayText));
            applyInsnRowBackground(activity, row, entry.getKey());
        }
    }

    void applyInsnRowBackground(FunctionDetailActivity activity, View row, long va) {
        if (activity.selectedInstructionVa > 0 && va == activity.selectedInstructionVa) {
            row.setBackgroundColor(resolveColor(activity,
                    com.google.android.material.R.attr.colorSecondaryContainer));
        } else if (disasmCurrentVa >= 0 && va == disasmCurrentVa) {
            row.setBackgroundColor(FunctionDetailActivity.withAlpha(resolveColor(activity,
                    com.google.android.material.R.attr.colorTertiary), 0x66));
        } else if (disasmMatchVas.contains(va)) {
            row.setBackgroundColor(FunctionDetailActivity.withAlpha(resolveColor(activity,
                    com.google.android.material.R.attr.colorTertiary), 0x24));
        } else {
            row.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        }
    }

    private static int resolveColor(FunctionDetailActivity activity, int attr) {
        return MaterialColors.getColor(activity, attr, Color.TRANSPARENT);
    }

    void smoothScrollToView(FunctionDetailActivity activity, View target, int topPadding) {
        if (target == null) return;
        activity.contentScroll.post(() -> {
            int[] rowLoc = new int[2];
            int[] scrollLoc = new int[2];
            target.getLocationOnScreen(rowLoc);
            activity.contentScroll.getLocationOnScreen(scrollLoc);
            int delta = rowLoc[1] - scrollLoc[1];
            activity.contentScroll.smoothScrollTo(0,
                    Math.max(0, activity.contentScroll.getScrollY() + delta - topPadding));
        });
    }

    private void smoothScrollToHexOffset(FunctionDetailActivity activity, long fileOffset) {
        if (hexGridView == null) return;
        activity.contentScroll.post(() -> {
            int[] gridLoc = new int[2];
            int[] scrollLoc = new int[2];
            hexGridView.getLocationOnScreen(gridLoc);
            activity.contentScroll.getLocationOnScreen(scrollLoc);
            int gridTop = activity.contentScroll.getScrollY() + (gridLoc[1] - scrollLoc[1]);
            int target = gridTop + hexGridView.getRowTopForOffset(fileOffset) - activity.dp(48);
            activity.contentScroll.smoothScrollTo(0, Math.max(0, target));
        });
    }

}
