package io.github.abdurazaaqmohammed.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.feature.apk.AppDetailsDialog;
import io.github.abdurazaaqmohammed.feature.apk.ExtractedApksIndex;
import io.github.abdurazaaqmohammed.feature.apk.ExtractorIconCache;
import io.github.abdurazaaqmohammed.feature.apk.InstallPackage;
import io.github.abdurazaaqmohammed.feature.apk.InstallPackageAdapter;
import io.github.abdurazaaqmohammed.feature.apk.MergeUtil;
import io.github.abdurazaaqmohammed.data.model.AppInfo;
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


public class APKExtractorActivity extends BaseActivity {
    private final AppRecyclerViewAdapter[] appAdapter = new AppRecyclerViewAdapter[2];
    public APKLogger logger;
    public boolean ask = false;
    public boolean errorOccurred;
    public String lang;
    public boolean antisplit;
    public String dateFormat;
    public boolean showExtractIcon;
    public boolean showExtractRes;
    public boolean saveWithPkgName;
    public boolean showExtractDex;
    public boolean showExtractManifest;
    public boolean showExtractBase;
    public boolean showExtractSplit;
    public int theme;
    public boolean showExtractLibs;
    public int sortMode;

    public Handler handler;
    public File superSplit;
    public Resources rss;
    public boolean zip = true;
    boolean system = false;
    private boolean signApk;
    private List<AppInfo> userAppInfoList;
    private List<AppInfo> systemAppInfoList;
    private boolean showLaunchActivities;
    private boolean loadingApps;
    private InstallPackageAdapter packageAdapter;
    private boolean loadingPackages;
    private boolean packagesTab;

    public static File getAppFolder() {
        return ServiceLocator.get().apkExtractOperations().getOutputFolder();
    }

    public static File getAppFolder(Context context) {
        return ServiceLocator.get().apkExtractOperations().getOutputFolder();
    }

    public static String formatDate(long millis, String pattern) {
        return ServiceLocator.get().apkExtractPackageInstallQuery().formatDate(millis, pattern);
    }

    public static String resolveSigType(File apk) {
        return ServiceLocator.get().apkExtractInstallAnalysis().resolveSignatureLabel(apk);
    }

    public void refreshDateStrings() {
        for (int i = 0; i < 2; i++) {
            if (appAdapter[i] == null) continue;
            for (AppInfo ai : appAdapter[i].appInfoList) {
                ai.firstInstalled = formatDate(ai.firstInstall, dateFormat);
                ai.lastUpdated = formatDate(ai.lastUpdate, dateFormat);
            }
        }
    }

    public void openInFileManager(String path) {
        if (path == null || path.isEmpty()) return;
        setResult(RESULT_OK, new Intent().putExtra("dirToLoad", path));
        finish();
    }

    /**
     * Opens a new MainActivity on top to locate and highlight the package file.
     * No CLEAR_TOP/SINGLE_TOP flag is used on purpose: this screen stays on the
     * back stack, so pressing Back returns here instead of exiting the app.
     * MainActivity's onResume consumes "locatePath" (parent folder + highlight)
     * and clears it, so revisiting this screen never re-triggers the locate.
     */
    private void locateInstallPackage(File file) {
        if (file == null) return;
        Intent open = new Intent(this, MainActivity.class);
        open.putExtra("locatePath", file.getAbsolutePath());
        // Marks this instance as a locate overlay: Back must pop it to reveal
        // App Manager beneath, not run MainActivity's go-up/exit logic.
        open.putExtra("back_pops_to_caller", true);
        startActivity(open);
    }

    /** Shared by the toolbar up-arrow and the system back gesture. */
    private void handleBack() {
        onBackPressed();
    }

    @Override
    public boolean onSupportNavigateUp() {
        handleBack();
        return true;
    }

    @Override
    public void onBackPressed() {
        AppRecyclerViewAdapter adapter = getCurrentAdapter();
        if(adapter.selectedItems.isEmpty()) super.onBackPressed();
        else adapter.clearSelection();
    }

    public static void deleteDir(File dir) {
        ServiceLocator.get().apkExtractOperations().deleteDirectory(dir);
    }

    public Runnable showFinishedDialog(String outputPath) {
        return showFinishedDialog(outputPath, null);
    }

