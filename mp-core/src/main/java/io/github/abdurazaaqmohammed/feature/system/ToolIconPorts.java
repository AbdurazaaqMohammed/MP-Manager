package io.github.abdurazaaqmohammed.feature.system;

import java.util.Map;

/**
 * Static access point that binds the UI icon and category maps into :mp-core.
 * The application shell binds the maps at startup. Lookups of an absent key
 * return 0, so callers keep a safe default instead of failing.
 */
public final class ToolIconPorts {

    private static volatile Map<String, Integer> iconRes;
    private static volatile Map<String, Integer> categoryRes;
    private static volatile Map<String, Integer> titleRes;
    private static volatile Map<String, Integer> subtitleRes;

    private ToolIconPorts() {}

    /** Installs the icon, category, title, and subtitle maps. Call this from the application shell. */
    public static void bind(Map<String, Integer> iconRes, Map<String, Integer> categoryRes,
            Map<String, Integer> titleRes, Map<String, Integer> subtitleRes) {
        ToolIconPorts.iconRes = iconRes;
        ToolIconPorts.categoryRes = categoryRes;
        ToolIconPorts.titleRes = titleRes;
        ToolIconPorts.subtitleRes = subtitleRes;
    }

    /** Resolves a semantic icon key to a drawable resource id, or 0 when absent. */
    public static int res(String key) {
        Map<String, Integer> m = iconRes;
        if (m == null) return 0;
        Integer value = m.get(key);
        return value == null ? 0 : value;
    }

    /** Resolves a semantic category key to a string resource id, or 0 when absent. */
    public static int category(String key) {
        Map<String, Integer> m = categoryRes;
        if (m == null) return 0;
        Integer value = m.get(key);
        return value == null ? 0 : value;
    }

    /** Resolves a semantic title key to a string resource id, or 0 when absent. */
    public static int title(String key) {
        Map<String, Integer> m = titleRes;
        if (m == null) return 0;
        Integer value = m.get(key);
        return value == null ? 0 : value;
    }

    /** Resolves a semantic subtitle key to a string resource id, or 0 when absent. */
    public static int subtitle(String key) {
        Map<String, Integer> m = subtitleRes;
        if (m == null) return 0;
        Integer value = m.get(key);
        return value == null ? 0 : value;
    }
}