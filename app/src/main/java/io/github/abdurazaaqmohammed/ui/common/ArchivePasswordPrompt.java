package io.github.abdurazaaqmohammed.ui.common;

import android.app.Activity;
import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

/**
 * Shared password dialog and retry loop for opening, listing, and extracting
 * entries from password-protected ZIP, 7z, and RAR archives.
 */
public final class ArchivePasswordPrompt {

    @FunctionalInterface
    public interface ArchiveTask {
        void run(@Nullable char[] password) throws Exception;
    }

    private ArchivePasswordPrompt() {
    }

    /**
     * Prompts on the UI thread and blocks the calling worker thread until the user
     * confirms or cancels. Returns {@code null} on cancellation or teardown.
     */
    @Nullable
    public static char[] prompt(Activity activity, boolean wrongRetry) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return null;
        final char[][] result = new char[1][];
        final CountDownLatch latch = new CountDownLatch(1);
        activity.runOnUiThread(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) {
                latch.countDown();
                return;
            }
            try {
                MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
                Context dialogContext = builder.getContext();
                TextInputLayout field = MpFields.outlinedText(dialogContext,
                        dialogContext.getString(R.string.password),
                        wrongRetry ? dialogContext.getString(R.string.wrong_unzip_password) : null, false);
                TextInputEditText input = (TextInputEditText) field.getEditText();
                input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                input.setSingleLine(true);
                // Password input type resets the typeface; restore the user's selected app font.
                AppFont.applyTo(input);
                // setSingleLine installs its own transformation, so restore password masking last.
                input.setTransformationMethod(PasswordTransformationMethod.getInstance());

                int padH = Math.round(20 * dialogContext.getResources().getDisplayMetrics().density);
                FrameLayout container = new FrameLayout(dialogContext);
                container.setPadding(padH, padH / 2, padH, 0);
                container.addView(field, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

                DialogUtil.showHorizontal(builder
                        .setTitle(R.string.password)
                        .setView(container)
                        .setPositiveButton(android.R.string.ok, (d, w) -> result[0] = passwordOf(input))
                        .setNegativeButton(android.R.string.cancel, (d, w) -> result[0] = null)
                        .setOnCancelListener(d -> result[0] = null)
                        .setOnDismissListener(d -> latch.countDown()));
            } catch (Exception e) {
                result[0] = null;
                latch.countDown();
            }
        });
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
        return result[0];
    }

    private static char[] passwordOf(TextInputEditText input) {
        Editable text = input.getText();
        return text == null ? new char[0] : text.toString().toCharArray();
    }

    /**
     * Runs {@code task} using any cached password for {@code archive}, prompting on
     * missing/wrong passwords and caching successful credentials in memory.
     */
    public static void runWithPassword(Activity activity, File archive,
                                       boolean preCheckNeedsPassword,
                                       @Nullable Runnable beforePromptUi,
                                       ArchiveTask task) throws IOException {
        char[] password = ArchiveBrowseUtil.getCachedPassword(archive);
        while (true) {
            try {
                if (preCheckNeedsPassword && (password == null || password.length == 0)
                        && ArchiveUtil.needsPassword(archive)) {
                    if (beforePromptUi != null) beforePromptUi.run();
                    password = prompt(activity, false);
                    if (password == null) throw new TransferCancelledException();
                    ArchiveBrowseUtil.putCachedPassword(archive, password);
                }
                task.run(password);
                if (password != null && password.length > 0) {
                    ArchiveBrowseUtil.putCachedPassword(archive, password);
                }
                return;
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e)) {
                    if (e instanceof TransferCancelledException tce) throw tce;
                    throw new TransferCancelledException();
                }
                if (!ArchiveUtil.isPasswordError(e)) {
                    if (e instanceof IOException io) throw io;
                    if (e instanceof RuntimeException re) throw re;
                    throw new IOException(e);
                }
                boolean wasRetry = password != null && password.length > 0;
                ArchiveBrowseUtil.clearCachedPassword(archive);
                if (beforePromptUi != null) beforePromptUi.run();
                password = prompt(activity, wasRetry);
                if (password == null) throw new TransferCancelledException();
                ArchiveBrowseUtil.putCachedPassword(archive, password);
            }
        }
    }

    /** Extracts a single archive entry with password prompt/retry and session caching. */
    public static void extractEntry(Activity activity, File archive, String entryPath, File outFile) throws IOException {
        runWithPassword(activity, archive, false, null,
                pw -> ArchiveBrowseUtil.extractEntry(archive, entryPath, outFile, pw));
    }

    /** Extracts multiple entries in one batch with password prompt/retry and session caching. */
    public static void extractEntries(Activity activity, File archive, Map<String, File> targets,
                                      @Nullable FileUtils.TransferListener listener) throws IOException {
        runWithPassword(activity, archive, true, null,
                pw -> ArchiveBrowseUtil.extractEntries(archive, targets, pw, listener));
    }

    /**
     * Prompts the user for {@code archive}'s password, validates it against the archive,
     * and stores it in the session cache on success. Returns {@code false} if cancelled.
     */
    public static boolean promptAndCache(Activity activity, File archive) throws IOException {
        boolean wrongRetry = false;
        while (true) {
            char[] pw = prompt(activity, wrongRetry);
            if (pw == null) return false;
            if (pw.length == 0) {
                wrongRetry = true;
                continue;
            }
            try {
                ArchiveBrowseUtil.verifyPassword(archive, pw);
                ArchiveBrowseUtil.putCachedPassword(archive, pw);
                return true;
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e)) return false;
                if (!ArchiveUtil.isPasswordError(e)) {
                    if (e instanceof IOException io) throw io;
                    throw new IOException(e);
                }
                ArchiveBrowseUtil.clearCachedPassword(archive);
                wrongRetry = true;
            }
        }
    }
}
