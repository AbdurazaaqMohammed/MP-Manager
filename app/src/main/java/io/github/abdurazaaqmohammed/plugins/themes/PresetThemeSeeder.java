package io.github.abdurazaaqmohammed.plugins.themes;

import android.content.Context;

import java.util.LinkedHashMap;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Seeds a set of complete Material 3 preset themes into the local theme pack
 * store on first launch. Presets are ordinary editable local themes, so once
 * seeded they appear in "My themes" and can be applied or refined in the
 * theme editor like any user-created theme.
 *
 * <p>Each preset uses a fixed key, making seeding idempotent: an already
 * present preset is never overwritten, so user edits to a preset survive
 * restarts. Colors are the offline-computed TonalSpot role tables that were
 * previously shipped as static accent overlays; keeping them in the theme
 * pack table makes the theme pack the single source of rendered color.
 */
public final class PresetThemeSeeder {

    /** Stable keys (hex, matching LocalThemes key rules) for the six presets. */
    private static final String KEY_PURPLE_LIGHT = "a700000000000001";
    private static final String KEY_PURPLE_DARK = "a700000000000002";
    private static final String KEY_BLUE_LIGHT = "a700000000000003";
    private static final String KEY_BLUE_DARK = "a700000000000004";
    private static final String KEY_GREEN_LIGHT = "a700000000000005";
    private static final String KEY_GREEN_DARK = "a700000000000006";

    private static final String SEED_FLAG = "preset_themes_seeded_v1";

    private PresetThemeSeeder() {
    }

    /**
     * Idempotently installs the preset themes. Safe to call from a background
     * thread on every app start. A one-way flag prevents re-seeding after the
     * user has edited or removed a preset.
     */
    public static void ensureSeeded(Context context) {
        if (context == null) return;
        try {
            android.content.SharedPreferences prefs =
                    androidx.preference.PreferenceManager.getDefaultSharedPreferences(context);
            if (prefs.getBoolean(SEED_FLAG, false)) return;

            seed(context, KEY_PURPLE_LIGHT, R.string.accent_preset_purple,
                    false, purpleColors(false));
            seed(context, KEY_PURPLE_DARK, R.string.accent_preset_purple,
                    true, purpleColors(true));
            seed(context, KEY_BLUE_LIGHT, R.string.accent_preset_blue,
                    false, blueColors(false));
            seed(context, KEY_BLUE_DARK, R.string.accent_preset_blue,
                    true, blueColors(true));
            seed(context, KEY_GREEN_LIGHT, R.string.accent_preset_green,
                    false, greenColors(false));
            seed(context, KEY_GREEN_DARK, R.string.accent_preset_green,
                    true, greenColors(true));

            prefs.edit().putBoolean(SEED_FLAG, true).apply();
        } catch (Exception ignored) {
            // Seeding is best-effort; a failure must never break app startup.
        }
    }

    private static void seed(Context context, String key, int colorNameRes,
                             boolean dark, Map<String, Integer> colors) {
        String id = ThemePacks.LOCAL_PKG_PREFIX + key;
        if (LocalThemes.read(context, id) != null) return;

        String variant = context.getString(dark
                ? R.string.theme_editor_dark : R.string.theme_editor_light);
        String name = context.getString(R.string.preset_theme_name,
                context.getString(colorNameRes), variant);

        LocalThemes.Draft draft = LocalThemes.newDraft(name, dark);
        draft.key = key;
        draft.colors.clear();
        draft.colors.putAll(colors);
        LocalThemes.save(context, draft);
    }

    // ---------- color tables (offline TonalSpot role values) ----------

