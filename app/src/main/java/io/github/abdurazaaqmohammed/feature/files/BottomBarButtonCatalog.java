package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems.Item;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems.Kind;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarOverflowMode;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts;
import io.github.abdurazaaqmohammed.data.prefs.SelectionBarItems;
import io.github.abdurazaaqmohammed.ui.main.FileMenuOrder;

/**
 * Android-side persistence and presentation helpers for both normal and selection
 * bottom bars, their per-button long-press shortcuts, and >5 overflow layout modes.
 */
public final class BottomBarButtonCatalog {

    public enum BarScope {
        NORMAL,
        SELECTION
    }

    /** One selectable action in the button picker. */
    public record ButtonAction(Kind kind, String id, String rawValue,
                               String title, String subtitle, int iconRes) {}

    private BottomBarButtonCatalog() {}

    public static List<Item> load(Context context) {
        return load(context, BarScope.NORMAL);
    }

    public static List<Item> load(Context context, BarScope scope) {
        if (context == null) {
            return scope == BarScope.SELECTION ? SelectionBarItems.defaults() : BottomBarItems.defaults();
        }
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        if (scope == BarScope.SELECTION) {
            return SelectionBarItems.parse(prefs.getString(SelectionBarItems.PREF_KEY, null));
        }
        return BottomBarItems.parse(prefs.getString(BottomBarItems.PREF_KEY, null));
    }

    public static void save(Context context, List<Item> items) {
        save(context, BarScope.NORMAL, items);
    }

    public static void save(Context context, BarScope scope, List<Item> items) {
        if (context == null) return;
        SharedPreferences.Editor editor = PreferenceManager.getDefaultSharedPreferences(context).edit();
        if (scope == BarScope.SELECTION) {
            if (SelectionBarItems.isDefault(items)) {
                editor.remove(SelectionBarItems.PREF_KEY);
            } else {
                editor.putString(SelectionBarItems.PREF_KEY, SelectionBarItems.serialize(items));
            }
        } else {
            if (BottomBarItems.isDefault(items)) {
                editor.remove(BottomBarItems.PREF_KEY);
            } else {
                editor.putString(BottomBarItems.PREF_KEY, BottomBarItems.serialize(items));
            }
        }
        editor.apply();
    }

    public static boolean isDefault(BarScope scope, List<Item> items) {
        return scope == BarScope.SELECTION
                ? SelectionBarItems.isDefault(items)
                : BottomBarItems.isDefault(items);
    }

    public static void reset(Context context) {
        reset(context, BarScope.NORMAL);
    }

    public static void reset(Context context, BarScope scope) {
        if (context == null) return;
        if (scope == BarScope.SELECTION) {
            PreferenceManager.getDefaultSharedPreferences(context).edit()
                    .remove(SelectionBarItems.PREF_KEY)
                    .apply();
            BottomBarShortcutCatalog.resetAllSelection(context);
        } else {
            PreferenceManager.getDefaultSharedPreferences(context).edit()
                    .remove(BottomBarItems.PREF_KEY)
                    .apply();
            BottomBarShortcutCatalog.resetAll(context);
        }
    }

    public static BottomBarOverflowMode loadOverflowMode(Context context) {
        if (context == null) return BottomBarOverflowMode.SCROLL;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        return BottomBarOverflowMode.fromRaw(prefs.getString(BottomBarOverflowMode.PREF_KEY, null));
    }

    public static void saveOverflowMode(Context context, BottomBarOverflowMode mode) {
        if (context == null) return;
        SharedPreferences.Editor editor = PreferenceManager.getDefaultSharedPreferences(context).edit();
        if (mode == null || mode == BottomBarOverflowMode.SCROLL) {
            editor.remove(BottomBarOverflowMode.PREF_KEY);
        } else {
            editor.putString(BottomBarOverflowMode.PREF_KEY, mode.rawValue);
        }
        editor.apply();
    }

    public static boolean needsLegacyResetPrompt(Context context) {
        if (context == null) return false;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        boolean alreadyPrompted = prefs.getBoolean(BottomBarItems.V2_RESET_PROMPTED_KEY, false);
        if (alreadyPrompted) return false;
        String rawNormal = prefs.getString(BottomBarItems.PREF_KEY, null);
        boolean hasCustomNormal = rawNormal != null && !rawNormal.trim().isEmpty()
                && !BottomBarItems.isDefault(BottomBarItems.parse(rawNormal));
        boolean hasCustomShortcut = BottomBarShortcutCatalog.hasAnyCustom(context);
        return BottomBarItems.needsLegacyResetPrompt(false, hasCustomNormal, hasCustomShortcut);
    }

    public static void markLegacyResetPromptHandled(Context context) {
        if (context == null) return;
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean(BottomBarItems.V2_RESET_PROMPTED_KEY, true)
                .commit();
    }

