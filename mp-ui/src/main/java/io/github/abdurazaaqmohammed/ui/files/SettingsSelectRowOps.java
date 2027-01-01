package io.github.abdurazaaqmohammed.ui.files;

import android.content.Context;

import io.github.abdurazaaqmohammed.ui.common.components.MpFields;

/** Shared single-choice select row wiring. */
final class SettingsSelectRowOps {

    private SettingsSelectRowOps() {
    }

    /**
     * Wires one single-line select row: the value line shows the current
     * option, and the row click lists the options in a single-choice
     * dialog. The pick callback writes the preference. The value text
     * follows the picked option.
     */
    static void wireSingleSelect(Context activity,
            MpFields.SettingsSelectRow row, CharSequence[] options,
            int selected, MpFields.ValueListener<Integer> onPick) {
        int[] current = {selected >= 0 && selected < options.length ? selected : 0};
        row.valueView.setText(options[current[0]]);
        row.root.setOnClickListener(v -> {
            io.github.abdurazaaqmohammed.ui.files.SettingsPrefDialogHelper.buildSingleChoiceDialog(activity,
                    row.title.getText(), options, current[0], (d, which) -> {
                        current[0] = which;
                        onPick.onChanged(which);
                        row.valueView.setText(options[which]);
                        d.dismiss();
                    });
        });
    }
}
