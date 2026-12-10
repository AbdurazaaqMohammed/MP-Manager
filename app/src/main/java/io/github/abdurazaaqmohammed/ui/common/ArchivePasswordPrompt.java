package io.github.abdurazaaqmohammed.ui.common;

import android.app.Activity;
import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.util.Log;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchivePasswordStore;
import io.github.abdurazaaqmohammed.util.archive.ArchiveUtil;
import io.github.abdurazaaqmohammed.util.archive.SavedPasswordAutofill;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

/**
 * Shared password dialog and retry loop for opening, listing, and extracting
 * entries from password-protected ZIP, 7z, and RAR archives.
 */
public final class ArchivePasswordPrompt {

    private static final String TAG = "ArchivePasswordPrompt";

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
    /** Dialog result: the typed password plus the user's remember choice. */
    private static final class PromptResult {
        final char[] password;
        final boolean remember;

        PromptResult(char[] password, boolean remember) {
            this.password = password;
            this.remember = remember;
        }
    }

    @Nullable
    public static char[] prompt(Activity activity, boolean wrongRetry) {
        PromptResult result = prompt(activity, wrongRetry, null);
        return result == null ? null : result.password;
    }

    /**
     * Prompts on the UI thread and blocks the calling worker thread until the user
     * confirms or cancels. Returns {@code null} on cancellation or teardown.
     *
     * @param saveLabel archive name shown next to the "remember" checkbox, or
     *                  {@code null} to hide saving entirely
     */
    @Nullable
    private static PromptResult prompt(Activity activity, boolean wrongRetry,
                                       @Nullable String saveLabel) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return null;
        final PromptResult[] result = new PromptResult[1];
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
                LinearLayout container = new LinearLayout(dialogContext);
                container.setOrientation(LinearLayout.VERTICAL);
                container.setPadding(padH, padH / 2, padH, 0);
                container.addView(field, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                final MaterialCheckBox remember;
                if (saveLabel != null) {
                    remember = new MaterialCheckBox(dialogContext);
                    remember.setText(dialogContext.getString(R.string.archive_password_remember, saveLabel));
                    remember.setChecked(false);
                    container.addView(remember, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                } else {
                    remember = null;
                }

                builder.setTitle(R.string.password)
                        .setView(container)
                        .setPositiveButton(android.R.string.ok, (d, w) ->
                                result[0] = new PromptResult(passwordOf(input),
                                        remember != null && remember.isChecked()))
                        .setNegativeButton(android.R.string.cancel, (d, w) -> result[0] = null)
                        .setNeutralButton(R.string.archive_saved_passwords, null)
                        .setOnCancelListener(d -> result[0] = null)
                        .setOnDismissListener(d -> latch.countDown());
                AlertDialog dialog = DialogUtil.showHorizontal(builder);
                if (dialog != null) {
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
                            .setOnClickListener(v -> ArchivePasswordsDialog.show(activity));
                }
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
        boolean remember = false;
        while (true) {
            try {
                if (preCheckNeedsPassword && (password == null || password.length == 0)
                        && ArchiveUtil.needsPassword(archive)) {
                    if (beforePromptUi != null) beforePromptUi.run();
                    // Verify saved candidates read-only; the task itself runs
                    // exactly once below with the winner. Running the task per
                    // candidate would repeat its side effects (e.g. moving
                    // existing destination files to the recycle bin) for every
                    // wrong saved password.
                    char[] saved = trySavedPasswordsForArchive(activity, archive);
                    if (saved != null) {
                        password = saved;
                        ArchiveBrowseUtil.putCachedPassword(archive, saved);
                    } else {
                        PromptResult choice = prompt(activity, false, archive.getName());
                        if (choice == null) throw new TransferCancelledException();
                        password = choice.password;
                        remember = choice.remember;
                        ArchiveBrowseUtil.putCachedPassword(archive, password);
                    }
                }
                task.run(password);
                if (password != null && password.length > 0) {
                    ArchiveBrowseUtil.putCachedPassword(archive, password);
                    if (remember) saveArchivePassword(activity, archive, password);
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
                char[] failedPassword = password;
                ArchiveBrowseUtil.clearCachedPassword(archive);
                if (beforePromptUi != null) beforePromptUi.run();
                // A saved password may fit even though the last typed one did
                // not. Verification is read-only; the task re-runs once at the
                // top of the loop with the winner (unless it is the password
                // that just failed, which would loop without prompting).
                char[] saved;
                try {
                    saved = trySavedPasswordsForArchive(activity, archive);
                } catch (Exception savedFailure) {
                    if (savedFailure instanceof IOException io) throw io;
                    if (savedFailure instanceof RuntimeException re) throw re;
                    throw new IOException(savedFailure);
                }
                if (saved != null && !Arrays.equals(saved, failedPassword)) {
                    password = saved;
                    ArchiveBrowseUtil.putCachedPassword(archive, saved);
                    continue;
                }
                PromptResult choice = prompt(activity, wasRetry, archive.getName());
                if (choice == null) throw new TransferCancelledException();
                password = choice.password;
                remember = choice.remember;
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
        try {
            char[] saved = trySavedPasswordsForArchive(activity, archive);
            if (saved != null) {
                ArchiveBrowseUtil.putCachedPassword(archive, saved);
                return true;
            }
        } catch (Exception e) {
            if (!ArchiveUtil.isPasswordError(e)) {
                if (e instanceof IOException io) throw io;
                throw new IOException(e);
            }
        }
        boolean wrongRetry = false;
        while (true) {
            PromptResult choice = prompt(activity, wrongRetry, archive.getName());
            if (choice == null) return false;
            char[] pw = choice.password;
            if (pw.length == 0) {
                wrongRetry = true;
                continue;
            }
            try {
                ArchiveBrowseUtil.verifyPassword(archive, pw);
                ArchiveBrowseUtil.putCachedPassword(archive, pw);
                if (choice.remember) saveArchivePassword(activity, archive, pw);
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

    /**
     * Tries saved archive passwords against {@code archive} by read-only
     * verification (never by running the caller's task), without showing UI.
     * Returns the working password, or {@code null} when none fit. Vault
     * failures are non-fatal: autofill is an optimisation, not a requirement.
     */
    @Nullable
    private static char[] trySavedPasswordsForArchive(Activity activity, File archive)
            throws Exception {
        return trySavedPasswords(activity, archive.getName(),
                pw -> ArchiveBrowseUtil.verifyPassword(archive, pw));
    }

    @Nullable
    private static char[] trySavedPasswords(Activity activity, @Nullable String label,
                                            ArchiveTask task) throws Exception {
        ArchivePasswordStore store = archivePasswordStore(activity);
        if (store == null) return null;
        List<String> candidates;
        try {
            candidates = label != null ? store.candidatesFor(label) : store.candidates();
        } catch (Exception e) {
            Log.w(TAG, "Saved archive passwords could not be read", e);
            return null;
        }
        return SavedPasswordAutofill.trySaved(candidates, task::run);
    }

    /** Best-effort save after a verified password; never fails the archive operation. */
    private static void saveArchivePassword(Activity activity, File archive, char[] password) {
        try {
            ArchivePasswordStore store = archivePasswordStore(activity);
            if (store != null) store.remember(archive.getName(), new String(password), "");
        } catch (Exception e) {
            Log.w(TAG, "Archive password could not be saved", e);
        }
    }

    @Nullable
    private static ArchivePasswordStore archivePasswordStore(Activity activity) {
        try {
            return ArchivePasswordStore.open(activity);
        } catch (Exception e) {
            Log.w(TAG, "Archive password vault is unavailable", e);
            return null;
        }
    }
}
