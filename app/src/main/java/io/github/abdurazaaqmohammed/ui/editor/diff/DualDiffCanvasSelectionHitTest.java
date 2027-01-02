package io.github.abdurazaaqmohammed.ui.editor.diff;

import androidx.annotation.Nullable;

/** Pure geometry for the two teardrop selection handles. No view or selection state. */
final class DualDiffCanvasSelectionHitTest {

    static final int HIT_NONE = 0;
    static final int HIT_START = 1;
    static final int HIT_END = 2;

    private static final float DROPLET_OFFSET_RATIO = 1.4142135f;

    private DualDiffCanvasSelectionHitTest() {
    }

    /** Centre of the teardrop bulb, matching drawHandle's translate and rotate. */
    static float[] bulbCenter(float[] handle, float handleRadius, boolean isStart) {
        double angleRad = Math.toRadians(isStart ? 30.0 : -30.0);
        double dist = handleRadius * DROPLET_OFFSET_RATIO;
        return new float[]{(float) (handle[0] - dist * Math.sin(angleRad)),
                (float) (handle[2] + dist * Math.cos(angleRad))};
    }

    /** Squared distance to the bulb or to the caret line, whichever is nearer. */
    static float distanceSq(float x, float y, float[] handle, float handleRadius, boolean isStart) {
        float[] bulb = bulbCenter(handle, handleRadius, isStart);
        float bx = x - bulb[0];
        float by = y - bulb[1];
        float bulbSq = bx * bx + by * by;
        float caretY = Math.max(handle[1], Math.min(y, handle[2]));
        float cx = x - handle[0];
        float cy = y - caretY;
        return Math.min(bulbSq, cx * cx + cy * cy);
    }

    /** True when the handle is drawn on screen. Off-screen handles must not steal taps. */
    static boolean visible(float[] handle, float viewHeight) {
        return handle != null && handle[2] >= 0f && handle[1] <= viewHeight;
    }

    /**
     * Picks the nearest handle inside the touch radius. A short single-line
     * selection puts both bulbs close together, so use the x direction as a
     * tie-breaker in the overlap zone.
     */
    static int nearest(float x, float y, @Nullable float[] start, @Nullable float[] end,
                       float handleRadius, float touchRadius, float viewHeight) {
        float startDist = Float.MAX_VALUE;
        if (visible(start, viewHeight)) {
            startDist = distanceSq(x, y, start, handleRadius, true);
        }
        float endDist = Float.MAX_VALUE;
        if (visible(end, viewHeight)) {
            endDist = distanceSq(x, y, end, handleRadius, false);
        }
        float r2 = touchRadius * touchRadius;
        boolean hitStart = startDist <= r2;
        boolean hitEnd = endDist <= r2;
        if (hitStart && hitEnd) {
            if (Math.abs(startDist - endDist) < handleRadius * handleRadius) {
                float mid = 0.5f * (start[0] + end[0]);
                return x <= mid ? HIT_START : HIT_END;
            }
            return startDist <= endDist ? HIT_START : HIT_END;
        }
        if (hitStart) return HIT_START;
        if (hitEnd) return HIT_END;
        return HIT_NONE;
    }
}