    private static Map<String, Integer> purpleColors(boolean dark) {
        Map<String, Integer> c = new LinkedHashMap<>();
        if (dark) {
            put(c, "colorPrimary", 0xFFCFBDFE);
            put(c, "colorOnPrimary", 0xFF36275D);
            put(c, "colorPrimaryContainer", 0xFF4D3D75);
            put(c, "colorOnPrimaryContainer", 0xFFE9DDFF);
            put(c, "colorSecondary", 0xFFCBC2DB);
            put(c, "colorOnSecondary", 0xFF332D41);
            put(c, "colorSecondaryContainer", 0xFF4A4458);
            put(c, "colorOnSecondaryContainer", 0xFFE8DEF8);
            put(c, "colorTertiary", 0xFFEFB8C8);
            put(c, "colorOnTertiary", 0xFF4A2532);
            put(c, "colorTertiaryContainer", 0xFF633B48);
            put(c, "colorOnTertiaryContainer", 0xFFFFD9E3);
            put(c, "colorError", 0xFFFFB4AB);
            put(c, "colorOnError", 0xFF690005);
            put(c, "colorErrorContainer", 0xFF93000A);
            put(c, "colorOnErrorContainer", 0xFFFFDAD6);
            put(c, "colorSurface", 0xFF141218);
            put(c, "colorOnSurface", 0xFFE6E0E9);
            put(c, "colorSurfaceVariant", 0xFF49454E);
            put(c, "colorOnSurfaceVariant", 0xFFCAC4CF);
            put(c, "colorOutline", 0xFF948F99);
            put(c, "colorOutlineVariant", 0xFF49454E);
            put(c, "colorSurfaceContainer", 0xFF211F24);
            put(c, "colorSurfaceContainerLow", 0xFF1D1B20);
            put(c, "colorSurfaceContainerHigh", 0xFF2B292F);
            put(c, "colorSurfaceContainerHighest", 0xFF36343A);
            put(c, "colorSurfaceInverse", 0xFFE6E0E9);
            put(c, "colorOnSurfaceInverse", 0xFF322F35);
            put(c, "colorPrimaryInverse", 0xFF65558F);
            put(c, "colorAccent", 0xFFCFBDFE);
        } else {
            put(c, "colorPrimary", 0xFF65558F);
            put(c, "colorOnPrimary", 0xFFFFFFFF);
            put(c, "colorPrimaryContainer", 0xFFE9DDFF);
            put(c, "colorOnPrimaryContainer", 0xFF201047);
            put(c, "colorSecondary", 0xFF625B71);
            put(c, "colorOnSecondary", 0xFFFFFFFF);
            put(c, "colorSecondaryContainer", 0xFFE8DEF8);
            put(c, "colorOnSecondaryContainer", 0xFF1E192B);
            put(c, "colorTertiary", 0xFF7E5260);
            put(c, "colorOnTertiary", 0xFFFFFFFF);
            put(c, "colorTertiaryContainer", 0xFFFFD9E3);
            put(c, "colorOnTertiaryContainer", 0xFF31101D);
            put(c, "colorError", 0xFFBA1A1A);
            put(c, "colorOnError", 0xFFFFFFFF);
            put(c, "colorErrorContainer", 0xFFFFDAD6);
            put(c, "colorOnErrorContainer", 0xFF410002);
            put(c, "colorSurface", 0xFFFDF7FF);
            put(c, "colorOnSurface", 0xFF1D1B20);
            put(c, "colorSurfaceVariant", 0xFFE7E0EB);
            put(c, "colorOnSurfaceVariant", 0xFF49454E);
            put(c, "colorOutline", 0xFF7A757F);
            put(c, "colorOutlineVariant", 0xFFCAC4CF);
            put(c, "colorSurfaceContainer", 0xFFF2ECF4);
            put(c, "colorSurfaceContainerLow", 0xFFF8F2FA);
            put(c, "colorSurfaceContainerHigh", 0xFFECE6EE);
            put(c, "colorSurfaceContainerHighest", 0xFFE6E0E9);
            put(c, "colorSurfaceInverse", 0xFF322F35);
            put(c, "colorOnSurfaceInverse", 0xFFF5EFF7);
            put(c, "colorPrimaryInverse", 0xFFCFBDFE);
            put(c, "colorAccent", 0xFF65558F);
        }
        return c;
    }

