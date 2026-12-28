package io.github.abdurazaaqmohammed.data.prefs;

import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItem;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutCategory;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutRules;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutTarget;

/**
 * Compatibility facade for the pure bottom-bar shortcut rules.
 * Model types and rules live in domain.settings.navigation.
 */
public final class BottomBarShortcuts {

    public static final String RIGHT_EXPAND_PAYLOAD = BottomBarShortcutRules.RIGHT_EXPAND_PAYLOAD;
    public static final String LEFT_EXPAND_PAYLOAD = BottomBarShortcutRules.LEFT_EXPAND_PAYLOAD;
    public static final String LEFT_TOOL_PREFIX = BottomBarShortcutRules.LEFT_TOOL_PREFIX;
    public static final String LEFT_STORAGE_PREFIX = BottomBarShortcutRules.LEFT_STORAGE_PREFIX;
    public static final String LEFT_BOOKMARK_PREFIX = BottomBarShortcutRules.LEFT_BOOKMARK_PREFIX;
    public static final String LEFT_PIN_PREFIX = BottomBarShortcutRules.LEFT_PIN_PREFIX;
    public static final String DYNAMIC_NORMAL_PREFIX = BottomBarShortcutRules.DYNAMIC_NORMAL_PREFIX;
    public static final String SELECTION_SHORTCUT_PREFIX = BottomBarShortcutRules.SELECTION_SHORTCUT_PREFIX;
    public static final BottomBarShortcutTarget DEFAULT_TARGET = BottomBarShortcutRules.DEFAULT_TARGET;

    private BottomBarShortcuts() {}

    public static String encode(BottomBarShortcutCategory category, String payload) {
        return BottomBarShortcutRules.encode(category, payload);
    }

    public static BottomBarShortcutTarget decode(String raw) {
        return BottomBarShortcutRules.decode(raw);
    }

    public static String stripLeftPrefix(String payload, String subPrefix) {
        return BottomBarShortcutRules.stripLeftPrefix(payload, subPrefix);
    }

    public static String prefKeyForNormalItem(BottomBarItem item) {
        return BottomBarShortcutRules.prefKeyForNormalItem(item);
    }

    public static String prefKeyForSelectionItem(BottomBarItem item) {
        return BottomBarShortcutRules.prefKeyForSelectionItem(item);
    }

    public static String encodeSelectionTarget(BottomBarItem target) {
        return BottomBarShortcutRules.encodeSelectionTarget(target);
    }

    public static BottomBarItem decodeSelectionTarget(String raw) {
        return BottomBarShortcutRules.decodeSelectionTarget(raw);
    }

    public static boolean matchesFilter(BottomBarShortcutCategory itemCategory,
                                        BottomBarShortcutCategory selectedFilter,
                                        String title,
                                        String subtitle,
                                        String query) {
        return BottomBarShortcutRules.matchesFilter(
                itemCategory, selectedFilter, title, subtitle, query);
    }
}
