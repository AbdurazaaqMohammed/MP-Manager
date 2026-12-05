package io.github.abdurazaaqmohammed.feature.translation;

import android.app.Activity;
import android.content.Context;
import android.os.Environment;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.codehasan.colorpicker.extensions.Extensions;
import modder.hub.dexeditor.utils.SavedDictionaryHelper;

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

    /** Returns the shared dictionaries directory, creating it if needed, or {@code null} on failure. */
    @Nullable
    public static File dictionaryDir(Context context) {
        File dir = new File(
                new File(Environment.getExternalStorageDirectory(),
                        UiPrefs.appPathDir(context, UiPrefs.defaultAppDir())),
                "dictionaries");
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
            Extensions.showMessage(activity, activity.getString(R.string.translation_dict_dir_failed));
            return;
        }
        List<File> dictionaries = SavedDictionaryHelper.listAllDictionariesPrioritized(dir, preferredPrefix);
        if (dictionaries.isEmpty()) {
            Extensions.showMessage(activity, activity.getString(R.string.translation_no_dictionaries_saved));
            return;
        }
        CharSequence[] names = new CharSequence[dictionaries.size()];
        for (int i = 0; i < dictionaries.size(); i++) {
            names[i] = dictionaries.get(i).getName();
        }
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(activity)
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
        dialog.show();
        if (!applyOnly) {
            dialog.getListView().setOnItemLongClickListener((parent, view, position, id) -> {
                int idx = (int) id;
                if (idx < 0 || idx >= dictionaries.size()) return false;
                File target = dictionaries.get(idx);
                new MaterialAlertDialogBuilder(activity)
                        .setTitle(R.string.delete)
                        .setMessage(activity.getString(R.string.translation_delete_dictionary, target.getName()))
                        .setPositiveButton(R.string.delete, (d, w) -> {
                            if (target.delete()) {
                                dialog.dismiss();
                                showDictionaryManager(activity, preferredPrefix, false, onApply);
                            } else {
                                Extensions.showMessage(activity,
                                        activity.getString(R.string.delete_failed, target.getName()));
                            }
                        })
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
                return true;
            });
        }
    }

    private static void showDictionarySummary(Activity activity, File file) {
        AppExecutors.io().execute(() -> {
            Map<String, String> entries = SavedDictionaryHelper.parseFile(file);
            AppExecutors.runOnUiIfAlive(activity, () -> new MaterialAlertDialogBuilder(activity)
                    .setTitle(file.getName())
                    .setMessage(activity.getString(R.string.translation_dictionary_entry_count, entries.size()))
                    .setPositiveButton(android.R.string.ok, null)
                    .show());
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
        AlertDialog dlg = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.delete)
                .setMultiChoiceItems(names, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete, null)
                .create();
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int deleted = 0;
            for (int i = 0; i < dictionaries.size(); i++) {
                if (checked[i] && dictionaries.get(i).delete()) deleted++;
            }
            if (deleted == 0) {
                Extensions.showMessage(dlg, activity.getString(R.string.translation_select_at_least_one));
                return;
            }
            dlg.dismiss();
            showDictionaryManager(activity, preferredPrefix, false, onApply);
        });
    }
}
