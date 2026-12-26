package io.github.abdurazaaqmohammed.re.translation;

import android.app.Activity;
import android.content.Context;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.codehasan.colorpicker.extensions.Extensions;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SavedDictionaryHelper;

/**
 * Shared UI helpers for locating, inspecting, applying, and deleting saved translation
 * dictionaries ({@code .json} and {@code .mtd}) in {@code <appDir>/dictionaries}.
 */
public final class DictionaryUiHelper {

    public interface OnDictionarySelected {
        void onSelected(File file);
    }

    private DictionaryUiHelper() {
    }

    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(Activity activity, @androidx.annotation.StringRes int resId) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        feedback(activity, activity.getString(resId));
    }

    /** Returns the shared dictionaries directory, creating it if needed, or {@code null} on failure. */
    @Nullable
    public static File dictionaryDir(Context context) {
        File dir = new File(UiPrefs.appPathDir(context, UiPrefs.defaultAppDir()), "dictionaries");
        return !dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory() ? null : dir;
    }

    /**
     * Opens the dictionary manager dialog listing every {@code .json} and {@code .mtd} file in
     * the dictionaries folder (files matching {@code preferredPrefix + "_"} are listed first).
     *
     * @param onApply optional callback when a dictionary row is tapped; when {@code null}, tapping
     *                shows a preview of the dictionary's entry count.
     */
    public static void showDictionaryManager(
            Activity activity,
            @Nullable String preferredPrefix,
            boolean applyOnly,
            @Nullable OnDictionarySelected onApply) {
        File dir = dictionaryDir(activity);
        if (dir == null) {
            feedback(activity, R.string.translation_dict_dir_failed);
            return;
        }
        List<File> dictionaries = SavedDictionaryHelper.listAllDictionariesPrioritized(dir, preferredPrefix);
        if (dictionaries.isEmpty()) {
            feedback(activity, R.string.translation_no_dictionaries_saved);
            return;
        }
        CharSequence[] names = new CharSequence[dictionaries.size()];
        for (int i = 0; i < dictionaries.size(); i++) {
            names[i] = dictionaries.get(i).getName();
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity)
                .setTitle(R.string.translation_dictionary_manager)
                .setItems(names, (dialog, which) -> {
                    File chosen = dictionaries.get(which);
                    if (onApply != null) {
                        onApply.onSelected(chosen);
                    } else {
                        showDictionarySummary(activity, chosen);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null);
        if (!applyOnly) {
            builder.setNeutralButton(R.string.delete, (d, w) ->
                    showMultiDeleteDialog(activity, preferredPrefix, dictionaries, onApply));
        }
        AlertDialog dialog = builder.create();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        applyChrome(dialog);
        if (!applyOnly) {
            dialog.getListView().setOnItemLongClickListener((parent, view, position, id) -> {
                int idx = (int) id;
                if (idx < 0 || idx >= dictionaries.size()) return false;
                File target = dictionaries.get(idx);
                AlertDialog confirm = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                        .setTitle(R.string.delete)
                        .setMessage(activity.getString(R.string.translation_delete_dictionary, target.getName()))
                        .setPositiveButton(R.string.delete, (d, w) -> {
                            if (target.delete()) {
                                dialog.dismiss();
                                showDictionaryManager(activity, preferredPrefix, false, onApply);
                            } else {
                                feedback(activity,
                                        activity.getString(R.string.delete_failed, target.getName()));
                            }
                        })
                        .setNegativeButton(android.R.string.cancel, null));
                applyChrome(confirm);
                return true;
            });
        }
    }

    private static void showDictionarySummary(Activity activity, File file) {
        AppExecutors.io().execute(() -> {
            Map<String, String> entries = SavedDictionaryHelper.parseFile(file);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                AlertDialog summary = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                        .setTitle(file.getName())
                        .setMessage(activity.getString(R.string.translation_dictionary_entry_count, entries.size()))
                        .setPositiveButton(android.R.string.ok, null));
                applyChrome(summary);
            });
        });
    }

    private static void showMultiDeleteDialog(
            Activity activity,
            @Nullable String preferredPrefix,
            List<File> dictionaries,
            @Nullable OnDictionarySelected onApply) {
        CharSequence[] names = new CharSequence[dictionaries.size()];
        boolean[] checked = new boolean[dictionaries.size()];
        for (int i = 0; i < dictionaries.size(); i++) {
            names[i] = dictionaries.get(i).getName();
        }
        AlertDialog dlg = BaseDialog.builder(activity)
                .setTitle(R.string.delete)
                .setMultiChoiceItems(names, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete, null)
                .create();
        DialogUtil.keepButtonsHorizontal(dlg);
        dlg.show();
        applyChrome(dlg);
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int deleted = 0;
            for (int i = 0; i < dictionaries.size(); i++) {
                if (checked[i] && dictionaries.get(i).delete()) deleted++;
            }
            if (deleted == 0) {
                // Dialog-window feedback stays on Extensions: MpFeedback
                // has no dialog anchor and this dialog stays open.
                Extensions.showMessage(dlg, activity.getString(R.string.translation_select_at_least_one));
                return;
            }
            dlg.dismiss();
            showDictionaryManager(activity, preferredPrefix, false, onApply);
        });
    }

    private static void applyChrome(AlertDialog dialog) {
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }
}
