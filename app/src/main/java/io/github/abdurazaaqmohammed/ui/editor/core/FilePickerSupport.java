package io.github.abdurazaaqmohammed.ui.editor.core;

import java.util.Locale;

/** Pure Java helpers for file picker path scoping and Save-As file name normalization. */
public final class FilePickerSupport {

    public static final String PREF_LAST_PATH = "custom_picker_last_path";

    private FilePickerSupport() {}

    /** Returns the SharedPreferences key storing the last browsed path for {@code preferenceKey}. */
    public static String resolveLastPathPreferenceKey(String preferenceKey) {
        return (preferenceKey == null || preferenceKey.isEmpty())
                ? PREF_LAST_PATH : PREF_LAST_PATH + '_' + preferenceKey;
    }

    /**
     * Validates a Save-As file name (rejects blank, dot segments, path separators, NUL)
     * and appends {@code requiredExtension} case-insensitively when missing.
     */
    public static String normalizeSaveFileName(String raw, String requiredExtension) {
        if (raw == null) return null;
        String name = raw.trim();
        if (name.isEmpty() || ".".equals(name) || "..".equals(name)) return null;
        if (name.indexOf('/') >= 0 || name.indexOf('\\') >= 0 || name.indexOf('\0') >= 0) return null;
        if (requiredExtension != null && !requiredExtension.isEmpty()) {
            String ext = requiredExtension.startsWith(".") ? requiredExtension : "." + requiredExtension;
            if (!name.toLowerCase(Locale.ROOT).endsWith(ext.toLowerCase(Locale.ROOT))) {
                name = name + ext;
            }
        }
        return name;
    }
}