    public static void resetLegacyAndMarkHandled(Context context) {
        if (context == null) return;
        reset(context, BarScope.NORMAL);
        reset(context, BarScope.SELECTION);
        saveOverflowMode(context, BottomBarOverflowMode.SCROLL);
        markLegacyResetPromptHandled(context);
    }

    public static String titleForItem(Context context, Item item) {
        if (context == null || item == null) return "";
        return switch (item.kind()) {
            case NAV -> {
                BottomBarShortcuts.ButtonId button = BottomBarItems.navButton(item.id());
                yield button == null ? item.id()
                        : context.getString(BottomBarShortcutCatalog.buttonLabelRes(button));
            }
            case FILE -> fileActionLabel(context, item.id());
            case SEL -> context.getString(selectionActionLabelRes(item.id()));
            case RIGHT -> drawerTitle(context, BottomBarShortcuts.Category.RIGHT_MENU, item);
            case LEFT -> drawerTitle(context, BottomBarShortcuts.Category.LEFT_MENU, item);
        };
    }

    public static String summaryForItem(Context context, Item item) {
        BarScope inferred = (item != null && item.kind() == Kind.SEL) ? BarScope.SELECTION : BarScope.NORMAL;
        return summaryForItem(context, inferred, item);
    }

    public static String summaryForItem(Context context, BarScope scope, Item item) {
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
            Item target = BottomBarShortcutCatalog.getSelectionTarget(context, item);
            longDesc = target != null
                    ? titleForItem(context, target)
                    : context.getString(R.string.shortcut_default_short);
        } else {
            BottomBarShortcuts.ShortcutTarget target = BottomBarShortcutCatalog.getTarget(context, item);
            longDesc = target.isCustom()
                    ? BottomBarShortcutCatalog.describeTarget(context, target)
                    : context.getString(R.string.shortcut_default_short);
        }
        return context.getString(R.string.bottom_bar_both_summary, primaryLabel, longDesc);
    }

    public static int iconForItem(Context context, Item item) {
        if (item == null) return R.drawable.baseline_info_24;
        return switch (item.kind()) {
            case NAV -> {
                BottomBarShortcuts.ButtonId button = BottomBarItems.navButton(item.id());
                yield button == null ? R.drawable.baseline_info_24
                        : BottomBarShortcutCatalog.buttonIconRes(button);
            }
            case FILE -> fileActionIcon(context, item.id());
            case SEL -> selectionActionIconRes(item.id());
            case RIGHT -> drawerIcon(context, BottomBarShortcuts.Category.RIGHT_MENU, item);
            case LEFT -> drawerIcon(context, BottomBarShortcuts.Category.LEFT_MENU, item);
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
            for (String id : BottomBarItems.SELECTION_ACTION_IDS) {
                actions.add(new ButtonAction(Kind.SEL, id, Kind.SEL.prefix + id,
                        context.getString(selectionActionLabelRes(id)),
                        selCategory, selectionActionIconRes(id)));
            }
            String fileCategory = context.getString(R.string.bottom_bar_cat_file);
            for (String id : BottomBarItems.FILE_ACTION_IDS) {
                actions.add(new ButtonAction(Kind.FILE, id, Kind.FILE.prefix + id,
                        fileActionLabel(context, id), fileCategory, fileActionIcon(context, id)));
            }
            return actions;
        }

        String navCategory = context.getString(R.string.bottom_bar_cat_nav);
        for (BottomBarShortcuts.ButtonId button : BottomBarShortcuts.ButtonId.values()) {
            String id = BottomBarItems.navId(button);
            actions.add(new ButtonAction(Kind.NAV, id, Kind.NAV.prefix + id,
                    context.getString(BottomBarShortcutCatalog.buttonLabelRes(button)),
                    navCategory, BottomBarShortcutCatalog.buttonIconRes(button)));
        }
        if (drawerActions != null) {
            for (BottomBarShortcutCatalog.ActionItem item : drawerActions) {
                Kind kind = item.category() == BottomBarShortcuts.Category.RIGHT_MENU
                        ? Kind.RIGHT : Kind.LEFT;
                actions.add(new ButtonAction(kind, item.payload(), item.encodedValue(),
                        item.title(), item.subtitle(), item.iconRes()));
            }
        }
        return actions;
    }

    private static BottomBarShortcutCatalog.ActionItem findCachedAction(Item item) {
        List<BottomBarShortcutCatalog.ActionItem> cached = BottomBarShortcutCatalog.peekCachedActions();
        if (cached == null || item == null) return null;
        String raw = item.rawValue();
        for (BottomBarShortcutCatalog.ActionItem action : cached) {
            if (raw.equals(action.encodedValue())) return action;
        }
        return null;
    }

    private static String drawerTitle(
            Context context, BottomBarShortcuts.Category category, Item item) {
        BottomBarShortcutCatalog.ActionItem cached = findCachedAction(item);
        if (cached != null) return cached.title();
        return BottomBarShortcutCatalog.fallbackLabel(context, category, item.id());
    }

    private static int drawerIcon(
            Context context, BottomBarShortcuts.Category category, Item item) {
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
