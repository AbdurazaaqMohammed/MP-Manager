package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Regex rule detection for optimize file filters.
 * The class keeps no Android dependencies and imports nothing.
 */
public final class RegexRuleHelper {

    private RegexRuleHelper() {
    }

    /**
     * Verbatim from ui.apk.ApkOptimizeDialog.regexRuleBody, lines 366-386.
     * Mirror the rule detection in RepackUtil.
     */
    public static String regexRuleBody(String entry) {
        if (entry == null || entry.startsWith("assets/")) return null;
        if (entry.startsWith("re:")) return entry.substring(3);
        if (entry.startsWith("*") && !hasNonStarRegexSyntax(entry)) return null;
        return containsRegexSyntax(entry) ? entry : null;
    }

    private static boolean containsRegexSyntax(String fd) {
        for (int i = 0; i < fd.length(); i++) {
            if ("\\[](){}*+?|^$".indexOf(fd.charAt(i)) >= 0) return true;
        }
        return false;
    }

    private static boolean hasNonStarRegexSyntax(String fd) {
        for (int i = 0; i < fd.length(); i++) {
            if ("\\[](){}+?|^$".indexOf(fd.charAt(i)) >= 0) return true;
        }
        return false;
    }
}