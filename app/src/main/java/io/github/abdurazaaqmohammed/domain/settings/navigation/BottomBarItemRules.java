package io.github.abdurazaaqmohammed.domain.settings.navigation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure-Java rules for the primary (tap) buttons of the bottom bar.
 * Missing or corrupt persisted strings fall back to the classic five buttons.
 */
public final class BottomBarItemRules {

    /** Hard limit for the configured primary buttons. */
    public static final int MAX_BUTTONS = 10;

    private static final String DELIMITER = "|";
    private static final String NAV_PREFIX = "nav:";
    private static final String FILE_PREFIX = "file:";
    private static final String SEL_PREFIX = "sel:";
    private static final String RIGHT_PREFIX = "right:";
    private static final String LEFT_PREFIX = "left:";

    /** File-menu actions that make sense as a persistent bottom-bar button. */
    public static final List<String> FILE_ACTION_IDS = Collections.unmodifiableList(Arrays.asList(
            "copy",
            "move",
            "rename",
            "delete",
            "compress",
            "share",
            "open_with",
            "properties",
            "bookmark",
            "pin_folder",
            "batch_chmod",
            "check",
            "cmd",
            "hide",
            "restore",
            "merge_split",
            "batch_sign",
            "batch_opt",
            "batch_install"
    ));

    private static final Set<String> FILE_ACTION_SET =
            Collections.unmodifiableSet(new HashSet<>(FILE_ACTION_IDS));

    /** Built-in right-menu actions plus drawer expansion. */
    public static final List<String> RIGHT_ACTION_IDS = Collections.unmodifiableList(Arrays.asList(
            BottomBarShortcutRules.RIGHT_EXPAND_PAYLOAD,
            "filter",
            "search",
            "xml_search",
            "search_results",
            "clear_search",
            "minimized_processes",
            "tasks",
            "select_all",
            "sort",
            "compare_folders",
            "show_system_hidden",
            "show_manual_hidden",
            "show_folder_size",
            "add_bookmark",
            "set_as_home",
            "swap_panes",
            "preferences",
            "exit"
    ));

    private static final Set<String> RIGHT_ACTION_SET =
            Collections.unmodifiableSet(new HashSet<>(RIGHT_ACTION_IDS));

    /** Selection-mode built-in helper ids. */
    public static final List<String> SELECTION_ACTION_IDS = Collections.unmodifiableList(Arrays.asList(
            "select_all",
            "invert",
            "exit",
            "same_type",
            "help"
    ));

    private static final Set<String> SELECTION_ACTION_SET =
            Collections.unmodifiableSet(new HashSet<>(SELECTION_ACTION_IDS));

    private BottomBarItemRules() {}

    /** Sanctioned instance door for ui callers (arch static-call gate). */
    public static final BottomBarItemRules defaultInstance = new BottomBarItemRules();

    /** The classic five buttons, in their original left-to-right order. */
    public List<BottomBarItem> defaults() {
        List<BottomBarItem> items = new ArrayList<>(5);
        for (BottomBarButtonId button : BottomBarButtonId.values()) {
            items.add(new BottomBarItem(BottomBarKind.NAV, navId(button)));
        }
        return items;
    }

    /** Short, stable id used inside a persisted {@code nav:} entry. */
    public String navId(BottomBarButtonId button) {
        if (button == null) return null;
        return switch (button) {
            case BACK -> "back";
            case FORWARD -> "forward";
            case ADD -> "add";
            case SYNC -> "sync";
            case UP -> "up";
        };
    }

    /** Maps a {@code nav:} entry id back to its long-press button identity. */
    public BottomBarButtonId navButton(String id) {
        if (id == null) return null;
        for (BottomBarButtonId button : BottomBarButtonId.values()) {
            if (navId(button).equals(id)) return button;
        }
        return null;
    }

    public boolean isKnownFileAction(String id) {
        return id != null && FILE_ACTION_SET.contains(id);
    }

    public boolean isKnownRightAction(String id) {
        return id != null && RIGHT_ACTION_SET.contains(id);
    }

    public boolean isKnownSelectionAction(String id) {
        return id != null && SELECTION_ACTION_SET.contains(id);
    }

    public boolean isAllowedInNormalBar(BottomBarKind kind) {
        return kind == BottomBarKind.NAV || kind == BottomBarKind.RIGHT || kind == BottomBarKind.LEFT;
    }

    public boolean isAllowedInSelectionBar(BottomBarKind kind) {
        return kind == BottomBarKind.SEL || kind == BottomBarKind.FILE;
    }

