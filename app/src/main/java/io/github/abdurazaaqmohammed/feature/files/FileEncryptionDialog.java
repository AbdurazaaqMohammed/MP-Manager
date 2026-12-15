package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;

/** Password prompts and background worker for the Tools sheet crypto rows. */
public final class FileEncryptionDialog {

    private FileEncryptionDialog() {
    }

    private static void feedback(MainActivity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(MainActivity activity, @androidx.annotation.StringRes int resId) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        feedback(activity, activity.getString(resId));
    }

    public static void showEncrypt(MainActivity activity, List<File> files, Runnable onFinished) {
        List<File> targets = regularFiles(files);
        if (targets.isEmpty()) {
            feedback(activity, R.string.file_tools_no_files);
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
        // Setting the password variation resets the typeface; restore the app font.
        AppFont.applyTo(password);
        AppFont.applyTo(confirm);

        Context dialogContext = builder.getContext();
        LinearLayout column = new LinearLayout(dialogContext);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(dialogContext, 20);
        column.setPadding(pad, dp(dialogContext, 4), pad, 0);
        column.addView(passwordBox);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(dialogContext, 10);
        confirmBox.setLayoutParams(lp);
        column.addView(confirmBox);
        TextView summary = new TextView(dialogContext);
        summary.setText(activity.getResources().getQuantityString(
                R.plurals.file_tools_selected, targets.size(), targets.size()));
        summary.setTextSize(12);
        summary.setTextColor(MaterialColors.getColor(summary,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        summary.setPadding(0, dp(dialogContext, 10), 0, 0);
        AppFont.applyTo(summary);
        column.addView(summary);
        int backgroundInset = dp(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        builder.setView(boundedScroll(dialogContext, column));

        AlertDialog dialog = DialogUtil.showHorizontal(
                builder.setPositiveButton(R.string.encrypt_file, null));
        if (dialog != null) {
            applyDialogChrome(dialog);
            // showHorizontal already showed the dialog, so install now; the
            // listener reinstalls on any re-show. This keeps validation open.
            Runnable installPositive = () -> {
                if (dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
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
                    });
                }
            };
            dialog.setOnShowListener(ignored -> installPositive.run());
            installPositive.run();
        }
    }

    public static void showDecrypt(MainActivity activity, List<File> files, Runnable onFinished) {
        List<File> targets = regularFiles(files);
        if (targets.isEmpty()) {
            feedback(activity, R.string.decrypt_none_selected);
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
        // Setting the password variation resets the typeface; restore the app font.
        AppFont.applyTo(password);
        Context dialogContext = builder.getContext();
        LinearLayout column = new LinearLayout(dialogContext);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(dialogContext, 20);
        column.setPadding(pad, dp(dialogContext, 4), pad, 0);
        column.addView(passwordBox);
        int backgroundInset = dp(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        builder.setView(boundedScroll(dialogContext, column));

        AlertDialog dialog = DialogUtil.showHorizontal(
                builder.setPositiveButton(R.string.decrypt_file, null));
        if (dialog != null) {
            applyDialogChrome(dialog);
            // showHorizontal already showed the dialog, so install now; the
            // listener reinstalls on any re-show. This keeps validation open.
            Runnable installPositive = () -> {
                if (dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                        String text = password.getText().toString();
                        if (text.isEmpty()) {
                            passwordBox.setError(activity.getString(R.string.encrypt_password_required));
                            return;
                        }
                        char[] secret = text.toCharArray();
                        password.setText("");
                        dialog.dismiss();
                        run(activity, targets, secret, false, onFinished);
                    });
                }
            };
            dialog.setOnShowListener(ignored -> installPositive.run());
            installPositive.run();
        }
    }

    /**
     * Wraps a dialog body in the bounded-scroll precedent (24dp background
     * insets, 48dp minimum viewport, 55% cap) so short/large-font windows
     * keep the actions reachable: AppCompat replaces custom-view
     * LayoutParams during attachment, so measurement is bounded instead.
     */
    // The inflated alert title/buttons bypass the activity inflater Factory2
    // (they inflate through the dialog context), so apply the app font
    // explicitly. No-op without a custom font.
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static NestedScrollView boundedScroll(Context context, View body) {
        NestedScrollView scroll = new NestedScrollView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        // AlertDialogLayout reserves only the footer minimum
                        // before measuring us. Leave room for its full height,
                        // including the shared action bar's stacked fallback.
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                // Never let panel/inset accounting collapse the viewport to
                // nothing: keep a 48dp minimum, still within the 55% cap.
                int minViewport = Math.min(dp(getContext(), 48), Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(body, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private static void run(MainActivity activity, List<File> files, char[] secret,
                            boolean encrypt, Runnable onFinished) {
        ProgressManager progress = new ProgressManager(activity, false)
                .setOperation(encrypt ? R.string.encrypt_file : R.string.decrypt_file)
                .setText(activity.getString(
                        encrypt ? R.string.encrypt_in_progress : R.string.decrypt_in_progress,
                        files.isEmpty() ? "" : files.get(0).getName()))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            int done = 0;
            String firstFailure = null;
            try {
                int total = files.size();
                progress.setProgress(0, Math.max(1, total));
                progress.setItems(0, total);
                for (int i = 0; i < total; i++) {
                    if (progress.isCancelling() || Thread.currentThread().isInterrupted()) break;
                    File source = files.get(i);
                    progress.setText(activity.getString(
                            encrypt ? R.string.encrypt_in_progress : R.string.decrypt_in_progress,
                            source.getName()));
                    File target = null;
                    try {
                        File wanted = encrypt
                                ? FileEncryptionTool.defaultEncryptedFile(source)
                                : FileEncryptionTool.defaultDecryptedFile(source);
                        target = FileEncryptionTool.uniqueTarget(wanted);
                        if (encrypt) FileEncryptionTool.encrypt(source, target, secret);
                        else FileEncryptionTool.decrypt(source, target, secret);
                        if (progress.isCancelling() || Thread.currentThread().isInterrupted()) {
                            if (target.exists()) target.delete();
                            break;
                        }
                        done++;
                    } catch (IOException e) {
                        if (progress.isCancelling() || Thread.currentThread().isInterrupted()) {
                            if (target != null && target.exists()) target.delete();
                            break;
                        }
                        if (firstFailure == null) firstFailure = e.getMessage();
                    }
                    progress.setProgress(i + 1, total);
                    progress.setItems(i + 1, total);
                }
            } finally {
                Arrays.fill(secret, '\0');
                progress.onFinished();
                progress.dismiss();
            }
            final int succeeded = done;
            final String failure = firstFailure;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (progress.isCancelling()) {
                    if (succeeded > 0) {
                        feedback(activity, activity.getString(
                                encrypt ? R.string.encrypt_done_count : R.string.decrypt_done_count,
                                succeeded));
                    } else {
                        feedback(activity, R.string.op_cancelled);
                    }
                    if (succeeded > 0 && onFinished != null) onFinished.run();
                    return;
                }
                if (succeeded > 0) {
                    feedback(activity, activity.getString(
                            encrypt ? R.string.encrypt_done_count : R.string.decrypt_done_count,
                            succeeded));
                }
                if (failure != null) {
                    String lower = failure == null ? "" : failure.toLowerCase(java.util.Locale.ROOT);
                    String message = lower.contains("wrong password") || lower.contains("tag")
                            ? activity.getString(R.string.decrypt_wrong_password)
                            : activity.getString(encrypt ? R.string.encrypt_failed
                            : R.string.decrypt_failed, failure);
                    feedback(activity, message);
                }
                if (onFinished != null) onFinished.run();
            });
        });
        progress.bindFuture(future);
    }

    private static List<File> regularFiles(List<File> files) {
        List<File> result = new ArrayList<>();
        if (files == null) return result;
        for (File file : files) {
            if (file != null && file.isFile()) result.add(file);
        }
        return result;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
