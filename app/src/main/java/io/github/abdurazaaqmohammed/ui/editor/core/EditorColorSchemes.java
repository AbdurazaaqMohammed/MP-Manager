package io.github.abdurazaaqmohammed.ui.editor.core;

import android.content.Context;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.editor.theme.EditorThemeChoice;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;
import io.github.rosemoe.sora.widget.schemes.SchemeDarcula;
import io.github.rosemoe.sora.widget.schemes.SchemeEclipse;
import io.github.rosemoe.sora.widget.schemes.SchemeGitHub;
import io.github.rosemoe.sora.widget.schemes.SchemeNotepadXX;
import io.github.rosemoe.sora.widget.schemes.SchemeVS2019;

/**
 * Creates fresh Sora color schemes for the editor theme preference.
 */
public final class EditorColorSchemes {

    private EditorColorSchemes() {
    }

    /** Returns the effective editor theme key for the current app theme. */
    public static String effectiveKey(Context context) {
        String stored = ServiceLocator.get().uiStore()
                .open("editor_prefs").getString("pref_theme", null);
        boolean pureBlack = context != null && ThemeRegistry.isPureBlackTheme(context);
        return EditorThemeChoice.resolve(stored, pureBlack);
    }

    /** Returns a fresh scheme for the key, or null for an unknown key. */
    public static EditorColorScheme create(String key) {
        if (key == null) return null;
        return switch (key) {
            case EditorThemeChoice.GRAY_KEY -> new SchemeDarcula();
            case EditorThemeChoice.BLACK_KEY -> new SchemeBlack();
            case EditorThemeChoice.WHITE_KEY -> new SchemeWhite();
            case "ecl" -> new SchemeEclipse();
            case "vs" -> new SchemeVS2019();
            case "gh" -> new SchemeGitHub();
            case "np" -> new SchemeNotepadXX();
            default -> null;
        };
    }

    /** Returns true when imported syntax files should keep their own colors and text styles. */
    public static boolean useSyntaxColors(Context context) {
        return ServiceLocator.get().uiStore()
                .open("editor_prefs").getBoolean("pref_use_syntax_colors", true);
    }

    /** Returns a fresh scheme for the effective key, or the gray scheme when unknown. */
    public static EditorColorScheme createEffective(Context context) {
        EditorColorScheme scheme = create(effectiveKey(context));
        return scheme != null ? scheme : new SchemeDarcula();
    }
}
