package io.github.abdurazaaqmohammed.ui.viewer.compare;

import android.content.Context;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.compare.CompareTextViewMath;
import io.github.abdurazaaqmohammed.domain.compare.core.LineFilterMode;
import io.github.abdurazaaqmohammed.domain.compare.core.LineIgnoreMode;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.ui.viewer.compare.CompareTextActivity.ViewMode;

/** Menu, jump, and search helpers extracted from {@link CompareTextActivity}. */
public final class CompareTextActivityMergeHelperMenus {

    private CompareTextActivityMergeHelperMenus() {
    }

    public static void prepareOptionsMenu(CompareTextActivity host, Menu menu) {
        MenuItem auto = menu.findItem(R.id.action_view_auto);
        MenuItem side = menu.findItem(R.id.action_view_side);
        MenuItem unified = menu.findItem(R.id.action_view_unified);
        if (auto != null) auto.setChecked(host.viewMode == ViewMode.AUTO);
        if (side != null) side.setChecked(host.viewMode == ViewMode.SIDE_BY_SIDE);
        if (unified != null) unified.setChecked(host.viewMode == ViewMode.UNIFIED);

        MenuItem ignoreNone = menu.findItem(R.id.action_ignore_none);
        MenuItem ignoreTrim = menu.findItem(R.id.action_ignore_trim);
        MenuItem ignoreWs = menu.findItem(R.id.action_ignore_whitespace);
        MenuItem ignoreWsEmpty = menu.findItem(R.id.action_ignore_whitespace_empty);
        if (ignoreNone != null) ignoreNone.setChecked(host.ignoreMode == LineIgnoreMode.NONE);
        if (ignoreTrim != null) ignoreTrim.setChecked(host.ignoreMode == LineIgnoreMode.TRIM);
        if (ignoreWs != null) ignoreWs.setChecked(host.ignoreMode == LineIgnoreMode.WHITESPACE);
        if (ignoreWsEmpty != null) ignoreWsEmpty.setChecked(host.ignoreMode == LineIgnoreMode.WHITESPACE_EMPTY);

        MenuItem filterAll = menu.findItem(R.id.action_filter_all);
        MenuItem filterDiff = menu.findItem(R.id.action_filter_differences);
        MenuItem filterSame = menu.findItem(R.id.action_filter_same);
        if (filterAll != null) filterAll.setChecked(host.filterMode == LineFilterMode.ALL);
        if (filterDiff != null) filterDiff.setChecked(host.filterMode == LineFilterMode.DIFFERENT);
        if (filterSame != null) filterSame.setChecked(host.filterMode == LineFilterMode.SAME);

        MenuItem match = menu.findItem(R.id.action_match_case);
        if (match != null) match.setChecked(host.matchCase);
        MenuItem wrap = menu.findItem(R.id.action_word_wrap);
        if (wrap != null) wrap.setChecked(host.wordWrap);

        MenuItem prevDiff = menu.findItem(R.id.action_prev_diff);
        MenuItem nextDiff = menu.findItem(R.id.action_next_diff);
        if (prevDiff != null) prevDiff.setEnabled(!host.diffPositions.isEmpty());
        if (nextDiff != null) nextDiff.setEnabled(!host.diffPositions.isEmpty());
    }