    public Runnable showFinishedDialog(String outputPath, ProgressManager pm) {
        return () -> {
            if(pm != null) pm.dismiss();
            if (!errorOccurred && AppExecutors.isActivityAlive(this))
                styleAlertDialog(BaseDialog.builder(this)
                        .setTitle(R.string.info)
                        .setMessage(rss.getString(R.string.success_saved, outputPath))
                        .setNegativeButton(R.string.locate, (dialog, which) -> {
                            File file = new File(outputPath);
                            Intent res = new Intent();
                            res.putExtra("dirToLoad", file.isDirectory() ? outputPath : file.getParent());
                            if (!file.isDirectory()) {
                                res.putExtra("highlightName", file.getName());
                            }
                            this.setResult(RESULT_OK, res);
                            finish();
                        })
                        .setPositiveButton(android.R.string.ok, null)
                        .create());
            errorOccurred = false;
        };
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), true);
        handler = AppExecutors.mainHandler();
        setContentView(R.layout.activity_extractor);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setHomeAsUpIndicator(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        }
        toolbar.setNavigationOnClickListener(v -> handleBack());

        UiStorePort.Store settings = ServiceLocator.get().uiStore().open("set");


        signApk = settings.getBoolean("signApk", true);
        ask = false;
        saveWithPkgName = settings.getBoolean("saveWithPkgName", false);
        dateFormat = settings.getString("dateFormat", "default");
        showExtractIcon = settings.getBoolean("showExtractIcon", false);
        showExtractBase = settings.getBoolean("showExtractBase", false);
        showExtractDex = settings.getBoolean("showExtractDex", false);
        showExtractLibs = settings.getBoolean("showExtractLibs", false);
        showExtractRes = settings.getBoolean("showExtractRes", false);
        showExtractManifest = settings.getBoolean("showExtractManifest", false);
        showExtractSplit = settings.getBoolean("showExtractSplit", false);
        showLaunchActivities = settings.getBoolean("showLaunchActivities", false);
        antisplit = settings.getBoolean("antisplit", false);
        sortMode = settings.getInt("sortMode", 0);
        lang = settings.getString("lang", "en");
        //if (Objects.equals(lang, Locale.getDefault().getLanguage()))
            rss = getResources();

        userAppInfoList = Collections.synchronizedList(new ArrayList<>());
        systemAppInfoList = Collections.synchronizedList(new ArrayList<>());
        setupAppLists();
        paintCachedApps();
        toolbar.post(this::loadApps);
        if (!LegacyUtils.supportsWriteExternalStorage) {
            getWindow().setStatusBarContrastEnforced(true);
            getWindow().setNavigationBarContrastEnforced(true);
        }

        findViewById(R.id.settingsButton).setOnClickListener(v -> {
            MaterialAlertDialogBuilder settingsBuilder = BaseDialog.builder(this);
            android.content.Context settingsDialogContext = settingsBuilder.getContext();
            ScrollView settingsMenu = (ScrollView) LayoutInflater.from(settingsDialogContext).inflate(R.layout.extractor_settings, null);

            CompoundButton signToggle = settingsMenu.findViewById(R.id.signToggle);
            signToggle.setChecked(signApk);
            signToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isChecked) {
                    styleAlertDialog(BaseDialog.builder(this)
                            .setTitle(rss.getString(R.string.warning))
                            .setMessage(rss.getString(R.string.warn_sign))
                            .setNegativeButton(rss.getString(android.R.string.cancel), (dialog, which) -> {
                                signToggle.setChecked(signApk = false);
                                dialog.dismiss();
                            })
                            .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                                signApk = true;
                                dialog.dismiss();
                            })
                            .create());
                }
            });

            UiStorePort.Store defaultSettings =
                    ServiceLocator.get().uiStore().open(this.getPackageName() + "_preferences");
            CheckBox autosignBox = settingsMenu.findViewById(R.id.autosign);
            autosignBox.setChecked(defaultSettings.getBoolean("autosign", true));
            autosignBox.setOnCheckedChangeListener((buttonView, isChecked) -> defaultSettings.edit().putBoolean("autosign", isChecked).apply());
            settingsMenu.findViewById(R.id.sign_settings).setOnClickListener(v1 -> SignatureKeyDialog.show(this));

            CompoundButton antisplitToggle = settingsMenu.findViewById(R.id.antisplitToggle);
            if (LegacyUtils.aboveSdk20) {
                antisplitToggle.setChecked(antisplit);
                antisplitToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
                    antisplit = isChecked;
                    signToggle.setVisibility(isChecked ? View.VISIBLE : View.GONE);
                });
            } else {
                antisplit = false;
                antisplitToggle.setVisibility(View.GONE);
            }

            CompoundButton pkgNameToggle = settingsMenu.findViewById(R.id.pkgNameToggle);
            pkgNameToggle.setChecked(saveWithPkgName);
            pkgNameToggle.setOnCheckedChangeListener((buttonView, isChecked) -> saveWithPkgName = isChecked);

            try {
                AutoCompleteTextView dateFormatTv = settingsMenu.findViewById(R.id.dateFormatTv);
                TextView dateFormatPreview = settingsMenu.findViewById(R.id.dateFormatPreview);
                if (dateFormatTv != null) {
                    List<String> presets = new ArrayList<>(Arrays.asList("default", "locale", "yyyy-MM-dd HH:mm:ss", "dd/MM/yyyy HH:mm", "MM/dd/yyyy hh:mm a", "yyyy-MM-dd", "dd MMM yyyy HH:mm", "HH:mm dd-MM-yyyy"));
                    if (dateFormat != null && !presets.contains(dateFormat)) presets.add(dateFormat);
                    dateFormatTv.setText(dateFormat == null ? "default" : dateFormat, false);
                    dateFormatTv.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, presets));
                    Runnable updatePreview = () -> {
                        if (dateFormatPreview != null) {
                            String cur = dateFormatTv.getText() == null ? "default" : dateFormatTv.getText().toString().trim();
                            if (cur.isEmpty()) cur = "default";
                            dateFormatPreview.setText(formatDate(System.currentTimeMillis(), cur));
                        }
                    };
                    updatePreview.run();
                    dateFormatTv.setOnItemClickListener((p, v2, pos, id) -> {
                        dateFormat = presets.get(pos);
                        updatePreview.run();
                        refreshDateStrings();
                        reloadListView();
                    });
                    dateFormatTv.addTextChangedListener(new TextWatcher() {
                        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                        @Override public void afterTextChanged(Editable s) {
                            String cur = s.toString().trim();
                            if (cur.isEmpty()) cur = "default";
                            dateFormat = cur;
                            if (dateFormatPreview != null) dateFormatPreview.setText(formatDate(System.currentTimeMillis(), cur));
                            refreshDateStrings();
                            reloadListView();
                        }
                    });
                }
            } catch (Exception ignored) { }



            try {
                AutoCompleteTextView compressTv = settingsMenu.findViewById(R.id.compressLevelTv);
                if (compressTv != null) {
                    List<String> levels = new ArrayList<>();
                    for (CompressionLevel cl : CompressionLevel.values()) levels.add(cl.name());
                    UiStorePort.Store defSettings =
                            ServiceLocator.get().uiStore().open(this.getPackageName() + "_preferences");
                    compressTv.setText(defSettings.getString(MergeUtil.APK_COMPRESS_LEVEL_KEY, CompressionLevel.NORMAL.name()), false);
                    compressTv.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, levels));
                    compressTv.setOnItemClickListener((p, v2, pos, id) ->
                            defSettings.edit().putString(MergeUtil.APK_COMPRESS_LEVEL_KEY, levels.get(pos)).apply());
                }
            } catch (Exception ignored) { }

            TextView title = new TextView(settingsDialogContext);
            AppFont.applyTo(title);
            title.setText(rss.getString(R.string.settings));
            title.setTextSize(25);
            AlertDialog settingsDialog = settingsBuilder
                    .setCustomTitle(title)
                    .setView(settingsMenu)
                    .setPositiveButton(rss.getString(R.string.close), (dialog, which) -> dialog.dismiss())
                    .create();
            KeyboardUtil.resizeForIme(settingsDialog);
            styleAlertDialog(settingsDialog);
        });
    }

    private void reloadListView() {
        getCurrentAdapter().notifyDataSetChanged();
    }

    private Comparator<AppInfo> buildComparator() {
        if (sortMode == 0) return CompareUtils::compareAppInfoByName;
        return (p1, p2) -> {
            long field1 = (sortMode == 1) ? p1.lastUpdate : p1.firstInstall;
            long field2 = (sortMode == 1) ? p2.lastUpdate : p2.firstInstall;
            return Long.compare(field2, field1);
        };
    }

    private void paintCachedApps() {
        try {
            PackageInstallQueryPort query = ServiceLocator.get().apkExtractPackageInstallQuery();
            CachedPackageSnapshot user = query.loadCachedPackages(false, dateFormat);
            CachedPackageSnapshot sys = query.loadCachedPackages(true, dateFormat);
            boolean painted = false;
            if (user != null && user.sortMode == sortMode && !user.apps.isEmpty()) {
                List<AppInfo> rows = appInfosFromDetails(user.apps, dateFormat);
                if (!rows.isEmpty()) {
                    userAppInfoList.clear();
                    userAppInfoList.addAll(rows);
                    appAdapter[0].setItems(userAppInfoList);
                    painted = true;
                }
            }
            if (sys != null && sys.sortMode == sortMode && !sys.apps.isEmpty()) {
                List<AppInfo> rows = appInfosFromDetails(sys.apps, dateFormat);
                if (!rows.isEmpty()) {
                    systemAppInfoList.clear();
                    systemAppInfoList.addAll(rows);
                    appAdapter[1].setItems(systemAppInfoList);
                    painted = true;
                }
            }
            if (painted) {
                try {
                    EditText searchBar = findViewById(R.id.search_bar);
                    appAdapter[0].getFilter().filter(searchBar.getText());
                    appAdapter[1].getFilter().filter(searchBar.getText());
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
    }

    private List<AppInfo> appInfosFromDetails(List<PackageDetails> details, String fmt) {
        List<AppInfo> out = new ArrayList<>();
        if (details == null) return out;
        for (PackageDetails d : details) {
            if (d == null || d.packageName == null || d.packageName.isEmpty() || d.name == null) continue;
            out.add(toAppInfo(d, fmt));
        }
        return out;
    }

    private static AppInfo toAppInfo(PackageDetails d, String fmt) {
        String versionName = d.versionName != null ? d.versionName : "";
        AppInfo ai = new AppInfo(d.filePath, d.name, null, d.packageName, d.enabled, d.isSplit,
                formatDate(d.firstInstall, fmt), formatDate(d.lastUpdate, fmt),
                (int) d.versionCode, versionName);
        ai.firstInstall = d.firstInstall;
        ai.lastUpdate = d.lastUpdate;
        ai.targetSdk = d.targetSdk;
        ai.minSdk = d.minSdk;
        ai.baseSize = d.baseSize;
        ai.totalSize = d.totalSize;
        ai.splitCount = d.splitCount;
        ai.apkDir = d.apkDir;
        ai.dataDir = d.dataDir;
        ai.extDataDir = d.extDataDir;
        ai.installer = d.installer;
        ai.installInitiator = d.installInitiator;
        ai.installOrigin = d.installOrigin;
        ai.sigType = d.sigType;
        return ai;
    }

    private void loadApps() {
        if (loadingApps) return;
        loadingApps = true;
        findViewById(R.id.progressBar).setVisibility(View.VISIBLE);
        if (userAppInfoList.isEmpty() && systemAppInfoList.isEmpty()) paintCachedApps();
        AppExecutors.io().execute(() -> {
            try {
            PackageManager pm = getPackageManager();
            Map<String, ApplicationInfo> appInfoByPkg = new HashMap<>();
            List<PackageInfo> installed = null;
            try {
                installed = pm.getInstalledPackages(0);
                if (installed != null) {
                    for (PackageInfo pi : installed) {
                        if (pi != null && pi.packageName != null && pi.applicationInfo != null) {
                            appInfoByPkg.put(pi.packageName, pi.applicationInfo);
                        }
                    }
                }
            } catch (Exception ignored) {}

            PackageInstallQueryPort query = ServiceLocator.get().apkExtractPackageInstallQuery();
            final int mode = sortMode;
            String fmt = dateFormat;
            List<PackageDetails> allDetails =
                    query.loadInstalledPackages(mode, query.getHiddenDetailKeys(), installed);

            List<AppInfo> freshUser = Collections.synchronizedList(new ArrayList<>());
            List<AppInfo> freshSystem = Collections.synchronizedList(new ArrayList<>());
            List<PackageDetails> userDetails = new ArrayList<>();
            List<PackageDetails> systemDetails = new ArrayList<>();
            for (PackageDetails d : allDetails) {
                if (d == null || d.packageName == null) continue;
                ApplicationInfo appInfoMeta = appInfoByPkg.get(d.packageName);
                AppInfo appInfo = toAppInfo(d, fmt);
                appInfo.appInfo = appInfoMeta;
                boolean isSystem = appInfoMeta != null
                        && (appInfoMeta.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                if (isSystem) {
                    freshSystem.add(appInfo);
                    systemDetails.add(d);
                } else {
                    freshUser.add(appInfo);
                    userDetails.add(d);
                }
            }

            Comparator<AppInfo> comparator = buildComparator();
            Collections.sort(freshUser, comparator);
            Collections.sort(freshSystem, comparator);

            AppExecutors.runOnUiIfAlive(this, () -> {
                findViewById(R.id.progressBar).setVisibility(View.GONE);

                userAppInfoList.clear();
                userAppInfoList.addAll(freshUser);
                systemAppInfoList.clear();
                systemAppInfoList.addAll(freshSystem);

                appAdapter[0].setItems(userAppInfoList);
                appAdapter[1].setItems(systemAppInfoList);

                appAdapter[0].setComparator(comparator);
                appAdapter[1].setComparator(comparator);

                EditText searchBar = findViewById(R.id.search_bar);
                appAdapter[0].getFilter().filter(searchBar.getText());
                appAdapter[1].getFilter().filter(searchBar.getText());

                loadingApps = false;
                ((SwipeRefreshLayout) findViewById(R.id.swipeRefreshUser)).setRefreshing(false);
                ((SwipeRefreshLayout) findViewById(R.id.swipeRefreshSystem)).setRefreshing(false);

                AppExecutors.io().execute(() -> {
                    try {
                        PackageInstallQueryPort cachePort =
                                ServiceLocator.get().apkExtractPackageInstallQuery();
                        cachePort.saveCachedPackages(false, mode, userDetails);
                        cachePort.saveCachedPackages(true, mode, systemDetails);
                    } catch (Exception ignored) {}
                    try {
                        loadAdditionalDetails(userAppInfoList, appAdapter[0]);
                        loadAdditionalDetails(systemAppInfoList, appAdapter[1]);
                    } catch (Exception e) {
                        new ErrorUtil(APKExtractorActivity.this).showError(e);
                    }
                });
            });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(this, () -> {
                    findViewById(R.id.progressBar).setVisibility(View.GONE);
                    loadingApps = false;
                    ((SwipeRefreshLayout) findViewById(R.id.swipeRefreshUser)).setRefreshing(false);
                    ((SwipeRefreshLayout) findViewById(R.id.swipeRefreshSystem)).setRefreshing(false);
                });
                new ErrorUtil(APKExtractorActivity.this).showError(e);
            }
        });
    }

    private void refreshApps() {
        appAdapter[0].clearSelection();
        appAdapter[1].clearSelection();
        loadApps();
    }

    private void loadInstallPackages() {
        if (loadingPackages) return;
        loadingPackages = true;
        findViewById(R.id.progressBar).setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            List<InstallPackageInfo> scanned =
                    ServiceLocator.get().apkExtractPackageInstallQuery().scanInstallPackages();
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
            AppExecutors.runOnUiIfAlive(this, () -> {
                loadingPackages = false;
                findViewById(R.id.progressBar).setVisibility(View.GONE);
                ((SwipeRefreshLayout) findViewById(R.id.swipeRefreshPackages)).setRefreshing(false);
                if (packageAdapter != null) packageAdapter.setItems(found);
                EditText searchBar = findViewById(R.id.search_bar);
                if (packageAdapter != null && searchBar != null)
                    packageAdapter.getFilter().filter(searchBar.getText());
                if (found.isEmpty()) feedback(rss.getString(R.string.no_install_packages));
            });
        });
    }

    private void setupAppLists() {
        FastScrollerRecyclerView userAppListView = findViewById(R.id.user_app_list_view);
        FastScrollerRecyclerView systemAppListView = findViewById(R.id.system_app_list_view);

        appAdapter[0] = new AppRecyclerViewAdapter(this, userAppInfoList);
        appAdapter[1] = new AppRecyclerViewAdapter(this, systemAppInfoList);

        FastScrollerRecyclerView packageListView = findViewById(R.id.package_list_view);
        packageAdapter = new InstallPackageAdapter(this);
        packageAdapter.setOnPackageClickListener(pkg -> locateInstallPackage(pkg.file));
        packageListView.setAdapter(packageAdapter);

        userAppListView.setAdapter(appAdapter[0]);
        systemAppListView.setAdapter(appAdapter[1]);

        ((SwipeRefreshLayout) findViewById(R.id.swipeRefreshUser)).setOnRefreshListener(this::refreshApps);
        ((SwipeRefreshLayout) findViewById(R.id.swipeRefreshSystem)).setOnRefreshListener(this::refreshApps);
        ((SwipeRefreshLayout) findViewById(R.id.swipeRefreshPackages)).setOnRefreshListener(this::loadInstallPackages);

        findViewById(R.id.confirmButton).setOnClickListener(v -> {
            AppRecyclerViewAdapter cur = getCurrentAdapter();
            List<String> displayList = new ArrayList<>(Arrays.asList(
                    rss.getString(R.string.extract_apk), rss.getString(R.string.share_apks),
                    getString(R.string.extract_rss), getString(R.string.extract_classes_dex),
                    getString(R.string.extract_am), getString(R.string.extract_base),
                    getString(R.string.extract_libs), getString(R.string.extract_ic)));
            List<Integer> iconList = new ArrayList<>(Arrays.asList(
                    R.drawable.save_24px, R.drawable.baseline_share_24,
                    R.drawable.inventory_2_24px, R.drawable.baseline_folder_zip_24,
                    R.drawable.baseline_text_snippet_24, R.drawable.apk_document_24px,
                    R.drawable.baseline_folder_zip_24, R.drawable.image_24px));
            List<Integer> idList = new ArrayList<>(Arrays.asList(0, 1, 2, 3, 4, 5, 6, 7));
            displayList.add(rss.getString(R.string.uninstall));
            iconList.add(R.drawable.baseline_delete_24);
            idList.add(8);
            if (hasElevatedShell()) {
                displayList.add(rss.getString(R.string.clear_app_data));
                iconList.add(R.drawable.baseline_delete_24);
                idList.add(9);
                displayList.add(rss.getString(R.string.force_stop));
                iconList.add(R.drawable.stop_circle_24px);
                idList.add(10);
                displayList.add(rss.getString(R.string.enable_app));
                iconList.add(R.drawable.baseline_check_circle_24);
                idList.add(11);
                displayList.add(rss.getString(R.string.disable_app));
                iconList.add(R.drawable.visibility_off_24px);
                idList.add(12);
            }

            MaterialAlertDialogBuilder optionsBuilder = BaseDialog.builder(this);
            android.content.Context optionsDialogContext = optionsBuilder.getContext();
            View dialogView = LayoutInflater.from(optionsDialogContext).inflate(R.layout.dialog_extract_options, null);
            RecyclerView gridView = dialogView.findViewById(R.id.extractOptionsGrid);
            gridView.setLayoutManager(new LinearLayoutManager(optionsDialogContext));

            AlertDialog alertDialog = optionsBuilder
                    .setView(dialogView)
                    .setNegativeButton(rss.getString(android.R.string.cancel), (d, w) -> cur.clearSelection())
                    .create();
            gridView.setAdapter(new ExtractOptionAdapter(optionsDialogContext,
                    displayList.toArray(new String[0]),
                    iconList.stream().mapToInt(Integer::intValue).toArray(),
                    which -> {
                        alertDialog.dismiss();
                        performAction(idList.get(which), cur);
                    }));
            styleAlertDialog(alertDialog);
        });

        TabLayout tabLayout = findViewById(R.id.tabLayout);
        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                int position = tab.getPosition();
                packagesTab = position == 2;
                findViewById(R.id.swipeRefreshUser).setVisibility(position == 0 ? View.VISIBLE : View.GONE);
                findViewById(R.id.swipeRefreshSystem).setVisibility(position == 1 ? View.VISIBLE : View.GONE);
                findViewById(R.id.swipeRefreshPackages).setVisibility(position == 2 ? View.VISIBLE : View.GONE);
                if (position == 0) system = false;
                else if (position == 1) system = true;

                EditText searchBar = findViewById(R.id.search_bar);
                findViewById(R.id.filterButton).setVisibility(packagesTab ? View.GONE : View.VISIBLE);
                if (packagesTab) {
                    appAdapter[0].clearSelection();
                    appAdapter[1].clearSelection();
                    if (packageAdapter != null && searchBar != null)
                        packageAdapter.getFilter().filter(searchBar.getText());
                    if (packageAdapter != null && packageAdapter.getItemCount() == 0)
                        loadInstallPackages();
                } else if (searchBar != null) {
                    getCurrentAdapter().getFilter().filter(searchBar.getText());
                }
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });

        EditText searchBar = findViewById(R.id.search_bar);
        searchBar.addTextChangedListener(new TextWatcher() {
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (packagesTab) {
                    if (packageAdapter != null) packageAdapter.getFilter().filter(s);
                } else {
                    getCurrentAdapter().getFilter().filter(s);
                }
            }

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void afterTextChanged(Editable s) {}
        });

        findViewById(R.id.filterButton).setOnClickListener(v -> {
            String[] display = new String[] { getString(R.string.name), getString(R.string.last_updated_date), getString(R.string.first_install_date) };
            AlertDialog ad = BaseDialog.builder(this)
                    .setSingleChoiceItems(display, sortMode, (dialog, which) -> {
                        sortMode = which;
                        Comparator<AppInfo> comparator = buildComparator();

                        Collections.sort(appAdapter[0].appInfoList, comparator);
                        Collections.sort(appAdapter[1].appInfoList, comparator);

                        appAdapter[0].setComparator(comparator);
                        appAdapter[1].setComparator(comparator);

                        appAdapter[0].getFilter().filter(searchBar.getText());
                        appAdapter[1].getFilter().filter(searchBar.getText());

                        dialog.dismiss();
                    }).create();
            styleAlertDialog(ad);
            ad.getListView().setItemChecked(sortMode, true);
        });

    }

    public static final class AppActions {
        public final List<String> displayList = new ArrayList<>();
        public final List<Integer> iconList = new ArrayList<>();
        public final List<Integer> actionIds = new ArrayList<>();
    }

    public void showAppDetails(AppInfo ai, AppRecyclerViewAdapter adapter) {
        AppDetailsDialog.show(this, ai, adapter);
    }

    public AppActions buildAppActions(AppInfo ai) {
        AppActions out = new AppActions();
        List<String> displayList = out.displayList;
        List<Integer> iconList = out.iconList;
        List<Integer> actionIds = out.actionIds;

        displayList.add(getString(R.string.extract_apk));
        iconList.add(ai.isSplit && !antisplit ? R.drawable.archive_24px : R.drawable.save_24px);
        actionIds.add(0);

        displayList.add(getString(R.string.share_apk));
        iconList.add(R.drawable.baseline_share_24);
        actionIds.add(1);

        displayList.add(getString(R.string.open_in_play_store));
        iconList.add(R.drawable.baseline_open_in_new_24);
        actionIds.add(111);

        displayList.add(getString(R.string.launch));
        iconList.add(R.drawable.baseline_open_in_new_24);
        actionIds.add(100);

        displayList.add(getString(R.string.app_info));
        iconList.add(R.drawable.baseline_info_24);
        actionIds.add(101);

        displayList.add(getString(R.string.uninstall));
        iconList.add(R.drawable.baseline_delete_24);
        actionIds.add(102);

        if (showExtractRes) {
            displayList.add(getString(R.string.extract_resources));
            iconList.add(R.drawable.inventory_2_24px);
            actionIds.add(2);
        }
        if (showExtractDex) {
            displayList.add(getString(R.string.extract_dex));
            iconList.add(R.drawable.baseline_folder_zip_24);
            actionIds.add(3);
        }
        if (showExtractManifest) {
            displayList.add(getString(R.string.extract_manifest));
            iconList.add(R.drawable.baseline_text_snippet_24);
            actionIds.add(4);
        }
        if (showExtractBase) {
            displayList.add(getString(R.string.extract_base_apk));
            iconList.add(R.drawable.apk_document_24px);
            actionIds.add(5);
        }
        if (showExtractLibs) {
            displayList.add(getString(R.string.extract_libs));
            iconList.add(R.drawable.baseline_folder_zip_24);
            actionIds.add(6);
        }
        if (showExtractIcon) {
            displayList.add(getString(R.string.extract_icon));
            iconList.add(R.drawable.image_24px);
            actionIds.add(7);
        }

        if(showLaunchActivities) {
            displayList.add(getString(R.string.launch_activity));
            iconList.add(R.drawable.baseline_open_in_new_24);
            actionIds.add(107);
        }
        if (ai.isSplit) {
            if (showExtractSplit) {
                displayList.add(getString(R.string.choose_split_apk));
                iconList.add(R.drawable.baseline_arrow_drop_down_24);
                actionIds.add(103);
            }
            if(antisplit) {
                displayList.add(getString(R.string.save_split_apks));
                iconList.add(R.drawable.archive_24px);
                actionIds.add(106);
            } else {
                displayList.add(getString(R.string.antisplit_merge_and_save));
                iconList.add(R.drawable.baseline_compress_24);
                actionIds.add(104);
            }

            displayList.add(getString(R.string.antisplit_merge_and_share));
            iconList.add(R.drawable.baseline_share_24);
            actionIds.add(105);
        }

        if (ai.apkDir != null && !ai.apkDir.isEmpty()) {
            displayList.add(getString(R.string.open_apk_dir));
            iconList.add(R.drawable.folder_24px);
            actionIds.add(108);
        }
        if (ai.dataDir != null && !ai.dataDir.isEmpty()) {
            displayList.add(getString(R.string.open_data_dir));
            iconList.add(R.drawable.folder_24px);
            actionIds.add(109);
        }
        if (ai.extDataDir != null && !ai.extDataDir.isEmpty()) {
            displayList.add(getString(R.string.open_ext_data_dir));
            iconList.add(R.drawable.folder_24px);
            actionIds.add(110);
        }

        if (ServiceLocator.get().apkExtractPackageInstallQuery().isRootExtractorAvailable()) {
            displayList.add(getString(R.string.clear_app_data));
            iconList.add(R.drawable.baseline_delete_24);
            actionIds.add(200);

            displayList.add(getString(R.string.force_stop));
            iconList.add(R.drawable.stop_circle_24px);
            actionIds.add(201);

            displayList.add(getString(R.string.enable_app));
            iconList.add(R.drawable.baseline_check_circle_24);
            actionIds.add(202);

            displayList.add(getString(R.string.disable_app));
            iconList.add(R.drawable.visibility_off_24px);
            actionIds.add(203);

            displayList.add(getString(R.string.uninstall_roots));
            iconList.add(R.drawable.baseline_delete_24);
            actionIds.add(204);
        }

        return out;
    }

    public void handleAppAction(int actionId, AppInfo ai, AppRecyclerViewAdapter adapter) {
        int groupPosition = adapter == null ? -1 : adapter.filteredAppInfoList.indexOf(ai);
        if (actionId == 0 || actionId == 1 || (actionId >= 104 && actionId <= 106)) {
            if (groupPosition < 0) return;
        }

        if (actionId == 0) extract(groupPosition, antisplit, true);
        else if (actionId == 1) share(groupPosition, antisplit);
        else if (actionId < 100) {
            if (groupPosition < 0) return;
            adapter.selectedItems.clear();
            adapter.selectedItems.add(ai.packageName);
            performAction(actionId, adapter);
            adapter.clearSelection();
        } else {
            String packageName = ai.packageName;
            switch (actionId) {
                    case 100: // Launch
                        if (!ServiceLocator.get().apkExtractPackageInstallQuery().launchApp(packageName))
                            feedback(getString(R.string.cannot_launch_app));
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
                        styleAlertDialog(BaseDialog.builder(this)
                                .setSingleChoiceItems(splitties.toArray(displayArr), -1, (dialog, which) -> {
                                    if (ask) {
                                        File f = superSplit = splitting.get(which);
                                        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                                                .addCategory(Intent.CATEGORY_OPENABLE)
                                                .setType("application/vnd.android.package-archive")
                                                .putExtra(Intent.EXTRA_TITLE, f.getName()), 5010);
                                    }
                                }).create());
                        break;
                    case 104: // Antisplit merge and save
                        extract(groupPosition, true, true);
                        break;
                    case 105: // Antisplit merge and share
                        share(groupPosition, true);
                        break;
                    case 106: // Antisplit =true save split apk as apks
                        extract(groupPosition, false, true);
                        break;
                    case 108:
                        openInFileManager(ai.apkDir);
                        break;
                    case 109:
                        openInFileManager(ai.dataDir);
                        break;
                    case 110:
                        openInFileManager(ai.extDataDir);
                        break;
                    case 107: // Launch activity
                        try {
                            List<String> activities = ServiceLocator.get().apkExtractPackageInstallQuery()
                                    .getPackageActivities(ai.packageName);
                            if (activities.isEmpty()) feedback(getString(R.string.no_launch_activities));

                            else {
                                final List<String> labelsList = new ArrayList<>(activities);

                                MaterialAlertDialogBuilder builder = BaseDialog.builder(this);

                                View dialogView = getLayoutInflater().inflate(R.layout.dialog_label_search, null);
                                EditText searchEt = dialogView.findViewById(R.id.searchEt);

                                builder.setView(KeyboardUtil.boundedScroll(
                                        builder.getContext(), dialogView));

                                AlertDialog dialog = builder.create();

                                RecyclerView lv = dialogView.findViewById(R.id.listView);
                                lv.setLayoutManager(new LinearLayoutManager(this));
                                lv.addItemDecoration(new DividerItemDecoration(this, DividerItemDecoration.VERTICAL));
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
                                        View v = getLayoutInflater().inflate(android.R.layout.simple_list_item_1, parent, false);
                                        android.util.TypedValue tv = new android.util.TypedValue();
                                        if (getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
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
                                applyDialogChrome(dialog);
                            }
                        } catch (Exception e) { new ErrorUtil(APKExtractorActivity.this).showError(e); }
                        break;
                    case 200: // Clear app data (root)
                        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                                .setTitle(R.string.clear_app_data)
                                .setMessage(getString(R.string.clear_all_data_for, ai.name))
                                .setPositiveButton(R.string.clear_app_data, (d, w) -> executeRootAction("Clear data", () -> ServiceLocator.get().apkExtractPackageInstallQuery().clearAppData(packageName), packageName))
                                .setNegativeButton(android.R.string.cancel, null)));
                        break;
                    case 201: // Force stop (root)
                        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                                .setTitle(R.string.force_stop)
                                .setMessage(getString(R.string.force_stop_x, ai.name))
                                .setPositiveButton(R.string.force_stop, (d, w) -> executeRootAction("Force stop", () -> ServiceLocator.get().apkExtractPackageInstallQuery().forceStopApp(packageName), packageName))
                                .setNegativeButton(android.R.string.cancel, null)));
                        break;
                    case 202: // Enable app (root)
                        executeRootAction("Enable app", () -> ServiceLocator.get().apkExtractPackageInstallQuery().setAppEnabled(packageName, true), packageName);
                        break;
                    case 203: // Disable app (root)
                        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                                .setTitle(R.string.disable_app)
                                .setMessage(getString(R.string.disable_x, ai.name))
                                .setPositiveButton(R.string.disable, (d, w) -> executeRootAction("Disable app", () -> ServiceLocator.get().apkExtractPackageInstallQuery().setAppEnabled(packageName, false), packageName))
                                .setNegativeButton(android.R.string.cancel, null)));
                        break;
                    case 204: // uninstall (root)
                        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                                .setTitle(R.string.root_uninstall)
                                .setMessage(rss.getString(R.string.uninstall_root, ai.name))
                                .setPositiveButton(rss.getString(R.string.uninstall), (d, w) -> executeRootAction("Uninstall", () -> ServiceLocator.get().apkExtractPackageInstallQuery().uninstallRoot(packageName), packageName))
                                .setNegativeButton(android.R.string.cancel, null)));
                        break;
            }
        }
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void executeRootAction(String actionName, RootRunnable action, String packageName) {
        if (!ServiceLocator.get().apkExtractPackageInstallQuery().isRootActionAvailable()) {
            feedback(getString(R.string.root_not_available));
            return;
        }
        AppExecutors.io().execute(() -> {
            try {
                action.run();
                //runOnUiThread(() -> feedback(actionName + " done"));
            } catch (Exception e) {
                new ErrorUtil(this).showError(e);
                //runOnUiThread(() -> feedback(actionName + " failed: " + e.getMessage()));
            }
        });
    }

    public interface RootRunnable {
        void run() throws Exception;
    }

    interface ElevatedOp {
        void run(String packageName) throws Exception;
    }

    private boolean hasElevatedShell() {
        return ServiceLocator.get().apkExtractPackageInstallQuery().hasElevatedShell();
    }

    private void elevatedExec(String baseCmd, String packageName, boolean guardCritical) throws Exception {
        ServiceLocator.get().apkExtractPackageInstallQuery()
                .runElevatedPackageCommand(baseCmd, packageName, guardCritical);
    }

    private void elevatedUninstall(String packageName) throws Exception {
        ServiceLocator.get().apkExtractPackageInstallQuery().uninstallElevated(packageName);
    }

    private String batchNames(List<AppInfo> targets) {
        StringBuilder sb = new StringBuilder();
        int n = Math.min(targets.size(), 10);
        for (int i = 0; i < n; i++) {
            if (i > 0) sb.append('\n');
            sb.append("• ").append(targets.get(i).name).append(" (").append(targets.get(i).packageName).append(')');
        }
        if (targets.size() > n) sb.append('\n').append(getString(R.string.and_n_more, targets.size() - n));
        return sb.toString();
    }

    private List<AppInfo> batchTargets(AppRecyclerViewAdapter adapter, List<Integer> positions) {
        List<AppInfo> out = new ArrayList<>(positions.size());
        for (int pos : positions) {
            try {
                out.add(adapter.filteredAppInfoList.get(pos));
            } catch (Exception ignored) {}
        }
        return out;
    }

    private void confirmBatchUninstall(List<AppInfo> targets) {
        if (targets.isEmpty()) return;
        boolean elevated = hasElevatedShell();
        String msg = (elevated ? getString(R.string.uninstall_batch_elevated, targets.size())
                : getString(R.string.uninstall_batch_normal, targets.size())) + "\n\n" + batchNames(targets);
        styleAlertDialog(BaseDialog.builder(this)
                .setTitle(R.string.uninstall)
                .setMessage(msg)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.uninstall, (d, w) -> {
                    if (elevated) runElevatedBatch(getString(R.string.uninstall), targets, this::elevatedUninstall);
                    else {
                        for (AppInfo ai : targets) {
                            try {
                                ServiceLocator.get().apkExtractPackageInstallQuery()
                                        .requestUninstall(ai.packageName);
                            } catch (Exception ignored) {}
                        }
                    }
                })
                .create());
    }

    private void confirmElevatedBatch(int titleId, int msgId, List<AppInfo> targets, ElevatedOp op) {
        if (targets.isEmpty()) return;
        styleAlertDialog(BaseDialog.builder(this)
                .setTitle(titleId)
                .setMessage(getString(msgId, targets.size()) + "\n\n" + batchNames(targets))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(titleId, (d, w) -> runElevatedBatch(getString(titleId), targets, op))
                .create());
    }

    private void runElevatedBatch(String progressTitle, List<AppInfo> targets, ElevatedOp op) {
        int total = targets.size();
        ProgressManager bpm = new ProgressManager(this, false)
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
                for (AppInfo ai : targets) {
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
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (cancelled && completed == 0) {
                    feedback(getString(R.string.op_cancelled));
                } else if (failed.isEmpty()) {
                    feedback(getString(R.string.batch_done_x, completed));
                } else {
                    feedback(getString(R.string.batch_failed_x, failed.size(), TextUtils.join(", ", failed)));
                }
                refreshApps();
            });
        });
        bpm.bindFuture(future);
    }

    // Public so the instrumented batch-extract regression test in the
    // feature.apk package can drive the branch directly. The multi-select UI
    // path is the only in-app caller.
    public void performAction(int whichAction, AppRecyclerViewAdapter adapter) {
        File appFolder = getAppFolder(this);
        final List<Integer> itemsToProcess = adapter.selectedPositions();

        String path = appFolder.getPath();
        boolean singleItem = itemsToProcess.size() == 1;
        // No shared progress dialog here: each branch owns the UI it needs.
        // Case 0 shows one determinate batch dialog, case 1 (share) builds
        // its own, cases 2-7 create one scoped to the branch, and the
        // elevated-op cases (8+) replace it with their confirmation dialogs.
        // A dialog shown here and dismissed only by some branches is exactly
        // the orphaned-spinner bug this structure prevents.
        switch (whichAction) {
            case 0: {
                // One determinate dialog for the whole batch: the bar advances
                // 1/N per finished APK while a bounded pool extracts in
                // parallel. Concurrency is capped at min(4, availableProcessors)
                // workers (not one cached-pool thread per selected APK, which
                // made a large selection spawn unbounded concurrent merges /
                // copies); the pool is shut down by the tail thread below.
                // Cancel stops the queue and unwinds the running copies
                // (doExtract checkpoints + copyFile listener); finished APKs
                // are complete files and stay.
                final int total = itemsToProcess.size();
                if (total == 0) break;
                // Authenticate before the batch starts when antisplit
                // outputs will be autosigned, instead of prompting only
                // after every extraction has finished.
                boolean willSignBatch = antisplit && signApk
                        && ServiceLocator.get().uiStore().open(this.getPackageName() + "_preferences").getBoolean("autosign", true);
                if (willSignBatch) {
                    boolean anySplit = false;
                    try {
                        for (int i : itemsToProcess) {
                            if (adapter.filteredAppInfoList.get(i).isSplit) { anySplit = true; break; }
                        }
                    } catch (Exception ignored) {
                    }
                    willSignBatch = anySplit;
                }
                if (willSignBatch) {
                    requireSigningAuth(cfg -> runBatchExtract(adapter, itemsToProcess, path, antisplit, singleItem, cfg));
                } else {
                    runBatchExtract(adapter, itemsToProcess, path, antisplit, singleItem, null);
                }
                break;
            }
            case 1:
                share(antisplit, itemsToProcess);
                break;
            case 2: {
                int itemsToProcessSize = itemsToProcess.size();
                ProgressManager pm = new ProgressManager(this, false)
                        .setOperation(R.string.extract_apks)
                        .setCancellable(true)
                        .setHideable(true)
                        .show();
                pm.setProgress(0, Math.max(1, itemsToProcessSize));
                pm.setItems(0, itemsToProcessSize);
                Future<?> future = AppExecutors.io().submit(() -> {
                    String thing = "resources.arsc";
                    ApkExtractPort extract = ServiceLocator.get().apkExtractOperations();
                    String lastDestName = null;
                    boolean hadError = false;
                    try {
                        for (int i = 0; i < itemsToProcessSize; i++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            int integer = itemsToProcess.get(i);
                            AppInfo ai = adapter.filteredAppInfoList.get(integer);
                            String packageName = ai.packageName;
                            String nameToSaveFile = saveWithPkgName ? packageName : ai.name;
                            String destName = nameToSaveFile + " v" + ai.versionName + ' ' + thing;
                            try {
                                pm.setText(rss.getString(R.string.extracting, destName));
                                extract.extractArchiveEntry(new File(ai.filePath), thing,
                                        extract.unusedFile(appFolder, destName));
                                lastDestName = destName;
                            } catch (Exception e) {
                                hadError = true;
                                if (!pm.isCancelling() && !TransferCancelledException.isCancellation(e)) {
                                    new ErrorUtil(APKExtractorActivity.this).showError(e);
                                }
                            }
                            pm.setProgress(i + 1, Math.max(1, itemsToProcessSize));
                            pm.setItems(i + 1, itemsToProcessSize);
                        }
                    } finally {
                        pm.onFinished();
                        pm.dismiss();
                    }
                    final String finalDestName = lastDestName;
                    final boolean ok = !pm.isCancelling() && !hadError && finalDestName != null;
                    if (ok) {
                        AppExecutors.runOnUiIfAlive(this, showFinishedDialog(singleItem ? path + File.separator + finalDestName : path, null));
                    } else if (pm.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(this, () -> feedback(getString(R.string.op_cancelled)));
                    }
                });
                pm.bindFuture(future);
                }
                break;

            case 3: {
                int itemsToProcessSize = itemsToProcess.size();
                ProgressManager pm = new ProgressManager(this, false)
                        .setOperation(R.string.extract_apks)
                        .setControllable(true)
                        .setHideable(true)
                        .show();
                if (!singleItem) {
                    pm.setProgress(0, Math.max(1, itemsToProcessSize));
                    pm.setItems(0, itemsToProcessSize);
                }
                Future<?> futureDex = AppExecutors.io().submit(() -> {
                    ApkExtractPort extract = ServiceLocator.get().apkExtractOperations();
                    String lastDestName = null;
                    boolean hadError = false;
                    try {
                        for (int j = 0; j < itemsToProcessSize; j++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            AppInfo ai = adapter.filteredAppInfoList.get(itemsToProcess.get(j));
                            String destName = (saveWithPkgName ? ai.packageName : ai.name) + " v" + ai.versionName + " classes.zip";
                            File outFile = extract.unusedFile(appFolder, destName);
                            try {
                                extract.extractDexZip(new File(ai.filePath), outFile,
                                        dexProgress(pm, destName, singleItem));
                                if (pm.isCancelling()) {
                                    outFile.delete();
                                    break;
                                }
                                lastDestName = destName;
                            } catch (TransferCancelledException e) {
                                outFile.delete();
                                break;
                            } catch (Exception e) {
                                outFile.delete();
                                hadError = true;
                                if (!pm.isCancelling() && !TransferCancelledException.isCancellation(e)) {
                                    new ErrorUtil(APKExtractorActivity.this).showError(e);
                                }
                            }
                            if (!singleItem) {
                                pm.setProgress(j + 1, Math.max(1, itemsToProcessSize));
                                pm.setItems(j + 1, itemsToProcessSize);
                            }
                        }
                    } finally {
                        pm.onFinished();
                        pm.dismiss();
                    }
                    final String finalDestName = lastDestName;
                    final boolean ok = !pm.isCancelling() && !hadError && finalDestName != null;
                    if (ok) {
                        AppExecutors.runOnUiIfAlive(this, showFinishedDialog(singleItem ? path + File.separator + finalDestName : path, null));
                    } else if (pm.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(this, () -> feedback(getString(R.string.op_cancelled)));
                    }
                });
                pm.bindFuture(futureDex);
                }
                break;

            case 4: {
                int itemsToProcessSize = itemsToProcess.size();
                ProgressManager pm = new ProgressManager(this, false)
                        .setOperation(R.string.extract_apks)
                        .setCancellable(true)
                        .setHideable(true)
                        .show();
                pm.setProgress(0, Math.max(1, itemsToProcessSize));
                pm.setItems(0, itemsToProcessSize);
                Future<?> futureManifest = AppExecutors.io().submit(() -> {
                    String am = "AndroidManifest.xml";
                    ApkExtractPort extract = ServiceLocator.get().apkExtractOperations();
                    String lastDestName = null;
                    boolean hadError = false;
                    try {
                        for (int i = 0; i < itemsToProcessSize; i++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            int integer = itemsToProcess.get(i);
                            AppInfo ai = adapter.filteredAppInfoList.get(integer);
                            String packageName = ai.packageName;
                            String destName = singleItem ? am : (saveWithPkgName ? packageName : ai.name) + " v" + ai.versionName + ' ' + am;
                            try {
                                pm.setText(rss.getString(R.string.extracting, destName));
                                extract.extractArchiveEntry(new File(ai.filePath), am,
                                        extract.unusedFile(appFolder, destName));
                                lastDestName = destName;
                            } catch (Exception e) {
                                hadError = true;
                                if (!pm.isCancelling() && !TransferCancelledException.isCancellation(e)) {
                                    new ErrorUtil(APKExtractorActivity.this).showError(e);
                                }
                            }
                            pm.setProgress(i + 1, Math.max(1, itemsToProcessSize));
                            pm.setItems(i + 1, itemsToProcessSize);
                        }
                    } finally {
                        pm.onFinished();
                        pm.dismiss();
                    }
                    final String finalDestName = lastDestName;
                    final boolean ok = !pm.isCancelling() && !hadError && finalDestName != null;
                    if (ok) {
                        AppExecutors.runOnUiIfAlive(this, showFinishedDialog(singleItem ? path + File.separator + finalDestName : path, null));
                    } else if (pm.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(this, () -> feedback(getString(R.string.op_cancelled)));
                    }
                });
                pm.bindFuture(futureManifest);
                }
                break;

            case 5: {
                int itemsToProcessSize = itemsToProcess.size();
                ProgressManager pm = new ProgressManager(this, false)
                        .setOperation(R.string.extract_apks)
                        .setControllable(true)
                        .setHideable(true)
                        .show();
                if (!singleItem) {
                    pm.setProgress(0, Math.max(1, itemsToProcessSize));
                    pm.setItems(0, itemsToProcessSize);
                }
                Future<?> futureBase = AppExecutors.io().submit(() -> {
                    ApkExtractPort extract = ServiceLocator.get().apkExtractOperations();
                    try {
                        for (int i = 0; i < itemsToProcessSize; i++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            int integer = itemsToProcess.get(i);
                            AppInfo ai = adapter.filteredAppInfoList.get(integer);
                            try {
                                final String pkgName = ai.packageName;
                                String name = (saveWithPkgName ? pkgName : ai.name) + " v" + ai.versionName + "_base.apk";
                                pm.setText(rss.getString(R.string.extracting, name));
                                extract.extractApk(new File(ai.filePath), pkgName, false, false,
                                        extract.unusedFile(appFolder, name), operationProgress(pm, false, singleItem));
                            } catch (TransferCancelledException ignored) {
                                break;
                            } catch (Exception e) {
                                if (TransferCancelledException.isCancellation(e)) break;
                                errorOccurred = true;
                                new ErrorUtil(APKExtractorActivity.this).showError(e);
                            }
                            if (!singleItem) {
                                pm.setProgress(i + 1, Math.max(1, itemsToProcessSize));
                                pm.setItems(i + 1, itemsToProcessSize);
                            }
                        }
                    } finally {
                        pm.onFinished();
                        pm.dismiss();
                    }
                    if (!pm.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(this, showFinishedDialog(path, null));
                    } else {
                        AppExecutors.runOnUiIfAlive(this, () -> feedback(getString(R.string.op_cancelled)));
                    }
                });
                pm.bindFuture(futureBase);
                }
                break;

            case 6: {
                int itemsToProcessSize = itemsToProcess.size();
                ProgressManager pm = new ProgressManager(this, false)
                        .setOperation(R.string.extract_apks)
                        .setControllable(true)
                        .setHideable(true)
                        .show();
                pm.setProgress(0, Math.max(1, itemsToProcessSize));
                pm.setItems(0, itemsToProcessSize);
                Future<?> futureLibs = AppExecutors.io().submit(() -> {
                    ApkExtractPort extract = ServiceLocator.get().apkExtractOperations();
                    try {
                        for (int i = 0; i < itemsToProcessSize; i++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            int integer = itemsToProcess.get(i);
                            AppInfo ai = adapter.filteredAppInfoList.get(integer);
                            try {
                                File outputDir = extract.unusedFile(appFolder,
                                        (saveWithPkgName ? ai.packageName : ai.name) + " libs");
                                extract.extractNativeLibs(new File(ai.filePath), outputDir,
                                        operationProgress(pm, true));
                            } catch (TransferCancelledException ignored) {
                                break;
                            } catch (Exception e) {
                                if (TransferCancelledException.isCancellation(e)) break;
                                errorOccurred = true;
                                new ErrorUtil(APKExtractorActivity.this).showError(e);
                            }
                            pm.setProgress(i + 1, Math.max(1, itemsToProcessSize));
                            pm.setItems(i + 1, itemsToProcessSize);
                        }
                    } finally {
                        pm.onFinished();
                        pm.dismiss();
                    }
                    if (!pm.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(this, showFinishedDialog(path, null));
                    } else {
                        AppExecutors.runOnUiIfAlive(this, () -> feedback(getString(R.string.op_cancelled)));
                    }
                });
                pm.bindFuture(futureLibs);
                }
                break;

            case 7: {
                int itemsToProcessSize = itemsToProcess.size();
                ProgressManager pm = new ProgressManager(this, false)
                        .setOperation(R.string.extract_apks)
                        .setCancellable(true)
                        .setHideable(true)
                        .show();
                pm.setProgress(0, Math.max(1, itemsToProcessSize));
                pm.setItems(0, itemsToProcessSize);
                Future<?> futureIcons = AppExecutors.io().submit(() -> {
                    ApkExtractPort extract = ServiceLocator.get().apkExtractOperations();
                    try {
                        for (int i = 0; i < itemsToProcessSize; i++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            int integer = itemsToProcess.get(i);
                            AppInfo ai = adapter.filteredAppInfoList.get(integer);
                            String name = (saveWithPkgName ? ai.packageName : ai.name) + " v" + ai.versionName + "_icon.png";
                            pm.setText(rss.getString(R.string.extracting, name));
                            try {
                                File outFile = extract.unusedFile(appFolder, name);
                                if (!extract.writeAppIconPng(ai.packageName, outFile)) {
                                    throw new IOException("Could not write icon for " + ai.packageName);
                                }
                            } catch (Exception e) {
                                errorOccurred = true;
                                new ErrorUtil(APKExtractorActivity.this).showError(e);
                            }
                            pm.setProgress(i + 1, Math.max(1, itemsToProcessSize));
                            pm.setItems(i + 1, itemsToProcessSize);
                        }
                    } finally {
                        pm.onFinished();
                        pm.dismiss();
                    }
                    if (!pm.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(this, showFinishedDialog(path, null));
                    } else {
                        AppExecutors.runOnUiIfAlive(this, () -> feedback(getString(R.string.op_cancelled)));
                    }
                });
                pm.bindFuture(futureIcons);
                }
                break;
            case 8:
                confirmBatchUninstall(batchTargets(adapter, itemsToProcess));
                break;
            case 9:
                confirmElevatedBatch(R.string.clear_app_data, R.string.batch_clear_data,
                        batchTargets(adapter, itemsToProcess),
                        pkg -> elevatedExec("pm clear", pkg, true));
                break;
            case 10:
                confirmElevatedBatch(R.string.force_stop, R.string.batch_force_stop,
                        batchTargets(adapter, itemsToProcess),
                        pkg -> elevatedExec("am force-stop", pkg, true));
                break;
            case 11:
                confirmElevatedBatch(R.string.enable_app, R.string.batch_enable,
                        batchTargets(adapter, itemsToProcess),
                        pkg -> elevatedExec("pm enable", pkg, false));
                break;
            case 12:
                confirmElevatedBatch(R.string.disable_app, R.string.batch_disable,
                        batchTargets(adapter, itemsToProcess),
                        pkg -> elevatedExec("pm disable-user --user 0", pkg, true));
                break;
        }
    }

    public Bitmap drawableToBitmap(Drawable drawable) {
        if (drawable instanceof BitmapDrawable)
            return ((BitmapDrawable) drawable).getBitmap();
        Bitmap bitmap = Bitmap.createBitmap(drawable.getIntrinsicWidth(), drawable.getIntrinsicHeight(),
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawable.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
        drawable.draw(canvas);
        return bitmap;
    }

    public final ExtractorIconCache iconCache = new ExtractorIconCache();

    private void loadAdditionalDetails(List<AppInfo> apps, AppRecyclerViewAdapter adapter) {
        // Also scan Extracted APKs folder to populate corner status badges
        ApkExtractPort extract = ServiceLocator.get().apkExtractOperations();
        try {
            Map<String, List<ExtractedApkEntry>> portIndex = extract.scanExtractedIndex();
            final Map<String, List<ExtractedApksIndex.Entry>> extractedIndex = new HashMap<>();
            if (portIndex != null) {
                for (Map.Entry<String, List<ExtractedApkEntry>> e : portIndex.entrySet()) {
                    List<ExtractedApksIndex.Entry> rows = new ArrayList<>();
                    if (e.getValue() != null) {
                        for (ExtractedApkEntry entry : e.getValue()) {
                            if (entry != null) {
                                rows.add(new ExtractedApksIndex.Entry(entry.file, entry.version));
                            }
                        }
                    }
                    extractedIndex.put(e.getKey(), rows);
                }
            }
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (appAdapter[0] != null) appAdapter[0].setExtractedIndex(extractedIndex);
                if (appAdapter[1] != null) appAdapter[1].setExtractedIndex(extractedIndex);
            });
        } catch (Exception ignored) {}

        for (int i = 0; i < apps.size(); i++) {
            AppInfo app = apps.get(i);
            try {
                if (app.icon == null && app.packageName != null) {
                    Bitmap bm = extract.getCachedOrLoadIcon(app.packageName, app.getVersionCode());
                    if (bm != null) {
                        app.icon = new BitmapDrawable(getResources(), bm);
                    }
                }
            } catch (Exception ignored) {}
        }
    }

    public void extract(int pos, boolean antisplit, boolean showFinishedDialog) {
        AppInfo ai = getCurrentAdapter().filteredAppInfoList.get(pos);
        if (LegacyUtils.aboveSdk20 && ai.isSplit && antisplit && ai.filePath != null) {
            File baseApk = new File(ai.filePath);
            File apkDirectory = baseApk.getParentFile();
            ProtectionInfo prot = ServiceLocator.get().apkExtractInstallAnalysis().checkProtection(apkDirectory);
            if (prot.isProtected) {
                applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                        .setTitle(R.string.protected_app_warning_title)
                        .setMessage(getString(R.string.antisplit_protected_warning_msg, prot.summary))
                        .setIcon(R.drawable.ic_circle_exclamation_24)
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.proceed_anyway, (dialog, which) ->
                                performExtract(ai, true, showFinishedDialog))));
                return;
            }
        }
        performExtract(ai, antisplit, showFinishedDialog);
    }

    /**
     * Output filename for an extraction, shared by the batch and single
     * paths. Both components are sanitized so app labels containing path
     * separators cannot escape the output directory.
     */
    private String buildExtractFileName(AppInfo ai, boolean antisplit) {
        return ServiceLocator.get().apkExtractOperations().buildExtractFileName(
                ai.name, ai.packageName, ai.versionName, ai.isSplit, antisplit, saveWithPkgName);
    }

    private OperationProgress operationProgress(ProgressManager pm, boolean forwardMessages) {
        return operationProgress(pm, forwardMessages, false, false);
    }

    private OperationProgress operationProgress(ProgressManager pm, boolean forwardMessages, boolean reportBytes) {
        return operationProgress(pm, forwardMessages, reportBytes, false);
    }

    private OperationProgress operationProgress(ProgressManager pm, boolean forwardMessages,
                                                boolean reportBytes, boolean formatExtracting) {
        return new OperationProgress() {
            @Override public void onMessage(String message) {
                if (forwardMessages && pm != null && message != null) {
                    pm.setText(formatExtracting ? rss.getString(R.string.extracting, message) : message);
                }
            }

            @Override public void update(long done, long total) {
                if (reportBytes && pm != null && total > 0L) pm.setBytes(done, total);
            }

            @Override public boolean isCancelled() {
                return pm != null && (pm.isCancelling() || Thread.currentThread().isInterrupted());
            }

            @Override public void checkpoint() {
                if (pm != null) {
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                        throw new TransferCancelledException();
                    }
                    pm.control().checkpoint();
                } else if (Thread.currentThread().isInterrupted()) {
                    throw new TransferCancelledException();
                }
            }
        };
    }

    private OperationProgress dexProgress(ProgressManager pm, String destName, boolean reportBytes) {
        return new OperationProgress() {
            @Override public void onMessage(String message) {
                if (pm != null && message != null) {
                    pm.setText(rss.getString(R.string.extracting_to, message, destName));
                }
            }

            @Override public void update(long done, long total) {
                if (reportBytes && pm != null && total > 0L) pm.setBytes(done, total);
            }

            @Override public boolean isCancelled() {
                return pm != null && (pm.isCancelling() || Thread.currentThread().isInterrupted());
            }

            @Override public void checkpoint() {
                if (pm != null) {
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                        throw new TransferCancelledException();
                    }
                    pm.control().checkpoint();
                } else if (Thread.currentThread().isInterrupted()) {
                    throw new TransferCancelledException();
                }
            }
        };
    }

    private void runBatchExtract(AppRecyclerViewAdapter adapter, List<Integer> itemsToProcess,
                                   String path, boolean antisplit, boolean singleItem, ApkSigningConfig preAuth) {
        final int total = itemsToProcess.size();
        if (total == 0) return;
        // Reset the stale-flag hazard: showFinishedDialog consumes
        // errorOccurred, so a flag left by an earlier failed action
        // must not suppress this batch's success dialog.
        errorOccurred = false;
        final AppRecyclerViewAdapter a = adapter;
        final ApkExtractPort extractPort = ServiceLocator.get().apkExtractOperations();
        ProgressManager batch = new ProgressManager(this, false);
        batch.setOperation(R.string.extract_apks);
        if (!singleItem) {
            batch.setTotal(total);
            batch.setProgress(0, total);
        }
        batch.setControllable(true);
        batch.setHideable(true);
        batch.setConfirmCancel(false);
        batch.show();
        final int workers = Math.min(4, Math.max(1, Runtime.getRuntime().availableProcessors()));
        final java.util.concurrent.atomic.AtomicInteger workerSeq = new java.util.concurrent.atomic.AtomicInteger();
        // shortcut: private pool, not AppExecutors.io(): batch.onCancel calls
        // shutdownNow to interrupt in-flight extractions, which must never hit a shared pool.
        final ExecutorService batchPool = Executors.newFixedThreadPool(workers, r -> {
            Thread t = new Thread(r, "apk-extract-batch-" + workerSeq.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
        batch.onCancel(batchPool::shutdownNow);
        // finished drives the bar (every settled item); succeeded /
        // failures / cancelled drive the honest final report, so a
        // cancelled run never reads as plain success.
        java.util.concurrent.atomic.AtomicInteger finished = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger succeeded = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger failures = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger cancelled = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicReference<Exception> firstError = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(total);
        final boolean batchAutosign = signApk && ServiceLocator.get().uiStore().open(this.getPackageName() + "_preferences").getBoolean("autosign", true);
        final List<File> toAutoSign = Collections.synchronizedList(new ArrayList<>());
        final java.util.concurrent.atomic.AtomicReference<File> singleOutput = new java.util.concurrent.atomic.AtomicReference<>();
        final Set<String> reservedOutputs = Collections.synchronizedSet(new HashSet<>());
        final boolean formatExtractingLabel = singleItem && !antisplit;
        final OperationProgress batchProgress = operationProgress(batch, singleItem, singleItem, formatExtractingLabel);
        for (int i = 0; i < total; i++) {
            final AppInfo ai = a.filteredAppInfoList.get(itemsToProcess.get(i));
            batch.setText(ai.name);
            batchPool.execute(() -> {
                // Reserve an unused target path before work starts so cancel
                // or failure cleanup only ever removes this worker's own file.
                File target = null;
                try {
                    target = extractPort.reserveUnusedFile(reservedOutputs, getAppFolder(this),
                            buildExtractFileName(ai, antisplit));
                    batch.control().checkpoint();
                    File extracted = extractPort.extractApk(new File(ai.filePath), ai.packageName,
                            ai.isSplit, antisplit, target, batchProgress);
                    succeeded.incrementAndGet();
                    if (singleItem) singleOutput.compareAndSet(null, extracted);
                    if (batchAutosign && LegacyUtils.aboveSdk20 && ai.isSplit && antisplit) {
                        toAutoSign.add(extracted);
                    }
                } catch (TransferCancelledException e) {
                    cancelled.incrementAndGet();
                    if (target != null) target.delete();
                } catch (Exception e) {
                    if (TransferCancelledException.isCancellation(e)) {
                        cancelled.incrementAndGet();
                    } else {
                        failures.incrementAndGet();
                        firstError.compareAndSet(null, e);
                    }
                    if (target != null) target.delete();
                } finally {
                    if (!singleItem) batch.setProgress(finished.incrementAndGet(), total);
                    else finished.incrementAndGet();
                    latch.countDown();
                }
            });
        }
        final String batchPath = path;
        final boolean batchSingle = singleItem;
        AppExecutors.io().execute(() -> {
            try {
                latch.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                batchPool.shutdownNow();
                return;
            }
            batchPool.shutdown();
            AppExecutors.runOnUiIfAlive(APKExtractorActivity.this, () -> {
                batch.onFinished();
                batch.dismiss();
                final int failed = failures.get();
                final int cancelledCount = cancelled.get();
                // Honest final report, unchanged from main except the
                // single-item dialog now locates the exact output
                // file instead of just the folder.
                Runnable report = () -> {
                    if (failed == 0 && cancelledCount == 0) {
                        if (batchSingle) {
                            File single = singleOutput.get();
                            showFinishedDialog(single != null ? single.getPath() : batchPath, null).run();
                        } else feedback(getString(R.string.batch_done_x, total));
                    } else {
                        if (failed > 0) new ErrorUtil(this).showError(firstError.get());
                        // Report cancellations honestly alongside any
                        // failure dialog: an all-cancelled batch must not
                        // claim "Done: <total>".
                        if (cancelledCount > 0) feedback(
                                getString(R.string.batch_done_failed_cancelled,
                                        succeeded.get(), failed, cancelledCount));
                    }
                };
                // Batch autosign phase: sign every successfully
                // extracted antisplit output before reporting, under
                // one authenticated key config. Per-file sign failures
                // do not abort the loop; a cancelled sibling never
                // blocks signing of outputs that did complete.
                List<File> toSign;
                synchronized (toAutoSign) {
                    toSign = new ArrayList<>(toAutoSign);
                }
                if (toSign.isEmpty()) {
                    report.run();
                    return;
                }
                final List<File> signTargets = toSign;
                if (preAuth != null) {
                    signBatchOutputs(signTargets, preAuth, report);
                } else {
                    requireSigningAuth(
                            cfg -> signBatchOutputs(signTargets, cfg, report),
                            () -> {
                                feedback(getString(R.string.log_inject_unsigned));
                                report.run();
                            });
                }
            });
        });
    }

    private void signBatchOutputs(List<File> signTargets, ApkSigningConfig config, Runnable report) {
        ProgressManager signPm = new ProgressManager(this, false)
                .setOperation(R.string.signing_card)
                .setCancellable(true)
                .setHideable(true);
        signPm.setProgress(0, 100);
        signPm.show();
        int totalSignTargets = Math.max(1, signTargets.size());
        Future<?> signFuture = AppExecutors.io().submit(() -> {
            Exception firstSignError = null;
            int signDone = 0;
            try {
                for (File toSignFile : signTargets) {
                    if (signPm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                    signPm.setText(getString(R.string.signing, toSignFile.getName()));
                    int startPct = (signDone * 100) / totalSignTargets;
                    int endPct = ((signDone + 1) * 100) / totalSignTargets;
                    try {
                        ServiceLocator.get().apkExtractInstallAnalysis().signApkFiles(
                                Collections.singletonList(toSignFile), config,
                                controlProgress(signPm));
                    } catch (Exception e) {
                        if (TransferCancelledException.isCancellation(e) || signPm.isCancelling()) break;
                        if (firstSignError == null) firstSignError = e;
                    }
                    signDone++;
                    signPm.setProgress(endPct, 100);
                }
            } finally {
                signPm.onFinished();
                signPm.dismiss();
            }
            final Exception signError = firstSignError;
            final boolean signCancelled = signPm.isCancelling();
            AppExecutors.runOnUiIfAlive(APKExtractorActivity.this, () -> {
                report.run();
                if (signError != null) new ErrorUtil(this).showError(signError);
                else if (signCancelled) feedback(getString(R.string.op_cancelled));
            });
        });
        signPm.bindFuture(signFuture);
    }

    private void performExtract(AppInfo ai, boolean antisplit, boolean showFinishedDialog) {
        // Resolve the signing key before extraction starts when this run
        // will autosign, instead of prompting after the extract completes.
        boolean willAutosign = LegacyUtils.aboveSdk20 && ai.isSplit && antisplit && signApk
                && ServiceLocator.get().uiStore().open(this.getPackageName() + "_preferences").getBoolean("autosign", true);
        if (willAutosign) {
            requireSigningAuth(cfg -> startPerformExtract(ai, antisplit, showFinishedDialog, cfg));
        } else {
            startPerformExtract(ai, antisplit, showFinishedDialog, null);
        }
    }

    private void startPerformExtract(AppInfo ai, boolean antisplit, boolean showFinishedDialog, ApkSigningConfig preAuth) {
        String fileNameString = buildExtractFileName(ai, antisplit);
        File output = new File(getAppFolder(this), fileNameString);

        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.extract_apks)
                .setText(rss.getString(R.string.extracting, fileNameString))
                .setControllable(true)
                .setHideable(true)
                .show();

        Future<?> future = AppExecutors.io().submit(() -> {
            File finalOutput = null;
            try {
                ApkExtractPort extract = ServiceLocator.get().apkExtractOperations();
                File target = extract.unusedFile(output.getParentFile(), output.getName());
                finalOutput = extract.extractApk(new File(ai.filePath), ai.packageName, ai.isSplit,
                        antisplit, target, operationProgress(pm, true, true, !(ai.isSplit && antisplit)));
            } catch (TransferCancelledException ignored) {
                AppExecutors.runOnUiIfAlive(this, () -> feedback(getString(R.string.op_cancelled)));
                return;
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e)) {
                    AppExecutors.runOnUiIfAlive(this, () -> feedback(getString(R.string.op_cancelled)));
                } else {
                    new ErrorUtil(APKExtractorActivity.this).showError(e);
                }
                return;
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            boolean wasSplit = LegacyUtils.aboveSdk20 && ai.isSplit;
            if (wasSplit && antisplit && signApk && ServiceLocator.get().uiStore().open(this.getPackageName() + "_preferences").getBoolean("autosign", true)) {
                File toSign = finalOutput;
                Runnable signThenFinish = () -> {
                    if (showFinishedDialog) AppExecutors.runOnUiIfAlive(this, showFinishedDialog(toSign.getPath(), null));
                };
                if (preAuth != null) {
                    AppExecutors.runOnUiIfAlive(this, () -> signFilesThen(Collections.singletonList(toSign), preAuth, signThenFinish));
                } else {
                    AppExecutors.runOnUiIfAlive(this, () -> requireSigningAuth(
                            cfg -> signFilesThen(Collections.singletonList(toSign), cfg, signThenFinish)));
                }
            } else if (showFinishedDialog) {
                AppExecutors.runOnUiIfAlive(this, showFinishedDialog(finalOutput.getPath(), null));
            }
        });
        pm.bindFuture(future);
    }

    /** Signs each file in order under one progress dialog, then runs {@code onDone} on the UI thread. */
    private void signFilesThen(List<File> files, ApkSigningConfig config, Runnable onDone) {
        ProgressManager signPm = new ProgressManager(this, false)
                .setOperation(R.string.signing_card)
                .setCancellable(true)
                .setHideable(true)
                .setProgress(0, 100)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                ServiceLocator.get().apkExtractInstallAnalysis().signApkFiles(files, config,
                        signingProgress(signPm));
                if (!signPm.isCancelling() && !Thread.currentThread().isInterrupted()) {
                    if (onDone != null) AppExecutors.runOnUiIfAlive(this, onDone);
                } else {
                    AppExecutors.runOnUiIfAlive(this, () -> feedback(getString(R.string.op_cancelled)));
                }
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || signPm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(this, () -> feedback(getString(R.string.op_cancelled)));
                    return;
                }
                new ErrorUtil(this).showError(e);
            } finally {
                signPm.onFinished();
                signPm.dismiss();
            }
        });
        signPm.bindFuture(future);
    }

    private OperationProgress controlProgress(ProgressManager signPm) {
        return new OperationProgress() {
            @Override public boolean isCancelled() {
                return signPm.isCancelling() || Thread.currentThread().isInterrupted();
            }

            @Override public void checkpoint() {
                if (signPm.isCancelling() || Thread.currentThread().isInterrupted()) {
                    throw new TransferCancelledException();
                }
                signPm.control().checkpoint();
            }
        };
    }

    private OperationProgress signingProgress(ProgressManager signPm) {
        return new OperationProgress() {
            @Override public void onMessage(String message) {
                if (message != null) signPm.setText(getString(R.string.signing, message));
            }

            @Override public void update(long done, long total) {
                signPm.setProgress((int) done, (int) Math.max(1L, total));
            }

            @Override public boolean isCancelled() {
                return signPm.isCancelling() || Thread.currentThread().isInterrupted();
            }

            @Override public void checkpoint() {
                if (signPm.isCancelling() || Thread.currentThread().isInterrupted()) {
                    throw new TransferCancelledException();
                }
                signPm.control().checkpoint();
            }
        };
    }

    private interface SigningConfigCallback {
        void onAuthenticated(ApkSigningConfig config);
    }

    private void requireSigningAuth(SigningConfigCallback callback) {
        requireSigningAuth(callback, () -> {});
    }

    private void requireSigningAuth(SigningConfigCallback callback, Runnable onAbandoned) {
        ApkInstallAnalysisPort analysis = ServiceLocator.get().apkExtractInstallAnalysis();
        UiStorePort.Store prefs =
                ServiceLocator.get().uiStore().open(this.getPackageName() + "_preferences");
        ApkSigningConfig base = analysis.loadSavedSigningConfig();
        String keyPath = base.keyPath;
        if (keyPath == null || keyPath.isEmpty()) {
            onAbandoned.run();
            return;
        }
        File keyFile = new File(keyPath);
        boolean isDebugKey = keyPath.toLowerCase(Locale.ROOT).endsWith("debug.keystore");
        if (!isDebugKey && !keyFile.isFile()) {
            feedback(getString(R.string.signing_key_file_missing, keyFile.getAbsolutePath()));
            onAbandoned.run();
            return;
        }
        if (!analysis.requiresPassword(keyPath)) {
            String password = isDebugKey ? "android" : base.password;
            callback.onAuthenticated(copySigningConfig(base, password));
            return;
        }
        if (prefs.getBoolean("useBiometrics", false) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            String storedPass = storedPassword(prefs);
            String verified = storedPass == null ? null
                    : analysis.resolveVerifiedPassword(keyPath, storedPass);
            if (verified != null) {
                authenticateWithBiometrics(base, verified, callback, onAbandoned);
                return;
            }
            requestSigningPassword(base, callback, onAbandoned);
            return;
        }
        String storedPass = prefs.getBoolean("save_password", false) ? storedPassword(prefs) : "";
        String verified = storedPass == null ? null
                : analysis.resolveVerifiedPassword(keyPath, storedPass);
        if (verified != null) {
            callback.onAuthenticated(copySigningConfig(base, verified));
            return;
        }
        requestSigningPassword(base, callback, onAbandoned);
    }

    private static ApkSigningConfig copySigningConfig(ApkSigningConfig base, String password) {
        return new ApkSigningConfig(base.keyPath, password, base.v1, base.v2, base.v3, base.v4,
                base.zipalign, base.signedBy, base.keyAlias);
    }

    private static String storedPassword(UiStorePort.Store prefs) {
        String stored = PasswordEncryptor.tryDecryptString(prefs.getString("keyPass", ""));
        if (stored == null) prefs.edit().remove("keyPass").apply();
        return stored;
    }

    private void authenticateWithBiometrics(ApkSigningConfig base, String verifiedPass,
                                            SigningConfigCallback callback, Runnable onAbandoned) {
        BiometricPrompt biometricPrompt = new BiometricPrompt(this, ContextCompat.getMainExecutor(this),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                        super.onAuthenticationError(errorCode, errString);
                        feedback(getString(R.string.sig_auth_error, errString));
                        onAbandoned.run();
                    }

                    @Override
                    public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                        super.onAuthenticationSucceeded(result);
                        callback.onAuthenticated(copySigningConfig(base, verifiedPass));
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        super.onAuthenticationFailed();
                        feedback(getString(R.string.sig_auth_failed));
                    }
                });
        BiometricPrompt.PromptInfo.Builder auth = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.auth_sign))
                .setSubtitle(getString(R.string.auth_sign_msg));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            auth.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG
                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
        } else {
            auth.setDeviceCredentialAllowed(true);
        }
        biometricPrompt.authenticate(auth.build());
    }

    private void requestSigningPassword(ApkSigningConfig base, SigningConfigCallback callback,
                                        Runnable onAbandoned) {
        ApkInstallAnalysisPort analysis = ServiceLocator.get().apkExtractInstallAnalysis();
        UiStorePort.Store prefs =
                ServiceLocator.get().uiStore().open(this.getPackageName() + "_preferences");
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        EditText pwInput = new EditText(dialogContext);
        pwInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pwInput.setHint(getString(R.string.enter_password));
        MaterialSwitch cbRemember = new MaterialSwitch(dialogContext);
        cbRemember.setText(getString(R.string.remember_password));
        cbRemember.setChecked(prefs.getBoolean("save_password", false));
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 24, 48, 24);
        layout.addView(UiFields.wrap(dialogContext, pwInput, null, 0));
        layout.addView(cbRemember);
        boolean[] handled = {false};
        Runnable abandonOnce = () -> {
            if (!handled[0]) {
                handled[0] = true;
                onAbandoned.run();
            }
        };
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(getString(R.string.enter_password))
                .setView(layout)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, (d, w) -> abandonOnce.run())
                .setOnCancelListener(d -> abandonOnce.run()));
        applyDialogChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String password = pwInput.getText() != null ? pwInput.getText().toString() : "";
            if (TextUtils.isEmpty(password)) {
                pwInput.setError(getString(R.string.no_password_entered));
                feedback(getString(R.string.no_password_entered));
                return;
            }
            File keyFile = new File(base.keyPath);
            if (!keyFile.isFile()) {
                feedback(getString(R.string.signing_key_file_missing, keyFile.getAbsolutePath()));
                abandonOnce.run();
                dialog.dismiss();
                return;
            }
            String verified = analysis.resolveVerifiedPassword(base.keyPath, password);
            if (verified == null) {
                pwInput.setError(getString(R.string.invalid_password));
                feedback(getString(R.string.invalid_password));
                pwInput.requestFocus();
                return;
            }
            handled[0] = true;
            boolean remember = cbRemember.isChecked();
            prefs.edit().putBoolean("save_password", remember).apply();
            if (remember) {
                prefs.edit().putString("keyPass", PasswordEncryptor.encryptString(verified)).apply();
            } else {
                prefs.edit().remove("keyPass").apply();
            }
            dialog.dismiss();
            callback.onAuthenticated(copySigningConfig(base, verified));
        });
    }

    private void share(boolean antisplit, List<Integer> itemsToProcess) {
        // Authenticate before merging when the result will be autosigned.
        boolean willSign = antisplit && signApk
                && ServiceLocator.get().uiStore().open(this.getPackageName() + "_preferences").getBoolean("autosign", true);
        if (willSign) {
            boolean anySplit = false;
            try {
                for (int i : itemsToProcess) {
                    if (getCurrentAdapter().filteredAppInfoList.get(i).isSplit) { anySplit = true; break; }
                }
            } catch (Exception ignored) {
            }
            willSign = anySplit;
        }
        if (willSign) {
            requireSigningAuth(cfg -> startShare(antisplit, itemsToProcess, cfg));
        } else {
            startShare(antisplit, itemsToProcess, null);
        }
    }

    private void startShare(boolean antisplit, List<Integer> itemsToProcess, ApkSigningConfig preAuth) {
        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.share_apk)
                .setText(getString(R.string.loading))
                .setControllable(true)
                .setHideable(true)
                .show();
        int totalItems = itemsToProcess.size();
        pm.setProgress(0, Math.max(1, totalItems));
        pm.setItems(0, totalItems);
        ArrayList<Uri> fileUris = new ArrayList<>();
        ArrayList<File> mergedFiles = new ArrayList<>();

        Future<?> shareFuture = AppExecutors.io().submit(() -> {
            String authority = "io.github.abdurazaaqmohammed.MPManager.provider";
            ApkExtractPort extract = ServiceLocator.get().apkExtractOperations();
            OperationProgress shareProgress = operationProgress(pm, false);
            try {
                for (int idx = 0; idx < totalItems; idx++) {
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                    int i = itemsToProcess.get(idx);
                    try {
                        AppInfo ai = getCurrentAdapter().filteredAppInfoList.get(i);
                        pm.setText(ai.name);
                        boolean split = ai.isSplit;
                        List<File> shareFiles = extract.collectShareFiles(
                                new File(ai.filePath), split, antisplit, shareProgress);
                        for (File f : shareFiles) {
                            if (f == null) continue;
                            if (split && antisplit) {
                                if (pm.isCancelling()) {
                                    f.delete();
                                    break;
                                }
                                fileUris.add(FileProvider.getUriForFile(this, authority, f));
                                mergedFiles.add(f);
                            } else {
                                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                                fileUris.add(FileProvider.getUriForFile(this, authority, f));
                            }
                        }
                        if (pm.isCancelling()) break;
                    } catch (TransferCancelledException ignored) {
                        break;
                    } catch (Exception e) {
                        if (TransferCancelledException.isCancellation(e)) break;
                        new ErrorUtil(APKExtractorActivity.this).showError(e);
                    }
                    pm.setProgress(idx + 1, Math.max(1, totalItems));
                    pm.setItems(idx + 1, totalItems);
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }

            if (pm.isCancelling() || fileUris.isEmpty()) {
                if (pm.isCancelling()) AppExecutors.runOnUiIfAlive(this, () -> feedback(getString(R.string.op_cancelled)));
                return;
            }
            if (!mergedFiles.isEmpty() && signApk && ServiceLocator.get().uiStore().open(this.getPackageName() + "_preferences").getBoolean("autosign", true)) {
                final List<File> toSign = new ArrayList<>(mergedFiles);
                if (preAuth != null) {
                    AppExecutors.runOnUiIfAlive(this, () -> signFilesThen(toSign, preAuth,
                            () -> fireMultipleShareIntent(fileUris)));
                } else {
                    AppExecutors.runOnUiIfAlive(this, () -> requireSigningAuth(
                            cfg -> signFilesThen(toSign, cfg, () -> fireMultipleShareIntent(fileUris))));
                }
            } else {
                AppExecutors.runOnUiIfAlive(this, () -> fireMultipleShareIntent(fileUris));
            }
        });
        pm.bindFuture(shareFuture);
    }

    private void fireMultipleShareIntent(ArrayList<Uri> fileUris) {
        Intent intent = new Intent(Intent.ACTION_SEND_MULTIPLE)
                .setType("application/vnd.android.package-archive")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, fileUris)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(intent, rss.getString(R.string.share_apk)));
    }

    public void share(int pos, boolean antisplit) {
        // Authenticate before merging when the result will be autosigned.
        boolean willSign = false;
        if (antisplit && signApk
                && ServiceLocator.get().uiStore().open(this.getPackageName() + "_preferences").getBoolean("autosign", true)) {
            try {
                willSign = getCurrentAdapter().filteredAppInfoList.get(pos).isSplit;
            } catch (Exception ignored) {
            }
        }
        if (willSign) {
            requireSigningAuth(cfg -> startShare(pos, antisplit, cfg));
        } else {
            startShare(pos, antisplit, null);
        }
    }

    private void startShare(int pos, boolean antisplit, ApkSigningConfig preAuth) {
        ProgressManager pm = new ProgressManager(this, true)
                .setOperation(R.string.share_apk)
                .setText(getString(R.string.loading))
                .setControllable(true)
                .setHideable(true)
                .show();

        Future<?> future = AppExecutors.io().submit(() -> {
            ArrayList<Uri> fileUris = new ArrayList<>();
            boolean isMultiple = false;
            final File[] toShare = new File[1];
            boolean split = false;
            try {
                AppInfo ai = getCurrentAdapter().filteredAppInfoList.get(pos);
                split = ai.isSplit;
                ApkExtractPort extract = ServiceLocator.get().apkExtractOperations();
                List<File> shareFiles = extract.collectShareFiles(new File(ai.filePath), split,
                        antisplit, operationProgress(pm, false));
                String authority = "io.github.abdurazaaqmohammed.MPManager.provider";

                if (split && antisplit) {
                    if (!shareFiles.isEmpty()) toShare[0] = shareFiles.get(0);
                } else if (split) {
                    for (File f : shareFiles) {
                        if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                        fileUris.add(FileProvider.getUriForFile(this, authority, f));
                    }
                    if (fileUris.size() > 1) {
                        isMultiple = true;
                    } else {
                        toShare[0] = new File(ai.filePath);
                    }
                } else {
                    toShare[0] = new File(ai.filePath);
                }
            } catch (TransferCancelledException ignored) {
                if (split && antisplit && toShare[0] != null) toShare[0].delete();
                return;
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    if (split && antisplit && toShare[0] != null) toShare[0].delete();
                    return;
                }
                new ErrorUtil(APKExtractorActivity.this).showError(e);
                return;
            } finally {
                pm.onFinished();
                pm.dismiss();
            }

            if (pm.isCancelling()) {
                if (split && antisplit && toShare[0] != null) toShare[0].delete();
                AppExecutors.runOnUiIfAlive(this, () -> feedback(getString(R.string.op_cancelled)));
                return;
            }

            final boolean shareMultiple = isMultiple;
            boolean merged = split && antisplit && toShare[0] != null;
            if (merged && signApk && ServiceLocator.get().uiStore().open(this.getPackageName() + "_preferences").getBoolean("autosign", true)) {
                File toSign = toShare[0];
                if (preAuth != null) {
                    AppExecutors.runOnUiIfAlive(this, () -> signFilesThen(Collections.singletonList(toSign), preAuth,
                            () -> fireSingleShareIntent(fileUris, shareMultiple, toSign)));
                } else {
                    AppExecutors.runOnUiIfAlive(this, () -> requireSigningAuth(
                            cfg -> signFilesThen(Collections.singletonList(toSign), cfg,
                                    () -> fireSingleShareIntent(fileUris, shareMultiple, toSign))));
                }
            } else if (shareMultiple || toShare[0] != null) {
                AppExecutors.runOnUiIfAlive(this, () -> fireSingleShareIntent(fileUris, shareMultiple, toShare[0]));
            }
        });
        pm.bindFuture(future);
    }

    private void fireSingleShareIntent(ArrayList<Uri> fileUris, boolean isMultiple, File single) {
        Intent intent;
        if (isMultiple) {
            intent = new Intent(Intent.ACTION_SEND_MULTIPLE)
                    .setType("application/vnd.android.package-archive")
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, fileUris);
        } else {
            Uri u = FileProvider.getUriForFile(this, "io.github.abdurazaaqmohammed.MPManager.provider", single);
            intent = new Intent(Intent.ACTION_SEND)
                    .setType("application/vnd.android.package-archive")
                    .putExtra(Intent.EXTRA_STREAM, u);
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(intent, rss.getString(R.string.share_apk)));
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    public void styleAlertDialog(AlertDialog ad) {
        AppExecutors.runOnUiIfAlive(APKExtractorActivity.this, () -> {
            ad.show();
            DialogUtil.keepButtonsHorizontal(ad);
            applyDialogChrome(ad);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Refresh in case apps were installed/uninstalled while away.
        try {
            if (!loadingApps) refreshApps();
            else reloadListView();
        } catch (Exception ignored) { }
    }


    @Override
    protected void onPause() {
        UiStorePort.Store.Editor e = ServiceLocator.get().uiStore().open("set").edit()
                .putBoolean("ask", ask)
                .putBoolean("signApk", signApk)
                .putBoolean("saveWithPkgName", saveWithPkgName)
                .putBoolean("showExtractIcon", showExtractIcon)
                .putBoolean("showExtractRes", showExtractRes)
                .putBoolean("showExtractBase", showExtractBase)
                .putBoolean("showExtractManifest", showExtractManifest)
                .putBoolean("showExtractDex", showExtractDex)
                .putBoolean("showExtractSplit", showExtractSplit)
                .putBoolean("showExtractLibs", showExtractLibs)
                .putBoolean("showLaunchActivities", showLaunchActivities)
                .putString("dateFormat", dateFormat == null ? "default" : dateFormat)
                .putBoolean("antisplit", antisplit)
                .putInt("sortMode", sortMode)
                .putString("lang", lang);
        e.apply();
        super.onPause();
    }

    private AppRecyclerViewAdapter getCurrentAdapter() {
        return appAdapter[system ? 1 : 0];
    }
}
