package io.github.abdurazaaqmohammed.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.feature.apk.AppDetailsDialog;
import io.github.abdurazaaqmohammed.feature.apk.ExtractedApksIndex;
import io.github.abdurazaaqmohammed.feature.apk.ExtractorIconCache;
import io.github.abdurazaaqmohammed.feature.apk.InstallPackage;
import io.github.abdurazaaqmohammed.feature.apk.InstallPackageAdapter;
import io.github.abdurazaaqmohammed.feature.apk.MergeUtil;
import io.github.abdurazaaqmohammed.domain.apk.extract.PackageDetails;
import io.github.abdurazaaqmohammed.domain.apk.extract.ApkExtractPort;
import io.github.abdurazaaqmohammed.domain.apk.extract.ApkInstallAnalysisPort;
import io.github.abdurazaaqmohammed.domain.apk.extract.ApkSigningConfig;
import io.github.abdurazaaqmohammed.domain.apk.extract.CachedPackageSnapshot;
import io.github.abdurazaaqmohammed.domain.apk.extract.ExtractedApkEntry;
import io.github.abdurazaaqmohammed.domain.apk.extract.InstallPackageInfo;
import io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress;
import io.github.abdurazaaqmohammed.domain.apk.extract.PackageDetails;
import io.github.abdurazaaqmohammed.domain.apk.extract.PackageInstallQueryPort;
import io.github.abdurazaaqmohammed.domain.apk.extract.ProtectionInfo;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.ui.apk.AppRecyclerViewAdapter;
import io.github.abdurazaaqmohammed.ui.apk.ExtractOptionAdapter;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.util.hash.PasswordEncryptor;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.text.CompareUtils;
import io.github.abdurazaaqmohammed.utils.LegacyUtils;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.view.WindowCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.tabs.TabLayout;
import com.reandroid.apk.APKLogger;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import net.lingala.zip4j.model.enums.CompressionLevel;

/**
 * Builds the per-app extract option list and handles the chosen option.
 * Code moved verbatim out of {@link APKExtractorActivity}; the host
 * instance arrives as the explicit {@code host} parameter.
 */
final class ApkExtractOptionDialogHelper {

    private ApkExtractOptionDialogHelper() {}

