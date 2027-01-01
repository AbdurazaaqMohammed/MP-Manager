package io.github.abdurazaaqmohammed.ui.files;

import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;

/**
 * Static helpers extracted from {@link RightMenuController} under AGENTS 5.6.
 * Moved bodies are identical; callers pass explicit parameters.
 */
public final class RightMenuControllerHelper {

    private RightMenuControllerHelper() {
    }

    public static void updatePreferencesFooterVisibility(RightMenuHost host, boolean organize) {
        View card = host.findViewById(R.id.rightMenuPreferencesCard);
        View divider = host.findViewById(R.id.rightMenuPreferencesDivider);
        if (card == null) return;
        Set<String> hidden = RightMenuOrder.getHiddenIds(host.hostContext());
        boolean isHidden = hidden.contains(RightMenuOrder.PREFERENCES);
        ImageButton hideBtn = host.findViewById(R.id.rightMenuPreferencesHideButton);
        TextView text = host.findViewById(R.id.rightMenuPreferencesText);
        ImageView icon = host.findViewById(R.id.rightMenuPreferencesIcon);

        if (organize) {
            card.setVisibility(View.VISIBLE);
            if (divider != null) divider.setVisibility(View.VISIBLE);
            card.setAlpha(isHidden ? 0.7f : 1.0f);
            if (hideBtn != null) {
                hideBtn.setVisibility(View.GONE);
            }
            if (text != null) {
                text.setEnabled(!isHidden);
                text.setAlpha(isHidden ? 0.55f : 1.0f);
            }
            if (icon != null) {
                icon.setImageResource(isHidden ? R.drawable.visibility_off_24px : R.drawable.baseline_settings_24);
                icon.setEnabled(!isHidden);
                icon.setAlpha(isHidden ? 0.55f : 1.0f);
            }
        } else {
            int visibility = isHidden ? View.GONE : View.VISIBLE;
            card.setVisibility(visibility);
            if (divider != null) divider.setVisibility(visibility);
            card.setAlpha(1.0f);
            if (hideBtn != null) hideBtn.setVisibility(View.GONE);
            if (text != null) {
                text.setEnabled(true);
                text.setAlpha(1.0f);
            }
            if (icon != null) {
                icon.setImageResource(R.drawable.baseline_settings_24);
                icon.setEnabled(true);
                icon.setAlpha(1.0f);
            }
        }
    }

    public static void setHiddenPref(RightMenuHost host, String key, boolean isChecked) {
        appSettings().putBoolean(key, isChecked);
        host.reloadCurrentFolder();
        if (host.isSameLocationInPanes()) {
            host.reloadPane(host.shownPane() != 1, true);
        }
    }

    public static UiPrefsPort uiPrefs() {
        return UiPortsPrefs.uiPrefs();
    }

    public static AppSettingsPrefsPort appSettings() {
        return UiPortsPrefs.appSettingsPrefs();
    }
}