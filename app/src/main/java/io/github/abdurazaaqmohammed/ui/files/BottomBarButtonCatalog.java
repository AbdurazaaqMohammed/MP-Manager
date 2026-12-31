package io.github.abdurazaaqmohammed.ui.files;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarButtonId;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItem;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItemRules;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItemsPort;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarKind;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarOverflowMode;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutCategory;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutTarget;
import io.github.abdurazaaqmohammed.domain.settings.navigation.SelectionBarItems;
import io.github.abdurazaaqmohammed.ui.files.FileMenuOrder;

/**
 * Android-side presentation helpers for normal and selection bottom bars,
 * their per-button long-press shortcuts, and >5 overflow layout modes.
 * Persistence delegates to the domain bottom-bar ports.
 */
public final class BottomBarButtonCatalog {

    public enum BarScope {
        NORMAL,
        SELECTION
    }

    /** One selectable action in the button picker. */
    public record ButtonAction(BottomBarKind kind, String id, String rawValue,
                               String title, String subtitle, int iconRes) {}

    private BottomBarButtonCatalog() {}

    private static BottomBarItemsPort itemsPort() {
        return ServiceLocator.get().bottomBarItems();
    }

    public static List<BottomBarItem> load(Context context) {
        return load(context, BarScope.NORMAL);
    }

    public static List<BottomBarItem> load(Context context, BarScope scope) {
        if (context == null) {
            return scope == BarScope.SELECTION ? SelectionBarItems.defaults() : BottomBarItemRules.defaultInstance.defaults();
        }
        return itemsPort().load(scope == BarScope.SELECTION);
    }

    public static void save(Context context, List<BottomBarItem> items) {
        save(context, BarScope.NORMAL, items);
    }

    public static void save(Context context, BarScope scope, List<BottomBarItem> items) {
        if (context == null) return;
        itemsPort().save(scope == BarScope.SELECTION, items);
    }

    public static boolean isDefault(BarScope scope, List<BottomBarItem> items) {
        return scope == BarScope.SELECTION
                ? SelectionBarItems.isDefault(items)
                : BottomBarItemRules.defaultInstance.isDefault(items);
    }

    public static void reset(Context context) {
        reset(context, BarScope.NORMAL);
    }

    public static void reset(Context context, BarScope scope) {
        if (context == null) return;
        itemsPort().reset(scope == BarScope.SELECTION);
    }

    public static BottomBarOverflowMode loadOverflowMode(Context context) {
        if (context == null) return BottomBarOverflowMode.SCROLL;
        return itemsPort().loadOverflowMode();
    }

    public static void saveOverflowMode(Context context, BottomBarOverflowMode mode) {
        if (context == null) return;
        itemsPort().saveOverflowMode(mode);
    }

    public static boolean needsLegacyResetPrompt(Context context) {
        if (context == null) return false;
        return itemsPort().needsLegacyResetPrompt();
    }

    public static void markLegacyResetPromptHandled(Context context) {
        if (context == null) return;
        itemsPort().markLegacyResetPromptHandled();
    }

    public static void resetLegacyAndMarkHandled(Context context) {
        if (context == null) return;
        itemsPort().resetLegacyAndMarkHandled();
    }

    public static String titleForItem(Context context, BottomBarItem item) {
        if (context == null || item == null) return "";
        return switch (item.kind()) {
            case NAV -> {
                BottomBarButtonId button = BottomBarItemRules.defaultInstance.navButton(item.id());
                yield button == null ? item.id()
                        : context.getString(BottomBarShortcutCatalog.buttonLabelRes(button));
            }
            case FILE -> fileActionLabel(context, item.id());
            case SEL -> context.getString(selectionActionLabelRes(item.id()));
            case RIGHT -> drawerTitle(context, BottomBarShortcutCategory.RIGHT_MENU, item);
            case LEFT -> drawerTitle(context, BottomBarShortcutCategory.LEFT_MENU, item);
        };
    }

