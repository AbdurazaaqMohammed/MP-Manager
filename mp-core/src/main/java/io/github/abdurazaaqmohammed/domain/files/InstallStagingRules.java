package io.github.abdurazaaqmohammed.domain.files;

import java.io.File;
import java.util.regex.Pattern;

/**
 * Pure rules for leftover install staging.
 * Covers the Shizuku staging directories in the app caches and the APK
 * copies that the root and Shizuku transports push to /data/local/tmp.
 */
public final class InstallStagingRules {

    /** Name prefix of the Shizuku staging directories in the app caches. */
    public static final String STAGE_DIR_PREFIX = "shizuku_install_";

    /**
     * Matches this app's install copies in /data/local/tmp:
     * {@code _mp<32 hex>_<n>.apk} from the Shizuku transport and
     * {@code _mp<1-10 digits>_<n>.apk} from the root transport.
     */
    private static final Pattern SHELL_TMP_APK = Pattern.compile(
            "_mp[0-9A-Za-z]{1,32}_\\d+\\.apk");

    private InstallStagingRules() {
    }

    /** True when a cache entry is a Shizuku install staging directory. */
    public static boolean isShizukuStageDir(File entry) {
        return entry != null && entry.getName().startsWith(STAGE_DIR_PREFIX);
    }

    /** True when a cache entry is a Shizuku staging directory older than maxAgeMs. */
    public static boolean isStaleShizukuStageDir(File entry, long now, long maxAgeMs) {
        return isShizukuStageDir(entry) && now - entry.lastModified() > maxAgeMs;
    }

    /**
     * True when a /data/local/tmp file name is a leftover install copy from
     * this app. Also covers the legacy names that the root cleanup targets:
     * {@code _split_<n>.apk} and {@code _install.apk}.
     */
    public static boolean isInstallTmpApkName(String name) {
        if (name == null) return false;
        if (SHELL_TMP_APK.matcher(name).matches()) return true;
        if ("_install.apk".equals(name)) return true;
        return name.startsWith("_split_") && name.endsWith(".apk");
    }
}
