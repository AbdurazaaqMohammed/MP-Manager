package io.github.ratul.topactivity.analysis;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Converts a snapshot tree into visible rows for a tree list.
 */
public final class UiTreeFlattener {

    private UiTreeFlattener() {
    }

    public static final class Row {
        public final UiNode node;
        public final boolean expanded;
        public final boolean hasChildren;
        public final boolean toggleVisible;
        public final boolean searchMatch;

        Row(UiNode node, boolean expanded, boolean searchMatch, boolean toggleVisible) {
            this.node = node;
            this.expanded = expanded;
            this.hasChildren = node.hasChildren();
            this.toggleVisible = toggleVisible;
            this.searchMatch = searchMatch;
        }
    }

    public static final class Result {
        public final List<Row> rows;
        public final int matchCount;
        public final String error;

        Result(List<Row> rows, int matchCount) {
            this(rows, matchCount, null);
        }

        Result(List<Row> rows, int matchCount, String error) {
            this.rows = rows;
            this.matchCount = matchCount;
            this.error = error;
        }
    }

    public static Set<Integer> defaultExpanded(UiSnapshot snapshot) {
        Set<Integer> expanded = new HashSet<>();
        if (snapshot == null) return expanded;
        for (UiNode node : snapshot.nodes()) {
            if (node.hasChildren() && node.depth <= 2) expanded.add(node.index);
        }
        return expanded;
    }

    public static Result flatten(UiSnapshot snapshot, Set<Integer> expanded, String query) {
        if (snapshot == null) return new Result(new ArrayList<>(), 0);
        String rawQuery = query == null ? "" : query.trim();
        String needle = rawQuery.toLowerCase(Locale.ROOT);
        List<Row> rows = new ArrayList<>();
        if (needle.isEmpty()) {
            Set<Integer> open = expanded == null ? new HashSet<>() : expanded;
            addVisible(snapshot.root, open, null, rows);
            return new Result(rows, 0);
        }

        Set<Integer> matches = new HashSet<>();
        Set<Integer> ancestors = new HashSet<>();
        if (UiSelector.isStructured(rawQuery)) {
            UiSelector.Query selector;
            try {
                selector = UiSelector.parse(rawQuery);
            } catch (UiSelector.ParseException e) {
                return new Result(new ArrayList<>(), 0, e.getMessage());
            }
            collectSelectorMatches(snapshot, snapshot.root, selector, matches, ancestors);
        } else {
            collectMatches(snapshot.root, needle, matches, ancestors);
        }
        addMatches(snapshot.root, matches, ancestors, rows);
        return new Result(rows, matches.size());
    }

    private static boolean collectSelectorMatches(UiSnapshot snapshot, UiNode node,
                                                    UiSelector.Query selector,
                                                    Set<Integer> matches,
                                                    Set<Integer> ancestors) {
        boolean descendantMatched = false;
        for (UiNode child : node.children) {
            if (collectSelectorMatches(snapshot, child, selector, matches, ancestors)) {
                descendantMatched = true;
            }
        }
        boolean matched = selector.matches(snapshot, node);
        if (matched) matches.add(node.index);
        if (descendantMatched) ancestors.add(node.index);
        return matched || descendantMatched;
    }

    private static void addVisible(UiNode node, Set<Integer> expanded, Set<Integer> only,
                                   List<Row> out) {
        if (only != null && !only.contains(node.index)) return;
        boolean isExpanded = node.hasChildren() && expanded.contains(node.index);
        out.add(new Row(node, isExpanded, false, node.hasChildren()));
        if (isExpanded) {
            for (UiNode child : node.children) addVisible(child, expanded, only, out);
        }
    }

    private static void addMatches(UiNode node, Set<Integer> matches, Set<Integer> ancestors,
                                   List<Row> out) {
        boolean isMatch = matches.contains(node.index);
        boolean isAncestor = ancestors.contains(node.index);
        if (!isMatch && !isAncestor) return;
        out.add(new Row(node, isAncestor, isMatch, false));
        if (isAncestor) {
            for (UiNode child : node.children) addMatches(child, matches, ancestors, out);
        }
    }

    private static boolean collectMatches(UiNode node, String needle, Set<Integer> matches,
                                          Set<Integer> ancestors) {
        boolean descendantMatched = false;
        for (UiNode child : node.children) {
            if (collectMatches(child, needle, matches, ancestors)) descendantMatched = true;
        }
        boolean matched = matches(node, needle);
        if (matched) matches.add(node.index);
        if (descendantMatched) ancestors.add(node.index);
        return matched || descendantMatched;
    }

    private static boolean matches(UiNode node, String needle) {
        return contains(node.className, needle)
                || contains(UiText.shortClassName(node.className), needle)
                || contains(node.resourceId, needle)
                || contains(UiText.shortResourceId(node.resourceId), needle)
                || contains(node.text, needle)
                || contains(node.contentDescription, needle)
                || contains(node.hintText, needle)
                || contains(node.paneTitle, needle)
                || contains(node.stateDescription, needle)
                || contains(node.packageName, needle)
                || contains(node.uniqueId, needle);
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }
}
