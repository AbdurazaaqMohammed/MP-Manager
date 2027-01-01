package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.StringAdapter;
import java.util.LinkedHashMap;
import java.util.Map;

class DexStringsReplaceDialogs {
    private final DexEditorActivity activity;

    DexStringsReplaceDialogs(DexEditorActivity activity) {
        this.activity = activity;
    }

    public void showStringReplaceAllDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) activity.getDip(16);
        container.setPadding(pad, pad, pad, pad);

        TextInputLayout findBox = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.find), null, false);
        MpFields.allowLongText(findBox);
        final TextInputEditText etFind = (TextInputEditText) findBox.getEditText();
        TextInputLayout replaceBox = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.replace_with), null, false);
        MpFields.allowLongText(replaceBox);
        final TextInputEditText etReplace = (TextInputEditText) replaceBox.getEditText();
        final com.google.android.material.materialswitch.MaterialSwitch swMatchCase =
                MpFields.switchControl(dialogContext, activity.getString(R.string.match_case),
                        UiPortsPrefs.uiStore().open("search_prefs")
                                .getBoolean("strings_replace_all_match_case", true), null);

        container.addView(findBox);
        container.addView(replaceBox);
        container.addView(swMatchCase);

        AlertDialog replaceAllDialog = builder
                .setTitle(R.string.replace_in_all_strings)
                .setView(container)
                .setPositiveButton(R.string.replace, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        SearchHistoryDropdown.attach(findBox, etFind, SearchHistoryStore.KEY_DEX_STRINGS_FILTER, activity, replaceAllDialog);
        KeyboardUtil.focusOnShow(replaceAllDialog, etFind, false);
        replaceAllDialog.show();
        replaceAllDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String find = etFind.getText().toString();
            String replace = etReplace.getText().toString();
            if (find.isEmpty()) {
                MpFields.setError(findBox, activity.getString(R.string.invalid_values));
                return;
            }
            UiPortsPrefs.uiStore().open("search_prefs").edit()
                    .putBoolean("strings_replace_all_match_case", swMatchCase.isChecked())
                    .apply();
            if (!find.trim().isEmpty()) {
                UiPortsFiles.searchHistoryStore().push(SearchHistoryStore.KEY_DEX_STRINGS_FILTER, find);
            }
            new StringBatchTask(activity, null, find, replace, swMatchCase.isChecked(), null).start();
            replaceAllDialog.dismiss();
        });
    }

    public void applyStringChanges(final StringAdapter adapter, final View btnApply) {
        final Map<String, String> changes = new LinkedHashMap<>(adapter.getModifiedStrings());
        if (changes.isEmpty()) return;
        new StringBatchTask(activity, changes, null, null, true, () -> {
            adapter.clearModifications();
            btnApply.setVisibility(View.GONE);
            activity.loadStrings();
        }).start();
    }

    /** Toolbar counter for the strings/translation tab: "modified/total". */
}
