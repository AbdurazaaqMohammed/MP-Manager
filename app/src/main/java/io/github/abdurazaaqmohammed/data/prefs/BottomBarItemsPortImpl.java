package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import java.util.List;

import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItem;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItemRules;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItemsPort;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarOverflowMode;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutsPort;
import io.github.abdurazaaqmohammed.domain.settings.navigation.SelectionBarItems;

/** Default SharedPreferences adapter for bottom bar button lists and overflow mode. */
public final class BottomBarItemsPortImpl implements BottomBarItemsPort {

    private final Context appContext;
    private final BottomBarShortcutsPort shortcutsPort;

    public BottomBarItemsPortImpl(Context context) {
        this.appContext = context;
        this.shortcutsPort = new BottomBarShortcutsPortImpl(context);
    }

    private SharedPreferences prefs() {
        return appContext == null ? null : PreferenceManager.getDefaultSharedPreferences(appContext);
    }

    @Override
    public List<BottomBarItem> load(boolean selectionBar) {
        SharedPreferences p = prefs();
        if (selectionBar) {
            return SelectionBarItems.parse(p == null ? null : p.getString(SelectionBarItems.PREF_KEY, null));
        }
        return BottomBarItemRules.defaultInstance.parse(p == null ? null : p.getString(PREF_KEY, null));
    }

    @Override
    public void save(boolean selectionBar, List<BottomBarItem> items) {
        SharedPreferences p = prefs();
        if (p == null) return;
        SharedPreferences.Editor editor = p.edit();
        if (selectionBar) {
            if (SelectionBarItems.isDefault(items)) {
                editor.remove(SelectionBarItems.PREF_KEY);
            } else {
                editor.putString(SelectionBarItems.PREF_KEY, SelectionBarItems.serialize(items));
            }
        } else {
            if (BottomBarItemRules.defaultInstance.isDefault(items)) {
                editor.remove(PREF_KEY);
            } else {
                editor.putString(PREF_KEY, BottomBarItemRules.defaultInstance.serialize(items));
            }
        }
        editor.apply();
    }

    @Override
    public void reset(boolean selectionBar) {
        SharedPreferences p = prefs();
        if (p == null) return;
        if (selectionBar) {
            p.edit().remove(SelectionBarItems.PREF_KEY).apply();
            shortcutsPort.resetAllSelection();
        } else {
            p.edit().remove(PREF_KEY).apply();
            shortcutsPort.resetAll();
        }
    }

    @Override
    public BottomBarOverflowMode loadOverflowMode() {
        SharedPreferences p = prefs();
        return BottomBarOverflowMode.fromRaw(
                p == null ? null : p.getString(BottomBarOverflowMode.PREF_KEY, null));
    }

    @Override
    public void saveOverflowMode(BottomBarOverflowMode mode) {
        SharedPreferences p = prefs();
        if (p == null) return;
        SharedPreferences.Editor editor = p.edit();
        if (mode == null || mode == BottomBarOverflowMode.SCROLL) {
            editor.remove(BottomBarOverflowMode.PREF_KEY);
        } else {
            editor.putString(BottomBarOverflowMode.PREF_KEY, mode.rawValue);
        }
        editor.apply();
    }

    @Override
    public boolean needsLegacyResetPrompt() {
        SharedPreferences p = prefs();
        if (p == null) return false;
        boolean alreadyPrompted = p.getBoolean(V2_RESET_PROMPTED_KEY, false);
        if (alreadyPrompted) return false;
        String rawNormal = p.getString(PREF_KEY, null);
        boolean hasCustomNormal = rawNormal != null && !rawNormal.trim().isEmpty()
                && !BottomBarItemRules.defaultInstance.isDefault(BottomBarItemRules.defaultInstance.parse(rawNormal));
        boolean hasCustomShortcut = shortcutsPort.hasAnyCustom();
        return BottomBarItemRules.defaultInstance.needsLegacyResetPrompt(false, hasCustomNormal, hasCustomShortcut);
    }

    @Override
    public void markLegacyResetPromptHandled() {
        SharedPreferences p = prefs();
        if (p == null) return;
        p.edit().putBoolean(V2_RESET_PROMPTED_KEY, true).commit();
    }

    @Override
    public void resetLegacyAndMarkHandled() {
        if (prefs() == null) return;
        reset(false);
        reset(true);
        saveOverflowMode(BottomBarOverflowMode.SCROLL);
        markLegacyResetPromptHandled();
    }
}
