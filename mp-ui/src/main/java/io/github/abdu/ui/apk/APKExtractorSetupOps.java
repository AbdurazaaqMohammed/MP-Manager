// APKExtractorActivity screen creation and list wiring. Bodies move verbatim from APKExtractorActivity.
package io.github.abdu.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.domain.apk.extract.PackageDetails;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.utils.LegacyUtils;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.WindowCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class APKExtractorSetupOps {
    public static void onCreate(APKExtractorActivity host, Bundle savedInstanceState) {
        WindowCompat.setDecorFitsSystemWindows(host.getWindow(), true);
        host.handler = AppExecutors.mainHandler();
        host.setContentView(R.layout.activity_extractor);
        MaterialToolbar toolbar = host.findViewById(R.id.toolbar);
        host.setSupportActionBar(toolbar);
        ActionBar actionBar = host.getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setHomeAsUpIndicator(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        }
        toolbar.setNavigationOnClickListener(v -> APKExtractorNavOps.handleBack(host));

        UiStorePort.Store settings = UiPortsPrefs.uiStore().open("set");

        host.signApk = settings.getBoolean("signApk", true);
        host.ask = false;
        host.saveWithPkgName = settings.getBoolean("saveWithPkgName", false);
        host.dateFormat = settings.getString("dateFormat", "default");
        host.showExtractIcon = settings.getBoolean("showExtractIcon", false);
        host.showExtractBase = settings.getBoolean("showExtractBase", false);
        host.showExtractDex = settings.getBoolean("showExtractDex", false);
        host.showExtractLibs = settings.getBoolean("showExtractLibs", false);
        host.showExtractRes = settings.getBoolean("showExtractRes", false);
        host.showExtractManifest = settings.getBoolean("showExtractManifest", false);
        host.showExtractSplit = settings.getBoolean("showExtractSplit", false);
        host.showLaunchActivities = settings.getBoolean("showLaunchActivities", false);
        host.antisplit = settings.getBoolean("antisplit", false);
        host.sortMode = settings.getInt("sortMode", 0);
        host.lang = settings.getString("lang", "en");
        //if (Objects.equals(lang, Locale.getDefault().getLanguage()))
            host.rss = host.getResources();

        host.userAppInfoList = Collections.synchronizedList(new ArrayList<>());
        host.systemAppInfoList = Collections.synchronizedList(new ArrayList<>());
        setupAppLists(host);
        APKExtractorAppListOps.paintCachedApps(host);
        toolbar.post(() -> APKExtractorAppListOps.loadApps(host));
        if (!LegacyUtils.supportsWriteExternalStorage) {
            host.getWindow().setStatusBarContrastEnforced(true);
            host.getWindow().setNavigationBarContrastEnforced(true);
        }

        host.findViewById(R.id.settingsButton).setOnClickListener(v -> APKExtractorSettingsOps.showSettingsDialog(host));
    }
    static void setupAppLists(APKExtractorActivity host) {
        FastScrollerRecyclerView userAppListView = host.findViewById(R.id.user_app_list_view);
        FastScrollerRecyclerView systemAppListView = host.findViewById(R.id.system_app_list_view);

        host.appAdapter[0] = new AppRecyclerViewAdapter(host, host.userAppInfoList);
        host.appAdapter[1] = new AppRecyclerViewAdapter(host, host.systemAppInfoList);

        FastScrollerRecyclerView packageListView = host.findViewById(R.id.package_list_view);
        host.packageAdapter = new InstallPackageAdapter(host);
        host.packageAdapter.setOnPackageClickListener(pkg -> APKExtractorNavOps.locateInstallPackage(host, pkg.file));
        packageListView.setAdapter(host.packageAdapter);

        userAppListView.setAdapter(host.appAdapter[0]);
        systemAppListView.setAdapter(host.appAdapter[1]);

        ((SwipeRefreshLayout) host.findViewById(R.id.swipeRefreshUser)).setOnRefreshListener(() -> APKExtractorAppListOps.refreshApps(host));
        ((SwipeRefreshLayout) host.findViewById(R.id.swipeRefreshSystem)).setOnRefreshListener(() -> APKExtractorAppListOps.refreshApps(host));
        ((SwipeRefreshLayout) host.findViewById(R.id.swipeRefreshPackages)).setOnRefreshListener(() -> APKExtractorAppListOps.loadInstallPackages(host));

        host.findViewById(R.id.confirmButton).setOnClickListener(v -> {
            AppRecyclerViewAdapter cur = APKExtractorAdapterOps.getCurrentAdapter(host);
            List<String> displayList = new ArrayList<>(Arrays.asList(
                    host.rss.getString(R.string.extract_apk), host.rss.getString(R.string.share_apks),
                    host.getString(R.string.extract_rss), host.getString(R.string.extract_classes_dex),
                    host.getString(R.string.extract_am), host.getString(R.string.extract_base),
                    host.getString(R.string.extract_libs), host.getString(R.string.extract_ic)));
            List<Integer> iconList = new ArrayList<>(Arrays.asList(
                    R.drawable.save_24px, R.drawable.baseline_share_24,
                    R.drawable.inventory_2_24px, R.drawable.baseline_folder_zip_24,
                    R.drawable.baseline_text_snippet_24, R.drawable.apk_document_24px,
                    R.drawable.baseline_folder_zip_24, R.drawable.image_24px));
            List<Integer> idList = new ArrayList<>(Arrays.asList(0, 1, 2, 3, 4, 5, 6, 7));
            displayList.add(host.rss.getString(R.string.uninstall));
            iconList.add(R.drawable.baseline_delete_24);
            idList.add(8);
            if (APKExtractorAppActionOps.hasElevatedShell(host)) {
                displayList.add(host.rss.getString(R.string.clear_app_data));
                iconList.add(R.drawable.baseline_delete_24);
                idList.add(9);
                displayList.add(host.rss.getString(R.string.force_stop));
                iconList.add(R.drawable.stop_circle_24px);
                idList.add(10);
                displayList.add(host.rss.getString(R.string.enable_app));
                iconList.add(R.drawable.baseline_check_circle_24);
                idList.add(11);
                displayList.add(host.rss.getString(R.string.disable_app));
                iconList.add(R.drawable.visibility_off_24px);
                idList.add(12);
            }

            MaterialAlertDialogBuilder optionsBuilder = BaseDialog.builder(host);
            android.content.Context optionsDialogContext = optionsBuilder.getContext();
            View dialogView = LayoutInflater.from(optionsDialogContext).inflate(R.layout.dialog_extract_options, null);
            RecyclerView gridView = dialogView.findViewById(R.id.extractOptionsGrid);
            gridView.setLayoutManager(new LinearLayoutManager(optionsDialogContext));

            AlertDialog alertDialog = optionsBuilder
                    .setView(dialogView)
                    .setNegativeButton(host.rss.getString(android.R.string.cancel), (d, w) -> cur.clearSelection())
                    .create();
            gridView.setAdapter(new ExtractOptionAdapter(optionsDialogContext,
                    displayList.toArray(new String[0]),
                    iconList.stream().mapToInt(Integer::intValue).toArray(),
                    which -> {
                        alertDialog.dismiss();
                        APKExtractorBatchExtractOps.performAction(host, idList.get(which), cur);
                    }));
            APKExtractorChromeOps.styleAlertDialog(host, alertDialog);
        });

        TabLayout tabLayout = host.findViewById(R.id.tabLayout);
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                int position = tab.getPosition();
                host.packagesTab = position == 2;
                host.findViewById(R.id.swipeRefreshUser).setVisibility(position == 0 ? View.VISIBLE : View.GONE);
                host.findViewById(R.id.swipeRefreshSystem).setVisibility(position == 1 ? View.VISIBLE : View.GONE);
                host.findViewById(R.id.swipeRefreshPackages).setVisibility(position == 2 ? View.VISIBLE : View.GONE);
                if (position == 0) host.system = false;
                else if (position == 1) host.system = true;

                EditText searchBar = host.findViewById(R.id.search_bar);
                host.findViewById(R.id.filterButton).setVisibility(host.packagesTab ? View.GONE : View.VISIBLE);
                if (host.packagesTab) {
                    host.appAdapter[0].clearSelection();
                    host.appAdapter[1].clearSelection();
                    if (host.packageAdapter != null && searchBar != null)
                        host.packageAdapter.getFilter().filter(searchBar.getText());
                    if (host.packageAdapter != null && host.packageAdapter.getItemCount() == 0)
                        APKExtractorAppListOps.loadInstallPackages(host);
                } else if (searchBar != null) {
                    APKExtractorAdapterOps.getCurrentAdapter(host).getFilter().filter(searchBar.getText());
                }
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });

        EditText searchBar = host.findViewById(R.id.search_bar);
        searchBar.addTextChangedListener(new TextWatcher() {
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (host.packagesTab) {
                    if (host.packageAdapter != null) host.packageAdapter.getFilter().filter(s);
                } else {
                    APKExtractorAdapterOps.getCurrentAdapter(host).getFilter().filter(s);
                }
            }

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void afterTextChanged(Editable s) {}
        });

        host.findViewById(R.id.filterButton).setOnClickListener(v -> {
            String[] display = new String[] { host.getString(R.string.name), host.getString(R.string.last_updated_date), host.getString(R.string.first_install_date) };
            AlertDialog ad = BaseDialog.builder(host)
                    .setSingleChoiceItems(display, host.sortMode, (dialog, which) -> {
                        host.sortMode = which;
                        Comparator<PackageDetails> comparator = APKExtractorAppListOps.buildComparator(host);

                        Collections.sort(host.appAdapter[0].appInfoList, comparator);
                        Collections.sort(host.appAdapter[1].appInfoList, comparator);

                        host.appAdapter[0].setComparator(comparator);
                        host.appAdapter[1].setComparator(comparator);

                        host.appAdapter[0].getFilter().filter(searchBar.getText());
                        host.appAdapter[1].getFilter().filter(searchBar.getText());

                        dialog.dismiss();
                    }).create();
            APKExtractorChromeOps.styleAlertDialog(host, ad);
            ad.getListView().setItemChecked(host.sortMode, true);
        });

    }
}
