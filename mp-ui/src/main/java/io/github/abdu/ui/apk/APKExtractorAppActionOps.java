// APKExtractorActivity app action dispatch, root actions and elevated batches. Bodies move verbatim from APKExtractorActivity.

package io.github.abdu.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsApkExtract;
import io.github.abdu.domain.apk.extract.PackageDetails;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import android.content.Intent;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Future;

public final class APKExtractorAppActionOps {
    private APKExtractorAppActionOps() {}

    public static void handleAppAction(APKExtractorActivity host, int actionId, PackageDetails ai, AppRecyclerViewAdapter adapter) {
        int groupPosition = adapter == null ? -1 : adapter.filteredAppInfoList.indexOf(ai);
        if (actionId == 0 || actionId == 1 || (actionId >= 104 && actionId <= 106)) {
            if (groupPosition < 0) return;
        }

        if (actionId == 0) APKExtractorExtractOps.extract(host, groupPosition, host.antisplit, true);
        else if (actionId == 1) APKExtractorShareOps.share(host, groupPosition, host.antisplit);
        else if (actionId < 100) {
            if (groupPosition < 0) return;
            adapter.selectedItems.clear();
            adapter.selectedItems.add(ai.packageName);
            APKExtractorBatchExtractOps.performAction(host, actionId, adapter);
            adapter.clearSelection();
        } else {
            String packageName = ai.packageName;
            switch (actionId) {
                    case 100: // Launch
                        if (!UiPortsApkExtract.apkExtractPackageInstallQuery().launchApp(packageName))
                            feedback(host, host.getString(R.string.cannot_launch_app));
                        break;
                    case 111: // Open in Play Store
                        UiPortsApkExtract.apkExtractPackageInstallQuery().openPlayStore(packageName);
                        break;
                    case 101: // App Info
                        UiPortsApkExtract.apkExtractPackageInstallQuery().openAppInfoSettings(packageName);
                        break;
                    case 102: // Uninstall
                        UiPortsApkExtract.apkExtractPackageInstallQuery().requestUninstall(packageName);
                        break;
                    case 103: // Choose split APK
                        List<File> siblingApks = UiPortsApkExtract.apkExtractPackageInstallQuery()
                                .listSiblingApks(new File(ai.filePath));
                        ArrayList<File> splitting = new ArrayList<>();
                        ArrayList<String> splitties = new ArrayList<>();
                        for (File f : siblingApks) {
                            if (f == null) continue;
                            splitting.add(f);
                            splitties.add(f.getName());
                        }
                        CharSequence[] displayArr = new CharSequence[splitties.size()];
                        APKExtractorChromeOps.styleAlertDialog(host, BaseDialog.builder(host)
                                .setSingleChoiceItems(splitties.toArray(displayArr), -1, (dialog, which) -> {
                                    if (host.ask) {
                                        File f = host.superSplit = splitting.get(which);
                                        host.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                                                .addCategory(Intent.CATEGORY_OPENABLE)
                                                .setType("application/vnd.android.package-archive")
                                                .putExtra(Intent.EXTRA_TITLE, f.getName()), 5010);
                                    }
                                }).create());
                        break;
                    case 104: // Antisplit merge and save
                        APKExtractorExtractOps.extract(host, groupPosition, true, true);
                        break;
                    case 105: // Antisplit merge and share
                        APKExtractorShareOps.share(host, groupPosition, true);
                        break;
                    case 106: // Antisplit =true save split apk as apks
                        APKExtractorExtractOps.extract(host, groupPosition, false, true);
                        break;
                    case 108:
                        APKExtractorNavOps.openInFileManager(host, ai.apkDir);
                        break;
                    case 109:
                        APKExtractorNavOps.openInFileManager(host, ai.dataDir);
                        break;
                    case 110:
                        APKExtractorNavOps.openInFileManager(host, ai.extDataDir);
                        break;
                    case 107: // Launch activity
                        try {
                            List<String> activities = UiPortsApkExtract.apkExtractPackageInstallQuery()
                                    .getPackageActivities(ai.packageName);
                            if (activities.isEmpty()) feedback(host, host.getString(R.string.no_launch_activities));

                            else {
                                final List<String> labelsList = new ArrayList<>(activities);

                                MaterialAlertDialogBuilder builder = BaseDialog.builder(host);

                                View dialogView = host.getLayoutInflater().inflate(R.layout.dialog_label_search, null);
                                EditText searchEt = dialogView.findViewById(R.id.searchEt);

                                builder.setView(dialogView);

                                AlertDialog dialog = builder.create();

                                RecyclerView lv = dialogView.findViewById(R.id.listView);
                                lv.setLayoutManager(new LinearLayoutManager(host));
                                lv.addItemDecoration(new DividerItemDecoration(host, DividerItemDecoration.VERTICAL));
                                ListAdapter<String, RecyclerView.ViewHolder> finalAdapter = new ListAdapter<>(
                                        new DiffUtil.ItemCallback<String>() {
                                            @Override
                                            public boolean areItemsTheSame(@NonNull String a, @NonNull String b) {
                                                return a.equals(b);
                                            }

                                            @Override
                                            public boolean areContentsTheSame(@NonNull String a, @NonNull String b) {
                                                return a.equals(b);
                                            }
                                        }) {
                                    @NonNull
                                    @Override
                                    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                                        View v = host.getLayoutInflater().inflate(android.R.layout.simple_list_item_1, parent, false);
                                        android.util.TypedValue tv = new android.util.TypedValue();
                                        if (host.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
                                            v.setBackgroundResource(tv.resourceId);
                                        }
                                        return new RecyclerView.ViewHolder(v) {};
                                    }

                                    @Override
                                    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                                        String selected = getItem(position);
                                        TextView tv = holder.itemView.findViewById(android.R.id.text1);
                                        tv.setText(selected);
                                        holder.itemView.setOnClickListener(v -> {
                                            dialog.dismiss();
                                            UiPortsApkExtract.apkExtractPackageInstallQuery()
                                                    .launchActivity(packageName, selected);
                                        });
                                    }
                                };
                                lv.setAdapter(finalAdapter);
                                finalAdapter.submitList(new ArrayList<>(labelsList));

                                searchEt.addTextChangedListener(new TextWatcher() {
                                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                                    @Override public void afterTextChanged(Editable s) {
                                        String q = s.toString().toLowerCase().trim();
                                        ArrayList<String> filtered = new ArrayList<>();
                                        if (q.isEmpty()) filtered.addAll(labelsList);
                                        else for (String label : labelsList) if (label.toLowerCase().contains(q)) filtered.add(label);
                                        finalAdapter.submitList(filtered);
                                    }
                                });

                                dialog.show();
                                DialogUtil.keepButtonsHorizontal(dialog);
                                APKExtractorChromeOps.applyDialogChrome(dialog);
                            }
                        } catch (Exception e) { new ErrorUtil(host).showError(e); }
                        break;
                    case 200: // Clear app data (root)
                        APKExtractorChromeOps.applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(host)
                                .setTitle(R.string.clear_app_data)
                                .setMessage(host.getString(R.string.clear_all_data_for, ai.name))
                                .setPositiveButton(R.string.clear_app_data, (d, w) -> executeRootAction(host, "Clear data", () -> UiPortsApkExtract.apkExtractPackageInstallQuery().clearAppData(packageName), packageName))
                                .setNegativeButton(android.R.string.cancel, null)));
                        break;
                    case 201: // Force stop (root)
                        APKExtractorChromeOps.applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(host)
                                .setTitle(R.string.force_stop)
                                .setMessage(host.getString(R.string.force_stop_x, ai.name))
                                .setPositiveButton(R.string.force_stop, (d, w) -> executeRootAction(host, "Force stop", () -> UiPortsApkExtract.apkExtractPackageInstallQuery().forceStopApp(packageName), packageName))
                                .setNegativeButton(android.R.string.cancel, null)));
                        break;
                    case 202: // Enable app (root)
                        executeRootAction(host, "Enable app", () -> UiPortsApkExtract.apkExtractPackageInstallQuery().setAppEnabled(packageName, true), packageName);
                        break;
                    case 203: // Disable app (root)
                        APKExtractorChromeOps.applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(host)
                                .setTitle(R.string.disable_app)
                                .setMessage(host.getString(R.string.disable_x, ai.name))
                                .setPositiveButton(R.string.disable, (d, w) -> executeRootAction(host, "Disable app", () -> UiPortsApkExtract.apkExtractPackageInstallQuery().setAppEnabled(packageName, false), packageName))
                                .setNegativeButton(android.R.string.cancel, null)));
                        break;
                    case 204: // uninstall (root)
                        APKExtractorChromeOps.applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(host)
                                .setTitle(R.string.root_uninstall)
                                .setMessage(host.rss.getString(R.string.uninstall_root, ai.name))
                                .setPositiveButton(host.rss.getString(R.string.uninstall), (d, w) -> executeRootAction(host, "Uninstall", () -> UiPortsApkExtract.apkExtractPackageInstallQuery().uninstallRoot(packageName), packageName))
                                .setNegativeButton(android.R.string.cancel, null)));
                        break;
            }
        }
    }
    static void feedback(APKExtractorActivity host, CharSequence message) {
        if (host.isFinishing() || host.isDestroyed()) return;
        MpFeedback.show(host, message, host.findViewById(R.id.bottomBar));
    }
    static void executeRootAction(APKExtractorActivity host, String actionName, APKExtractorActivity.RootRunnable action, String packageName) {
        if (!UiPortsApkExtract.apkExtractPackageInstallQuery().isRootActionAvailable()) {
            feedback(host, host.getString(R.string.root_not_available));
            return;
        }
        AppExecutors.io().execute(() -> {
            try {
                action.run();
                //runOnUiThread(() -> feedback(actionName + " done"));
            } catch (Exception e) {
                new ErrorUtil(host).showError(e);
                //runOnUiThread(() -> feedback(actionName + " failed: " + e.getMessage()));
            }
        });
    }
    static boolean hasElevatedShell(APKExtractorActivity host) {
        return UiPortsApkExtract.apkExtractPackageInstallQuery().hasElevatedShell();
    }
    static void elevatedExec(APKExtractorActivity host, String baseCmd, String packageName, boolean guardCritical) throws Exception {
        UiPortsApkExtract.apkExtractPackageInstallQuery()
                .runElevatedPackageCommand(baseCmd, packageName, guardCritical);
    }
    static void elevatedUninstall(APKExtractorActivity host, String packageName) throws Exception {
        UiPortsApkExtract.apkExtractPackageInstallQuery().uninstallElevated(packageName);
    }
    static String batchNames(APKExtractorActivity host, List<PackageDetails> targets) {
        StringBuilder sb = new StringBuilder();
        int n = Math.min(targets.size(), 10);
        for (int i = 0; i < n; i++) {
            if (i > 0) sb.append('\n');
            sb.append("• ").append(targets.get(i).name).append(" (").append(targets.get(i).packageName).append(')');
        }
        if (targets.size() > n) sb.append('\n').append(host.getString(R.string.and_n_more, targets.size() - n));
        return sb.toString();
    }
    static List<PackageDetails> batchTargets(APKExtractorActivity host, AppRecyclerViewAdapter adapter, List<Integer> positions) {
        List<PackageDetails> out = new ArrayList<>(positions.size());
        for (int pos : positions) {
            try {
                out.add(adapter.filteredAppInfoList.get(pos));
            } catch (Exception ignored) {}
        }
        return out;
    }
    static void confirmBatchUninstall(APKExtractorActivity host, List<PackageDetails> targets) {
        if (targets.isEmpty()) return;
        boolean elevated = hasElevatedShell(host);
        String msg = (elevated ? host.getString(R.string.uninstall_batch_elevated, targets.size())
                : host.getString(R.string.uninstall_batch_normal, targets.size())) + "\n\n" + batchNames(host, targets);
        APKExtractorChromeOps.styleAlertDialog(host, BaseDialog.builder(host)
                .setTitle(R.string.uninstall)
                .setMessage(msg)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.uninstall, (d, w) -> {
                    if (elevated) runElevatedBatch(host, host.getString(R.string.uninstall), targets, (packageName) -> elevatedUninstall(host, packageName));
                    else {
                        for (PackageDetails ai : targets) {
                            try {
                                UiPortsApkExtract.apkExtractPackageInstallQuery()
                                        .requestUninstall(ai.packageName);
                            } catch (Exception ignored) {}
                        }
                    }
                })
                .create());
    }
    static void confirmElevatedBatch(APKExtractorActivity host, int titleId, int msgId, List<PackageDetails> targets, APKExtractorActivity.ElevatedOp op) {
        if (targets.isEmpty()) return;
        APKExtractorChromeOps.styleAlertDialog(host, BaseDialog.builder(host)
                .setTitle(titleId)
                .setMessage(host.getString(msgId, targets.size()) + "\n\n" + batchNames(host, targets))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(titleId, (d, w) -> runElevatedBatch(host, host.getString(titleId), targets, op))
                .create());
    }
    static void runElevatedBatch(APKExtractorActivity host, String progressTitle, List<PackageDetails> targets, APKExtractorActivity.ElevatedOp op) {
        int total = targets.size();
        ProgressManager bpm = new ProgressManager(host, false)
                .setOperation(progressTitle)
                .setText(progressTitle)
                .setCancellable(true)
                .setHideable(true)
                .show();
        bpm.setProgress(0, Math.max(1, total));
        bpm.setItems(0, total);
        Future<?> future = AppExecutors.io().submit(() -> {
            List<String> failed = new ArrayList<>();
            int done = 0;
            try {
                for (PackageDetails ai : targets) {
                    if (bpm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                    try {
                        bpm.setText(progressTitle + ": " + ai.name);
                        op.run(ai.packageName);
                    } catch (Exception e) {
                        failed.add(ai.name);
                    }
                    done++;
                    bpm.setProgress(done, Math.max(1, total));
                    bpm.setItems(done, total);
                }
            } finally {
                bpm.onFinished();
                bpm.dismiss();
            }
            int completed = done;
            boolean cancelled = bpm.isCancelling();
            AppExecutors.runOnUiIfAlive(host, () -> {
                if (cancelled && completed == 0) {
                    feedback(host, host.getString(R.string.op_cancelled));
                } else if (failed.isEmpty()) {
                    feedback(host, host.getString(R.string.batch_done_x, completed));
                } else {
                    feedback(host, host.getString(R.string.batch_failed_x, failed.size(), TextUtils.join(", ", failed)));
                }
                APKExtractorAppListOps.refreshApps(host);
            });
        });
        bpm.bindFuture(future);
    }
}
