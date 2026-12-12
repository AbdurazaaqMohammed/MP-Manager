package io.github.abdurazaaqmohammed.ui.viewer;

/**
 * Size rules for the viewer's continuous-scroll ("comic") reading mode.
 *
 * <p>In paged mode every row is one screen. In continuous mode each row keeps
 * the source aspect ratio at full viewport width, so pages of different
 * heights flow into each other without letterboxing — a short page is short,
 * a webtoon strip is tall. Rows are capped at 64 viewport heights so a corrupt
 * or absurd aspect ratio cannot produce a row that makes scrolling unusable;
 * a real webtoon strip stays well under that.
 *
 * <p>Pure integer arithmetic so the rules are verifiable on the host.
 */
public final class ComicLayoutPlanner {

    /** Upper bound for a row, as a multiple of the viewport height. */
    public static final int MAX_VIEWPORTS_TALL = 64;

    private ComicLayoutPlanner() {
    }

    /**
     * Returns the row height in pixels for an image of
     * {@code imageWidth × imageHeight} drawn at full {@code viewportWidth}.
     *
     * @param imageWidth     decoded image width, or {@code <= 0} when unknown
     * @param imageHeight    decoded image height, or {@code <= 0} when unknown
     * @param viewportWidth  current RecyclerView width
     * @param viewportHeight current RecyclerView height
     * @return height for the row; always at least one pixel
     */
    public static int rowHeight(int imageWidth, int imageHeight,
                                int viewportWidth, int viewportHeight) {
        return rowHeight(imageWidth, imageHeight, viewportWidth, viewportHeight, false);
    }

    /**
     * Same as {@link #rowHeight(int, int, int, int)} with an explicit fit mode.
     *
     * <p>{@code fitHeight} makes every row exactly one viewport tall, so the
     * whole page is visible at once and letterboxed instead of filling the
     * width. That is the reading mode for pages whose full composition matters
     * more than edge-to-edge art.
     */
    public static int rowHeight(int imageWidth, int imageHeight,
                                int viewportWidth, int viewportHeight,
                                boolean fitHeight) {
        int viewport = Math.max(1, viewportHeight);
        if (fitHeight) return viewport;
        if (imageWidth <= 0 || imageHeight <= 0 || viewportWidth <= 0) {
            return viewport;
        }
        long scaled = Math.max(1L, (long) imageHeight * viewportWidth / imageWidth);
        long maximum = (long) viewport * MAX_VIEWPORTS_TALL;
        return (int) Math.min(scaled, maximum);
    }
}
