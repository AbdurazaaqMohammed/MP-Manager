package io.github.abdurazaaqmohammed.re.apk;

import android.app.Activity;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.reandroid.arsc.chunk.TypeBlock;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscConfigOpResult;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscConfigOpStatus;
import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscDataPort;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;

/**
 * Shared UI actions and dialogs for copying, renaming, and deleting ARSC configuration blocks
 * across both {@link ArscEditorActivity} and {@link ArscEditorPlusActivity}.
 */
final class ArscConfigUi {

    private static final int MENU_COPY = 1;
    private static final int MENU_DELETE = 2;
    private static final int MENU_RENAME = 3;

    private ArscConfigUi() {
    }

    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(Activity activity, @androidx.annotation.StringRes int resId) {
        feedback(activity, activity.getString(resId));
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    /** Shows Copy / Delete / Rename actions anchored on a config row. */
    static void showSimpleConfigMenu(Activity activity, ArscDataPort data, TypeBlock tb,
                                     View anchor, Runnable onMutated) {
        if (activity == null || data == null || tb == null || anchor == null) return;
        PopupMenus.show(anchor, menu -> {
            menu.add(0, MENU_COPY, 0, android.R.string.copy);
            menu.add(0, MENU_DELETE, 1, R.string.delete);
            menu.add(0, MENU_RENAME, 2, R.string.rename);
        }, item -> {
            switch (item.getItemId()) {
                case MENU_COPY -> promptCopyConfig(activity, data, tb, onMutated);
                case MENU_DELETE -> confirmDeleteConfig(activity, data, tb, onMutated);
                case MENU_RENAME -> promptRenameConfig(activity, data, tb, onMutated);
                default -> {
                    return false;
                }
            }
            return true;
        });
    }

    /** Prompts for target qualifiers and copies {@code tb} into that configuration. */
    static void promptCopyConfig(Activity activity, ArscDataPort data, TypeBlock tb, Runnable onMutated) {
        promptQualifierOperation(activity, data, tb, true, onMutated);
    }

    /** Prompts for new qualifiers and renames {@code tb}. */
    static void promptRenameConfig(Activity activity, ArscDataPort data, TypeBlock tb, Runnable onMutated) {
        promptQualifierOperation(activity, data, tb, false, onMutated);
    }

    /** Confirms and deletes {@code tb}, invoking {@code onMutated} on success. */
    static void confirmDeleteConfig(Activity activity, ArscDataPort data, TypeBlock tb, Runnable onMutated) {
        if (activity == null || data == null || tb == null) return;
        String label = ServiceLocator.get().arscDataLoader().configLabel(tb);
        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(activity.getString(R.string.deletex, label))
                .setMessage(R.string.delete_entry_info)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    ArscConfigOpResult res = data.removeTypeBlock(tb);
                    if (res.status() == ArscConfigOpStatus.OK) {
                        if (onMutated != null) onMutated.run();
                        feedback(activity, res.entryCount() > 0
                                ? activity.getString(R.string.deleted_x_entries, res.entryCount())
                                : activity.getString(R.string.arsc_deleted_config_x, label));
                    } else {
                        feedback(activity, R.string.nothing_deleted);
                    }
                })));
    }

    private static void promptQualifierOperation(Activity activity, ArscDataPort data, TypeBlock tb,
                                                 boolean isCopy, Runnable onMutated) {
        if (activity == null || data == null || tb == null) return;
        String currentLabel = ServiceLocator.get().arscDataLoader().configLabel(tb);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        android.content.Context dialogContext = builder.getContext();
        EditText input = new EditText(dialogContext);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setSingleLine(true);
        input.setText(currentLabel);
        int dash = currentLabel.indexOf('-');
        if (dash >= 0 && dash + 1 <= currentLabel.length()) {
            input.setSelection(dash + 1, currentLabel.length());
        } else {
            input.setSelection(currentLabel.length());
        }

        String title = (isCopy ? activity.getString(R.string.copy_config)
                : activity.getString(R.string.rename_config)) + ": " + currentLabel;
        AlertDialog dialog = builder
                .setTitle(title)
                .setView(UiFields.wrap(dialogContext, input,
                        activity.getString(R.string.arsc_config_qualifiers_hint), 16))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(isCopy ? android.R.string.copy : R.string.rename, null)
                .create();
        KeyboardUtil.focusOnShow(dialog, input, false);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String raw = input.getText() == null ? "" : input.getText().toString();
            ArscConfigOpResult res = runOperation(data, tb, raw, isCopy, false);
            if (res.status() == ArscConfigOpStatus.EXISTS) {
                dialog.dismiss();
                confirmMergeCollision(activity, data, tb, raw, res.targetLabel(), isCopy, onMutated);
                return;
            }
            if (handleResultToast(activity, res, isCopy, onMutated)) {
                dialog.dismiss();
            }
        });
    }

    private static void confirmMergeCollision(Activity activity, ArscDataPort data, TypeBlock tb,
                                              String rawTarget, String targetLabel,
                                              boolean isCopy, Runnable onMutated) {
        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(targetLabel)
                .setMessage(activity.getString(R.string.arsc_config_exists_merge, targetLabel))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.arsc_merge, (d, w) -> {
                    ArscConfigOpResult merged = runOperation(data, tb, rawTarget, isCopy, true);
                    handleResultToast(activity, merged, isCopy, onMutated);
                })));
    }

    private static ArscConfigOpResult runOperation(ArscDataPort data, TypeBlock tb,
                                                 String rawTarget, boolean isCopy, boolean allowMerge) {
        return isCopy
                ? data.copyTypeBlock(tb, rawTarget, allowMerge)
                : data.renameTypeBlock(tb, rawTarget, allowMerge);
    }

    private static boolean handleResultToast(Activity activity, ArscConfigOpResult res,
                                             boolean isCopy, Runnable onMutated) {
        switch (res.status()) {
            case OK -> {
                if (onMutated != null) onMutated.run();
                feedback(activity, activity.getString(
                        isCopy ? R.string.arsc_copied_config_x : R.string.arsc_renamed_config_x,
                        res.targetLabel()));
                return true;
            }
            case SAME_CONFIG -> {
                feedback(activity, R.string.arsc_config_same);
                return false;
            }
            case INVALID_INPUT -> {
                feedback(activity, activity.getString(
                        R.string.arsc_invalid_qualifiers,
                        res.errorDetail() == null ? "" : res.errorDetail()));
                return false;
            }
            default -> {
                feedback(activity, R.string.arsc_update_failed);
                return false;
            }
        }
    }
}
