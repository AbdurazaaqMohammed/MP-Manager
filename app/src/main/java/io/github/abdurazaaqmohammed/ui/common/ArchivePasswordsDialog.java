package io.github.abdurazaaqmohammed.ui.common;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.PersistableBundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.archive.ArchivePasswordStore;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.security.Credential;

/**
 * Manager for saved archive passwords: list, add, copy and delete entries kept
 * in the encrypted credential vault.
 *
 * <p>Opened from the archive password prompt and available as a standalone
 * dialog. Passwords are never shown on screen; the copy action places the
 * plaintext on the clipboard at the user's explicit request. Vault failures
 * (missing Keystore key, corrupt file) are reported once instead of crashing
 * the caller.
 */
public final class ArchivePasswordsDialog {

    private ArchivePasswordsDialog() {
    }

    /** Shows the manager for {@code activity}, loading entries from the vault. */
    public static void show(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        final ArchivePasswordStore store;
        try {
            store = ArchivePasswordStore.open(activity);
        } catch (Exception e) {
            showUnavailable(activity);
            return;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context context = builder.getContext();
        int padH = dp(context, 20);
        int padV = dp(context, 8);

        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(padH, padV, padH, 0);

        NestedScrollView scroll = new NestedScrollView(context);
        LinearLayout rows = new LinearLayout(context);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        MaterialButton add = textButton(context, R.string.archive_password_add);
        body.addView(add, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = builder
                .setTitle(R.string.archive_saved_passwords)
                .setView(body)
                .setNegativeButton(android.R.string.ok, null)
                .create();
        final Runnable[] refresh = new Runnable[1];
        final AtomicInteger loadGeneration = new AtomicInteger(0);
        refresh[0] = () -> reload(activity, context, rows, store, refresh[0], loadGeneration);
        dialog.setOnShowListener(d -> refresh[0].run());
        add.setOnClickListener(v -> showAddDialog(activity, store, refresh[0]));
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
    }

    private static void reload(Activity activity, Context context, LinearLayout rows,
                               ArchivePasswordStore store, Runnable refresh,
                               AtomicInteger loadGeneration) {
        // Vault reads (decrypt + parse) run off the UI thread; only the newest
        // load applies its rows, so rapid delete/add refreshes cannot resurrect
        // stale entries. §8.97
        final int generation = loadGeneration.incrementAndGet();
        AppExecutors.io().execute(() -> {
            final List<Credential> entries;
            try {
                entries = store.saved();
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (loadGeneration.get() == generation) showUnavailable(activity);
                });
                return;
            }
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (loadGeneration.get() != generation) return;
                rows.removeAllViews();
                if (entries.isEmpty()) {
                    TextView empty = new TextView(context);
                    empty.setText(R.string.archive_passwords_empty);
                    empty.setTextColor(MaterialColors.getColor(empty,
                            com.google.android.material.R.attr.colorOnSurfaceVariant));
                    AppFont.applyTo(empty);
                    rows.addView(empty, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    return;
                }
                for (Credential entry : entries) {
                    rows.addView(row(activity, context, rows, store, entry, refresh));
                }
            });
        });
    }

    private static View row(Activity activity, Context context, LinearLayout rows,
                            ArchivePasswordStore store, Credential entry, Runnable refresh) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(context, 10), 0, dp(context, 2));

        TextView label = new TextView(context);
        label.setText(entry.label);
        label.setTypeface(label.getTypeface(), android.graphics.Typeface.BOLD);
        label.setTextSize(16);
        AppFont.applyTo(label);
        row.addView(label);

        TextView meta = new TextView(context);
        String note = entry.note == null ? "" : entry.note.trim();
        meta.setText(note.isEmpty() ? context.getString(R.string.archive_password_saved_entry) : note);
        meta.setTextColor(MaterialColors.getColor(meta,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(meta);
        row.addView(meta);

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(android.view.Gravity.END);
        MaterialButton copy = textButton(context, R.string.archive_password_copy);
        MaterialButton delete = textButton(context, R.string.archive_password_delete);
        actions.addView(copy);
        actions.addView(delete);
        row.addView(actions);

        copy.setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null) return;
            ClipData clip = ClipData.newPlainText(
                    context.getString(R.string.password), entry.secret);
            if (Build.VERSION.SDK_INT >= 33) {
                // Keep the secret out of clipboard-history previews on API 33+.
                PersistableBundle sensitive = new PersistableBundle();
                sensitive.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
                clip.getDescription().setExtras(sensitive);
            }
            clipboard.setPrimaryClip(clip);
            MpFeedback.show(activity, activity.getString(R.string.archive_password_copied), null);
        });
        delete.setOnClickListener(v -> confirmDelete(activity, context, store, entry, refresh));

        View divider = new View(context);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(context, 1)));
        dividerParams.topMargin = dp(context, 4);
        divider.setBackgroundColor(MaterialColors.getColor(divider,
                com.google.android.material.R.attr.colorOutlineVariant));
        row.addView(divider, dividerParams);
        return row;
    }

    private static void confirmDelete(Activity activity, Context context, ArchivePasswordStore store,
                                      Credential entry, Runnable refresh) {
        DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.archive_password_delete_title)
                .setMessage(entry.label)
                .setPositiveButton(R.string.archive_password_delete, (d, w) -> {
                    try {
                        store.forget(entry.id);
                        MpFeedback.show(activity,
                                activity.getString(R.string.archive_password_deleted), null);
                        refresh.run();
                    } catch (Exception e) {
                        showUnavailable(activity);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private static void showAddDialog(Activity activity, ArchivePasswordStore store, Runnable onSaved) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context context = builder.getContext();
        int padH = dp(context, 20);
        int padV = dp(context, 8);

        LinearLayout form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(padH, padV, padH, 0);

        TextInputLayout nameField = MpFields.outlinedText(context,
                context.getString(R.string.archive_password_name), null, false);
        TextInputLayout secretField = MpFields.outlinedText(context,
                context.getString(R.string.password), null, false);
        TextInputEditText secretInput = (TextInputEditText) secretField.getEditText();
        secretInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        // Password input type resets the typeface; restore the user's selected app font.
        AppFont.applyTo(secretInput);
        TextInputLayout noteField = MpFields.outlinedText(context,
                context.getString(R.string.archive_password_note), null, false);
        form.addView(nameField);
        form.addView(secretField);
        form.addView(noteField);

        AlertDialog dialog = builder
                .setTitle(R.string.archive_password_add)
                .setView(KeyboardUtil.boundedScroll(context, form))
                .setPositiveButton(R.string.archive_password_save, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    nameField.setError(null);
                    secretField.setError(null);
                    String name = textOf(nameField);
                    String secret = textOf(secretField);
                    if (name.trim().isEmpty()) {
                        nameField.setError(context.getString(R.string.archive_password_name_required));
                        return;
                    }
                    if (secret.isEmpty()) {
                        secretField.setError(context.getString(R.string.archive_password_password_required));
                        return;
                    }
                    try {
                        store.remember(name, secret, textOf(noteField));
                        MpFeedback.show(activity,
                                activity.getString(R.string.archive_password_saved), null);
                        dialog.dismiss();
                        onSaved.run();
                    } catch (Exception e) {
                        showUnavailable(activity);
                    }
                }));
        KeyboardUtil.resizeForIme(dialog);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
    }

    private static void showUnavailable(Activity activity) {
        DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.archive_saved_passwords)
                .setMessage(R.string.archive_passwords_unavailable)
                .setPositiveButton(android.R.string.ok, null));
    }

    private static String textOf(TextInputLayout field) {
        TextInputEditText input = (TextInputEditText) field.getEditText();
        if (input == null) return "";
        Editable text = input.getText();
        return text == null ? "" : text.toString();
    }

    private static MaterialButton textButton(Context context, int label) {
        MaterialButton button = UiButtons.create(context, label, UiButtons.Variant.TEXT);
        button.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return button;
    }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }
}
