package io.github.abdurazaaqmohammed.data.settings.main;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItem;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItemRules;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItemsPort;
import io.github.abdurazaaqmohammed.domain.settings.navigation.SelectionBarItems;

/** Static helpers extracted from {@link AppSettingsPrefsAdapter}. Behavior is unchanged. */
public final class AppSettingsPrefsAdapterCapHelper {

    private AppSettingsPrefsAdapterCapHelper() {
    }

    public static void setBottomBarButtons(SharedPreferences prefs, boolean selectionBar,
                                           List<String> rawItems) {
        List<BottomBarItem> items = new ArrayList<>();
        if (rawItems != null) {
            for (String raw : rawItems) {
                BottomBarItem item = BottomBarItemRules.defaultInstance.parseItem(raw);
                if (item == null) continue;
                if (selectionBar && !BottomBarItemRules.defaultInstance.isAllowedInSelectionBar(item.kind())) continue;
                items.add(item);
            }
        }
        SharedPreferences.Editor editor = prefs.edit();
        if (selectionBar) {
            if (SelectionBarItems.isDefault(items)) {
                editor.remove(SelectionBarItems.PREF_KEY);
            } else {
                editor.putString(SelectionBarItems.PREF_KEY, SelectionBarItems.serialize(items));
            }
        } else {
            if (BottomBarItemRules.defaultInstance.isDefault(items)) {
                editor.remove(BottomBarItemsPort.PREF_KEY);
            } else {
                editor.putString(BottomBarItemsPort.PREF_KEY, BottomBarItemRules.defaultInstance.serialize(items));
            }
        }
        editor.apply();
    }
}
