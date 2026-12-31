package io.github.abdurazaaqmohammed.ui.apk;

import io.github.abdurazaaqmohammed.domain.apk.ApkInfoFormatRules;

/**
 * Static display helpers for APK info, moved from ApkInfoDialogs.
 */
public final class ApkInfoDialogsShow {

    /** Upper bound for plugin-supplied result text shown to the user. */
    public static final int MAX_PLUGIN_MESSAGE_CHARS = 512;

    private ApkInfoDialogsShow() {
    }

    /** Plugin-supplied result text is clamped before any UI display. */
    public static String boundedPluginMessage(String message) {
        return ApkInfoFormatRules.defaultInstance.boundedPluginMessage(message);
    }
}