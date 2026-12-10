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
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.security.Credential;
import io.github.abdurazaaqmohammed.util.security.SigningKeyStore;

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
        MaterialButton delete = textButton(context, R.string.signing_profile_delete);
        actions.addView(use);
        actions.addView(delete);
        row.addView(actions);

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
