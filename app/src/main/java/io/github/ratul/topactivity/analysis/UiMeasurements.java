package io.github.ratul.topactivity.analysis;

/**
 * Pure edge measurements for a node in pixels.
 */
public final class UiMeasurements {

    private UiMeasurements() {
    }

    public static final class Edges {
        public final int left;
        public final int top;
        public final int right;
        public final int bottom;

        public Edges(int left, int top, int right, int bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }
    }

    public static final class Gap {
        public final int horizontalPx;
        public final int verticalPx;

        public Gap(int horizontalPx, int verticalPx) {
            this.horizontalPx = horizontalPx;
            this.verticalPx = verticalPx;
        }
    }

    public static Edges marginsToScreen(UiNode node, int screenWidth, int screenHeight) {
        return marginsToContainer(node.bounds,
                new UiBounds(0, 0, Math.max(0, screenWidth), Math.max(0, screenHeight)));
    }

    public static Edges gapsToParent(UiNode node) {
        if (node == null || node.parent == null) return null;
        return marginsToContainer(node.bounds, node.parent.bounds);
    }

    public static Edges marginsToContainer(UiBounds inner, UiBounds container) {
        if (inner == null || container == null) return null;
        return new Edges(inner.left - container.left,
                inner.top - container.top,
                container.right - inner.right,
                container.bottom - inner.bottom);
    }

    public static Gap gapBetween(UiBounds first, UiBounds second) {
        if (first == null || second == null || first.isEmpty() || second.isEmpty()) {
            return new Gap(0, 0);
        }
        return new Gap(axisGap(first.left, first.right, second.left, second.right),
                axisGap(first.top, first.bottom, second.top, second.bottom));
    }

    private static int axisGap(int aLow, int aHigh, int bLow, int bHigh) {
        if (aHigh < bLow) return bLow - aHigh;
        if (bHigh < aLow) return aLow - bHigh;
        return 0;
    }

    public static Gap gapToPreviousSibling(UiNode node) {
        UiNode sibling = sibling(node, -1);
        return sibling == null ? null : gapBetween(sibling.bounds, node.bounds);
    }

    public static Gap gapToNextSibling(UiNode node) {
        UiNode sibling = sibling(node, 1);
        return sibling == null ? null : gapBetween(node.bounds, sibling.bounds);
    }

    private static UiNode sibling(UiNode node, int offset) {
        if (node == null || node.parent == null) return null;
        int index = node.siblingIndex + offset;
        if (index < 0 || index >= node.parent.children.size()) return null;
        return node.parent.children.get(index);
    }

    public static int pxToDp(int pixels, float density) {
        float scale = density > 0f && Float.isFinite(density) ? density : 1f;
        return Math.round(pixels / scale);
    }
}
