package io.github.abdurazaaqmohammed.data.prefs;

import java.util.List;

import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarButtonId;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItem;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItemRules;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarKind;

/**
 * Compatibility facade for the pure bottom-bar item rules.
 * Model types and rules live in domain.settings.navigation.
 */
public final class BottomBarItems {

    public static final String PREF_KEY = "bottom_bar_primary_buttons";
    public static final String V2_RESET_PROMPTED_KEY = "bottom_bar_v2_reset_prompted";
    public static final int MAX_BUTTONS = BottomBarItemRules.MAX_BUTTONS;
    public static final List<String> FILE_ACTION_IDS = BottomBarItemRules.FILE_ACTION_IDS;
    public static final List<String> RIGHT_ACTION_IDS = BottomBarItemRules.RIGHT_ACTION_IDS;
    public static final List<String> SELECTION_ACTION_IDS = BottomBarItemRules.SELECTION_ACTION_IDS;

    private BottomBarItems() {}

    public static List<BottomBarItem> defaults() {
        return BottomBarItemRules.defaults();
    }

    public static String navId(BottomBarButtonId button) {
        return BottomBarItemRules.navId(button);
    }

    public static BottomBarButtonId navButton(String id) {
        return BottomBarItemRules.navButton(id);
    }

    public static boolean isKnownFileAction(String id) {
        return BottomBarItemRules.isKnownFileAction(id);
    }

    public static boolean isKnownRightAction(String id) {
        return BottomBarItemRules.isKnownRightAction(id);
    }

    public static boolean isKnownSelectionAction(String id) {
        return BottomBarItemRules.isKnownSelectionAction(id);
    }

    public static boolean isAllowedInNormalBar(BottomBarKind kind) {
        return BottomBarItemRules.isAllowedInNormalBar(kind);
    }

    public static boolean isAllowedInSelectionBar(BottomBarKind kind) {
        return BottomBarItemRules.isAllowedInSelectionBar(kind);
    }

    public static boolean needsLegacyResetPrompt(boolean alreadyPrompted,
                                                 boolean hasCustomNormalPref,
                                                 boolean hasCustomShortcut) {
        return BottomBarItemRules.needsLegacyResetPrompt(
                alreadyPrompted, hasCustomNormalPref, hasCustomShortcut);
    }

    public static boolean isKnownLeftPayload(String id) {
        return BottomBarItemRules.isKnownLeftPayload(id);
    }

    public static List<BottomBarItem> parse(String raw) {
        return BottomBarItemRules.parse(raw);
    }

    public static BottomBarItem parseItem(String rawValue) {
        return BottomBarItemRules.parseItem(rawValue);
    }

    public static String serialize(List<BottomBarItem> items) {
        return BottomBarItemRules.serialize(items);
    }

    public static boolean isDefault(List<BottomBarItem> items) {
        return BottomBarItemRules.isDefault(items);
    }
}
