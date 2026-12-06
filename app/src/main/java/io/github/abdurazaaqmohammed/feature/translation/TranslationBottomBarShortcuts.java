package io.github.abdurazaaqmohammed.feature.translation;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Manages customizable long-press actions for the 5 bottom-bar buttons in Translation Mode.
 */
public final class TranslationBottomBarShortcuts {

    private static final String PREFS_NAME = "translation_bottom_bar_lp";
    private static final String KEY_PREFIX = "slot_";

    public static final String SLOT_SELECT_ALL = "btn_select_all";
    public static final String SLOT_INVERT = "btn_invert";
    public static final String SLOT_TRANSLATE = "btn_translate";
    public static final String SLOT_JUMP = "btn_jump";
    public static final String SLOT_UNTRANSLATED = "btn_untranslated";

    public static final String ACTION_HINT = "hint";
    public static final String ACTION_SAVE = "save";
    public static final String ACTION_SAVE_DICTIONARY = "save_dictionary";
    public static final String ACTION_DICTIONARY_MANAGER = "dictionary_manager";
    public static final String ACTION_FILTER = "filter";
    public static final String ACTION_REPLACE = "replace";
    public static final String ACTION_CHECK = "check";
    public static final String ACTION_LANGUAGE = "language";
    public static final String ACTION_MINIMIZE = "minimize";
    public static final String ACTION_CLEAR_FILTER = "clear_filter";
    public static final String ACTION_CLEAR_SELECTION = "clear_selection";
    public static final String ACTION_JUMP_FIRST_UNTRANSLATED = "jump_first_untranslated";
    public static final String ACTION_TOGGLE_NOISE_FILTER = "toggle_noise_filter";
    public static final String ACTION_CUSTOMIZE = "customize";
    public static final String ACTION_EXIT = "exit";

    private static final List<String> SLOTS = Collections.unmodifiableList(Arrays.asList(
            SLOT_SELECT_ALL,
            SLOT_INVERT,
            SLOT_TRANSLATE,
            SLOT_JUMP,
            SLOT_UNTRANSLATED
    ));

    private static final List<String> ACTIONS = Collections.unmodifiableList(Arrays.asList(
            ACTION_HINT,
            ACTION_SAVE,
            ACTION_SAVE_DICTIONARY,
            ACTION_DICTIONARY_MANAGER,
            ACTION_FILTER,
            ACTION_REPLACE,
            ACTION_CHECK,
            ACTION_LANGUAGE,
            ACTION_MINIMIZE,
            ACTION_CLEAR_FILTER,
            ACTION_CLEAR_SELECTION,
            ACTION_JUMP_FIRST_UNTRANSLATED,
            ACTION_TOGGLE_NOISE_FILTER,
            ACTION_CUSTOMIZE,
            ACTION_EXIT
    ));

    private TranslationBottomBarShortcuts() {
    }

    public static List<String> allSlots() {
        return SLOTS;
    }

    public static List<String> allActions() {
        return ACTIONS;
    }

    public static boolean isValidSlot(String slotKey) {
        return slotKey != null && SLOTS.contains(slotKey);
    }

    public static String normalizeAction(String raw) {
        if (raw == null) return ACTION_HINT;
        return ACTIONS.contains(raw) ? raw : ACTION_HINT;
    }

    public static String getAction(Context context, String slotKey) {
        if (context == null || !isValidSlot(slotKey)) return ACTION_HINT;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return normalizeAction(prefs.getString(KEY_PREFIX + slotKey, ACTION_HINT));
    }

    public static void setAction(Context context, String slotKey, String actionId) {
        if (context == null || !isValidSlot(slotKey)) return;
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PREFIX + slotKey, normalizeAction(actionId))
                .apply();
    }

    public static void resetAll(Context context) {
        if (context == null) return;
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply();
    }
}