    /** Handles compare text menu items and returns false for items it does not own. */
    public static boolean onOptionsItemSelected(CompareTextActivity host, @NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            host.finish();
            return true;
        }
        if (id == R.id.action_compare_text_exit) {
            host.finish();
            return true;
        }
        if (id == R.id.action_view_auto) {
            item.setChecked(true);
            host.setViewMode(ViewMode.AUTO);
            return true;
        }
        if (id == R.id.action_view_side) {
            item.setChecked(true);
            host.setViewMode(ViewMode.SIDE_BY_SIDE);
            return true;
        }
        if (id == R.id.action_view_unified) {
            item.setChecked(true);
            host.setViewMode(ViewMode.UNIFIED);
            return true;
        }
        if (id == R.id.action_ignore_none) {
            item.setChecked(true);
            host.setIgnoreMode(LineIgnoreMode.NONE);
            return true;
        }
        if (id == R.id.action_ignore_trim) {
            item.setChecked(true);
            host.setIgnoreMode(LineIgnoreMode.TRIM);
            return true;
        }
        if (id == R.id.action_ignore_whitespace) {
            item.setChecked(true);
            host.setIgnoreMode(LineIgnoreMode.WHITESPACE);
            return true;
        }
        if (id == R.id.action_ignore_whitespace_empty) {
            item.setChecked(true);
            host.setIgnoreMode(LineIgnoreMode.WHITESPACE_EMPTY);
            return true;
        }
        if (id == R.id.action_match_case) {
            host.matchCase = !host.matchCase;
            item.setChecked(host.matchCase);
            host.rebuildDiff();
            return true;
        }
        if (id == R.id.action_word_wrap) {
            host.wordWrap = !host.wordWrap;
            item.setChecked(host.wordWrap);
            ServiceLocator.get().uiStore().open(CompareTextActivity.PREF_FILE).edit()
                    .putBoolean(CompareTextActivity.PREF_WORD_WRAP, host.wordWrap).apply();
            if (host.selectionOverlay != null) host.selectionOverlay.clearSelection();
            host.diffCanvasView.setWordWrap(host.wordWrap);
            if (host.diffScroll != null) host.diffScroll.setWordWrap(host.wordWrap);
            host.diffAdapter.notifyDataSetChanged();
            return true;
        }
        if (id == R.id.action_filter_all) {
            item.setChecked(true);
            host.setFilterMode(LineFilterMode.ALL);
            return true;
        }
        if (id == R.id.action_filter_differences) {
            item.setChecked(true);
            host.setFilterMode(LineFilterMode.DIFFERENT);
            return true;
        }
        if (id == R.id.action_filter_same) {
            item.setChecked(true);
            host.setFilterMode(LineFilterMode.SAME);
            return true;
        }
        if (id == R.id.action_export_diff) {
            host.exportDiff();
            return true;
        }
        if (id == R.id.action_diff_search) {
            openSearchBar(host);
            return true;
        }
        if (id == R.id.action_diff_jump) {
            showJumpDialog(host);
            return true;
        }
        if (id == R.id.action_prev_diff) {
            host.gotoPreviousDifference();
            return true;
        }
        if (id == R.id.action_next_diff) {
            host.gotoNextDifference();
            return true;
        }
        return false;
    }

    public static void showJumpDialog(CompareTextActivity host) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dialogContext = builder.getContext();
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                host.getString(R.string.enter_line_to_jump_to),
                "1…" + host.visibleLines.size(), false);
        final TextInputEditText input = (TextInputEditText) field.getEditText();
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        AppFont.applyTo(input);
        int pad = (int) (20 * host.getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        builder.setTitle(R.string.jump_to_line)
                .setView(container)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null);
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            CharSequence text = input.getText();
            if (TextUtils.isEmpty(text)) {
                field.setError(host.getString(R.string.enter_line_to_jump_to));
                return;
            }
            try {
                int index = CompareTextViewMath.defaultInstance.parseJumpLineIndex(
                        text, host.visibleLines.size());
                host.scrollToDiffLine(index);
                dialog.dismiss();
            } catch (NumberFormatException e) {
                field.setError(host.getString(R.string.value_is_out_of_range));
            }
        });
    }

    public static void setupSearchBar(CompareTextActivity host) {
        host.findViewById(R.id.text_search_next).setOnClickListener(v -> stepSearch(host, 1));
        host.findViewById(R.id.text_search_prev).setOnClickListener(v -> stepSearch(host, -1));
        host.findViewById(R.id.text_search_close).setOnClickListener(v -> closeSearchBar(host));
        host.findViewById(R.id.text_search_history).setOnClickListener(v -> showSearchHistory(host, v));
        host.searchInput.setOnEditorActionListener((v, actionId, event) -> {
            stepSearch(host, 1);
            return true;
        });
    }

    /** Shows the search bar, pre-filled with the last searched string. */
    public static void openSearchBar(CompareTextActivity host) {
        host.searchBar.setVisibility(View.VISIBLE);
        List<SearchHistoryStore.Item> history =
                ServiceLocator.get().searchHistoryStore().load(SearchHistoryStore.KEY_COMPARE_TEXT);
        String last = history.isEmpty() ? "" : history.get(0).query;
        host.searchInput.setText(last);
        host.searchInput.setSelection(last.length());
        host.searchInput.requestFocus();
        InputMethodManager imm = (InputMethodManager) host.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(host.searchInput, InputMethodManager.SHOW_IMPLICIT);
    }

    public static void closeSearchBar(CompareTextActivity host) {
        host.searchBar.setVisibility(View.GONE);
        host.lastSearchIndex = -1;
        host.activeSearchQuery = "";
        host.diffCanvasView.setSearchQuery("", host.matchCase);
        InputMethodManager imm = (InputMethodManager) host.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(host.searchInput.getWindowToken(), 0);
    }

    public static void showSearchHistory(CompareTextActivity host, View anchor) {
        List<SearchHistoryStore.Item> history =
                ServiceLocator.get().searchHistoryStore().load(SearchHistoryStore.KEY_COMPARE_TEXT);
        if (history.isEmpty()) {
            host.feedback(R.string.history);
            return;
        }
        SearchHistoryDropdown.show(host, anchor, history, new SearchHistoryDropdown.Listener() {
            @Override
            public void onSelect(String query) {
                host.searchInput.setText(query);
                host.searchInput.setSelection(query.length());
                stepSearch(host, 1);
            }

            @Override
            public void onChanged(List<SearchHistoryStore.Item> items) {
                ServiceLocator.get().searchHistoryStore().save(
                        SearchHistoryStore.KEY_COMPARE_TEXT, items);
            }
        });
    }

    /** Moves to the next ({@code direction} &gt; 0) or previous match, wrapping around. */
    public static void stepSearch(CompareTextActivity host, int direction) {
        String query = host.searchInput.getText() == null
                ? "" : host.searchInput.getText().toString().trim();
        if (TextUtils.isEmpty(query) || host.visibleLines.isEmpty()) {
            host.feedback(R.string.no_matches_found);
            return;
        }
        if (!query.equals(host.activeSearchQuery)) {
            host.activeSearchQuery = query;
            host.lastSearchIndex = direction > 0 ? -1 : host.visibleLines.size();
            host.diffCanvasView.setSearchQuery(query, host.matchCase);
            ServiceLocator.get().searchHistoryStore().push(SearchHistoryStore.KEY_COMPARE_TEXT, query);
        }
        String needle = host.matchCase ? query : query.toLowerCase(Locale.ROOT);
        int found = CompareTextViewMath.defaultInstance.findNextMatch(
                host.visibleLines, needle, host.matchCase, host.lastSearchIndex, direction);
        if (found < 0) {
            host.feedback(R.string.no_matches_found);
            return;
        }
        host.lastSearchIndex = found;
        host.scrollToDiffLine(found);
    }
}
