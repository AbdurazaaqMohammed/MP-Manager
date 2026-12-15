package io.github.abdurazaaqmohammed.re.apk;

import io.github.abdurazaaqmohammed.re.apk.JiaguDumpEngine;

import io.github.abdurazaaqmohammed.re.apk.SignWrapper;

import android.content.pm.PackageManager;
import android.text.InputType;
import android.text.TextUtils;
import android.text.method.ScrollingMovementMethod;
import android.graphics.Typeface;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Root Jiagu Dumper (tools hub). UI over {@link JiaguDumpEngine}: dump the real
 * DEX files of a running Jiagu-protected app out of process memory, optionally
 * rebuilding the unpacked APK right away when an original APK path is given.
 */
public final class JiaguDumpDialog {

    private JiaguDumpDialog() {}

    public static void show(AppCompatActivity activity) {
        show(activity, null);
    }

    public static void show(AppCompatActivity activity, String prefillPackage) {
        if (!PrivilegeManager.Root.isRootAvailable(activity)) {
            showDialog(BaseDialog.builder(activity)
                    .setTitle(R.string.jiagu_dumper_title)
                    .setMessage(R.string.jiagu_root_required)
                    .setPositiveButton(android.R.string.ok, null));
            return;
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        android.content.Context dialogContext = builder.getContext();
        int pad = UiButtons.dp(dialogContext, 16);
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, 0);

        List<String> packages = JiaguDumpEngine.installedPackages(activity);
        ArrayAdapter<String> suggestions = new ArrayAdapter<>(dialogContext,
                android.R.layout.simple_dropdown_item_1line, packages);

        TextInputLayout pkgLayout = UiFields.box(dialogContext,
                dialogContext.getString(R.string.jiagu_package_hint));
        AutoCompleteTextView pkgInput = new AutoCompleteTextView(dialogContext);
        AppFont.applyTo(pkgInput);
        UiFields.ensureInputPadding(pkgInput);
        pkgInput.setAdapter(suggestions);
        pkgInput.setThreshold(1);
        pkgInput.setSingleLine(true);
        pkgLayout.addView(pkgInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (prefillPackage != null && !prefillPackage.isEmpty()) {
            pkgInput.setText(prefillPackage);
        }
        // "pick from installed apps" button: full package list with app labels
        MaterialButton pick = UiButtons.create(dialogContext, R.string.jiagu_pick_app,
                UiButtons.Variant.OUTLINED);
        AppFont.applyTo(pick);
        pick.setOnClickListener(v -> showAppPicker(activity, packages, pkgInput, dialogContext));
        LinearLayout.LayoutParams pickLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        int fieldGap = UiButtons.dp(dialogContext, 8);
        pickLp.setMargins(0, fieldGap, 0, fieldGap);
        root.addView(pick, pickLp);
        root.addView(pkgLayout);

        TextInputLayout waitLayout = UiFields.box(dialogContext,
                dialogContext.getString(R.string.jiagu_wait_hint));
        EditText waitInput = UiFields.field(waitLayout, InputType.TYPE_CLASS_NUMBER);
        AppFont.applyTo(waitInput);
        waitInput.setText("15");
        LinearLayout.LayoutParams waitLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        waitLp.topMargin = fieldGap;
        root.addView(waitLayout, waitLp);

        TextInputLayout apkLayout = UiFields.box(dialogContext,
                dialogContext.getString(R.string.jiagu_apk_path_hint));
        EditText apkInput = UiFields.field(apkLayout, InputType.TYPE_CLASS_TEXT);
        AppFont.applyTo(apkInput);
        apkInput.setSingleLine(true);
        LinearLayout.LayoutParams apkLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        apkLp.topMargin = fieldGap;
        apkLp.bottomMargin = fieldGap;
        root.addView(apkLayout, apkLp);

        // Intentional monospace log data, not app-font chrome.
        TextView logView = new TextView(dialogContext);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextSize(11);
        logView.setTextIsSelectable(true);
        logView.setMovementMethod(new ScrollingMovementMethod());
        ScrollView logScroll = new ScrollView(dialogContext);
        logScroll.addView(logView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiButtons.dp(dialogContext, 220)));
        root.addView(logScroll);

        StringBuilder logBuf = new StringBuilder();
        AtomicBoolean busy = new AtomicBoolean(false);
        Runnable rerender = () -> {
            logView.setText(logBuf.toString());
            logScroll.post(() -> logScroll.fullScroll(ScrollView.FOCUS_DOWN));
        };
        JiaguDumpEngine.LogSink sink = line -> AppExecutors.runOnUiIfAlive(activity, () -> {
            logBuf.append(line).append('\n');
            rerender.run();
        });

        AlertDialog dialog = showDialog(builder
                .setTitle(R.string.jiagu_dumper_title)
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.jiagu_dump_start, null));
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            if (!busy.compareAndSet(false, true)) return;
            final String pkg = pkgInput.getText() == null ? "" : pkgInput.getText().toString().trim();
            if (!JiaguDumpEngine.isValidPackage(pkg)) {
                pkgLayout.setError(activity.getString(R.string.jiagu_invalid_package));
                busy.set(false);
                return;
            }
            pkgLayout.setError(null);
            int waitSecTmp = 15;
            try {
                waitSecTmp = Math.max(3, Math.min(120, Integer.parseInt(waitInput.getText().toString())));
            } catch (Exception ignored) {
            }
            final int waitSec = waitSecTmp;
            final String apkPath = apkInput.getText() == null ? "" : apkInput.getText().toString().trim();
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);
            Runnable finishUi = () -> {
                busy.set(false);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    try {
                        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(true);
                    } catch (Exception ignored) {}
                });
            };
            AppExecutors.io().execute(() -> {
                try {
                    File outDir = JiaguDumpEngine.dump(activity, pkg, waitSec, sink);
                    if (!TextUtils.isEmpty(apkPath)) {
                        File apk = new File(apkPath);
                        if (!apk.isFile()) {
                            sink.log("APK path not found: " + apkPath);
                        } else {
                            sink.log("== Rebuilding " + apk.getName() + " ...");
                            File rebuilt = JiaguDumpEngine.rebuild(activity, apk, outDir, sink);
                            sink.log("Built " + rebuilt.getAbsolutePath());
                            if (PreferenceManager.getDefaultSharedPreferences(activity)
                                    .getBoolean("autosign", true)) {
                                AppExecutors.runOnUiIfAlive(activity, () -> SignWrapper.requireAuth(activity, wrapper -> {
                                    ProgressManager pm = new ProgressManager(activity, false)
                                            .setOperation(R.string.signing_card)
                                            .setFile(rebuilt.getName())
                                            .setText(activity.getString(R.string.signing, rebuilt.getName()))
                                            .setCancellable(true)
                                            .setHideable(false)
                                            .show();
                                    Future<?> signFuture = AppExecutors.io().submit(() -> {
                                        try {
                                            wrapper.signApk(rebuilt, pm, 0, 100);
                                            sink.log("Signed " + rebuilt.getName());
                                        } catch (Exception e) {
                                            if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                                                sink.log("Signing cancelled");
                                            } else {
                                                sink.log("Signing failed: " + e.getMessage());
                                            }
                                        } finally {
                                            pm.onFinished();
                                            pm.dismiss();
                                            finishUi.run();
                                        }
                                    });
                                    pm.bindFuture(signFuture);
                                }, finishUi));
                                return;
                            }
                        }
                    }
                } catch (Exception e) {
                    sink.log("FAILED: " + e.getMessage());
                }
                finishUi.run();
            });
        });
    }

    private static AlertDialog showDialog(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        applyDialogChrome(dialog);
        return dialog;
    }

    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    /** Dialog listing installed apps (label + package); tapping fills the package field. */
    private static void showAppPicker(AppCompatActivity activity, List<String> packages,
                                      AutoCompleteTextView target, android.content.Context dialogContext) {
        PackageManager pm = activity.getPackageManager();
        List<String> rows = new ArrayList<>();
        for (String pkg : packages) {
            String label = pkg;
            try {
                CharSequence l = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
                if (l != null && l.length() > 0) label = l + "\n" + pkg;
            } catch (Exception ignored) {
            }
            rows.add(label);
        }
        showDialog(BaseDialog.builder(dialogContext)
                .setTitle(R.string.jiagu_pick_app)
                .setItems(rows.toArray(new String[0]), (d, which) -> target.setText(packages.get(which)))
                .setNegativeButton(android.R.string.cancel, null));
    }
}
