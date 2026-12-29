package io.github.abdurazaaqmohammed.ui.files;
import io.github.abdurazaaqmohammed.feature.files.BatchPrivilegeFileOps;

import android.app.Activity;
import android.content.Context;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Material 3 dialog for batch chmod/chown in Root/Shizuku-accessible directories.
 *
 * <p>The mode field starts empty on purpose: applying a prefilled {@code 0644}
 * to a selected directory would strip its execute/search bit and lock it.
 * Both fields are optional, but at least one must be supplied. Invalid input
 * keeps the dialog open (with the field error shown) so the draft is not lost.
 */
public final class BatchPermissionsDialog {

    private BatchPermissionsDialog() {
    }

    public static void showBatchChmodChownDialog(@NonNull Activity activity,
                                                 @NonNull List<String> selectedPaths,
                                                 @NonNull Runnable onSuccess) {
        if (selectedPaths.isEmpty()) return;
        if (!hasElevatedChannel(activity)) {
            MpFeedback.show(activity,
                    activity.getString(R.string.tool_requires_root), null);
            return;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        // Build content with the builder's context so the dialog theme applies.
        Context context = builder.getContext();

        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(context, 16);
        box.setPadding(pad, UiButtons.dp(context, 8), pad, UiButtons.dp(context, 8));

        TextInputLayout modeField = MpFields.outlinedText(context,
                context.getString(R.string.batch_chmod_mode), null, false);
        TextInputEditText modeInput = (TextInputEditText) modeField.getEditText();
        if (modeInput != null) {
            // No default mode: an explicit value from the user is required
            // before chmod runs against any selected path.
            modeInput.setSingleLine(true);
            modeInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4), octalOnly()});
            modeInput.addTextChangedListener(clearErrorOnChange(modeField));
            box.addView(modeField, fieldParams(context));
        }

        TextInputLayout ownerField = MpFields.outlinedText(context,
                context.getString(R.string.batch_chown_owner),
                context.getString(R.string.batch_chown_owner_hint), false);
        TextInputEditText ownerInput = (TextInputEditText) ownerField.getEditText();
        if (ownerInput != null) {
            ownerInput.setSingleLine(true);
            ownerInput.addTextChangedListener(clearErrorOnChange(ownerField));
            box.addView(ownerField, fieldParams(context));
        }

        MaterialCheckBox recursiveBox = MpFields.checkBox(context,
                context.getString(R.string.batch_ops_recursive), false, null);
        box.addView(recursiveBox);

        android.view.View scroll = KeyboardUtil.boundedScroll(context, box);

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(activity.getString(R.string.batch_chmod_chown_title, selectedPaths.size()))
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null));
        KeyboardUtil.resizeForIme(dialog);

        // Keep the dialog open on invalid input instead of dismissing it and
        // losing the user's draft.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String mode = modeInput == null ? "" : modeInput.getText().toString().trim();
            String owner = ownerInput == null ? "" : ownerInput.getText().toString().trim();
            boolean rec = recursiveBox.isChecked();
            if (mode.isEmpty() && owner.isEmpty()) {
                MpFields.setError(modeField, activity.getString(R.string.batch_ops_nothing));
                return;
            }
            StringBuilder combined = new StringBuilder();
            try {
                if (!mode.isEmpty()) {
                    combined.append(BatchPrivilegeFileOps.buildBatchChmodCommand(mode, selectedPaths, rec));
                }
                if (!owner.isEmpty()) {
                    if (combined.length() > 0) combined.append(" && ");
                    combined.append(BatchPrivilegeFileOps.buildBatchChownCommand(owner, selectedPaths, rec));
                }
            } catch (IllegalArgumentException ex) {
                MpFields.setError(mode.isEmpty() || BatchPrivilegeFileOps.isValidOctalMode(mode)
                                ? ownerField : modeField,
                        ex.getMessage());
                return;
            }
            dialog.dismiss();
            if (combined.length() > 0) {
                runElevatedCommand(activity, combined.toString(), onSuccess);
            }
        });
    }

    private static LinearLayout.LayoutParams fieldParams(Context context) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = UiButtons.dp(context, 12);
        return params;
    }

    private static TextWatcher clearErrorOnChange(TextInputLayout field) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { MpFields.setError(field, null); }
        };
    }

    /** Keeps the mode field to octal digits; full validation still runs on confirm. */
    private static InputFilter octalOnly() {
        return (source, start, end, dest, dstart, dend) -> {
            StringBuilder out = new StringBuilder(end - start);
            for (int i = start; i < end; i++) {
                char c = source.charAt(i);
                if (c >= '0' && c <= '7') out.append(c);
            }
            return out.toString();
        };
    }

    private static boolean hasElevatedChannel(@NonNull Activity activity) {
        return PrivilegeManager.Root.isRootAvailable(activity) || PrivilegeManager.Shizuku.ready();
    }

    private static void runElevatedCommand(@NonNull Activity activity,
                                           @NonNull String cmd,
                                           @NonNull Runnable onSuccess) {
        AppExecutors.io().execute(() -> {
            boolean ok = false;
            String err = null;
            try {
                ShellSession.Result res = PrivilegeManager.shell().exec(cmd);
                ok = res != null && res.success;
                if (!ok && res != null) err = res.stderr;
            } catch (Exception e) {
                err = e.getMessage();
            }
            boolean success = ok;
            String errorMsg = err;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (success) {
                    MpFeedback.show(activity,
                            activity.getString(R.string.batch_ops_success), null);
                    onSuccess.run();
                } else {
                    MpFeedback.show(activity,
                            activity.getString(R.string.batch_ops_failed,
                                    errorMsg != null ? errorMsg : ""), null);
                }
            });
        });
    }
}
