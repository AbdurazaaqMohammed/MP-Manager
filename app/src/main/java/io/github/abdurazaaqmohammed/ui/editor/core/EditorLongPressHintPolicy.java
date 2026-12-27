package io.github.abdurazaaqmohammed.ui.editor.core;

/**
 * Pure Java preference-key and visibility policy for per-editor long-press hint dialogs.
 * Kept free of Android SDK classes so unit tests run directly on the JVM.
 */
public final class EditorLongPressHintPolicy {

    public static final String PREFS_NAME = "editor_long_press_hints";
    public static final String KEY_PREFIX = "hide_";

    private EditorLongPressHintPolicy() {
    }

    public static String prefKey(String editorKey) {
        String normalized = editorKey == null ? "" : editorKey.trim();
        return KEY_PREFIX + normalized;
    }

    public static boolean shouldShowHint(boolean dismissed,
                                         boolean restoredFromMinimized,
                                         int itemCount) {
        return shouldShowHint(dismissed, restoredFromMinimized, false, itemCount);
    }

    public static boolean shouldShowHint(boolean dismissed,
                                         boolean restoredFromMinimized,
                                         boolean shownThisSession,
                                         int itemCount) {
        return !dismissed && !restoredFromMinimized && !shownThisSession && itemCount > 0;
    }
}
