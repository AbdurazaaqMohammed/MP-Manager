package io.github.ratul.topactivity.analysis;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Immutable UI tree snapshot with pre-order indexed nodes.
 */
public final class UiSnapshot {

    public final long capturedAtMillis;
    public final long captureDurationMs;
    public final long contentVersion;
    public final String packageName;
    public final String windowClass;
    public final int screenWidth;
    public final int screenHeight;
    public final float density;
    public final int orientation;
    public final boolean truncated;
    public final int skippedChildren;
    public final UiNode root;
    private final List<UiNode> nodes;
    private final int maxDepth;

    public UiSnapshot(UiNode root,
                      long capturedAtMillis,
                      long captureDurationMs,
                      long contentVersion,
                      String packageName,
                      String windowClass,
                      int screenWidth,
                      int screenHeight,
                      float density,
                      int orientation,
                      boolean truncated,
                      int skippedChildren) {
        if (root == null) throw new IllegalArgumentException("root must not be null");
        this.root = root;
        this.capturedAtMillis = capturedAtMillis;
        this.captureDurationMs = Math.max(0, captureDurationMs);
        this.contentVersion = contentVersion;
        this.packageName = packageName == null ? "" : packageName;
        this.windowClass = windowClass == null ? "" : windowClass;
        this.screenWidth = Math.max(0, screenWidth);
        this.screenHeight = Math.max(0, screenHeight);
        this.density = density <= 0f ? 1f : density;
        this.orientation = orientation;
        this.truncated = truncated;
        this.skippedChildren = Math.max(0, skippedChildren);

        List<UiNode> flat = new ArrayList<>();
        int[] deepest = new int[1];
        index(root, null, 0, new int[0], root.siblingIndex, flat, deepest);
        this.nodes = Collections.unmodifiableList(flat);
        this.maxDepth = deepest[0];
    }

    private static void index(UiNode node, UiNode parent, int depth, int[] path,
                              int siblingIndex, List<UiNode> out, int[] deepest) {
        node.parent = parent;
        node.parentIndex = parent == null ? -1 : parent.index;
        node.index = out.size();
        node.depth = depth;
        node.path = path.clone();
        node.siblingIndex = siblingIndex;
        out.add(node);
        if (depth > deepest[0]) deepest[0] = depth;
        List<UiNode> children = node.children;
        for (int i = 0; i < children.size(); i++) {
            UiNode child = children.get(i);
            int[] childPath = new int[path.length + 1];
            System.arraycopy(path, 0, childPath, 0, path.length);
            childPath[path.length] = i;
            index(child, node, depth + 1, childPath, i, out, deepest);
        }
    }

    public List<UiNode> nodes() {
        return nodes;
    }

    public int nodeCount() {
        return nodes.size();
    }

    public int maxDepth() {
        return maxDepth;
    }

    public UiNode nodeAt(int index) {
        if (index < 0 || index >= nodes.size()) return null;
        return nodes.get(index);
    }

    public UiNode navigate(int[] path) {
        if (path == null) return null;
        UiNode current = root;
        for (int childIndex : path) {
            current = current.child(childIndex);
            if (current == null) return null;
        }
        return current;
    }

    public UiNode nodeByPath(int[] path) {
        return navigate(path);
    }

    public boolean isScreenPortrait() {
        return orientation == 1;
    }
}
