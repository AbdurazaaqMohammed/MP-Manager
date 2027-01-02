// APKExtractorActivity app list loading, sorting, cache painting and install package scan. Bodies move verbatim from APKExtractorActivity.
package io.github.abdu.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsApkExtract;
import io.github.abdu.domain.apk.extract.CachedPackageSnapshot;
import io.github.abdu.domain.apk.extract.InstallPackageInfo;
import io.github.abdu.domain.apk.extract.PackageDetails;
import io.github.abdu.domain.apk.extract.PackageInstallQueryPort;
import io.github.abdu.feature.apk.InstallPackage;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdu.util.text.CompareUtils;
import android.content.pm.ApplicationInfo;
import android.view.View;
import android.widget.EditText;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class APKExtractorAppListOps {
    static void reloadListView(APKExtractorActivity host) {
        APKExtractorAdapterOps.getCurrentAdapter(host).notifyDataSetChanged();
    }
    static Comparator<PackageDetails> buildComparator(APKExtractorActivity host) {
        if (host.sortMode == 0) return CompareUtils::compareAppInfoByName;
        return (p1, p2) -> {
            long field1 = (host.sortMode == 1) ? p1.lastUpdate : p1.firstInstall;
            long field2 = (host.sortMode == 1) ? p2.lastUpdate : p2.firstInstall;
            return Long.compare(field2, field1);
        };
    }
    static void paintCachedApps(APKExtractorActivity host) {
        try {
            PackageInstallQueryPort query = UiPortsApkExtract.apkExtractPackageInstallQuery();
            CachedPackageSnapshot user = query.loadCachedPackages(false, host.dateFormat);
            CachedPackageSnapshot sys = query.loadCachedPackages(true, host.dateFormat);
            boolean painted = false;
            if (user != null && user.sortMode == host.sortMode && !user.apps.isEmpty()) {
                List<PackageDetails> rows = appInfosFromDetails(host, user.apps);
                if (!rows.isEmpty()) {
                    host.userAppInfoList.clear();
                    host.userAppInfoList.addAll(rows);
                    host.appAdapter[0].setItems(host.userAppInfoList);
                    painted = true;
                }
            }
            if (sys != null && sys.sortMode == host.sortMode && !sys.apps.isEmpty()) {
                List<PackageDetails> rows = appInfosFromDetails(host, sys.apps);
                if (!rows.isEmpty()) {
                    host.systemAppInfoList.clear();
                    host.systemAppInfoList.addAll(rows);
                    host.appAdapter[1].setItems(host.systemAppInfoList);
                    painted = true;
                }
            }
            if (painted) {
                try {
                    EditText searchBar = host.findViewById(R.id.search_bar);
                    host.appAdapter[0].getFilter().filter(searchBar.getText());
                    host.appAdapter[1].getFilter().filter(searchBar.getText());
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
    }
    static List<PackageDetails> appInfosFromDetails(APKExtractorActivity host, List<PackageDetails> details) {
        List<PackageDetails> out = new ArrayList<>();
        if (details == null) return out;
        for (PackageDetails d : details) {
            if (d == null || d.packageName == null || d.packageName.isEmpty() || d.name == null) continue;
            out.add(d);
        }
        return out;
    }
    static void loadApps(APKExtractorActivity host) {
        if (host.loadingApps) return;
        host.loadingApps = true;
        host.findViewById(R.id.progressBar).setVisibility(View.VISIBLE);
        if (host.userAppInfoList.isEmpty() && host.systemAppInfoList.isEmpty()) paintCachedApps(host);
        AppExecutors.io().execute(() -> {
            try {
            PackageInstallQueryPort query = UiPortsApkExtract.apkExtractPackageInstallQuery();
            Map<String, InstallPackageInfo> snapByPkg = new HashMap<>();
            List<InstallPackageInfo> installed = null;
            try {
                installed = query.snapshotInstalledPackages();
                if (installed != null) {
                    for (InstallPackageInfo pi : installed) {
                        if (pi != null && pi.packageName != null) {
                            snapByPkg.put(pi.packageName, pi);
                        }
                    }
                }
            } catch (Exception ignored) {}

            final int mode = host.sortMode;
            List<PackageDetails> allDetails =
                    query.loadInstalledPackages(mode, query.getHiddenDetailKeys(), installed);

            List<PackageDetails> freshUser = Collections.synchronizedList(new ArrayList<>());
            List<PackageDetails> freshSystem = Collections.synchronizedList(new ArrayList<>());
            List<PackageDetails> userDetails = new ArrayList<>();
            List<PackageDetails> systemDetails = new ArrayList<>();
            for (PackageDetails d : allDetails) {
                if (d == null || d.packageName == null) continue;
                InstallPackageInfo infoMeta = snapByPkg.get(d.packageName);
                PackageDetails appInfo = d;
                boolean isSystem = infoMeta != null
                        && (infoMeta.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                if (isSystem) {
                    freshSystem.add(appInfo);
                    systemDetails.add(d);
                } else {
                    freshUser.add(appInfo);
                    userDetails.add(d);
                }
            }

            Comparator<PackageDetails> comparator = buildComparator(host);
            Collections.sort(freshUser, comparator);
            Collections.sort(freshSystem, comparator);

            AppExecutors.runOnUiIfAlive(host, () -> {
                host.findViewById(R.id.progressBar).setVisibility(View.GONE);

                host.userAppInfoList.clear();
                host.userAppInfoList.addAll(freshUser);
                host.systemAppInfoList.clear();
                host.systemAppInfoList.addAll(freshSystem);

                host.appAdapter[0].setItems(host.userAppInfoList);
                host.appAdapter[1].setItems(host.systemAppInfoList);

                host.appAdapter[0].setComparator(comparator);
                host.appAdapter[1].setComparator(comparator);

                EditText searchBar = host.findViewById(R.id.search_bar);
                host.appAdapter[0].getFilter().filter(searchBar.getText());
                host.appAdapter[1].getFilter().filter(searchBar.getText());

                host.loadingApps = false;
                ((SwipeRefreshLayout) host.findViewById(R.id.swipeRefreshUser)).setRefreshing(false);
                ((SwipeRefreshLayout) host.findViewById(R.id.swipeRefreshSystem)).setRefreshing(false);

                AppExecutors.io().execute(() -> {
                    try {
                        PackageInstallQueryPort cachePort =
                                UiPortsApkExtract.apkExtractPackageInstallQuery();
                        cachePort.saveCachedPackages(false, mode, userDetails);
                        cachePort.saveCachedPackages(true, mode, systemDetails);
                    } catch (Exception ignored) {}
                    try {
                        APKExtractorDetailsOps.loadAdditionalDetails(host, host.userAppInfoList, host.appAdapter[0]);
                        APKExtractorDetailsOps.loadAdditionalDetails(host, host.systemAppInfoList, host.appAdapter[1]);
                    } catch (Exception e) {
                        new ErrorUtil(host).showError(e);
                    }
                });
            });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.findViewById(R.id.progressBar).setVisibility(View.GONE);
                    host.loadingApps = false;
                    ((SwipeRefreshLayout) host.findViewById(R.id.swipeRefreshUser)).setRefreshing(false);
                    ((SwipeRefreshLayout) host.findViewById(R.id.swipeRefreshSystem)).setRefreshing(false);
                });
                new ErrorUtil(host).showError(e);
            }
        });
    }
    static void refreshApps(APKExtractorActivity host) {
        host.appAdapter[0].clearSelection();
        host.appAdapter[1].clearSelection();
        loadApps(host);
    }
    static void loadInstallPackages(APKExtractorActivity host) {
        if (host.loadingPackages) return;
        host.loadingPackages = true;
        host.findViewById(R.id.progressBar).setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            List<InstallPackageInfo> scanned =
                    UiPortsApkExtract.apkExtractPackageInstallQuery().scanInstallPackages();
            final List<InstallPackage> found = new ArrayList<>();
            if (scanned != null) {
                for (InstallPackageInfo info : scanned) {
                    if (info == null || info.file == null) continue;
                    InstallPackage.Format format = info.format != null
                            ? InstallPackage.Format.valueOf(info.format.name())
                            : InstallPackage.Format.APK;
                    found.add(new InstallPackage(info.file, format));
                }
            }
            AppExecutors.runOnUiIfAlive(host, () -> {
                host.loadingPackages = false;
                host.findViewById(R.id.progressBar).setVisibility(View.GONE);
                ((SwipeRefreshLayout) host.findViewById(R.id.swipeRefreshPackages)).setRefreshing(false);
                if (host.packageAdapter != null) host.packageAdapter.setItems(found);
                EditText searchBar = host.findViewById(R.id.search_bar);
                if (host.packageAdapter != null && searchBar != null)
                    host.packageAdapter.getFilter().filter(searchBar.getText());
                if (found.isEmpty()) APKExtractorAppActionOps.feedback(host, host.rss.getString(R.string.no_install_packages));
            });
        });
    }
}
