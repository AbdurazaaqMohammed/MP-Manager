package io.github.abdurazaaqmohammed.domain.settings.navigation;

import java.util.List;

/**
 * Persistence and pure-rule port for bottom bar button lists and overflow mode.
 * Implementations live in data. Pass {@code selectionBar = true} for the selection bar.
 */
public interface BottomBarItemsPort {

    String PREF_KEY = "bottom_bar_primary_buttons";
    String V2_RESET_PROMPTED_KEY = "bottom_bar_v2_reset_prompted";
    int MAX_BUTTONS = BottomBarItemRules.MAX_BUTTONS;
    List<String> FILE_ACTION_IDS = BottomBarItemRules.FILE_ACTION_IDS;
    List<String> RIGHT_ACTION_IDS = BottomBarItemRules.RIGHT_ACTION_IDS;
    List<String> SELECTION_ACTION_IDS = BottomBarItemRules.SELECTION_ACTION_IDS;

    /** Loads the configured items for the normal or selection bar. */
    List<BottomBarItem> load(boolean selectionBar);

    /** Saves the items, removing the stored value when it matches defaults. */
    void save(boolean selectionBar, List<BottomBarItem> items);

    /** Removes stored items and resets the matching long-press shortcuts. */
    void reset(boolean selectionBar);

    BottomBarOverflowMode loadOverflowMode();

    void saveOverflowMode(BottomBarOverflowMode mode);

    /** Stored-state check for the legacy bottom bar reset prompt. */
    boolean needsLegacyResetPrompt();

    void markLegacyResetPromptHandled();

    void resetLegacyAndMarkHandled();

    default List<BottomBarItem> defaults() {
        return BottomBarItemRules.defaultInstance.defaults();
    }

    default List<BottomBarItem> selectionDefaults() {
        return SelectionBarItems.defaults();
    }

    default String navId(BottomBarButtonId button) {
        return BottomBarItemRules.defaultInstance.navId(button);
    }

    default BottomBarButtonId navButton(String id) {
        return BottomBarItemRules.defaultInstance.navButton(id);
    }

    default boolean isKnownFileAction(String id) {
        return BottomBarItemRules.defaultInstance.isKnownFileAction(id);
    }

    default boolean isKnownRightAction(String id) {
        return BottomBarItemRules.defaultInstance.isKnownRightAction(id);
    }

    default boolean isKnownSelectionAction(String id) {
        return BottomBarItemRules.defaultInstance.isKnownSelectionAction(id);
    }

    default boolean isAllowedInNormalBar(BottomBarKind kind) {
        return BottomBarItemRules.defaultInstance.isAllowedInNormalBar(kind);
    }

    default boolean isAllowedInSelectionBar(BottomBarKind kind) {
        return BottomBarItemRules.defaultInstance.isAllowedInSelectionBar(kind);
    }

    default boolean needsLegacyResetPrompt(boolean alreadyPrompted,
                                           boolean hasCustomNormalPref,
                                           boolean hasCustomShortcut) {
        return BottomBarItemRules.defaultInstance.needsLegacyResetPrompt(
                alreadyPrompted, hasCustomNormalPref, hasCustomShortcut);
    }

    default boolean isKnownLeftPayload(String id) {
        return BottomBarItemRules.defaultInstance.isKnownLeftPayload(id);
    }

    default List<BottomBarItem> parse(String raw) {
        return BottomBarItemRules.defaultInstance.parse(raw);
    }

    default BottomBarItem parseItem(String rawValue) {
        return BottomBarItemRules.defaultInstance.parseItem(rawValue);
    }

    default String serialize(List<BottomBarItem> items) {
        return BottomBarItemRules.defaultInstance.serialize(items);
    }

    default boolean isDefault(List<BottomBarItem> items) {
        return BottomBarItemRules.defaultInstance.isDefault(items);
    }

    default List<BottomBarItem> parse(boolean selectionBar, String raw) {
        return selectionBar ? SelectionBarItems.parse(raw) : BottomBarItemRules.defaultInstance.parse(raw);
    }

    default String serialize(boolean selectionBar, List<BottomBarItem> items) {
        return selectionBar ? SelectionBarItems.serialize(items) : BottomBarItemRules.defaultInstance.serialize(items);
    }

    default boolean isDefault(boolean selectionBar, List<BottomBarItem> items) {
        return selectionBar ? SelectionBarItems.isDefault(items) : BottomBarItemRules.defaultInstance.isDefault(items);
    }
}
