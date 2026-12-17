package io.github.abdurazaaqmohammed.i18n;

import android.content.res.Resources;
import android.os.Build;
import android.view.Menu;
import android.view.MenuItem;
import android.view.SubMenu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Translates text that Android inflates from XML attributes. Layout inflation
 * resolves {@code @string} references in native code, so the resources
 * wrapper cannot see them. This pass maps the English text back to the
 * translated text of the active pack.
 */
public final class TranslationViews {

    private static final String APP_PACKAGE = "io.github.abdurazaaqmohammed.MPManager";
    private static final String[] ARRAY_KEYS = {
            "install_locations", "font_styles", "pref_magnifier_size_entries",
            "pref_capture_range_entries", "pref_capture_speed_entries",
            "line_spacing_entries", "native_re_tabs", "network_sftp_auth_options",
            "ftp_security_options"
    };

    private static volatile int mapGeneration = -1;
    private static volatile Map<String, String> reverseMap = Collections.emptyMap();

    private TranslationViews() {
    }

    public static Resources unwrap(Resources resources) {
        return resources instanceof LocalizedResources lr ? lr.getBase() : resources;
    }

    private static Map<String, String> reverseMap(Resources base) {
        if (base == null) return Collections.emptyMap();
        int generation = LanguagePacks.generation();
        if (generation == mapGeneration) return reverseMap;
        synchronized (TranslationViews.class) {
            if (generation == mapGeneration) return reverseMap;
            LanguagePack pack = LanguagePacks.activePack();
            if (pack == null) {
                reverseMap = Collections.emptyMap();
                mapGeneration = generation;
                return reverseMap;
            }
            Map<String, String> map = new HashMap<>();
            for (Map.Entry<String, String> entry : pack.strings().entrySet()) {
                try {
                    int id = base.getIdentifier(entry.getKey(), "string", APP_PACKAGE);
                    if (id == 0) continue;
                    String english = base.getString(id);
                    if (english == null || english.isEmpty() || english.equals(entry.getValue())) {
                        continue;
                    }
                    map.putIfAbsent(english, entry.getValue());
                } catch (RuntimeException ignored) {
                }
            }
            for (String key : packArrayKeys(pack)) {
                List<String> translatedItems = pack.array(key);
                if (translatedItems == null) continue;
                try {
                    int id = base.getIdentifier(key, "array", APP_PACKAGE);
                    if (id == 0) continue;
                    String[] englishItems = base.getStringArray(id);
                    if (englishItems == null || englishItems.length != translatedItems.size()) continue;
                    for (int i = 0; i < englishItems.length; i++) {
                        String english = englishItems[i];
                        String translated = translatedItems.get(i);
                        if (english != null && !english.isEmpty() && translated != null
                                && !english.equals(translated)) {
                            map.putIfAbsent(english, translated);
                        }
                    }
                } catch (RuntimeException ignored) {
                }
            }
            reverseMap = map;
            mapGeneration = generation;
            return map;
        }
    }

    private static List<String> packArrayKeys(LanguagePack pack) {
        List<String> keys = new java.util.ArrayList<>();
        for (String key : ARRAY_KEYS) {
            if (pack.array(key) != null) keys.add(key);
        }
        return keys;
    }

    /** Translate preference titles, summaries, and list entries after XML inflation. */
    public static void translatePreferences(PreferenceGroup screen, Resources resources) {
        if (screen == null || LanguagePacks.activePack() == null) return;
        Map<String, String> map = reverseMap(unwrap(resources));
        if (!map.isEmpty()) translatePreferenceGroup(screen, map);
    }

    private static void translatePreferenceGroup(PreferenceGroup group, Map<String, String> map) {
        for (int i = 0; i < group.getPreferenceCount(); i++) {
            Preference preference = group.getPreference(i);
            if (preference == null) continue;
            CharSequence title = preference.getTitle();
            if (title != null) {
                String translated = map.get(title.toString());
                if (translated != null) preference.setTitle(translated);
            }
            CharSequence summary = preference.getSummary();
            if (summary != null) {
                String translated = map.get(summary.toString());
                if (translated != null) preference.setSummary(translated);
            }
            if (preference instanceof ListPreference list) {
                CharSequence[] entries = list.getEntries();
                if (entries != null) {
                    CharSequence[] translated = new CharSequence[entries.length];
                    boolean changed = false;
                    for (int j = 0; j < entries.length; j++) {
                        String item = entries[j] == null ? null : entries[j].toString();
                        String value = item == null ? null : map.get(item);
                        translated[j] = value == null ? entries[j] : value;
                        if (value != null) changed = true;
                    }
                    if (changed) list.setEntries(translated);
                }
            }
            if (preference instanceof PreferenceGroup childGroup) {
                translatePreferenceGroup(childGroup, map);
            }
        }
    }

