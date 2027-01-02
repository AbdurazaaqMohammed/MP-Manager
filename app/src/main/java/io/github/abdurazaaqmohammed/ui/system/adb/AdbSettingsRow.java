package io.github.abdurazaaqmohammed.ui.system.adb;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/** The settings entry point for the built-in ADB connection. */
public final class AdbSettingsRow {

    private AdbSettingsRow() {
    }

    public static void attach(ViewGroup parent, Activity activity) {
        View button = UiButtons.create(activity, R.string.adb_settings_entry,
                UiButtons.Variant.OUTLINED);
        button.setOnClickListener(v -> AdbAccessDialog.show(activity, null));
        parent.addView(button, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }
}
