package io.github.abdurazaaqmohammed.ui.editor.arsc;

import android.app.Activity;
import android.content.Context;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.codehasan.colorpicker.extensions.Extensions;
import io.github.abdurazaaqmohammed.domain.translation.SavedDictionaryHelper;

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
        File dir = new File(UiPortsPrefs.uiPrefs().appPathDir(), "dictionaries");        return !dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory() ? null : dir;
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
        AlertDialog dialog = DialogUtil.showStyled(builder);
        if (!applyOnly) {
            dialog.getListView().setOnItemLongClickListener((parent, view, position, id) -> {
                int idx = (int) id;
                if (idx < 0 || idx >= dictionaries.size()) return false;
                File target = dictionaries.get(idx);
                DialogUtil.showStyled(BaseDialog.builder(activity)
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
                return true;
            });
        }
    }

    private static void showDictionarySummary(Activity activity, File file) {
        AppExecutors.io().execute(() -> {
            Map<String, String> entries = SavedDictionaryHelper.parseFile(file);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                DialogUtil.showStyled(BaseDialog.builder(activity)
                        .setTitle(file.getName())
                        .setMessage(activity.getString(R.string.translation_dictionary_entry_count, entries.size()))
                        .setPositiveButton(android.R.string.ok, null));
            });
        });
    }

    private static void showMultiDeleteDialog(
            Activity activity,
            @Nullable String preferredPrefix,
            List<File> dictionaries,
            @Nullable OnDictionarySelected onApply) {
        List<String> names = new ArrayList<>(dictionaries.size());
        for (File dictionary : dictionaries) {
            names.add(dictionary.getName());
        }
        boolean[] checked = new boolean[dictionaries.size()];
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        LinearLayout panel = UiButtons.createMultiChoicePanel(builder.getContext(), names, checked,
                activity.getString(android.R.string.selectAll),
                activity.getString(R.string.invert_selection));
        AlertDialog dlg = DialogUtil.showStyled(builder
                .setTitle(R.string.delete)
                .setView(panel)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete, null));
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

}