    private static Map<String, Integer> blueColors(boolean dark) {
        Map<String, Integer> c = new LinkedHashMap<>();
        if (dark) {
            put(c, "colorPrimary", 0xFFB2C5FF);
            put(c, "colorOnPrimary", 0xFF172E60);
            put(c, "colorPrimaryContainer", 0xFF304578);
            put(c, "colorOnPrimaryContainer", 0xFFDAE2FF);
            put(c, "colorSecondary", 0xFFC0C6DD);
            put(c, "colorOnSecondary", 0xFF2A3042);
            put(c, "colorSecondaryContainer", 0xFF404659);
            put(c, "colorOnSecondaryContainer", 0xFFDCE2F9);
            put(c, "colorTertiary", 0xFFE1BBDD);
            put(c, "colorOnTertiary", 0xFF412741);
            put(c, "colorTertiaryContainer", 0xFF5A3D59);
            put(c, "colorOnTertiaryContainer", 0xFFFED7F9);
            put(c, "colorError", 0xFFFFB4AB);
            put(c, "colorOnError", 0xFF690005);
            put(c, "colorErrorContainer", 0xFF93000A);
            put(c, "colorOnErrorContainer", 0xFFFFDAD6);
            put(c, "colorSurface", 0xFF121318);
            put(c, "colorOnSurface", 0xFFE2E2E9);
            put(c, "colorSurfaceVariant", 0xFF45464F);
            put(c, "colorOnSurfaceVariant", 0xFFC5C6D0);
            put(c, "colorOutline", 0xFF8F909A);
            put(c, "colorOutlineVariant", 0xFF45464F);
            put(c, "colorSurfaceContainer", 0xFF1E1F25);
            put(c, "colorSurfaceContainerLow", 0xFF1A1B21);
            put(c, "colorSurfaceContainerHigh", 0xFF282A2F);
            put(c, "colorSurfaceContainerHighest", 0xFF33343A);
            put(c, "colorSurfaceInverse", 0xFFE2E2E9);
            put(c, "colorOnSurfaceInverse", 0xFF2F3036);
            put(c, "colorPrimaryInverse", 0xFF495D92);
            put(c, "colorAccent", 0xFFB2C5FF);
        } else {
            put(c, "colorPrimary", 0xFF495D92);
            put(c, "colorOnPrimary", 0xFFFFFFFF);
            put(c, "colorPrimaryContainer", 0xFFDAE2FF);
            put(c, "colorOnPrimaryContainer", 0xFF001847);
            put(c, "colorSecondary", 0xFF585E71);
            put(c, "colorOnSecondary", 0xFFFFFFFF);
            put(c, "colorSecondaryContainer", 0xFFDCE2F9);
            put(c, "colorOnSecondaryContainer", 0xFF151B2C);
            put(c, "colorTertiary", 0xFF735471);
            put(c, "colorOnTertiary", 0xFFFFFFFF);
            put(c, "colorTertiaryContainer", 0xFFFED7F9);
            put(c, "colorOnTertiaryContainer", 0xFF2B122B);
            put(c, "colorError", 0xFFBA1A1A);
            put(c, "colorOnError", 0xFFFFFFFF);
            put(c, "colorErrorContainer", 0xFFFFDAD6);
            put(c, "colorOnErrorContainer", 0xFF410002);
            put(c, "colorSurface", 0xFFFAF8FF);
            put(c, "colorOnSurface", 0xFF1A1B21);
            put(c, "colorSurfaceVariant", 0xFFE1E2EC);
            put(c, "colorOnSurfaceVariant", 0xFF45464F);
            put(c, "colorOutline", 0xFF757780);
            put(c, "colorOutlineVariant", 0xFFC5C6D0);
            put(c, "colorSurfaceContainer", 0xFFEEEDF4);
            put(c, "colorSurfaceContainerLow", 0xFFF4F3FA);
            put(c, "colorSurfaceContainerHigh", 0xFFE8E7EF);
            put(c, "colorSurfaceContainerHighest", 0xFFE2E2E9);
            put(c, "colorSurfaceInverse", 0xFF2F3036);
            put(c, "colorOnSurfaceInverse", 0xFFF1F0F7);
            put(c, "colorPrimaryInverse", 0xFFB2C5FF);
            put(c, "colorAccent", 0xFF495D92);
        }
        return c;
    }

