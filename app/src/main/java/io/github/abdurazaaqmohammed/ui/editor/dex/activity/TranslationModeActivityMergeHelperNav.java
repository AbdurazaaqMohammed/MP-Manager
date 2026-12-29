package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.app.Activity;
import android.content.Context;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.StringAdapter;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Language and jump dialog builders for TranslationModeActivity.
 * Host state and callbacks arrive as explicit parameters.
 */
public final class TranslationModeActivityMergeHelperNav {

    private TranslationModeActivityMergeHelperNav() {
    }

    public static void showLanguageDialog(Activity activity, String currentLanguage,
                                          Consumer<String> onLanguageSelected) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(dialogContext, 16);
        root.setPadding(pad, Extensions.dp2px(dialogContext, 8), pad, 0);

        TextInputLayout inputBox = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.translation_language_hint), null, false);
        EditText input = inputBox.getEditText();
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setText(currentLanguage);
        root.addView(inputBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TranslationModeActivityMergeHelper.applyDialogInsets(builder, dialogContext);

        AlertDialog dialog = builder
                .setTitle(R.string.translation_language)
                .setView(TranslationModeActivityMergeHelper.boundedDialogScroll(dialogContext, root))
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String val = input.getText() == null ? "" : input.getText().toString().trim();
                    onLanguageSelected.accept(val);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        TranslationModeActivityMergeHelper.applyChrome(dialog);
    }

    public static void showJumpDialog(Activity activity, StringAdapter adapter, int visibleCount,
                                      IntConsumer scrollToPosition, Consumer<String> openItem) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Extensions.dp2px(dialogContext, 16);
        root.setPadding(pad, Extensions.dp2px(dialogContext, 8), pad, 0);

        TextInputLayout inputBox = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.translation_jump_hint, visibleCount), null, false);
        EditText input = inputBox.getEditText();
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        root.addView(inputBox, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TranslationModeActivityMergeHelper.applyDialogInsets(builder, dialogContext);

        AlertDialog dialog = builder
                .setTitle(R.string.translation_jump)
                .setView(TranslationModeActivityMergeHelper.boundedDialogScroll(dialogContext, root))
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        TranslationModeActivityMergeHelper.applyChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String val = input.getText() == null ? "" : input.getText().toString().trim();
            int n;
            try {
                n = Integer.parseInt(val);
            } catch (NumberFormatException e) {
                Extensions.showMessage(dialog, activity.getString(R.string.translation_jump_out_of_range, visibleCount));
                return;
            }
            if (n < 1 || n > visibleCount) {
                Extensions.showMessage(dialog, activity.getString(R.string.translation_jump_out_of_range, visibleCount));
                return;
            }
            dialog.dismiss();
            String item = adapter.getDisplayedStringAt(n - 1);
            int rowPos = adapter.displayedIndexOf(item);
            if (rowPos >= 0) scrollToPosition.accept(rowPos);
            if (!adapter.isSelectionMode() && item != null) {
                openItem.accept(item);
            }
        });
    }
}
