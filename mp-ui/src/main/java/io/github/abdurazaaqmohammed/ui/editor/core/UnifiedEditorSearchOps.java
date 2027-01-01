package io.github.abdurazaaqmohammed.ui.editor.core;

import android.text.TextUtils;
import android.view.View;

import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.domain.editor.FileMenuRules;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemePackEditorColors;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.rosemoe.sora.widget.EditorSearcher;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

/** Search engine extracted from UnifiedEditorFragment (W-13 pass 3). */
final class UnifiedEditorSearchOps {

    private UnifiedEditorSearchOps() {
    }

    static void searchFor(UnifiedEditorFragment fragment, String query, boolean useRegex, boolean matchCase) {
        if (fragment.editor == null || !FileMenuRules.defaultInstance.hasText(query)) return;
        try {
            fragment.searchPanel.setVisibility(View.VISIBLE);
            if (fragment.searchInput != null) fragment.searchInput.setText(query);
            fragment.regex = useRegex;
            fragment.matchCase = matchCase;
            fragment.wholeWord = false;
            int type = useRegex ? EditorSearcher.SearchOptions.TYPE_REGULAR_EXPRESSION
                    : EditorSearcher.SearchOptions.TYPE_NORMAL;
            startSearch(fragment, query, type, !matchCase, true);
        } catch (PatternSyntaxException e) {
            // startSearch handles this error. This catch shows the dialog only as a fallback.
            showInvalidRegexError(fragment, e);
        } catch (Exception ignored) {
        }
    }

    static void performSearch(UnifiedEditorFragment fragment) {
        CharSequence query = fragment.searchInput.getText();
        if (TextUtils.isEmpty(query)) return;
        try {
            EditorSearcher searcher = fragment.editor.getSearcher();
            int type = fragment.regex ? EditorSearcher.SearchOptions.TYPE_REGULAR_EXPRESSION
                    : fragment.wholeWord ? EditorSearcher.SearchOptions.TYPE_WHOLE_WORD
                    : EditorSearcher.SearchOptions.TYPE_NORMAL;
            startSearch(fragment, query.toString(), type, !fragment.matchCase, true);
        } catch (PatternSyntaxException e) {
            showInvalidRegexError(fragment, e);
        } catch (Exception e) {
            if (fragment.getContext() != null) new ErrorUtil(fragment.getActivity()).showError(e);
        }
    }

