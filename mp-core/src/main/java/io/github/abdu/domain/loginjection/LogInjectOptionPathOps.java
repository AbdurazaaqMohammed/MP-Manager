// LogInjector option, path and selection helpers. Bodies move verbatim from LogInjector.
package io.github.abdu.domain.loginjection;

import io.github.abdu.domain.apk.LogFilterRules;

public final class LogInjectOptionPathOps {
    public static String logLevel(String level) {
        return LogFilterRules.defaultInstance.logLevel(level);
    }

    public static String normalizeOutputMode(String mode) {
        return LogFilterRules.defaultInstance.normalizeOutputMode(mode);
    }

    public static String normalizeLogPath(String pathTemplate) {
        return LogFilterRules.defaultInstance.normalizeLogPath(pathTemplate);
    }

    public static String sanitizePackageName(String pkg) {
        return LogFilterRules.defaultInstance.sanitizePackageName(pkg);
    }

    public static String previewLogPath(String template, String pkg) {
        return LogFilterRules.defaultInstance.previewLogPath(template, pkg);
    }

    public static String previewFallbackPath(String pkg) {
        return "/sdcard/Android/data/" + sanitizePackageName(pkg) + "/files/mp_logs/<timestamp>.log";
    }

    public static String copyableLogPath(String resolvedPath) {
        return LogFilterRules.defaultInstance.copyableLogPath(resolvedPath);
    }

    /** True when both option sets select the same candidate classes. */
    public static boolean sameSelection(LogInjector.Options a, LogInjector.Options b) {
        return a.includeConstructors == b.includeConstructors
                && a.includeStaticInitializers == b.includeStaticInitializers
                && a.skipLibraries == b.skipLibraries
                && a.includeSynthetic == b.includeSynthetic;
    }

}
