package io.github.abdurazaaqmohammed.ui.common;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.editor.FilePickerDialog;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.security.Credential;
import io.github.abdurazaaqmohammed.util.security.SigningKeyStore;
import io.github.abdurazaaqmohammed.util.security.SigningMaterialIO;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Manager for saved signing profiles: list, apply and delete entries kept in
 * the encrypted credential vault.
 *
 * <p>Opened from the signing dialog. "Use" hands the profile back to the
 * caller, which fills the key path, alias and passphrase; the passphrase is
 * never shown in the list. Vault failures are reported once instead of
 * crashing the caller.
 */
public final class SigningProfilesDialog {

    /** Receives the profile the user chose to apply. */
    public interface OnProfileChosen {
        void onChosen(Credential profile);
    }

    private SigningProfilesDialog() {
    }

    public static void show(Activity activity, SigningKeyStore store, OnProfileChosen onChosen,
                            Runnable onClosed) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context context = builder.getContext();

        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        int padH = dp(context, 20);
        body.setPadding(padH, dp(context, 8), padH, 0);

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.END);
        MaterialButton importKey = UiButtons.create(context, R.string.signing_import,
                UiButtons.Variant.OUTLINED);
        header.addView(importKey);
        body.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        NestedScrollView scroll = new NestedScrollView(context);
        LinearLayout rows = new LinearLayout(context);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        AlertDialog dialog = builder
                .setTitle(R.string.signing_profiles_title)
                .setView(body)
                .setNegativeButton(android.R.string.ok, null)
                .create();
        final Runnable[] refresh = new Runnable[1];
        final AtomicInteger loadGeneration = new AtomicInteger(0);
        refresh[0] = () -> reload(activity, context, rows, store, onChosen, dialog, refresh[0],
                loadGeneration);
        importKey.setOnClickListener(v -> showImport(activity, context, store, refresh[0]));
        dialog.setOnShowListener(d -> refresh[0].run());
        if (onClosed != null) dialog.setOnDismissListener(d -> onClosed.run());
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
    }

    private static void reload(Activity activity, Context context, LinearLayout rows,
                               SigningKeyStore store, OnProfileChosen onChosen,
                               AlertDialog dialog, Runnable refresh,
                               AtomicInteger loadGeneration) {
        // Vault reads (decrypt + parse) run off the UI thread; only the newest
        // load applies its rows. Mirrors ArchivePasswordsDialog (§8.97/§8.99).
        final int generation = loadGeneration.incrementAndGet();
        AppExecutors.io().execute(() -> {
            final List<Credential> entries;
            try {
                entries = store.saved();
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (loadGeneration.get() == generation) unavailable(activity, e);
                });
                return;
            }
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (loadGeneration.get() != generation) return;
                rows.removeAllViews();
                if (entries.isEmpty()) {
                    TextView empty = new TextView(context);
                    empty.setText(R.string.signing_profiles_empty);
                    empty.setTextColor(MaterialColors.getColor(empty,
                            com.google.android.material.R.attr.colorOnSurfaceVariant));
                    AppFont.applyTo(empty);
                    rows.addView(empty);
                    return;
                }
                for (Credential entry : entries) {
                    rows.addView(row(activity, context, store, entry, onChosen, dialog, refresh));
                }
            });
        });
    }

    private static View row(Activity activity, Context context, SigningKeyStore store,
                            Credential entry, OnProfileChosen onChosen,
                            AlertDialog dialog, Runnable refresh) {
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
        String path = SigningKeyStore.keyPathOf(entry);
        String alias = SigningKeyStore.aliasOf(entry);
        StringBuilder metaText = new StringBuilder(path.isEmpty() ? "" : new File(path).getName());
        if (!alias.isEmpty()) {
            if (metaText.length() > 0) metaText.append(" · ");
            metaText.append(alias);
        }
        if (path.isEmpty()) {
            metaText.append(context.getString(R.string.signing_profile_not_saved));
        }
        meta.setText(metaText);
        meta.setTextColor(MaterialColors.getColor(meta,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(meta);
        row.addView(meta);

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(android.view.Gravity.END);
        MaterialButton use = textButton(context, R.string.signing_profile_use);
        MaterialButton export = textButton(context, R.string.signing_export);
        MaterialButton delete = textButton(context, R.string.signing_profile_delete);
        actions.addView(export);
        actions.addView(use);
        actions.addView(delete);
        row.addView(actions);

        export.setOnClickListener(v -> showExport(activity, context, entry));

        use.setOnClickListener(v -> {
            File key = new File(SigningKeyStore.keyPathOf(entry));
            if (!key.isFile()) {
                MpFeedback.show(activity,
                        context.getString(R.string.signing_profile_missing_key, key.getPath()), null);
                return;
            }
            onChosen.onChosen(entry);
            dialog.dismiss();
        });
        delete.setOnClickListener(v -> confirmDelete(activity, context, store, entry, refresh));
        return row;
    }

    private static void confirmDelete(Activity activity, Context context, SigningKeyStore store,
                                      Credential entry, Runnable refresh) {
        DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.signing_profile_delete)
                .setMessage(entry.label)
                .setPositiveButton(R.string.signing_profile_delete, (d, w) ->
                        AppExecutors.io().execute(() -> {
                            String error = null;
                            try {
                                store.delete(entry.id);
                            } catch (Exception e) {
                                error = e.getMessage() == null ? e.toString() : e.getMessage();
                            }
                            String message = error;
                            AppExecutors.runOnUiIfAlive(activity, () -> {
                                if (message == null) {
                                    MpFeedback.show(activity,
                                            activity.getString(R.string.signing_profile_deleted), null);
                                    refresh.run();
                                } else {
                                    MpFeedback.show(activity,
                                            context.getString(R.string.signing_profile_delete_failed, message),
                                            null);
                                }
                            });
                        }))
                .setNegativeButton(android.R.string.cancel, null));
    }

    /**
     * Exports a saved profile's key as PKCS#12 plus PEM certificate/key into
     * the app's keys directory, protected by a fresh passphrase. The source
     * store passphrase comes from the profile itself.
     */
    private static void showExport(Activity activity, Context context, Credential entry) {
        String path = SigningKeyStore.keyPathOf(entry);
        File keyFile = new File(path);
        if (!keyFile.isFile()) {
            MpFeedback.show(activity,
                    context.getString(R.string.signing_profile_missing_key, path), null);
            return;
        }
        TextInputLayout passField = MpFields.outlinedText(context,
                context.getString(R.string.signing_export_pass), null, false);
        TextInputEditText passInput = (TextInputEditText) passField.getEditText();
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(context, 20);
        container.setPadding(pad, dp(context, 8), pad, 0);
        container.addView(passField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.signing_export_title)
                .setView(container)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String pass = passInput.getText() == null
                            ? "" : passInput.getText().toString();
                    if (pass.length() < 6) {
                        MpFeedback.show(activity,
                                activity.getString(R.string.signing_export_short_pass), null);
                        return;
                    }
                    String storePass = SigningKeyStore.passphraseOf(entry);
                    AppExecutors.io().execute(() -> {
                        try {
                            SigningMaterialIO.Export export = SigningMaterialIO.export(
                                    keyFile, SigningKeyStore.aliasOf(entry),
                                    storePass.toCharArray(), storePass.toCharArray(),
                                    UiPrefs.keysDir(activity), entry.label, pass.toCharArray());
                            String files = export.pkcs12().getName() + ", "
                                    + export.certificatePem().getName() + ", "
                                    + export.privateKeyPem().getName();
                            AppExecutors.runOnUiIfAlive(activity, () -> MpFeedback.show(activity,
                                    activity.getString(R.string.signing_export_done, files), null));
                        } catch (Exception e) {
                            String message = e.getMessage() == null ? e.toString() : e.getMessage();
                            AppExecutors.runOnUiIfAlive(activity, () -> MpFeedback.show(activity,
                                    activity.getString(R.string.signing_export_failed, message), null));
                        }
                    });
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    /**
     * Imports a keystore from anywhere on the device: the chosen file is
     * rewritten as a local PKCS#12, verified, and saved as a profile so it can
     * be picked for signing immediately.
     */
    private static void showImport(Activity activity, Context context, SigningKeyStore store,
                                   Runnable refresh) {
        FilePickerDialog.Properties properties = new FilePickerDialog.Properties();
        properties.selection_mode = FilePickerDialog.SINGLE_MODE;
        properties.selection_type = FilePickerDialog.FILE_SELECT;
        properties.root = UiPrefs.keysDir(activity);
        properties.offset = properties.root;
        properties.preferenceKey = "signing_import";
        properties.extensions = new String[]{"p12", "pfx", "jks", "bks", "keystore"};
        FilePickerDialog picker = new FilePickerDialog(activity, properties);
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            File source = new File(files[0]);
            TextInputLayout passField = MpFields.outlinedText(context,
                    context.getString(R.string.signing_import_pass), null, false);
            TextInputEditText passInput = (TextInputEditText) passField.getEditText();
            LinearLayout container = new LinearLayout(context);
            container.setOrientation(LinearLayout.VERTICAL);
            int pad = dp(context, 20);
            container.setPadding(pad, dp(context, 8), pad, 0);
            container.addView(passField, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            DialogUtil.showHorizontal(BaseDialog.builder(activity)
                    .setTitle(R.string.signing_import_title)
                    .setView(container)
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        String pass = passInput.getText() == null
                                ? "" : passInput.getText().toString();
                        String base = source.getName();
                        int dot = base.lastIndexOf('.');
                        if (dot > 0) base = base.substring(0, dot);
                        String stem = base;
                        AppExecutors.io().execute(() -> {
                            try {
                                SigningMaterialIO.Imported imported = SigningMaterialIO
                                        .importKeyStore(source, pass.toCharArray(),
                                                UiPrefs.keysDir(activity), stem);
                                String label = source.getName();
                                int labelDot = label.lastIndexOf('.');
                                if (labelDot > 0) label = label.substring(0, labelDot);
                                if (!imported.alias().isEmpty()) {
                                    label = label + " (" + imported.alias() + ")";
                                }
                                store.save(label, imported.keystore().getPath(),
                                        imported.alias(), pass);
                                AppExecutors.runOnUiIfAlive(activity, () -> {
                                    MpFeedback.show(activity, activity.getString(
                                            R.string.signing_import_done,
                                            imported.keystore().getName()), null);
                                    refresh.run();
                                });
                            } catch (Exception e) {
                                String message = e.getMessage() == null
                                        ? e.toString() : e.getMessage();
                                AppExecutors.runOnUiIfAlive(activity, () -> MpFeedback.show(
                                        activity, activity.getString(
                                                R.string.signing_import_failed, message), null));
                            }
                        });
                    })
                    .setNegativeButton(android.R.string.cancel, null));
        });
        picker.show();
    }

    private static MaterialButton textButton(Context context, int text) {
        return UiButtons.create(context, text, UiButtons.Variant.OUTLINED);
    }

    private static void unavailable(Activity activity, Exception error) {
        String message = error.getMessage() == null ? error.toString() : error.getMessage();
        MpFeedback.show(activity,
                activity.getString(R.string.signing_profiles_unavailable, message), null);
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
