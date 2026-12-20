package io.github.ratul.topactivity.analysis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Finds visible nodes under a screen point.
 */
public final class UiHitTester {

    private UiHitTester() {
    }

    public static List<UiNode> findCandidates(UiSnapshot snapshot, int x, int y) {
        if (snapshot == null) return Collections.emptyList();
        List<UiNode> matches = new ArrayList<>();
        for (UiNode node : snapshot.nodes()) {
            // The accessibility "visible to user" flag reads false while the
            // inspection overlay covers the screen, so use screen bounds.
            if (node.bounds.isEmpty()) continue;
            if (node.bounds.contains(x, y)) matches.add(node);
        }
        matches.sort(new Comparator<UiNode>() {
            @Override
            public int compare(UiNode a, UiNode b) {
                int depth = Integer.compare(b.depth, a.depth);
                if (depth != 0) return depth;
                int area = Integer.compare(a.bounds.area(), b.bounds.area());
                if (area != 0) return area;
                return Integer.compare(a.index, b.index);
            }
        });
        return matches;
    }

    public static UiNode findBest(UiSnapshot snapshot, int x, int y) {
        List<UiNode> matches = findCandidates(snapshot, x, y);
        return matches.isEmpty() ? null : matches.get(0);
    }
}
