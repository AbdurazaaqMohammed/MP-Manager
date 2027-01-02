package io.github.ratul.topactivity.analysis;

/**
 * Immutable screen rectangle in pixels.
 */
public final class UiBounds {

    public final int left;
    public final int top;
    public final int right;
    public final int bottom;

    public UiBounds(int left, int top, int right, int bottom) {
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    public static UiBounds empty() {
        return new UiBounds(0, 0, 0, 0);
    }

    public int width() {
        return Math.max(0, right - left);
    }

    public int height() {
        return Math.max(0, bottom - top);
    }

    public int area() {
        return width() * height();
    }

    public boolean isEmpty() {
        return right <= left || bottom <= top;
    }

    public boolean contains(int x, int y) {
        return x >= left && x < right && y >= top && y < bottom;
    }

    public boolean intersects(UiBounds other) {
        if (other == null) return false;
        return left < other.right && right > other.left && top < other.bottom && bottom > other.top;
    }

    public boolean intersects(int width, int height) {
        return left < width && right > 0 && top < height && bottom > 0;
    }

    public UiBounds offsetBy(int dx, int dy) {
        if (dx == 0 && dy == 0) return this;
        return new UiBounds(left + dx, top + dy, right + dx, bottom + dy);
    }

    public int centerX() {
        return (left + right) / 2;
    }

    public int centerY() {
        return (top + bottom) / 2;
    }

    public boolean sameAs(UiBounds other) {
        return other != null
                && left == other.left
                && top == other.top
                && right == other.right
                && bottom == other.bottom;
    }

    @Override
    public String toString() {
        return left + ", " + top + ", " + right + ", " + bottom;
    }
}
