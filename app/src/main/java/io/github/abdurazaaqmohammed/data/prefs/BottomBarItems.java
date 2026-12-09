package io.github.abdurazaaqmohammed.data.prefs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure-Java model for the primary (tap) buttons of the file manager's bottom bar.
 *
 * <p>The bar starts with the five classic navigation buttons and can grow to
 * {@link #MAX_BUTTONS} entries. Entries are either a {@link Kind#NAV} built-in
 * action or a {@link Kind#FILE} action taken from the file long-press menu.
 * Persisted strings are delimiter-separated and validated on the way in, so a
 * missing or corrupted preference always falls back to the classic five.</p>
 *
 * <p>Long-press shortcut preferences stay in {@link BottomBarShortcuts}; this
 * model only owns the primary bar layout and never rewrites those keys.</p>
 */
public final class BottomBarItems {

    /** SharedPreferences key holding the encoded primary button list. */
    public static final String PREF_KEY = "bottom_bar_primary_buttons";

    /** SharedPreferences flag tracking whether the v2 redesign prompt was shown cleanly. */
    public static final String V2_RESET_PROMPTED_KEY = "bottom_bar_v2_reset_prompted";

    /** Hard limit for the configured primary buttons (the default five included). */
    public static final int MAX_BUTTONS = 10;

    private static final String DELIMITER = "|";
    private static final String NAV_PREFIX = "nav:";
    private static final String FILE_PREFIX = "file:";
    private static final String SEL_PREFIX = "sel:";
    private static final String RIGHT_PREFIX = BottomBarShortcuts.Category.RIGHT_MENU.prefix;
    private static final String LEFT_PREFIX = BottomBarShortcuts.Category.LEFT_MENU.prefix;

    /** Whether an entry is navigation, file action, selection helper, or drawer action. */
    public enum Kind {
        NAV(NAV_PREFIX),
        FILE(FILE_PREFIX),
        RIGHT(RIGHT_PREFIX),
        LEFT(LEFT_PREFIX),
        SEL(SEL_PREFIX);

        public final String prefix;

        Kind(String prefix) {
            this.prefix = prefix;
        }
    }

    public record Item(Kind kind, String id) {
        public Item {
            if (kind == null || id == null || id.isEmpty()) {
                throw new IllegalArgumentException("Bottom bar item needs a kind and id");
            }
        }

        public boolean isNav() {
            return kind == Kind.NAV;
        }

        public String rawValue() {
            return kind.prefix + id;
        }
    }

    /**
     * File-menu actions that make sense as a persistent bottom-bar button.
     * These are the ids understood by {@code FileMenuOrder} and executed by the
     * same handler as the row long-press menu.
     */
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

    /** Built-in right-menu actions (matching {@code RightMenuOrder}) plus drawer expansion. */
    public static final List<String> RIGHT_ACTION_IDS = Collections.unmodifiableList(Arrays.asList(
            BottomBarShortcuts.RIGHT_EXPAND_PAYLOAD,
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

    private BottomBarItems() {}

    /** The classic five buttons, in their original left-to-right order. */
    public static List<Item> defaults() {
        List<Item> items = new ArrayList<>(5);
        for (BottomBarShortcuts.ButtonId button : BottomBarShortcuts.ButtonId.values()) {
            items.add(new Item(Kind.NAV, navId(button)));
        }
        return items;
    }

    /** Short, stable id used inside a persisted {@code nav:} entry. */
    public static String navId(BottomBarShortcuts.ButtonId button) {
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
    public static BottomBarShortcuts.ButtonId navButton(String id) {
        if (id == null) return null;
        for (BottomBarShortcuts.ButtonId button : BottomBarShortcuts.ButtonId.values()) {
            if (navId(button).equals(id)) return button;
        }
        return null;
    }

    public static boolean isKnownFileAction(String id) {
        return id != null && FILE_ACTION_SET.contains(id);
    }

    public static boolean isKnownRightAction(String id) {
        return id != null && RIGHT_ACTION_SET.contains(id);
    }

    public static boolean isKnownSelectionAction(String id) {
        return id != null && SELECTION_ACTION_SET.contains(id);
    }

    public static boolean isAllowedInNormalBar(Kind kind) {
        return kind == Kind.NAV || kind == Kind.RIGHT || kind == Kind.LEFT;
    }

    public static boolean isAllowedInSelectionBar(Kind kind) {
        return kind == Kind.SEL || kind == Kind.FILE;
    }

    public static boolean needsLegacyResetPrompt(boolean alreadyPrompted,
                                                boolean hasCustomNormalPref,
                                                boolean hasCustomShortcut) {
        return !alreadyPrompted && (hasCustomNormalPref || hasCustomShortcut);
    }

    public static boolean isKnownLeftPayload(String id) {
        if (id == null || id.isEmpty()) return false;
        if (BottomBarShortcuts.LEFT_EXPAND_PAYLOAD.equals(id)) return true;
        return BottomBarShortcuts.stripLeftPrefix(id, BottomBarShortcuts.LEFT_TOOL_PREFIX) != null
                || BottomBarShortcuts.stripLeftPrefix(id, BottomBarShortcuts.LEFT_STORAGE_PREFIX) != null
                || BottomBarShortcuts.stripLeftPrefix(id, BottomBarShortcuts.LEFT_BOOKMARK_PREFIX) != null
                || BottomBarShortcuts.stripLeftPrefix(id, BottomBarShortcuts.LEFT_PIN_PREFIX) != null;
    }

    /**
     * Parses a persisted list. A missing, blank, malformed, duplicated or
     * over-long value returns the classic five so the bar can never disappear.
     * A valid shorter list is kept as-is (the user may intentionally remove
     * buttons).
     */
    public static List<Item> parse(String raw) {
        if (raw == null || raw.trim().isEmpty()) return defaults();
        String[] tokens = raw.split("\\|", -1);
        List<Item> items = new ArrayList<>(tokens.length);
        for (String token : tokens) {
            String value = token.trim();
            if (value.isEmpty()) return defaults();
            Item item = parseItem(value);
            if (item == null || items.contains(item)) return defaults();
            items.add(item);
        }
        if (items.isEmpty() || items.size() > MAX_BUTTONS) return defaults();
        return items;
    }

    /** Parses one {@code nav:...}/{@code file:...}/{@code right:...}/{@code left:...} token, or null when unknown. */
    public static Item parseItem(String rawValue) {
        if (rawValue == null) return null;
        String value = rawValue.trim();
        if (value.startsWith(NAV_PREFIX)) {
            String id = value.substring(NAV_PREFIX.length()).trim();
            return navButton(id) == null ? null : new Item(Kind.NAV, id);
        }
        if (value.startsWith(FILE_PREFIX)) {
            String id = value.substring(FILE_PREFIX.length()).trim();
            return isKnownFileAction(id) ? new Item(Kind.FILE, id) : null;
        }
        if (value.startsWith(RIGHT_PREFIX)) {
            String id = value.substring(RIGHT_PREFIX.length()).trim();
            return isKnownRightAction(id) ? new Item(Kind.RIGHT, id) : null;
        }
        if (value.startsWith(LEFT_PREFIX)) {
            String id = value.substring(LEFT_PREFIX.length()).trim();
            return isKnownLeftPayload(id) ? new Item(Kind.LEFT, id) : null;
        }
        if (value.startsWith(SEL_PREFIX)) {
            String id = value.substring(SEL_PREFIX.length()).trim();
            return isKnownSelectionAction(id) ? new Item(Kind.SEL, id) : null;
        }
        return null;
    }

    /**
     * Serializes an ordered list, dropping unknown/duplicate entries and
     * clamping to {@link #MAX_BUTTONS}. An empty/invalid result becomes the
     * default five rather than an empty bar.
     */
    public static String serialize(List<Item> items) {
        List<Item> clean = sanitize(items);
        if (clean.isEmpty()) clean = defaults();
        StringBuilder sb = new StringBuilder();
        for (Item item : clean) {
            if (sb.length() > 0) sb.append(DELIMITER);
            sb.append(item.rawValue());
        }
        return sb.toString();
    }

    private static List<Item> sanitize(List<Item> items) {
        List<Item> clean = new ArrayList<>();
        if (items == null) return clean;
        for (Item item : items) {
            if (item == null || !isValid(item) || clean.contains(item)) continue;
            clean.add(item);
            if (clean.size() == MAX_BUTTONS) break;
        }
        return clean;
    }

    private static boolean isValid(Item item) {
        if (item == null) return false;
        return switch (item.kind()) {
            case NAV -> navButton(item.id()) != null;
            case FILE -> isKnownFileAction(item.id());
            case RIGHT -> isKnownRightAction(item.id());
            case LEFT -> isKnownLeftPayload(item.id());
            case SEL -> isKnownSelectionAction(item.id());
        };
    }

    public static boolean isDefault(List<Item> items) {
        return defaults().equals(items);
    }
}
