package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Pure string rules for log tags, log levels, and output paths.
 * Every method body matches LogInjector in the apk package, word for word.
 * The class holds no state and uses no platform types.
 */
public final class LogFilterRules {

    public static final LogFilterRules defaultInstance = new LogFilterRules();

    public static final String OUTPUT_FILE_AND_LOGCAT = "both";
    public static final String OUTPUT_FILE_ONLY = "file";
    public static final String OUTPUT_LOGCAT_ONLY = "logcat";
    public static final String DEFAULT_LOG_PATH = "[SDCARD]/Download/MP_Logs/[PACKAGE]_[TIME].log";

    private LogFilterRules() {
    }

    /** Original: LogInjector.logLevel, line 180. */
    public String logLevel(String level) {
        if (level != null && level.length() == 1 && "vdiwe".indexOf(level.charAt(0)) >= 0) {
            return level;
        }
        return "d";
    }

    /** Original: LogInjector.normalizeOutputMode, line 237. */
    public String normalizeOutputMode(String mode) {
        if (OUTPUT_FILE_ONLY.equals(mode) || OUTPUT_LOGCAT_ONLY.equals(mode)) {
            return mode;
        }
        return OUTPUT_FILE_AND_LOGCAT;
    }

    /** Original: LogInjector.normalizeLogPath, line 244. */
    public String normalizeLogPath(String pathTemplate) {
        if (pathTemplate == null || pathTemplate.trim().isEmpty()) {
            return DEFAULT_LOG_PATH;
        }
        return pathTemplate.trim();
    }

    /** Original: LogInjector.sanitizePackageName, line 251. */
    public String sanitizePackageName(String pkg) {
        if (pkg == null) return "app";
        String cleaned = pkg.trim().replaceAll("[^a-zA-Z0-9._-]", "_");
        while (cleaned.startsWith(".")) cleaned = cleaned.substring(1);
        return cleaned.isEmpty() ? "app" : cleaned;
    }

    /** Original: LogInjector.previewLogPath, line 258. */
    public String previewLogPath(String template, String pkg) {
        String normalized = normalizeLogPath(template);
        String resolvedPkg = sanitizePackageName(pkg);
        return normalized
                .replace("[SDCARD]", "/sdcard")
                .replace("[PACKAGE]", resolvedPkg)
                .replace("[TIME]", "<timestamp>")
                .replace('\\', '/')
                .replace("//", "/");
    }

    /** Original: LogInjector.copyableLogPath, line 274. */
    public String copyableLogPath(String resolvedPath) {
        if (resolvedPath == null) return "";
        if (resolvedPath.contains("<timestamp>")) {
            int slash = resolvedPath.lastIndexOf('/');
            if (slash > 0) return resolvedPath.substring(0, slash);
        }
        return resolvedPath;
    }

    /** Original: LogInjector.logTag, line 2303. */
    public String logTag(String type) {
        String simple = prettyOwner(type);
        int dot = simple.lastIndexOf('.');
        if (dot >= 0) simple = simple.substring(dot + 1);
        String tag = "MP/" + simple;
        return tag.length() > 23 ? tag.substring(0, 23) : tag;
    }

    /** Original: LogInjector.prettyOwner, line 2275. Helper for logTag. */
    private static String prettyOwner(String type) {
        if (type.startsWith("L") && type.endsWith(";")) {
            return type.substring(1, type.length() - 1).replace('/', '.');
        }
        return type;
    }
}