    static void startSearch(UnifiedEditorFragment fragment, String query, int type, boolean ignoreCase, boolean next) {
        try {
            if (fragment.editor != null && fragment.editor.getColorScheme() != null
                    && !ThemePackEditorColors.hasEditorToken(fragment.requireContext(),
                            ThemePackEditorColors.TOKEN_EDITOR_MATCH_HIGHLIGHT)) {
                fragment.editor.getColorScheme().setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND,
                        ThemePackEditorColors.DEFAULT_MATCH_HIGHLIGHT);
            }
            EditorSearcher searcher = fragment.editor.getSearcher();
            searcher.setCyclicJumping(true); // Find wraps around instead of dying at the last match
            searcher.search(query, new EditorSearcher.SearchOptions(type, ignoreCase));
            // Record the query only after the search starts successfully.
            fragment.lastSearchQuery = query;
            fragment.lastSearchType = type;
            fragment.lastIgnoreCase = ignoreCase;
            if (!query.trim().isEmpty() && fragment.getContext() != null) {
                UiPortsFiles.searchHistoryStore().push(UnifiedEditorFragment.KEY_EDITOR_SEARCH, query);
            }
            jumpWhenReady(fragment, searcher, 0, next);
        } catch (PatternSyntaxException e) {
            showInvalidRegexError(fragment, e);
        } catch (Exception e) {
            if (fragment.getContext() != null) new ErrorUtil(fragment.getActivity()).showError(e);
        }
    }

    /** Shows the regex error position and a copyable stack trace. */
    static void showInvalidRegexError(UnifiedEditorFragment fragment, PatternSyntaxException e) {
        if (!fragment.isAdded() || fragment.getContext() == null || fragment.getActivity() == null) return;
        InvalidRegexDialog.show(fragment.getActivity(), e);
    }
    /**
     * Jumps to the next/previous match, (re)starting the search when the query
     * or one of the options changed since the last run - otherwise the arrows
     * would navigate a stale result set.
     */
    static void goToMatch(UnifiedEditorFragment fragment, boolean next) {
        CharSequence query = fragment.searchInput.getText();
        if (TextUtils.isEmpty(query)) return;
        int type = fragment.regex ? EditorSearcher.SearchOptions.TYPE_REGULAR_EXPRESSION
                : fragment.wholeWord ? EditorSearcher.SearchOptions.TYPE_WHOLE_WORD
                : EditorSearcher.SearchOptions.TYPE_NORMAL;
        boolean ignoreCase = !fragment.matchCase;
        boolean queryChanged = !query.toString().equals(fragment.lastSearchQuery)
                || fragment.lastSearchType == null || fragment.lastSearchType != type
                || fragment.lastIgnoreCase != ignoreCase;
        try {
            EditorSearcher searcher = fragment.editor.getSearcher();
            if (queryChanged || !searcher.hasQuery()) {
                startSearch(fragment, query.toString(), type, ignoreCase, next);
                return;
            }
            if (next ? searcher.gotoNext() : searcher.gotoPrevious()) return;
            // Matches may still be computing right after a search; retry briefly
            // instead of restarting the search and losing the position.
            fragment.editor.postDelayed(() -> {
                try {
                    EditorSearcher s = fragment.editor.getSearcher();
                    if (!TextUtils.isEmpty(fragment.lastSearchQuery)
                            && (next ? s.gotoNext() : s.gotoPrevious())) return;
                    if (fragment.isAdded()) MpFeedback.show(fragment.requireActivity(), fragment.getString(R.string.no_matches_found), null);
                } catch (Exception ignored) {
                }
            }, 120);
        } catch (PatternSyntaxException e) {
            showInvalidRegexError(fragment, e);
        } catch (Exception e) {
            if (fragment.getContext() != null) new ErrorUtil(fragment.getActivity()).showError(e);
        }
    }

    private static void jumpWhenReady(UnifiedEditorFragment fragment, EditorSearcher searcher, int attempt, boolean next) {
        if (!fragment.isAdded() || fragment.editor.getSearcher() != searcher) return;
        if (next ? searcher.gotoNext() : searcher.gotoPrevious()) return;
        if (attempt >= 12) {
            MpFeedback.show(fragment.requireActivity(), fragment.getString(R.string.no_matches_found), null);
            return;
        }
        fragment.editor.postDelayed(() -> jumpWhenReady(fragment, searcher, attempt + 1, next), 80);
    }

    static void performReplace(UnifiedEditorFragment fragment) {
        String replacement = fragment.replaceInput != null && fragment.replaceInput.getText() != null
                ? fragment.replaceInput.getText().toString() : "";
        int gen = ++fragment.pendingReplaceGeneration;
        ensureSearchReadyAndRun(fragment, false, replacement, 0, gen);
    }

    static void performReplaceAll(UnifiedEditorFragment fragment) {
        String replacement = fragment.replaceInput != null && fragment.replaceInput.getText() != null
                ? fragment.replaceInput.getText().toString() : "";
        int gen = ++fragment.pendingReplaceGeneration;
        ensureSearchReadyAndRun(fragment, true, replacement, 0, gen);
    }

    static void ensureSearchReadyAndRun(UnifiedEditorFragment fragment, boolean replaceAll, String replacement, int attempt, int gen) {
        if (!fragment.isAdded() || fragment.editor == null || fragment.searchInput == null) return;
        if (gen != fragment.pendingReplaceGeneration) return;
        if (attempt > 0 && (fragment.searchPanel == null || fragment.searchPanel.getVisibility() != View.VISIBLE)) return;
        CharSequence q = fragment.searchInput.getText();
        if (TextUtils.isEmpty(q)) return;
        String queryStr = q.toString();
        int type = fragment.regex ? EditorSearcher.SearchOptions.TYPE_REGULAR_EXPRESSION
                : fragment.wholeWord ? EditorSearcher.SearchOptions.TYPE_WHOLE_WORD
                : EditorSearcher.SearchOptions.TYPE_NORMAL;
        boolean ignoreCase = !fragment.matchCase;
        boolean queryChanged = !queryStr.equals(fragment.lastSearchQuery)
                || fragment.lastSearchType == null || fragment.lastSearchType != type
                || fragment.lastIgnoreCase != ignoreCase;
        try {
            EditorSearcher searcher = fragment.editor.getSearcher();
            if (queryChanged || !searcher.hasQuery()) {
                if (fragment.editor.getColorScheme() != null
                        && !ThemePackEditorColors.hasEditorToken(fragment.requireContext(),
                                ThemePackEditorColors.TOKEN_EDITOR_MATCH_HIGHLIGHT)) {
                    fragment.editor.getColorScheme().setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND,
                            ThemePackEditorColors.DEFAULT_MATCH_HIGHLIGHT);
                }
                searcher.setCyclicJumping(true);
                searcher.search(queryStr, new EditorSearcher.SearchOptions(type, ignoreCase));
                // Record the query only after the search starts successfully.
                fragment.lastSearchQuery = queryStr;
                fragment.lastSearchType = type;
                fragment.lastIgnoreCase = ignoreCase;
                if (!queryStr.trim().isEmpty() && fragment.getContext() != null) {
                    UiPortsFiles.searchHistoryStore().push(UnifiedEditorFragment.KEY_EDITOR_SEARCH, queryStr);
                }
                fragment.editor.postDelayed(() -> ensureSearchReadyAndRun(fragment, replaceAll, replacement, 1, gen), 60);
                return;
            }
            if (replaceAll) {
                if (searcher.getMatchedPositionCount() > 0) {
                    searcher.replaceAll(replacement);
                    return;
                }
                if (attempt < 8) {
                    fragment.editor.postDelayed(() -> ensureSearchReadyAndRun(fragment, true, replacement, attempt + 1, gen), 60);
                    return;
                }
                MpFeedback.show(fragment.requireActivity(), fragment.getString(R.string.no_matches_found), null);
                return;
            }
            if (searcher.isMatchedPositionSelected() || searcher.gotoNext()) {
                searcher.replaceCurrentMatch(replacement);
                return;
            }
            if (attempt < 8) {
                fragment.editor.postDelayed(() -> ensureSearchReadyAndRun(fragment, false, replacement, attempt + 1, gen), 60);
                return;
            }
            MpFeedback.show(fragment.requireActivity(), fragment.getString(R.string.no_matches_found), null);
        } catch (PatternSyntaxException e) {
            showInvalidRegexError(fragment, e);
        } catch (Exception e) {
            if (fragment.getContext() != null) new ErrorUtil(fragment.getActivity()).showError(e);
        }
    }
}
