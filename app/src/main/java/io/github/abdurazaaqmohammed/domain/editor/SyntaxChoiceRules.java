package io.github.abdurazaaqmohammed.domain.editor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Pure rules for building and manipulating syntax-choice lists in the editor
 * dialog. No platform or UI dependencies.
 */
public final class SyntaxChoiceRules {

    public static final SyntaxChoiceRules defaultInstance = new SyntaxChoiceRules();

    private static final Comparator<SyntaxEntry> BY_LABEL_COMPARATOR = (a, b) ->
            a.label.compareToIgnoreCase(b.label);

    /** A single syntax option: a display label paired with a TextMate scope. */
    public static final class SyntaxEntry {

        /** Human-readable label shown in the dialog. */
        public final String label;

        /** TextMate scope string, or null for plain text. */
        public final String scope;

        /** True for user-defined syntaxes, false for built-ins. */
        public final boolean custom;

        /**
         * @param label   display name
         * @param scope   TextMate scope or null for plain text
         * @param custom  true for user-defined syntaxes
         */
        public SyntaxEntry(String label, String scope, boolean custom) {
            this.label = label;
            this.scope = scope;
            this.custom = custom;
        }

        @Override
        public String toString() {
            return "SyntaxEntry{label=" + label + ", scope=" + scope + ", custom=" + custom + "}";
        }
    }

    private SyntaxChoiceRules() {
    }

    /**
     * Filter the entries so that only those whose label contains the query
     * (case-insensitive) are returned. An empty or null query returns a copy
     * of all entries.
     *
     * @param entries the full list of syntax entries
     * @param query   user-visible search text
     * @return a new list with matching entries
     */
    public List<SyntaxEntry> filterByLabel(List<SyntaxEntry> entries, String query) {
        List<SyntaxEntry> result = new ArrayList<>();
        String q = query != null ? query.toLowerCase() : "";
        if (q.isEmpty()) {
            for (SyntaxEntry e : entries) {
                result.add(e);
            }
            return result;
        }
        for (SyntaxEntry e : entries) {
            if (e.label.toLowerCase().contains(q)) {
                result.add(e);
            }
        }
        return result;
    }

    /**
     * Sort the list in-place by label (case-insensitive).
     *
     * @param list the list to sort
     */
    public void sortByLabel(List<SyntaxEntry> list) {
        Collections.sort(list, BY_LABEL_COMPARATOR);
    }

    /**
     * Find the index of the entry whose scope equals the given scope string.
     *
     * @param entries the list to search
     * @param scope   the scope to find, or null for plain text
     * @return the zero-based index, or -1 if not found
     */
    public int findIndexByScope(List<SyntaxEntry> entries, String scope) {
        if (scope == null) {
            return -1;
        }
        for (int i = 0; i < entries.size(); i++) {
            String s = entries.get(i).scope;
            if (s != null && s.equals(scope)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Check whether the given scope exists in the list.
     *
     * @param entries the list to search
     * @param scope   the scope to look for, or null for plain text
     * @return true if the scope is present
     */
    public boolean scopeExists(List<SyntaxEntry> entries, String scope) {
        return findIndexByScope(entries, scope) >= 0;
    }

    /**
     * Determine the index of the first item that should be pre-selected
     * when the dialog opens and the currently desired scope is not available.
     *
     * <p>When the list is empty the method returns 0; otherwise it returns 0
     * (plain-text entry), which matches the dialog's default behaviour.</p>
     *
     * @param entries   the full list of syntax entries
     * @param desired   the scope the user currently wants
     * @param defaultIndex the fallback index to use when the list is empty
     * @return the index to select, or the default if not found
     */
    public int findDefaultIndex(List<SyntaxEntry> entries, String desired, int defaultIndex) {
        if (entries.isEmpty()) {
            return defaultIndex;
        }
        int idx = findIndexByScope(entries, desired);
        return idx >= 0 ? idx : defaultIndex;
    }

    /**
     * Remove the entry at the given index and return the entry that was
     * removed.
     *
     * @param entries the list to modify
     * @param index   position to remove
     * @return the removed entry
     */
    public SyntaxEntry removeEntry(List<SyntaxEntry> entries, int index) {
        if (index < 0 || index >= entries.size()) {
            return null;
        }
        return entries.remove(index);
    }

    /**
     * Build a replacement scope string when the deleted entry's scope is no
     * longer in the list. The method prefers the first entry that still
     * carries that scope; if none remain it returns the desired scope
     * unchanged so the caller can apply a separate fallback.
     *
     * @param entries     the (possibly already modified) list
     * @param deletedScope the scope that was just removed
     * @param desired     the scope the user originally wanted
     * @return a scope to apply, or null for plain text
     */
    public String pickBestScope(List<SyntaxEntry> entries, String deletedScope, String desired) {
        // First try: find any entry that still carries the deleted scope.
        for (SyntaxEntry e : entries) {
            if (deletedScope.equals(e.scope)) {
                return deletedScope;
            }
        }
        // Fallback: use the originally desired scope (may be null).
        return desired;
    }

    /**
     * Return a full copy of the given list.
     *
     * @param entries the list to copy
     * @return a new list with the same entries
     */
    public List<SyntaxEntry> copyEntries(List<SyntaxEntry> entries) {
        List<SyntaxEntry> copy = new ArrayList<>(entries.size());
        for (SyntaxEntry e : entries) {
            copy.add(new SyntaxEntry(e.label, e.scope, e.custom));
        }
        return copy;
    }
}