    static APKExtractorActivity.AppActions buildAppActions(final APKExtractorActivity host, PackageDetails ai) {
        APKExtractorActivity.AppActions out = new APKExtractorActivity.AppActions();
        List<String> displayList = out.displayList;
        List<Integer> iconList = out.iconList;
        List<Integer> actionIds = out.actionIds;

        displayList.add(host.getString(R.string.extract_apk));
        iconList.add(ai.isSplit && !host.antisplit ? R.drawable.archive_24px : R.drawable.save_24px);
        actionIds.add(0);

        displayList.add(host.getString(R.string.share_apk));
        iconList.add(R.drawable.baseline_share_24);
        actionIds.add(1);

        displayList.add(host.getString(R.string.open_in_play_store));
        iconList.add(R.drawable.baseline_open_in_new_24);
        actionIds.add(111);

        displayList.add(host.getString(R.string.launch));
        iconList.add(R.drawable.baseline_open_in_new_24);
        actionIds.add(100);

        displayList.add(host.getString(R.string.app_info));
        iconList.add(R.drawable.baseline_info_24);
        actionIds.add(101);

        displayList.add(host.getString(R.string.uninstall));
        iconList.add(R.drawable.baseline_delete_24);
        actionIds.add(102);

        if (host.showExtractRes) {
            displayList.add(host.getString(R.string.extract_resources));
            iconList.add(R.drawable.inventory_2_24px);
            actionIds.add(2);
        }
        if (host.showExtractDex) {
            displayList.add(host.getString(R.string.extract_dex));
            iconList.add(R.drawable.baseline_folder_zip_24);
            actionIds.add(3);
        }
        if (host.showExtractManifest) {
            displayList.add(host.getString(R.string.extract_manifest));
            iconList.add(R.drawable.baseline_text_snippet_24);
            actionIds.add(4);
        }
        if (host.showExtractBase) {
            displayList.add(host.getString(R.string.extract_base_apk));
            iconList.add(R.drawable.apk_document_24px);
            actionIds.add(5);
        }
        if (host.showExtractLibs) {
            displayList.add(host.getString(R.string.extract_libs));
            iconList.add(R.drawable.baseline_folder_zip_24);
            actionIds.add(6);
        }
        if (host.showExtractIcon) {
            displayList.add(host.getString(R.string.extract_icon));
            iconList.add(R.drawable.image_24px);
            actionIds.add(7);
        }

        if(host.showLaunchActivities) {
            displayList.add(host.getString(R.string.launch_activity));
            iconList.add(R.drawable.baseline_open_in_new_24);
            actionIds.add(107);
        }
        if (ai.isSplit) {
            if (host.showExtractSplit) {
                displayList.add(host.getString(R.string.choose_split_apk));
                iconList.add(R.drawable.baseline_arrow_drop_down_24);
                actionIds.add(103);
            }
            if(host.antisplit) {
                displayList.add(host.getString(R.string.save_split_apks));
                iconList.add(R.drawable.archive_24px);
                actionIds.add(106);
            } else {
                displayList.add(host.getString(R.string.antisplit_merge_and_save));
                iconList.add(R.drawable.baseline_compress_24);
                actionIds.add(104);
            }

            displayList.add(host.getString(R.string.antisplit_merge_and_share));
            iconList.add(R.drawable.baseline_share_24);
            actionIds.add(105);
        }

        if (ai.apkDir != null && !ai.apkDir.isEmpty()) {
            displayList.add(host.getString(R.string.open_apk_dir));
            iconList.add(R.drawable.folder_24px);
            actionIds.add(108);
        }
        if (ai.dataDir != null && !ai.dataDir.isEmpty()) {
            displayList.add(host.getString(R.string.open_data_dir));
            iconList.add(R.drawable.folder_24px);
            actionIds.add(109);
        }
        if (ai.extDataDir != null && !ai.extDataDir.isEmpty()) {
            displayList.add(host.getString(R.string.open_ext_data_dir));
            iconList.add(R.drawable.folder_24px);
            actionIds.add(110);
        }

        if (ServiceLocator.get().apkExtractPackageInstallQuery().isRootExtractorAvailable()) {
            displayList.add(host.getString(R.string.clear_app_data));
            iconList.add(R.drawable.baseline_delete_24);
            actionIds.add(200);

            displayList.add(host.getString(R.string.force_stop));
            iconList.add(R.drawable.stop_circle_24px);
            actionIds.add(201);

            displayList.add(host.getString(R.string.enable_app));
            iconList.add(R.drawable.baseline_check_circle_24);
            actionIds.add(202);

            displayList.add(host.getString(R.string.disable_app));
            iconList.add(R.drawable.visibility_off_24px);
            actionIds.add(203);

            displayList.add(host.getString(R.string.uninstall_roots));
            iconList.add(R.drawable.baseline_delete_24);
            actionIds.add(204);
        }

        return out;
    }

