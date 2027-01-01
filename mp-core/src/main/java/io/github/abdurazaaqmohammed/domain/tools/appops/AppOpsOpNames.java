package io.github.abdurazaaqmohammed.domain.tools.appops;

import java.util.Locale;

/**
 * AppOp op-name helpers.
 *
 * <p>Moved verbatim from
 * {@code feature/system/appops/AppOpsEngine.java:844-862} (bake rows 48-49);
 * bodies are unchanged except that the methods are public so the feature
 * layer can reach them across packages.
 */
public final class AppOpsOpNames {

    private AppOpsOpNames() {}

    /**
     * Turns an op identifier into a readable phrase by splitting on
     * underscores, lowercasing every word, and capitalizing the first
     * word: {@code RUN_IN_BACKGROUND} becomes "Run in background". This is
     * the honest last-resort description for ops missing from the
     * dictionary; it is identifier-derived text and stays untranslated.
     */
    public static String humanizeOpKey(String opKey) {
        if (opKey == null || opKey.isEmpty()) return opKey;
        String[] words = opKey.toLowerCase(Locale.ROOT).split("_+");
        StringBuilder out = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) continue;
            if (out.length() > 0) {
                out.append(' ').append(word);
            } else {
                out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
        }
        return out.length() > 0 ? out.toString() : opKey;
    }

    public static String mapPermToOp(String simplePermName) {
        if ("POST_NOTIFICATIONS".equals(simplePermName)) return "POST_NOTIFICATION";
        if ("ACCESS_COARSE_LOCATION".equals(simplePermName)) return "COARSE_LOCATION";
        if ("ACCESS_FINE_LOCATION".equals(simplePermName)) return "FINE_LOCATION";
        return simplePermName;
    }
}