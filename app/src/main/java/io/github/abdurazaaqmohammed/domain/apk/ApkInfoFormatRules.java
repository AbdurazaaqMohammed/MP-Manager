package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Pure string formatting rules for the APK info display.
 * Every method is copied verbatim from ApkInfoDialogs.java.
 * The class keeps no Android dependencies and imports nothing.
 */
public final class ApkInfoFormatRules {

    public static final ApkInfoFormatRules defaultInstance = new ApkInfoFormatRules();

    /** Upper bound copied from ApkInfoDialogs.MAX_PLUGIN_MESSAGE_CHARS (line 1755). */
    public static final int MAX_PLUGIN_MESSAGE_CHARS = 512;

    private ApkInfoFormatRules() {
    }

    /**
     * Verbatim from ApkInfoDialogs.boundedPluginMessage, lines 1758-1767.
     * Clamps plugin-supplied result text before any display.
     */
    public String boundedPluginMessage(String message) {
        if (message == null) return "";
        try {
            if (message.length() > MAX_PLUGIN_MESSAGE_CHARS) {
                return message.substring(0, MAX_PLUGIN_MESSAGE_CHARS);
            }
        } catch (Exception ignored) {
        }
        return message;
    }

    /**
     * Verbatim from ApkInfoDialogs lines 1983-1985 (version name plus version code).
     * The original calls TextUtils.isEmpty(versionName); the equivalent
     * null-or-length check replaces that Android call. unsetLabel replaces
     * context.getString(R.string.version_name_unset) and is passed in by the caller.
     */
    public String versionDisplay(String versionName, long versionCode, String unsetLabel) {
        return (versionName == null || versionName.isEmpty() ? unsetLabel : versionName)
                + (versionCode > 0 ? " (" + versionCode + ")" : "");
    }

    /**
     * Verbatim from ApkInfoDialogs line 1970 (installed version row in the
     * comparison builder: append(instVerName).append(" (").append(String.valueOf(instVerCode)).append(")")).
     */
    public String installedVersionDisplay(String instVerName, long instVerCode) {
        return instVerName + " (" + String.valueOf(instVerCode) + ")";
    }

    /**
     * Verbatim from ApkInfoDialogs lines 510 and 517 (architecture suffix of a
     * native library display row: libDisplay.get(x).substring(libDisplay.get(x).indexOf('['))).
     */
    public String archSuffix(String libDisplayEntry) {
        return libDisplayEntry.substring(libDisplayEntry.indexOf('['));
    }

    /**
     * Verbatim from ApkInfoDialogs lines 1240-1242 (unique output name on a
     * file name collision). The original uses (++i) inside a while loop;
     * index is the already incremented counter value passed in by the caller.
     */
    public String dedupeOutputName(String outName, int index) {
        int d = outName.lastIndexOf('.');
        return (d > 0 ? outName.substring(0, d) : outName) + "_" + index + (d > 0 ? outName.substring(d) : "");
    }

    /**
     * Verbatim from ApkInfoDialogs lines 2032-2033 (protection row prefix).
     * notFoundLabel replaces context.getString(R.string.protection_not_found)
     * and is passed in by the caller.
     */
    public String protectionSummary(boolean protectedApk, String summary, String notFoundLabel) {
        return protectedApk ? "\u26A0\uFE0F " + summary : notFoundLabel;
    }
}