    static void handleAppAction(final APKExtractorActivity host, int actionId, PackageDetails ai, AppRecyclerViewAdapter adapter) {
        int groupPosition = adapter == null ? -1 : adapter.filteredAppInfoList.indexOf(ai);
        if (actionId == 0 || actionId == 1 || (actionId >= 104 && actionId <= 106)) {
            if (groupPosition < 0) return;
        }

        if (actionId == 0) host.extract(groupPosition, host.antisplit, true);
        else if (actionId == 1) host.share(groupPosition, host.antisplit);
        else if (actionId < 100) {
            if (groupPosition < 0) return;
            adapter.selectedItems.clear();
            adapter.selectedItems.add(ai.packageName);
            host.performAction(actionId, adapter);
            adapter.clearSelection();
        } else {
            String packageName = ai.packageName;
            switch (actionId) {
                    case 100: // Launch
                        if (!ServiceLocator.get().apkExtractPackageInstallQuery().launchApp(packageName))
                            host.feedback(host.getString(R.string.cannot_launch_app));
                        break;
                    case 111: // Open in Play Store
                        ServiceLocator.get().apkExtractPackageInstallQuery().openPlayStore(packageName);
                        break;
                    case 101: // App Info
                        ServiceLocator.get().apkExtractPackageInstallQuery().openAppInfoSettings(packageName);
                        break;
                    case 102: // Uninstall
                        ServiceLocator.get().apkExtractPackageInstallQuery().requestUninstall(packageName);
                        break;
                    case 103: // Choose split APK
                        List<File> siblingApks = ServiceLocator.get().apkExtractPackageInstallQuery()
                                .listSiblingApks(new File(ai.filePath));
                        ArrayList<File> splitting = new ArrayList<>();
                        ArrayList<String> splitties = new ArrayList<>();
                        for (File f : siblingApks) {
                            if (f == null) continue;
                            splitting.add(f);
                            splitties.add(f.getName());
                        }
                        CharSequence[] displayArr = new CharSequence[splitties.size()];
                        host.styleAlertDialog(BaseDialog.builder(host)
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
                        host.extract(groupPosition, true, true);
                        break;
                    case 105: // Antisplit merge and share
                        host.share(groupPosition, true);
                        break;
                    case 106: // Antisplit =true save split apk as apks
                        host.extract(groupPosition, false, true);
                        break;
                    case 108:
                        host.openInFileManager(ai.apkDir);
                        break;
                    case 109:
                        host.openInFileManager(ai.dataDir);
                        break;
                    case 110:
                        host.openInFileManager(ai.extDataDir);
                        break;
                    case 107: // Launch activity
                        try {
                            List<String> activities = ServiceLocator.get().apkExtractPackageInstallQuery()
                                    .getPackageActivities(ai.packageName);
                            if (activities.isEmpty()) host.feedback(host.getString(R.string.no_launch_activities));

                            else {
                                final List<String> labelsList = new ArrayList<>(activities);

                                MaterialAlertDialogBuilder builder = BaseDialog.builder(host);

                                View dialogView = host.getLayoutInflater().inflate(R.layout.dialog_label_search, null);
                                EditText searchEt = dialogView.findViewById(R.id.searchEt);

                                builder.setView(KeyboardUtil.boundedScroll(
                                        builder.getContext(), dialogView));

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
                                            ServiceLocator.get().apkExtractPackageInstallQuery()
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

                                KeyboardUtil.resizeForIme(dialog);
                                dialog.show();
                                DialogUtil.keepButtonsHorizontal(dialog);
                                host.applyDialogChrome(dialog);
                            }
                        } catch (Exception e) { new ErrorUtil(host).showError(e); }
                        break;
                    case 200: // Clear app data (root)
                        host.applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(host)
                                .setTitle(R.string.clear_app_data)
                                .setMessage(host.getString(R.string.clear_all_data_for, ai.name))
                                .setPositiveButton(R.string.clear_app_data, (d, w) -> host.executeRootAction("Clear data", () -> ServiceLocator.get().apkExtractPackageInstallQuery().clearAppData(packageName), packageName))
                                .setNegativeButton(android.R.string.cancel, null)));
                        break;
                    case 201: // Force stop (root)
                        host.applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(host)
                                .setTitle(R.string.force_stop)
                                .setMessage(host.getString(R.string.force_stop_x, ai.name))
                                .setPositiveButton(R.string.force_stop, (d, w) -> host.executeRootAction("Force stop", () -> ServiceLocator.get().apkExtractPackageInstallQuery().forceStopApp(packageName), packageName))
                                .setNegativeButton(android.R.string.cancel, null)));
                        break;
                    case 202: // Enable app (root)
                        host.executeRootAction("Enable app", () -> ServiceLocator.get().apkExtractPackageInstallQuery().setAppEnabled(packageName, true), packageName);
                        break;
                    case 203: // Disable app (root)
                        host.applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(host)
                                .setTitle(R.string.disable_app)
                                .setMessage(host.getString(R.string.disable_x, ai.name))
                                .setPositiveButton(R.string.disable, (d, w) -> host.executeRootAction("Disable app", () -> ServiceLocator.get().apkExtractPackageInstallQuery().setAppEnabled(packageName, false), packageName))
                                .setNegativeButton(android.R.string.cancel, null)));
                        break;
                    case 204: // uninstall (root)
                        host.applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(host)
                                .setTitle(R.string.root_uninstall)
                                .setMessage(host.rss.getString(R.string.uninstall_root, ai.name))
                                .setPositiveButton(host.rss.getString(R.string.uninstall), (d, w) -> host.executeRootAction("Uninstall", () -> ServiceLocator.get().apkExtractPackageInstallQuery().uninstallRoot(packageName), packageName))
                                .setNegativeButton(android.R.string.cancel, null)));
                        break;
            }
        }
    }
}
