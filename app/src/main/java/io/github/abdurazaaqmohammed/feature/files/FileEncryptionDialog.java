package io.github.abdurazaaqmohammed.feature.files;

import android.text.InputType;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.codehasan.colorpicker.extensions.Extensions;

/** Password prompts and background worker for the Tools sheet crypto rows. */
public final class FileEncryptionDialog {

    private FileEncryptionDialog() {
    }

    public static void showEncrypt(MainActivity activity, List<File> files, Runnable onFinished) {
        List<File> targets = regularFiles(files);
        if (targets.isEmpty()) {
            Extensions.showMessage(activity, R.string.file_tools_no_files);
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity)
                .setTitle(R.string.encrypt_password_title)
                .setIcon(R.drawable.lock_24px)
                .setNegativeButton(android.R.string.cancel, null);
        TextInputLayout passwordBox = MpFields.outlinedText(builder.getContext(),
                activity.getString(R.string.encrypt_password_hint), null, false);
        TextInputLayout confirmBox = MpFields.outlinedText(builder.getContext(),
                activity.getString(R.string.encrypt_password_confirm_hint), null, false);
        EditText password = passwordBox.getEditText();
        EditText confirm = confirmBox.getEditText();
        password.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        confirm.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        LinearLayout column = new LinearLayout(builder.getContext());
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 20);
        column.setPadding(pad, dp(activity, 4), pad, 0);
        column.addView(passwordBox);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(activity, 10);
        confirmBox.setLayoutParams(lp);
        column.addView(confirmBox);
        TextView summary = new TextView(builder.getContext());
        summary.setText(activity.getResources().getQuantityString(
                R.plurals.file_tools_selected, targets.size(), targets.size()));
        summary.setTextSize(12);
        summary.setPadding(0, dp(activity, 10), 0, 0);
        column.addView(summary);
        builder.setView(column);

        AlertDialog dialog = builder.setPositiveButton(R.string.encrypt_file, null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String first = password.getText().toString();
                    String second = confirm.getText().toString();
                    if (first.isEmpty()) {
                        passwordBox.setError(activity.getString(R.string.encrypt_password_required));
                        return;
                    }
                    if (first.length() < 4) {
                        passwordBox.setError(activity.getString(R.string.encrypt_password_too_short));
                        return;
                    }
                    if (!first.equals(second)) {
                        confirmBox.setError(activity.getString(R.string.encrypt_password_mismatch));
                        return;
                    }
                    char[] secret = first.toCharArray();
                    password.setText("");
                    confirm.setText("");
                    dialog.dismiss();
                    run(activity, targets, secret, true, onFinished);
                }));
        dialog.show();
    }

    public static void showDecrypt(MainActivity activity, List<File> files, Runnable onFinished) {
        List<File> targets = regularFiles(files);
        if (targets.isEmpty()) {
            Extensions.showMessage(activity, R.string.decrypt_none_selected);
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity)
                .setTitle(R.string.decrypt_password_title)
                .setIcon(R.drawable.lock_open_24px)
                .setNegativeButton(android.R.string.cancel, null);
        TextInputLayout passwordBox = MpFields.outlinedText(builder.getContext(),
                activity.getString(R.string.encrypt_password_hint), null, false);
        EditText password = passwordBox.getEditText();
        password.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout column = new LinearLayout(builder.getContext());
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(activity, 20);
        column.setPadding(pad, dp(activity, 4), pad, 0);
        column.addView(passwordBox);
        builder.setView(column);

        AlertDialog dialog = builder.setPositiveButton(R.string.decrypt_file, null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String text = password.getText().toString();
                    if (text.isEmpty()) {
                        passwordBox.setError(activity.getString(R.string.encrypt_password_required));
                        return;
                    }
                    char[] secret = text.toCharArray();
                    password.setText("");
                    dialog.dismiss();
                    run(activity, targets, secret, false, onFinished);
                }));
        dialog.show();
    }

    private static void run(MainActivity activity, List<File> files, char[] secret,
                            boolean encrypt, Runnable onFinished) {
        ProgressManager progress = new ProgressManager(activity, true).show();
        AppExecutors.io().execute(() -> {
            int done = 0;
            String firstFailure = null;
            try {
                for (File source : files) {
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        if (progress != null) {
                            progress.setText(activity.getString(
                                    encrypt ? R.string.encrypt_in_progress : R.string.decrypt_in_progress,
                                    source.getName()));
                        }
                    });
                    try {
                        File wanted = encrypt
                                ? FileEncryptionTool.defaultEncryptedFile(source)
                                : FileEncryptionTool.defaultDecryptedFile(source);
                        File target = FileEncryptionTool.uniqueTarget(wanted);
                        if (encrypt) FileEncryptionTool.encrypt(source, target, secret);
                        else FileEncryptionTool.decrypt(source, target, secret);
                        done++;
                    } catch (IOException e) {
                        if (firstFailure == null) firstFailure = e.getMessage();
                    }
                }
            } finally {
                Arrays.fill(secret, '\0');
            }
            final int succeeded = done;
            final String failure = firstFailure;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (progress != null) progress.dismiss();
                if (succeeded > 0) {
                    Extensions.showMessage(activity, activity.getString(
                            encrypt ? R.string.encrypt_done_count : R.string.decrypt_done_count,
                            succeeded));
                }
                if (failure != null) {
                    String lower = failure == null ? "" : failure.toLowerCase(java.util.Locale.ROOT);
                    String message = lower.contains("wrong password") || lower.contains("tag")
                            ? activity.getString(R.string.decrypt_wrong_password)
                            : activity.getString(encrypt ? R.string.encrypt_failed
                            : R.string.decrypt_failed, failure);
                    Extensions.showMessage(activity, message);
                }
                if (onFinished != null) onFinished.run();
            });
        });
    }

    private static List<File> regularFiles(List<File> files) {
        List<File> result = new ArrayList<>();
        if (files == null) return result;
        for (File file : files) {
            if (file != null && file.isFile()) result.add(file);
        }
        return result;
    }

    private static int dp(MainActivity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
