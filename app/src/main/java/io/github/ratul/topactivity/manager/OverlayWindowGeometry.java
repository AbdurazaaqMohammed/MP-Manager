package io.github.ratul.topactivity.manager;

/**
 * Pure geometry for floating overlay windows.
 */
public final class OverlayWindowGeometry {

    private OverlayWindowGeometry() {
    }

    public static final class Position {
        public final int x;
        public final int y;

        public Position(int x, int y) {
            this.x = x;
            this.y = y;
        }
    }

    public static Position clamp(int x, int y, int panelWidth, int panelHeight,
                                 int screenWidth, int screenHeight) {
        int maxX = Math.max(0, screenWidth - Math.max(0, panelWidth));
        int maxY = Math.max(0, screenHeight - Math.max(0, panelHeight));
        return new Position(clampValue(x, 0, maxX), clampValue(y, 0, maxY));
    }

    public static Position centered(int panelWidth, int panelHeight,
                                    int screenWidth, int screenHeight) {
        int x = Math.max(0, (screenWidth - Math.max(0, panelWidth)) / 2);
        int y = Math.max(0, (screenHeight - Math.max(0, panelHeight)) / 2);
        return clamp(x, y, panelWidth, panelHeight, screenWidth, screenHeight);
    }

    public static Position drag(int startX, int startY, int dx, int dy,
                                int panelWidth, int panelHeight,
                                int screenWidth, int screenHeight) {
        return clamp(startX + dx, startY + dy, panelWidth, panelHeight, screenWidth, screenHeight);
    }

    public static int clampValue(int value, int min, int max) {
        if (max < min) return min;
        return Math.max(min, Math.min(max, value));
    }
}