    public static String translateText(String text, Resources resources) {
        if (text == null || text.isEmpty()) return null;
        return reverseMap(unwrap(resources)).get(text);
    }

    public static CharSequence translateTitle(CharSequence title, Resources resources) {
        if (title == null) return null;
        String translated = translateText(title.toString(), resources);
        return translated == null ? title : translated;
    }

    /** Translate a view tree immediately after layout inflation. */
    public static void translateInflated(View root) {
        if (root == null || LanguagePacks.activePack() == null) return;
        Resources base = unwrap(root.getContext().getResources());
        Map<String, String> map = reverseMap(base);
        if (map.isEmpty()) return;
        translateView(root, map);
    }

    private static void translateView(View view, Map<String, String> map) {
        if (view == null) return;
        CharSequence contentDescription = view.getContentDescription();
        if (contentDescription != null) {
            String translated = map.get(contentDescription.toString());
            if (translated != null) view.setContentDescription(translated);
        }
        if (view instanceof TextView tv) {
            if (!(tv instanceof EditText)) {
                CharSequence text = tv.getText();
                if (text != null) {
                    String translated = map.get(text.toString());
                    if (translated != null) tv.setText(translated);
                }
            }
            CharSequence hint = tv.getHint();
            if (hint != null) {
                String translated = map.get(hint.toString());
                if (translated != null) tv.setHint(translated);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                CharSequence tooltip = tv.getTooltipText();
                if (tooltip != null) {
                    String translated = map.get(tooltip.toString());
                    if (translated != null) tv.setTooltipText(translated);
                }
            }
        }
        if (view instanceof Toolbar toolbar) {
            CharSequence title = toolbar.getTitle();
            if (title != null) {
                String translated = map.get(title.toString());
                if (translated != null) toolbar.setTitle(translated);
            }
            CharSequence subtitle = toolbar.getSubtitle();
            if (subtitle != null) {
                String translated = map.get(subtitle.toString());
                if (translated != null) toolbar.setSubtitle(translated);
            }
            translateMenu(toolbar.getMenu(), map);
        }
        if (view instanceof com.google.android.material.navigation.NavigationBarView nav) {
            translateMenu(nav.getMenu(), map);
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                translateView(group.getChildAt(i), map);
            }
        }
    }

    /** Translate menu items inflated from XML resources. */
    public static void translateMenu(Menu menu, Resources resources) {
        if (menu == null || LanguagePacks.activePack() == null) return;
        Map<String, String> map = reverseMap(unwrap(resources));
        if (!map.isEmpty()) translateMenu(menu, map);
    }

    private static void translateMenu(Menu menu, Map<String, String> map) {
        if (menu == null) return;
        for (int i = 0; i < menu.size(); i++) {
            MenuItem item = menu.getItem(i);
            if (item == null) continue;
            CharSequence title = item.getTitle();
            if (title != null) {
                String translated = map.get(title.toString());
                if (translated != null) item.setTitle(translated);
            }
            CharSequence description = item.getContentDescription();
            if (description != null) {
                String translated = map.get(description.toString());
                if (translated != null) item.setContentDescription(translated);
            }
            SubMenu subMenu = item.getSubMenu();
            if (subMenu != null) translateMenu(subMenu, map);
        }
    }

    /** Translate Toolbar menus and titles in an inflated decor tree. */
    public static void translateDecorMenus(View root, Resources resources) {
        if (root == null || LanguagePacks.activePack() == null) return;
        Map<String, String> map = reverseMap(unwrap(resources));
        if (map.isEmpty()) return;
        translateDecorMenus(root, map);
    }

    private static void translateDecorMenus(View view, Map<String, String> map) {
        if (view == null) return;
        if (view instanceof Toolbar toolbar) {
            translateMenu(toolbar.getMenu(), map);
        }
        if (view instanceof com.google.android.material.navigation.NavigationBarView nav) {
            translateMenu(nav.getMenu(), map);
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                translateDecorMenus(group.getChildAt(i), map);
            }
        }
    }
}
