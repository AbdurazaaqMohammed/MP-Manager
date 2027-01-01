package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import java.util.ArrayList;

import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarButtonId;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarItem;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutCategory;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutRules;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutTarget;
import io.github.abdurazaaqmohammed.domain.settings.navigation.BottomBarShortcutsPort;

/** Default SharedPreferences adapter for bottom bar long-press shortcuts. */
public final class BottomBarShortcutsPortImpl implements BottomBarShortcutsPort {

    private final Context appContext;

    public BottomBarShortcutsPortImpl(Context context) {
        this.appContext = context;
    }

    private SharedPreferences prefs() {
        return appContext == null ? null : PreferenceManager.getDefaultSharedPreferences(appContext);
    }

    @Override
    public BottomBarShortcutTarget getTarget(BottomBarButtonId button) {
        if (button == null) return BottomBarShortcutRules.DEFAULT_TARGET;
        SharedPreferences p = prefs();
        if (p == null) return BottomBarShortcutRules.DEFAULT_TARGET;
        return BottomBarShortcutRules.defaultInstance.decode(p.getString(button.prefKey, null));
    }

    @Override
    public BottomBarShortcutTarget getTarget(BottomBarItem item) {
        if (item == null) return BottomBarShortcutRules.DEFAULT_TARGET;
        String key = BottomBarShortcutRules.defaultInstance.prefKeyForNormalItem(item);
        if (key == null) return BottomBarShortcutRules.DEFAULT_TARGET;
        SharedPreferences p = prefs();
        if (p == null) return BottomBarShortcutRules.DEFAULT_TARGET;
        return BottomBarShortcutRules.defaultInstance.decode(p.getString(key, null));
    }

    @Override
    public boolean hasCustom(BottomBarButtonId button) {
        return getTarget(button).isCustom();
    }

    @Override
    public boolean hasCustom(BottomBarItem item) {
        return getTarget(item).isCustom();
    }

    @Override
    public boolean hasAnyCustom() {
        SharedPreferences p = prefs();
        if (p == null) return false;
        for (BottomBarButtonId id : BottomBarButtonId.values()) {
            if (hasCustom(id)) return true;
        }
        for (String key : p.getAll().keySet()) {
            if (key != null && key.startsWith(DYNAMIC_NORMAL_PREFIX)) {
                if (BottomBarShortcutRules.defaultInstance.decode(p.getString(key, null)).isCustom()) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public void setTarget(BottomBarButtonId button, BottomBarShortcutCategory category, String payload) {
        if (button == null) return;
        writeNormalTargetKey(button.prefKey, category, payload);
    }

    @Override
    public void setTarget(BottomBarItem item, BottomBarShortcutCategory category, String payload) {
        if (item == null) return;
        writeNormalTargetKey(BottomBarShortcutRules.defaultInstance.prefKeyForNormalItem(item), category, payload);
    }

    private void writeNormalTargetKey(String key, BottomBarShortcutCategory category, String payload) {
        SharedPreferences p = prefs();
        if (p == null || key == null) return;
        String encoded = BottomBarShortcutRules.defaultInstance.encode(category, payload);
        if (encoded == null) {
            p.edit().remove(key).apply();
        } else {
            p.edit().putString(key, encoded).apply();
        }
    }

    @Override
    public void clearTarget(BottomBarButtonId button) {
        if (button == null) return;
        SharedPreferences p = prefs();
        if (p != null) p.edit().remove(button.prefKey).apply();
    }

    @Override
    public void clearTarget(BottomBarItem item) {
        if (item == null) return;
        String key = BottomBarShortcutRules.defaultInstance.prefKeyForNormalItem(item);
        if (key == null) return;
        SharedPreferences p = prefs();
        if (p != null) p.edit().remove(key).apply();
    }

    @Override
    public void resetAll() {
        SharedPreferences p = prefs();
        if (p == null) return;
        SharedPreferences.Editor editor = p.edit();
        for (BottomBarButtonId id : BottomBarButtonId.values()) {
            editor.remove(id.prefKey);
        }
        for (String key : new ArrayList<>(p.getAll().keySet())) {
            if (key != null && key.startsWith(DYNAMIC_NORMAL_PREFIX)) {
                editor.remove(key);
            }
        }
        editor.apply();
    }

    @Override
    public BottomBarItem getSelectionTarget(BottomBarItem slotItem) {
        if (slotItem == null) return null;
        String key = BottomBarShortcutRules.defaultInstance.prefKeyForSelectionItem(slotItem);
        if (key == null) return null;
        SharedPreferences p = prefs();
        if (p == null) return null;
        return BottomBarShortcutRules.defaultInstance.decodeSelectionTarget(p.getString(key, null));
    }

    @Override
    public void setSelectionTarget(BottomBarItem slotItem, BottomBarItem target) {
        if (slotItem == null) return;
        String key = BottomBarShortcutRules.defaultInstance.prefKeyForSelectionItem(slotItem);
        if (key == null) return;
        SharedPreferences p = prefs();
        if (p == null) return;
        String encoded = BottomBarShortcutRules.defaultInstance.encodeSelectionTarget(target);
        SharedPreferences.Editor editor = p.edit();
        if (encoded == null) editor.remove(key);
        else editor.putString(key, encoded);
        editor.apply();
    }

    @Override
    public void clearSelectionTarget(BottomBarItem slotItem) {
        setSelectionTarget(slotItem, null);
    }

    @Override
    public boolean hasAnyCustomSelection() {
        SharedPreferences p = prefs();
        if (p == null) return false;
        for (String key : p.getAll().keySet()) {
            if (key != null && key.startsWith(SELECTION_SHORTCUT_PREFIX)) {
                if (BottomBarShortcutRules.defaultInstance.decodeSelectionTarget(p.getString(key, null)) != null) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public void resetAllSelection() {
        SharedPreferences p = prefs();
        if (p == null) return;
        SharedPreferences.Editor editor = p.edit();
        for (String key : new ArrayList<>(p.getAll().keySet())) {
            if (key != null && key.startsWith(SELECTION_SHORTCUT_PREFIX)) {
                editor.remove(key);
            }
        }
        editor.apply();
    }
}
