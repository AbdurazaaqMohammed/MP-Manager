package io.github.abdurazaaqmohammed.domain.settings.navigation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Pure-Java model for the selection-mode bottom bar buttons. */
public final class SelectionBarItems {

    public static final String PREF_KEY = "bottom_bar_selection_buttons";

    private static final String DELIMITER = "|";

    private SelectionBarItems() {}

    /** Default five selection helper buttons in classic in-place order. */
    public static List<BottomBarItem> defaults() {
        return Collections.unmodifiableList(new ArrayList<>(Arrays.asList(
                new BottomBarItem(BottomBarKind.SEL, "select_all"),
                new BottomBarItem(BottomBarKind.SEL, "invert"),
                new BottomBarItem(BottomBarKind.SEL, "exit"),
                new BottomBarItem(BottomBarKind.SEL, "same_type"),
                new BottomBarItem(BottomBarKind.SEL, "help")
        )));
    }

    public static List<BottomBarItem> parse(String raw) {
        if (raw == null || raw.trim().isEmpty()) return defaults();
        String[] tokens = raw.split("\\|", -1);
        List<BottomBarItem> items = new ArrayList<>(tokens.length);
        for (String token : tokens) {
            String value = token.trim();
            if (value.isEmpty()) return defaults();
            BottomBarItem item = BottomBarItemRules.defaultInstance.parseItem(value);
            if (item == null || !BottomBarItemRules.defaultInstance.isAllowedInSelectionBar(item.kind())
                    || items.contains(item)) {
                return defaults();
            }
            items.add(item);
        }
        if (items.isEmpty() || items.size() > BottomBarItemRules.MAX_BUTTONS) return defaults();
        return items;
    }

    public static String serialize(List<BottomBarItem> items) {
        List<BottomBarItem> clean = sanitize(items);
        if (clean.isEmpty()) clean = defaults();
        StringBuilder sb = new StringBuilder();
        for (BottomBarItem item : clean) {
            if (sb.length() > 0) sb.append(DELIMITER);
            sb.append(item.rawValue());
        }
        return sb.toString();
    }

    private static List<BottomBarItem> sanitize(List<BottomBarItem> items) {
        List<BottomBarItem> clean = new ArrayList<>();
        if (items == null) return clean;
        for (BottomBarItem item : items) {
            if (item == null || !BottomBarItemRules.defaultInstance.isAllowedInSelectionBar(item.kind())
                    || !isValidSelectionOrFile(item) || clean.contains(item)) {
                continue;
            }
            clean.add(item);
            if (clean.size() == BottomBarItemRules.MAX_BUTTONS) break;
        }
        return clean;
    }

    private static boolean isValidSelectionOrFile(BottomBarItem item) {
        if (item.kind() == BottomBarKind.SEL) return BottomBarItemRules.defaultInstance.isKnownSelectionAction(item.id());
        if (item.kind() == BottomBarKind.FILE) return BottomBarItemRules.defaultInstance.isKnownFileAction(item.id());
        return false;
    }

    public static boolean isDefault(List<BottomBarItem> items) {
        return defaults().equals(items);
    }
}
