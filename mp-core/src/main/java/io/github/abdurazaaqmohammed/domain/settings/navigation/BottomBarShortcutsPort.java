package io.github.abdurazaaqmohammed.domain.settings.navigation;

/**
 * Persistence and pure-rule port for bottom bar long-press shortcuts.
 * Implementations live in data.
 */
public interface BottomBarShortcutsPort {

    String RIGHT_EXPAND_PAYLOAD = BottomBarShortcutRules.RIGHT_EXPAND_PAYLOAD;
    String LEFT_EXPAND_PAYLOAD = BottomBarShortcutRules.LEFT_EXPAND_PAYLOAD;
    String LEFT_TOOL_PREFIX = BottomBarShortcutRules.LEFT_TOOL_PREFIX;
    String LEFT_STORAGE_PREFIX = BottomBarShortcutRules.LEFT_STORAGE_PREFIX;
    String LEFT_BOOKMARK_PREFIX = BottomBarShortcutRules.LEFT_BOOKMARK_PREFIX;
    String LEFT_PIN_PREFIX = BottomBarShortcutRules.LEFT_PIN_PREFIX;
    String DYNAMIC_NORMAL_PREFIX = BottomBarShortcutRules.DYNAMIC_NORMAL_PREFIX;
    String SELECTION_SHORTCUT_PREFIX = BottomBarShortcutRules.SELECTION_SHORTCUT_PREFIX;
    BottomBarShortcutTarget DEFAULT_TARGET = BottomBarShortcutRules.DEFAULT_TARGET;

    BottomBarShortcutTarget getTarget(BottomBarButtonId button);

    BottomBarShortcutTarget getTarget(BottomBarItem item);

    boolean hasCustom(BottomBarButtonId button);

    boolean hasCustom(BottomBarItem item);

    boolean hasAnyCustom();

    void setTarget(BottomBarButtonId button, BottomBarShortcutCategory category, String payload);

    void setTarget(BottomBarItem item, BottomBarShortcutCategory category, String payload);

    void clearTarget(BottomBarButtonId button);

    void clearTarget(BottomBarItem item);

    void resetAll();

    BottomBarItem getSelectionTarget(BottomBarItem slotItem);

    void setSelectionTarget(BottomBarItem slotItem, BottomBarItem target);

    void clearSelectionTarget(BottomBarItem slotItem);

    boolean hasAnyCustomSelection();

    void resetAllSelection();

    default String encode(BottomBarShortcutCategory category, String payload) {
        return BottomBarShortcutRules.defaultInstance.encode(category, payload);
    }

    default BottomBarShortcutTarget decode(String raw) {
        return BottomBarShortcutRules.defaultInstance.decode(raw);
    }

    default String stripLeftPrefix(String payload, String subPrefix) {
        return BottomBarShortcutRules.defaultInstance.stripLeftPrefix(payload, subPrefix);
    }

    default String prefKeyForNormalItem(BottomBarItem item) {
        return BottomBarShortcutRules.defaultInstance.prefKeyForNormalItem(item);
    }

    default String prefKeyForSelectionItem(BottomBarItem item) {
        return BottomBarShortcutRules.defaultInstance.prefKeyForSelectionItem(item);
    }

    default String encodeSelectionTarget(BottomBarItem target) {
        return BottomBarShortcutRules.defaultInstance.encodeSelectionTarget(target);
    }

    default BottomBarItem decodeSelectionTarget(String raw) {
        return BottomBarShortcutRules.defaultInstance.decodeSelectionTarget(raw);
    }

    default boolean matchesFilter(BottomBarShortcutCategory itemCategory,
                                  BottomBarShortcutCategory selectedFilter,
                                  String title,
                                  String subtitle,
                                  String query) {
        return BottomBarShortcutRules.defaultInstance.matchesFilter(
                itemCategory, selectedFilter, title, subtitle, query);
    }
}
