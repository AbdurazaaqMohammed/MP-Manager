package io.github.ratul.topactivity.utils;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure rules for the UI Analysis service lifetime and overlay opacity.
 */
public final class UiAnalysisState {

    public static final int OVERLAY_TRANSPARENCY_MIN = 0;
    public static final int OVERLAY_TRANSPARENCY_MAX = 100;
    public static final int TAB_COUNT = 4;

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

    public static int clampTab(int tab) {
        return Math.max(0, Math.min(TAB_COUNT - 1, tab));
    }

    /**
     * Parses the persisted favorite attribute labels. One label per line.
     */
    public static List<String> parseFavorites(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n", -1)) {
            String label = line.trim();
            if (!label.isEmpty() && !out.contains(label)) out.add(label);
        }
        return out;
    }

    /**
     * Formats favorite attribute labels for storage. One label per line.
     */
    public static String formatFavorites(List<String> favorites) {
        if (favorites == null || favorites.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        for (String label : favorites) {
            if (label == null) continue;
            String trimmed = label.trim();
            if (trimmed.isEmpty() || trimmed.contains("\n")) continue;
            if (out.length() > 0) out.append('\n');
            out.append(trimmed);
        }
        return out.toString();
    }

    /**
     * Toggles a favorite label in place. Returns true when the label is now a favorite.
     */
    public static boolean toggleFavorite(List<String> favorites, String label) {
        if (favorites == null || label == null) return false;
        String key = label.trim();
        if (key.isEmpty()) return false;
        if (favorites.remove(key)) return false;
        // A new favorite goes first so the user sees it at the top at once.
        favorites.add(0, key);
        return true;
    }
}
