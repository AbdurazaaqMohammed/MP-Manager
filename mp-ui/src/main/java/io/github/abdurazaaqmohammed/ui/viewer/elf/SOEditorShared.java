package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.app.Activity;
import android.graphics.Color;
import android.widget.ImageButton;

import androidx.core.graphics.drawable.DrawableCompat;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.re.api.ElfPatchQueue;

/**
 * Shared button-state helpers for the ELF viewer screens.
 * Use these methods to update the save buttons from one place.
 */
public final class SOEditorShared {

    private SOEditorShared() {
    }

    public static void updateSaveButtonState(Activity activity, ImageButton saveBtn,
            boolean savingPatches, ElfPatchQueue patchQueue) {
        if (saveBtn == null) return;
        boolean enabled = !savingPatches && patchQueue.hasEnabledPatches();
        saveBtn.setEnabled(enabled);
        saveBtn.setAlpha(enabled ? 1f : 0.6f);
        int tint = enabled
                ? MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT)
                : MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        DrawableCompat.setTint(saveBtn.getDrawable(), tint);
    }

    public static void updateOverlaySaveButton(Activity activity, ImageButton overlaySaveBtn,
            boolean savingPatches, ElfPatchQueue patchQueue) {
        if (overlaySaveBtn == null) return;
        boolean enabled = !savingPatches && patchQueue.hasEnabledPatches();
        overlaySaveBtn.setEnabled(enabled);
        overlaySaveBtn.setAlpha(enabled ? 1f : 0.6f);
        int tint = enabled
                ? MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT)
                : MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        DrawableCompat.setTint(overlaySaveBtn.getDrawable(), tint);
    }
}