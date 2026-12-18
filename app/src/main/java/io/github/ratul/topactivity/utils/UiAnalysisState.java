package io.github.ratul.topactivity.utils;

/**
 * Pure rules for the UI Analysis service lifetime and overlay opacity.
 */
public final class UiAnalysisState {

    public static final int OVERLAY_TRANSPARENCY_MIN = 0;
    public static final int OVERLAY_TRANSPARENCY_MAX = 100;

    private UiAnalysisState() {
    }

    /**
     * The auto-disable preference applies only to a service enabled by one-click start.
     */
    public static boolean shouldDisableOnStop(boolean autoDisableOnStop, boolean startedViaOneClick) {
        return autoDisableOnStop && startedViaOneClick;
    }

    public static int clampTransparency(int percent) {
        return Math.max(OVERLAY_TRANSPARENCY_MIN,
                Math.min(OVERLAY_TRANSPARENCY_MAX, percent));
    }

    /**
     * Maps 0..100 percent transparency to 1..0 window alpha.
     */
    public static float alphaForTransparency(int percent) {
        int clamped = clampTransparency(percent);
        return 1f - (clamped / 100f);
    }
}
