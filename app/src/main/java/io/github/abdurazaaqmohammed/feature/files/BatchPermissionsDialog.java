package io.github.abdurazaaqmohammed.feature.files;

import android.app.Activity;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Material 3 dialog for batch chmod/chown in Root/Shizuku-accessible directories.
 */
public final class BatchPermissionsDialog {

    private BatchPermissionsDialog() {
    }

    public static void showBatchChmodChownDialog(@NonNull Activity activity,
                                                 @NonNull List<String> selectedPaths,
                                                 @NonNull Runnable onSuccess) {
        if (selectedPaths.isEmpty()) return;
        if (!hasElevatedChannel(activity)) {
            Toast.makeText(activity, R.string.tool_requires_root, Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);

        EditText modeInput = new EditText(activity);
        modeInput.setSingleLine(true);
        modeInput.setText("0644");
        box.addView(UiFields.wrap(activity, modeInput, activity.getString(R.string.batch_chmod_mode), 12));

        EditText ownerInput = new EditText(activity);
        ownerInput.setSingleLine(true);
        ownerInput.setHint(R.string.batch_chown_owner_hint);
        box.addView(UiFields.wrap(activity, ownerInput, activity.getString(R.string.batch_chown_owner), 12));

        CheckBox recursiveBox = new CheckBox(activity);
        recursiveBox.setText(R.string.batch_ops_recursive);
        box.addView(recursiveBox);

        new MaterialAlertDialogBuilder(activity)
                .setTitle(activity.getString(R.string.batch_chmod_chown_title, selectedPaths.size()))
                .setView(box)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String mode = modeInput.getText().toString().trim();
                    String owner = ownerInput.getText().toString().trim();
                    boolean rec = recursiveBox.isChecked();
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
                        Toast.makeText(activity, ex.getMessage(), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (combined.length() > 0) {
                        runElevatedCommand(activity, combined.toString(), onSuccess);
                    } else {
                        Toast.makeText(activity, R.string.batch_ops_nothing, Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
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
                    Toast.makeText(activity, R.string.batch_ops_success, Toast.LENGTH_SHORT).show();
                    onSuccess.run();
                } else {
                    Toast.makeText(activity,
                            activity.getString(R.string.batch_ops_failed, errorMsg != null ? errorMsg : ""),
                            Toast.LENGTH_LONG).show();
                }
            });
        });
    }
}