    public boolean needsLegacyResetPrompt(boolean alreadyPrompted,
                                                 boolean hasCustomNormalPref,
                                                 boolean hasCustomShortcut) {
        return !alreadyPrompted && (hasCustomNormalPref || hasCustomShortcut);
    }

    public boolean isKnownLeftPayload(String id) {
        if (id == null || id.isEmpty()) return false;
        if (BottomBarShortcutRules.LEFT_EXPAND_PAYLOAD.equals(id)) return true;
        return BottomBarShortcutRules.defaultInstance.stripLeftPrefix(id, BottomBarShortcutRules.LEFT_TOOL_PREFIX) != null
                || BottomBarShortcutRules.defaultInstance.stripLeftPrefix(id, BottomBarShortcutRules.LEFT_STORAGE_PREFIX) != null
                || BottomBarShortcutRules.defaultInstance.stripLeftPrefix(id, BottomBarShortcutRules.LEFT_BOOKMARK_PREFIX) != null
                || BottomBarShortcutRules.defaultInstance.stripLeftPrefix(id, BottomBarShortcutRules.LEFT_PIN_PREFIX) != null;
    }

    /**
     * Parses a persisted list. A missing, blank, malformed, duplicated or
     * over-long value returns the classic five. A valid shorter list is kept.
     */
    public List<BottomBarItem> parse(String raw) {
        if (raw == null || raw.trim().isEmpty()) return defaults();
        String[] tokens = raw.split("\\|", -1);
        List<BottomBarItem> items = new ArrayList<>(tokens.length);
        for (String token : tokens) {
            String value = token.trim();
            if (value.isEmpty()) return defaults();
            BottomBarItem item = parseItem(value);
            if (item == null || items.contains(item)) return defaults();
            items.add(item);
        }
        if (items.isEmpty() || items.size() > MAX_BUTTONS) return defaults();
        return items;
    }

    /** Parses one button token, or null when the token is unknown. */
    public BottomBarItem parseItem(String rawValue) {
        if (rawValue == null) return null;
        String value = rawValue.trim();
        if (value.startsWith(NAV_PREFIX)) {
            String id = value.substring(NAV_PREFIX.length()).trim();
            return navButton(id) == null ? null : new BottomBarItem(BottomBarKind.NAV, id);
        }
        if (value.startsWith(FILE_PREFIX)) {
            String id = value.substring(FILE_PREFIX.length()).trim();
            return isKnownFileAction(id) ? new BottomBarItem(BottomBarKind.FILE, id) : null;
        }
        if (value.startsWith(RIGHT_PREFIX)) {
            String id = value.substring(RIGHT_PREFIX.length()).trim();
            return isKnownRightAction(id) ? new BottomBarItem(BottomBarKind.RIGHT, id) : null;
        }
        if (value.startsWith(LEFT_PREFIX)) {
            String id = value.substring(LEFT_PREFIX.length()).trim();
            return isKnownLeftPayload(id) ? new BottomBarItem(BottomBarKind.LEFT, id) : null;
        }
        if (value.startsWith(SEL_PREFIX)) {
            String id = value.substring(SEL_PREFIX.length()).trim();
            return isKnownSelectionAction(id) ? new BottomBarItem(BottomBarKind.SEL, id) : null;
        }
        return null;
    }

    /**
     * Serializes an ordered list, dropping unknown or duplicate entries and
     * clamping to {@link #MAX_BUTTONS}. An empty result becomes the default five.
     */
    public String serialize(List<BottomBarItem> items) {
        List<BottomBarItem> clean = sanitize(items);
        if (clean.isEmpty()) clean = defaults();
        StringBuilder sb = new StringBuilder();
        for (BottomBarItem item : clean) {
            if (sb.length() > 0) sb.append(DELIMITER);
            sb.append(item.rawValue());
        }
        return sb.toString();
    }

    private List<BottomBarItem> sanitize(List<BottomBarItem> items) {
        List<BottomBarItem> clean = new ArrayList<>();
        if (items == null) return clean;
        for (BottomBarItem item : items) {
            if (item == null || !isValid(item) || clean.contains(item)) continue;
            clean.add(item);
            if (clean.size() == MAX_BUTTONS) break;
        }
        return clean;
    }

    private boolean isValid(BottomBarItem item) {
        if (item == null) return false;
        return switch (item.kind()) {
            case NAV -> navButton(item.id()) != null;
            case FILE -> isKnownFileAction(item.id());
            case RIGHT -> isKnownRightAction(item.id());
            case LEFT -> isKnownLeftPayload(item.id());
            case SEL -> isKnownSelectionAction(item.id());
        };
    }

    public boolean isDefault(List<BottomBarItem> items) {
        return defaults().equals(items);
    }
}
