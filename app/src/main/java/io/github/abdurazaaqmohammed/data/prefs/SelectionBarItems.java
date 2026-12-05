package io.github.abdurazaaqmohammed.data.prefs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems.Item;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems.Kind;

/**
 * Pure-Java model for the file manager's selection-mode bottom bar buttons.
 * Allows selection helpers ({@link Kind#SEL}) and file actions ({@link Kind#FILE}),
 * completely independent from normal-mode navigation buttons.
 */
public final class SelectionBarItems {

    public static final String PREF_KEY = "bottom_bar_selection_buttons";

    private static final String DELIMITER = "|";

    private SelectionBarItems() {}

    /** Default five multi-select helper buttons matching classic in-place order. */
    public static List<Item> defaults() {
        return Collections.unmodifiableList(new ArrayList<>(Arrays.asList(
                new Item(Kind.SEL, "select_all"),
                new Item(Kind.SEL, "invert"),
                new Item(Kind.SEL, "exit"),
                new Item(Kind.SEL, "same_type"),
                new Item(Kind.SEL, "help")
        )));
    }

    public static List<Item> parse(String raw) {
        if (raw == null || raw.trim().isEmpty()) return defaults();
        String[] tokens = raw.split("\\|", -1);
        List<Item> items = new ArrayList<>(tokens.length);
        for (String token : tokens) {
            String value = token.trim();
            if (value.isEmpty()) return defaults();
            Item item = BottomBarItems.parseItem(value);
            if (item == null || !BottomBarItems.isAllowedInSelectionBar(item.kind()) || items.contains(item)) {
                return defaults();
            }
            items.add(item);
        }
        if (items.isEmpty() || items.size() > BottomBarItems.MAX_BUTTONS) return defaults();
        return items;
    }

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
            if (item == null || !BottomBarItems.isAllowedInSelectionBar(item.kind())
                    || !isValidSelectionOrFile(item) || clean.contains(item)) {
                continue;
            }
            clean.add(item);
            if (clean.size() == BottomBarItems.MAX_BUTTONS) break;
        }
        return clean;
    }

    private static boolean isValidSelectionOrFile(Item item) {
        if (item.kind() == Kind.SEL) return BottomBarItems.isKnownSelectionAction(item.id());
        if (item.kind() == Kind.FILE) return BottomBarItems.isKnownFileAction(item.id());
        return false;
    }

    public static boolean isDefault(List<Item> items) {
        return defaults().equals(items);
    }
}