    public static String summaryForItem(Context context, BottomBarItem item) {
        BarScope inferred = (item != null && item.kind() == BottomBarKind.SEL) ? BarScope.SELECTION : BarScope.NORMAL;
        return summaryForItem(context, inferred, item);
    }

    public static String summaryForItem(Context context, BarScope scope, BottomBarItem item) {
        if (context == null || item == null) return "";
        String primaryLabel = switch (item.kind()) {
            case NAV -> context.getString(R.string.bottom_bar_cat_nav);
            case RIGHT -> context.getString(R.string.bottom_bar_cat_right);
            case LEFT -> context.getString(R.string.bottom_bar_cat_left);
            case FILE -> context.getString(R.string.bottom_bar_cat_file);
            case SEL -> context.getString(R.string.bottom_bar_cat_selection);
        };
        String longDesc;
        if (scope == BarScope.SELECTION) {
            BottomBarItem target = BottomBarShortcutCatalog.getSelectionTarget(context, item);
            longDesc = target != null
                    ? titleForItem(context, target)
                    : context.getString(R.string.shortcut_default_short);
        } else {
            BottomBarShortcutTarget target = BottomBarShortcutCatalog.getTarget(context, item);
            longDesc = target.isCustom()
                    ? BottomBarShortcutCatalog.describeTarget(context, target)
                    : context.getString(R.string.shortcut_default_short);
        }
        return context.getString(R.string.bottom_bar_both_summary, primaryLabel, longDesc);
    }

    public static int iconForItem(Context context, BottomBarItem item) {
        if (item == null) return R.drawable.baseline_info_24;
        return switch (item.kind()) {
            case NAV -> {
                BottomBarButtonId button = BottomBarItemRules.defaultInstance.navButton(item.id());
                yield button == null ? R.drawable.baseline_info_24
                        : BottomBarShortcutCatalog.buttonIconRes(button);
            }
            case FILE -> fileActionIcon(context, item.id());
            case SEL -> selectionActionIconRes(item.id());
            case RIGHT -> drawerIcon(context, BottomBarShortcutCategory.RIGHT_MENU, item);
            case LEFT -> drawerIcon(context, BottomBarShortcutCategory.LEFT_MENU, item);
        };
    }

    public static int selectionActionLabelRes(String id) {
        if (id == null) return R.string.multi_select;
        return switch (id) {
            case "select_all" -> android.R.string.selectAll;
            case "invert" -> R.string.invert_selection;
            case "same_type" -> R.string.select_same_type;
            case "help" -> R.string.selection_action_help;
            case "exit" -> R.string.selection_action_exit;
            default -> R.string.multi_select;
        };
    }

    public static int selectionActionIconRes(String id) {
        if (id == null) return R.drawable.baseline_info_24;
        return switch (id) {
            case "select_all" -> R.drawable.baseline_select_all_24;
            case "invert" -> R.drawable.tab_inactive_24px;
            case "same_type" -> R.drawable.flip_24px;
            case "help" -> R.drawable.baseline_info_24;
            case "exit" -> R.drawable.close_24px;
            default -> R.drawable.baseline_info_24;
        };
    }

    /** Instant list (scoped cleanly to NORMAL vs SELECTION) for immediate picker rendering. */
    public static List<ButtonAction> quickActions(Context context, BarScope scope) {
        List<BottomBarShortcutCatalog.ActionItem> cached =
                scope == BarScope.NORMAL ? BottomBarShortcutCatalog.peekCachedActions() : null;
        return combineActions(context, scope, cached);
    }

    public static List<ButtonAction> quickActions(Context context) {
        return quickActions(context, BarScope.NORMAL);
    }

    /** Full action inventory scoped to either NORMAL (Nav/Right/Left) or SELECTION (Selection/File). */
    public static List<ButtonAction> allActions(Context context, BarScope scope) {
        List<BottomBarShortcutCatalog.ActionItem> drawer =
                scope == BarScope.NORMAL ? BottomBarShortcutCatalog.getActionsCached(context) : null;
        return combineActions(context, scope, drawer);
    }

