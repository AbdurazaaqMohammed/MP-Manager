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
import io.github.abdurazaaqmohammed.data.prefs.BottomBarShortcuts;
import io.github.abdurazaaqmohammed.ui.main.FileMenuOrder;

/**
 * Android-side persistence and presentation helpers for the primary bottom-bar
 * buttons. Execution lives in {@link BottomBarFileActionExecutor} (file menu
 * actions) and in the existing button listeners (navigation actions).
 */
public final class BottomBarButtonCatalog {

    /** One selectable action in the button picker. */
    public record ButtonAction(Kind kind, String id, String rawValue,
                               String title, String subtitle, int iconRes) {}

    private BottomBarButtonCatalog() {}

    public static List<Item> load(Context context) {
        if (context == null) return BottomBarItems.defaults();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        return BottomBarItems.parse(prefs.getString(BottomBarItems.PREF_KEY, null));
    }

    public static void save(Context context, List<Item> items) {
        if (context == null) return;
        SharedPreferences.Editor editor = PreferenceManager.getDefaultSharedPreferences(context).edit();
        if (BottomBarItems.isDefault(items)) {
            // Keep the default implicit so future default changes apply and a
            // reset leaves no stale preference behind.
            editor.remove(BottomBarItems.PREF_KEY);
        } else {
            editor.putString(BottomBarItems.PREF_KEY, BottomBarItems.serialize(items));
        }
        editor.apply();
    }

    public static void reset(Context context) {
        if (context == null) return;
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .remove(BottomBarItems.PREF_KEY)
                .apply();
    }

    public static String titleForItem(Context context, Item item) {
        if (context == null || item == null) return "";
        if (item.isNav()) {
            BottomBarShortcuts.ButtonId button = BottomBarItems.navButton(item.id());
            return button == null ? item.id()
                    : context.getString(BottomBarShortcutCatalog.buttonLabelRes(button));
        }
        return fileActionLabel(context, item.id());
    }

    public static String summaryForItem(Context context, Item item) {
        if (context == null || item == null) return "";
        if (item.isNav()) {
            BottomBarShortcuts.ButtonId button = BottomBarItems.navButton(item.id());
            if (button == null) return "";
            BottomBarShortcuts.ShortcutTarget target =
                    BottomBarShortcutCatalog.getTarget(context, button);
            String description = target.isCustom()
                    ? BottomBarShortcutCatalog.describeTarget(context, target)
                    : context.getString(R.string.shortcut_default_short);
            return context.getString(R.string.bottom_bar_long_press_summary, description);
        }
        return context.getString(R.string.bottom_bar_file_action_summary);
    }

    public static int iconForItem(Context context, Item item) {
        if (item == null) return R.drawable.baseline_info_24;
        if (item.isNav()) {
            BottomBarShortcuts.ButtonId button = BottomBarItems.navButton(item.id());
            return button == null ? R.drawable.baseline_info_24
                    : BottomBarShortcutCatalog.buttonIconRes(button);
        }
        return fileActionIcon(context, item.id());
    }

    /** All actions the picker can offer: the five built-ins first, then file actions. */
    public static List<ButtonAction> allActions(Context context) {
        List<ButtonAction> actions = new ArrayList<>();
        String navCategory = context.getString(R.string.bottom_bar_cat_nav);
        for (BottomBarShortcuts.ButtonId button : BottomBarShortcuts.ButtonId.values()) {
            String id = BottomBarItems.navId(button);
            actions.add(new ButtonAction(Kind.NAV, id, Kind.NAV.prefix + id,
                    context.getString(BottomBarShortcutCatalog.buttonLabelRes(button)),
                    navCategory, BottomBarShortcutCatalog.buttonIconRes(button)));
        }
        String fileCategory = context.getString(R.string.bottom_bar_cat_file);
        for (String id : BottomBarItems.FILE_ACTION_IDS) {
            actions.add(new ButtonAction(Kind.FILE, id, Kind.FILE.prefix + id,
                    fileActionLabel(context, id), fileCategory, fileActionIcon(context, id)));
        }
        return actions;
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
