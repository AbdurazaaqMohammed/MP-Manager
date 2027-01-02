package io.github.abdurazaaqmohammed.domain.database.graph;

/** Measured card bounds on the layout canvas. */
public final class NodeBox {

    public final SchemaNode node;
    public final float x;
    public final float y;
    public final float width;
    public final float height;

    public NodeBox(SchemaNode node, float x, float y, float width, float height) {
        this.node = node;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }

    public float left() {
        return x;
    }

    public float right() {
        return x + width;
    }

    public float top() {
        return y;
    }

    public float bottom() {
        return y + height;
    }

    public float centerX() {
        return x + width / 2f;
    }

    public float centerY() {
        return y + height / 2f;
    }

    public boolean containsPoint(float px, float py) {
        return px >= x && px <= x + width && py >= y && py <= y + height;
    }

    public boolean onBoundary(float px, float py, float epsilon) {
        boolean withinX = px >= x - epsilon && px <= x + width + epsilon;
        boolean withinY = py >= y - epsilon && py <= y + height + epsilon;
        if (!withinX || !withinY) return false;
        return Math.abs(px - x) <= epsilon || Math.abs(px - right()) <= epsilon
                || Math.abs(py - y) <= epsilon || Math.abs(py - bottom()) <= epsilon;
    }

    public boolean overlapsStrictly(NodeBox other) {
        return x < other.x + other.width - 0.001f
                && x + width > other.x + 0.001f
                && y < other.y + other.height - 0.001f
                && y + height > other.y + 0.001f;
    }
}
