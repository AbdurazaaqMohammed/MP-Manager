package io.github.abdurazaaqmohammed.ui.common.util;

import android.app.Activity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;

/**
 * One-time tip shown when the user enters edit/organize mode on any of the
 * updated menu customizers. "Got it" (or dismissing the dialog) marks only
 * the current surface as seen; "Don't show again" silences it across all
 * surfaces permanently.
 */
public final class MenuEditTipDialog {

    public static final String SURFACE_FILE_MENU = "file_menu";
    public static final String SURFACE_APK_MORE = "apk_more";
    public static final String SURFACE_RIGHT_MENU = "right_menu";
    public static final String SURFACE_RIGHT_DRAWER = "right_drawer";
    public static final String SURFACE_OPEN_WITH = "open_with";
    public static final String SURFACE_APP_DETAILS = "app_details";
    public static final String SURFACE_SIDEBAR = "sidebar";

    private static final String PREF_DONT_SHOW_AGAIN = "menu_edit_tip_dont_show_again";
    private static final String PREF_SEEN_PREFIX = "menu_edit_tip_seen_";

    private MenuEditTipDialog() {
    }

    public static void show(@Nullable Activity activity, @NonNull String surfaceId) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        AppSettingsPrefsPort prefs = ServiceLocator.get().appSettingsPrefs();
        if (prefs.getBoolean(PREF_DONT_SHOW_AGAIN, false)) return;
        String seenKey = PREF_SEEN_PREFIX + surfaceId;
        if (prefs.getBoolean(seenKey, false)) return;
        // Mark this surface as seen before showing so re-renders or rapid
        // re-entry never stack a duplicate dialog on top of itself.
        prefs.putBoolean(seenKey, true);

        AlertDialog dialog = BaseDialog.builder(activity)
                .setTitle(R.string.menu_edit_tip_title)
                .setMessage(R.string.menu_edit_tip_message)
                .setPositiveButton(R.string.menu_edit_tip_got_it, (d, w) -> d.dismiss())
                .setNegativeButton(R.string.menu_edit_tip_dont_show, (d, w) ->
                        prefs.putBoolean(PREF_DONT_SHOW_AGAIN, true))
                .create();
        dialog.show();
    }
}