    public static List<ButtonAction> allActions(Context context) {
        return allActions(context, BarScope.NORMAL);
    }

    private static List<ButtonAction> combineActions(
            Context context, BarScope scope, List<BottomBarShortcutCatalog.ActionItem> drawerActions) {
        List<ButtonAction> actions = new ArrayList<>();
        if (scope == BarScope.SELECTION) {
            String selCategory = context.getString(R.string.bottom_bar_cat_selection);
            for (String id : BottomBarItemRules.SELECTION_ACTION_IDS) {
                actions.add(new ButtonAction(BottomBarKind.SEL, id, BottomBarKind.SEL.prefix + id,
                        context.getString(selectionActionLabelRes(id)),
                        selCategory, selectionActionIconRes(id)));
            }
            String fileCategory = context.getString(R.string.bottom_bar_cat_file);
            for (String id : BottomBarItemRules.FILE_ACTION_IDS) {
                actions.add(new ButtonAction(BottomBarKind.FILE, id, BottomBarKind.FILE.prefix + id,
                        fileActionLabel(context, id), fileCategory, fileActionIcon(context, id)));
            }
            return actions;
        }

        String navCategory = context.getString(R.string.bottom_bar_cat_nav);
        for (BottomBarButtonId button : BottomBarButtonId.values()) {
            String id = BottomBarItemRules.defaultInstance.navId(button);
            actions.add(new ButtonAction(BottomBarKind.NAV, id, BottomBarKind.NAV.prefix + id,
                    context.getString(BottomBarShortcutCatalog.buttonLabelRes(button)),
                    navCategory, BottomBarShortcutCatalog.buttonIconRes(button)));
        }
        if (drawerActions != null) {
            for (BottomBarShortcutCatalog.ActionItem item : drawerActions) {
                BottomBarKind kind = item.category() == BottomBarShortcutCategory.RIGHT_MENU
                        ? BottomBarKind.RIGHT : BottomBarKind.LEFT;
                actions.add(new ButtonAction(kind, item.payload(), item.encodedValue(),
                        item.title(), item.subtitle(), item.iconRes()));
            }
        }
        return actions;
    }

    private static BottomBarShortcutCatalog.ActionItem findCachedAction(BottomBarItem item) {
        List<BottomBarShortcutCatalog.ActionItem> cached = BottomBarShortcutCatalog.peekCachedActions();
        if (cached == null || item == null) return null;
        String raw = item.rawValue();
        for (BottomBarShortcutCatalog.ActionItem action : cached) {
            if (raw.equals(action.encodedValue())) return action;
        }
        return null;
    }

    private static String drawerTitle(
            Context context, BottomBarShortcutCategory category, BottomBarItem item) {
        BottomBarShortcutCatalog.ActionItem cached = findCachedAction(item);
        if (cached != null) return cached.title();
        return BottomBarShortcutCatalog.fallbackLabel(context, category, item.id());
    }

    private static int drawerIcon(
            Context context, BottomBarShortcutCategory category, BottomBarItem item) {
        BottomBarShortcutCatalog.ActionItem cached = findCachedAction(item);
        if (cached != null && cached.iconRes() != 0) return cached.iconRes();
        return BottomBarShortcutCatalog.fallbackIcon(context, category, item.id());
    }

    public static String fileActionLabel(Context context, String id) {
        if (context == null || id == null) return "";
        String label = FileMenuOrder.labelFor(context, id, "").trim();
        return label.isEmpty() ? id : label;
    }

    public static int fileActionIcon(Context context, String id) {
        if (id == null) return R.drawable.baseline_info_24;
        int icon = FileMenuOrder.iconFor(context, id, false, false);
        return icon != 0 ? icon : R.drawable.baseline_info_24;
    }
}
