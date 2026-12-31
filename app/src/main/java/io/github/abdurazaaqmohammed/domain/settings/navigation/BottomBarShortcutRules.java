package io.github.abdurazaaqmohammed.domain.settings.navigation;

import java.util.Locale;

/** Pure-Java wire encoding and filter rules for bottom bar long-press shortcuts. */
public final class BottomBarShortcutRules {

    /** Special drawer-expand payloads offered at the top of right and left menu catalogs. */
    public static final String RIGHT_EXPAND_PAYLOAD = "expand_right_menu";
    public static final String LEFT_EXPAND_PAYLOAD = "expand_left_menu";

    /** Sub-type prefixes nested inside left-menu payloads. */
    public static final String LEFT_TOOL_PREFIX = "tool:";
    public static final String LEFT_STORAGE_PREFIX = "storage:";
    public static final String LEFT_BOOKMARK_PREFIX = "bookmark:";
    public static final String LEFT_PIN_PREFIX = "pin:";

    /** Prefix for dynamic custom normal-bar button long-press shortcuts. */
    public static final String DYNAMIC_NORMAL_PREFIX = "bottom_shortcut_item_";

    /** Prefix for selection-bar button long-press shortcuts. */
    public static final String SELECTION_SHORTCUT_PREFIX = "bottom_selection_shortcut_";

    public static final BottomBarShortcutTarget DEFAULT_TARGET =
            new BottomBarShortcutTarget(BottomBarShortcutCategory.DEFAULT, "", "");

    private BottomBarShortcutRules() {}

    /** Sanctioned instance door for ui callers (arch static-call gate). */
    public static final BottomBarShortcutRules defaultInstance = new BottomBarShortcutRules();

    /** Encodes a category and payload pair, or null for default. */
    public String encode(BottomBarShortcutCategory category, String payload) {
        if (category == null || category == BottomBarShortcutCategory.DEFAULT || payload == null) return null;
        String trimmed = payload.trim();
        if (trimmed.isEmpty()) return null;
        return category.prefix + trimmed;
    }

    /** Decodes a persisted shortcut string back into a typed target. */
    public BottomBarShortcutTarget decode(String raw) {
        if (raw == null || raw.isEmpty()) return DEFAULT_TARGET;
        for (BottomBarShortcutCategory c : BottomBarShortcutCategory.values()) {
            if (c == BottomBarShortcutCategory.DEFAULT) continue;
            if (raw.startsWith(c.prefix)) {
                String payload = raw.substring(c.prefix.length()).trim();
                if (payload.isEmpty()) return DEFAULT_TARGET;
                return new BottomBarShortcutTarget(c, payload, c.prefix + payload);
            }
        }
        return DEFAULT_TARGET;
    }

    /** Strips a known left-menu sub-prefix, or returns null if the prefix does not match. */
    public String stripLeftPrefix(String payload, String subPrefix) {
        if (payload == null || subPrefix == null || !payload.startsWith(subPrefix)) return null;
        String rest = payload.substring(subPrefix.length()).trim();
        return rest.isEmpty() ? null : rest;
    }

    /** Preference key for a normal-bar item long-press target. */
    public String prefKeyForNormalItem(BottomBarItem item) {
        if (item == null) return null;
        if (item.isNav()) {
            BottomBarButtonId button = BottomBarItemRules.defaultInstance.navButton(item.id());
            if (button != null) return button.prefKey;
        }
        return DYNAMIC_NORMAL_PREFIX + item.rawValue();
    }

    /** Preference key for a selection-bar item long-press target. */
    public String prefKeyForSelectionItem(BottomBarItem item) {
        if (item == null) return null;
        return SELECTION_SHORTCUT_PREFIX + item.rawValue();
    }

    /** Encodes a selection-bar long-press target, or null for default. */
    public String encodeSelectionTarget(BottomBarItem target) {
        if (target == null || !BottomBarItemRules.defaultInstance.isAllowedInSelectionBar(target.kind())) return null;
        return target.rawValue();
    }

    /** Decodes a persisted selection-bar long-press target, or null if default or invalid. */
    public BottomBarItem decodeSelectionTarget(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        BottomBarItem parsed = BottomBarItemRules.defaultInstance.parseItem(raw.trim());
        if (parsed == null || !BottomBarItemRules.defaultInstance.isAllowedInSelectionBar(parsed.kind())) return null;
        return parsed;
    }

    /** Evaluates whether a catalog entry matches the selected filter and search text. */
    public boolean matchesFilter(BottomBarShortcutCategory itemCategory,
                                        BottomBarShortcutCategory selectedFilter,
                                        String title,
                                        String subtitle,
                                        String query) {
        if (itemCategory == null) return false;
        if (selectedFilter != null
                && selectedFilter != BottomBarShortcutCategory.DEFAULT
                && itemCategory != selectedFilter) {
            return false;
        }
        if (query == null) return true;
        String q = query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return true;
        if (title != null && title.toLowerCase(Locale.ROOT).contains(q)) return true;
        return subtitle != null && subtitle.toLowerCase(Locale.ROOT).contains(q);
    }
}
