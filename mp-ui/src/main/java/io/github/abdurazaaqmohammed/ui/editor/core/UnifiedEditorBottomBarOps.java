package io.github.abdurazaaqmohammed.ui.editor.core;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.view.inputmethod.InputMethodManager;

import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.editor.symbols.SymbolDrawerMigration;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.Cursor;

/** Legacy bottom-bar custom actions extracted from UnifiedEditorFragment (W-13 pass 3). */
final class UnifiedEditorBottomBarOps {

    private UnifiedEditorBottomBarOps() {
    }


    // Legacy custom action ids persisted in imported symbol data. These
    // values are storage format (formerly the deleted v1 module's
    // BottomBarMigration constants) and must not change.
    static final int LEGACY_ACTION_SEARCH = 100;
    static final int LEGACY_ACTION_FIND_REPLACE = 101;
    static final int LEGACY_ACTION_REPLACE_LINE_CLIPBOARD = 102;

    static boolean executeBottomBarCustomAction(UnifiedEditorFragment fragment, int actionId, String text, String secondText, String options) {
        if (fragment.editor == null || (!fragment.editor.isEditable() && actionId != LEGACY_ACTION_SEARCH)) return false;
        try {
            switch (actionId) {
                case LEGACY_ACTION_SEARCH:
                    // The old behavior ran "find next" on an empty searcher, so
                    // with no visible panel and no text it did nothing at all.
                    // First press opens the search panel and focuses the field;
                    // further presses jump to the next match.
                    if (fragment.searchPanel == null) break;
                    if (fragment.searchPanel.getVisibility() != View.VISIBLE
                            || TextUtils.isEmpty(fragment.searchInput.getText())) {
                        fragment.showSearchPanel();
                        if (fragment.searchInput != null) {
                            fragment.searchInput.requestFocus();
                            Context ctx = fragment.requireContext().getApplicationContext();
                            InputMethodManager imm = (InputMethodManager)
                                    ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
                            if (imm != null) imm.showSoftInput(fragment.searchInput, InputMethodManager.SHOW_IMPLICIT);
                        }
                    } else {
                        UnifiedEditorSearchOps.goToMatch(fragment, true);
                    }
                    break;
                case LEGACY_ACTION_FIND_REPLACE:
                    // Buttons created before the options feature behaved as regex + match case
                    UnifiedEditorFragmentMergeHelper.performFindAndReplace(
                            fragment, fragment.editor, text, secondText, options == null ? "rc" : options,
                            e -> UnifiedEditorSearchOps.showInvalidRegexError(fragment, e));
                    break;
                case LEGACY_ACTION_REPLACE_LINE_CLIPBOARD: {
                    Cursor cursor = fragment.editor.getCursor();
                    Content content = fragment.editor.getText();
                    int line = cursor.getLeftLine();
                    CharSequence clip = fragment.getClipboard();
                    if (clip != null)
                        content.replace(line, 0, line, content.getColumnCount(line), clip);
                    else return false;
                    break;
                }
                default: return false;
            }
            return true;
        } catch (Exception e) {
            new ErrorUtil(fragment.getActivity()).showError(e);
            return false;
        }
    }

    static void loadBottomBarFunctions(UnifiedEditorFragment fragment) {
        if (fragment.symbolInputView == null) return;
        try {
            SymbolDrawerMigration.migrate(fragment.requireContext());
            fragment.symbolInputView.onHostResume();
        } catch (Exception e) {
            if (fragment.getContext() != null) new ErrorUtil(fragment.getActivity()).showError(e);
        }
    }
}
