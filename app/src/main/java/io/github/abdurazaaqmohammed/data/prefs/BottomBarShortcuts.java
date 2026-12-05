package io.github.abdurazaaqmohammed.data.prefs;

import java.util.Locale;

/**
 * Pure-Java data model, wire encoding, and filter matching for custom long-press
 * shortcuts assigned to the 5 bottom-bar navigation/action buttons.
 */
public final class BottomBarShortcuts {

    /** Preference-key prefix constants and the 5 customizable bottom buttons. */
    public enum ButtonId {
        BACK("bottom_shortcut_back"),
        FORWARD("bottom_shortcut_forward"),
        ADD("bottom_shortcut_add"),
        SYNC("bottom_shortcut_sync"),
        UP("bottom_shortcut_up");

        public final String prefKey;

        ButtonId(String prefKey) {
            this.prefKey = prefKey;
        }

        public static ButtonId fromPrefKey(String prefKey) {
            if (prefKey == null) return null;
            for (ButtonId id : values()) {
                if (id.prefKey.equals(prefKey)) return id;
            }
            return null;
        }
    }

    /** Source menu categories selectable as custom long-press actions. */
    public enum Category {
        DEFAULT(""),
        RIGHT_MENU("right:"),
        LEFT_MENU("left:");

        public final String prefix;

        Category(String prefix) {
            this.prefix = prefix;
        }
    }

    /** Special drawer-expand payloads offered at the top of Right/Left menu catalogs. */
    public static final String RIGHT_EXPAND_PAYLOAD = "expand_right_menu";
    public static final String LEFT_EXPAND_PAYLOAD = "expand_left_menu";

    /** Sub-type prefixes nested inside {@link Category#LEFT_MENU} payloads. */
    public static final String LEFT_TOOL_PREFIX = "tool:";
    public static final String LEFT_STORAGE_PREFIX = "storage:";
    public static final String LEFT_BOOKMARK_PREFIX = "bookmark:";
    public static final String LEFT_PIN_PREFIX = "pin:";

    public record ShortcutTarget(Category category, String payload, String rawValue) {
        public boolean isCustom() {
            return category != null
                    && category != Category.DEFAULT
                    && payload != null
                    && !payload.isEmpty();
        }
    }

    public static final ShortcutTarget DEFAULT_TARGET =
            new ShortcutTarget(Category.DEFAULT, "", "");

    private BottomBarShortcuts() {}

    /** Encodes a category + payload pair for SharedPreferences storage, or null for default. */
    public static String encode(Category category, String payload) {
        if (category == null || category == Category.DEFAULT || payload == null) return null;
        String trimmed = payload.trim();
        if (trimmed.isEmpty()) return null;
        return category.prefix + trimmed;
    }

    /** Decodes a persisted shortcut string back into a typed target (defaults safely). */
    public static ShortcutTarget decode(String raw) {
        if (raw == null || raw.isEmpty()) return DEFAULT_TARGET;
        for (Category c : Category.values()) {
            if (c == Category.DEFAULT) continue;
            if (raw.startsWith(c.prefix)) {
                String payload = raw.substring(c.prefix.length()).trim();
                if (payload.isEmpty()) return DEFAULT_TARGET;
                return new ShortcutTarget(c, payload, c.prefix + payload);
            }
        }
        return DEFAULT_TARGET;
    }

    /** Helper to strip a known Left-Menu sub-prefix; returns null if prefix doesn't match. */
    public static String stripLeftPrefix(String payload, String subPrefix) {
        if (payload == null || subPrefix == null || !payload.startsWith(subPrefix)) return null;
        String rest = payload.substring(subPrefix.length()).trim();
        return rest.isEmpty() ? null : rest;
    }

    /** Prefix for dynamic custom normal-bar button long-press shortcuts (`nav:` keeps ButtonId keys). */
    public static final String DYNAMIC_NORMAL_PREFIX = "bottom_shortcut_item_";

    /** Prefix for selection-bar button long-press shortcuts. */
    public static final String SELECTION_SHORTCUT_PREFIX = "bottom_selection_shortcut_";

    /** SharedPreferences key for a normal-bar item's long-press target. */
    public static String prefKeyForNormalItem(BottomBarItems.Item item) {
        if (item == null) return null;
        if (item.isNav()) {
            ButtonId button = BottomBarItems.navButton(item.id());
            if (button != null) return button.prefKey;
        }
        return DYNAMIC_NORMAL_PREFIX + item.rawValue();
    }

    /** SharedPreferences key for a selection-bar item's long-press target. */
    public static String prefKeyForSelectionItem(BottomBarItems.Item item) {
        if (item == null) return null;
        return SELECTION_SHORTCUT_PREFIX + item.rawValue();
    }

    /** Encodes a selection-bar long-press target, or null for default tooltip/omitted menu. */
    public static String encodeSelectionTarget(BottomBarItems.Item target) {
        if (target == null || !BottomBarItems.isAllowedInSelectionBar(target.kind())) return null;
        return target.rawValue();
    }

    /** Decodes a persisted selection-bar long-press target, or null if default/invalid. */
    public static BottomBarItems.Item decodeSelectionTarget(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        BottomBarItems.Item parsed = BottomBarItems.parseItem(raw.trim());
        if (parsed == null || !BottomBarItems.isAllowedInSelectionBar(parsed.kind())) return null;
        return parsed;
    }

    /**
     * Evaluates whether a catalog entry matches the selected filter chip and search text.
     * Pass {@code null} or {@link Category#DEFAULT} for {@code selectedFilter} to match all categories.
     */
    public static boolean matchesFilter(Category itemCategory,
                                        Category selectedFilter,
                                        String title,
                                        String subtitle,
                                        String query) {
        if (itemCategory == null) return false;
        if (selectedFilter != null
                && selectedFilter != Category.DEFAULT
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