    private static Map<String, Integer> greenColors(boolean dark) {
        Map<String, Integer> c = new LinkedHashMap<>();
        if (dark) {
            put(c, "colorPrimary", 0xFF9DD49E);
            put(c, "colorOnPrimary", 0xFF013913);
            put(c, "colorPrimaryContainer", 0xFF1E5128);
            put(c, "colorOnPrimaryContainer", 0xFFB8F1B9);
            put(c, "colorSecondary", 0xFFB8CCB5);
            put(c, "colorOnSecondary", 0xFF243424);
            put(c, "colorSecondaryContainer", 0xFF3A4B3A);
            put(c, "colorOnSecondaryContainer", 0xFFD4E8D0);
            put(c, "colorTertiary", 0xFFA1CED6);
            put(c, "colorOnTertiary", 0xFF00363D);
            put(c, "colorTertiaryContainer", 0xFF1F4D54);
            put(c, "colorOnTertiaryContainer", 0xFFBDEAF3);
            put(c, "colorError", 0xFFFFB4AB);
            put(c, "colorOnError", 0xFF690005);
            put(c, "colorErrorContainer", 0xFF93000A);
            put(c, "colorOnErrorContainer", 0xFFFFDAD6);
            put(c, "colorSurface", 0xFF101510);
            put(c, "colorOnSurface", 0xFFE0E4DB);
            put(c, "colorSurfaceVariant", 0xFF424940);
            put(c, "colorOnSurfaceVariant", 0xFFC1C9BE);
            put(c, "colorOutline", 0xFF8C9389);
            put(c, "colorOutlineVariant", 0xFF424940);
            put(c, "colorSurfaceContainer", 0xFF1C211C);
            put(c, "colorSurfaceContainerLow", 0xFF181D18);
            put(c, "colorSurfaceContainerHigh", 0xFF272B26);
            put(c, "colorSurfaceContainerHighest", 0xFF313630);
            put(c, "colorSurfaceInverse", 0xFFE0E4DB);
            put(c, "colorOnSurfaceInverse", 0xFF2D322C);
            put(c, "colorPrimaryInverse", 0xFF37693D);
            put(c, "colorAccent", 0xFF9DD49E);
        } else {
            put(c, "colorPrimary", 0xFF37693D);
            put(c, "colorOnPrimary", 0xFFFFFFFF);
            put(c, "colorPrimaryContainer", 0xFFB8F1B9);
            put(c, "colorOnPrimaryContainer", 0xFF002108);
            put(c, "colorSecondary", 0xFF516350);
            put(c, "colorOnSecondary", 0xFFFFFFFF);
            put(c, "colorSecondaryContainer", 0xFFD4E8D0);
            put(c, "colorOnSecondaryContainer", 0xFF0F1F11);
            put(c, "colorTertiary", 0xFF39656C);
            put(c, "colorOnTertiary", 0xFFFFFFFF);
            put(c, "colorTertiaryContainer", 0xFFBDEAF3);
            put(c, "colorOnTertiaryContainer", 0xFF001F24);
            put(c, "colorError", 0xFFBA1A1A);
            put(c, "colorOnError", 0xFFFFFFFF);
            put(c, "colorErrorContainer", 0xFFFFDAD6);
            put(c, "colorOnErrorContainer", 0xFF410002);
            put(c, "colorSurface", 0xFFF7FBF2);
            put(c, "colorOnSurface", 0xFF181D18);
            put(c, "colorSurfaceVariant", 0xFFDEE5D9);
            put(c, "colorOnSurfaceVariant", 0xFF424940);
            put(c, "colorOutline", 0xFF727970);
            put(c, "colorOutlineVariant", 0xFFC1C9BE);
            put(c, "colorSurfaceContainer", 0xFFEBEFE7);
            put(c, "colorSurfaceContainerLow", 0xFFF1F5EC);
            put(c, "colorSurfaceContainerHigh", 0xFFE5E9E1);
            put(c, "colorSurfaceContainerHighest", 0xFFE0E4DB);
            put(c, "colorSurfaceInverse", 0xFF2D322C);
            put(c, "colorOnSurfaceInverse", 0xFFEEF2E9);
            put(c, "colorPrimaryInverse", 0xFF9DD49E);
            put(c, "colorAccent", 0xFF37693D);
        }
        return c;
    }

    private static void put(Map<String, Integer> map, String token, int argb) {
        map.put(token, argb);
    }
}
