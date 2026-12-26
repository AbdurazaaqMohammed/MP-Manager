package io.github.abdurazaaqmohammed.ui.common.theme;

import android.content.Intent;

import androidx.activity.result.ActivityResult;

import java.util.function.Consumer;

/**
 * SAF launch bridge for the theme editor's import/export and image picks.
 * The settings host supplies the implementation; ui.common stays free of
 * feature and activity imports.
 */
public interface ExternalSettingLauncher {
    void launch(Intent intent, Consumer<ActivityResult> callback);
}
