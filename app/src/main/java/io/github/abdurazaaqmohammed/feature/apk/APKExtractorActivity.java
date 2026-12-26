package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.ExtractorCache;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.feature.apk.AppDetailsConfig;
import io.github.abdurazaaqmohammed.feature.apk.AppDetailsDialog;
import io.github.abdurazaaqmohammed.feature.apk.AppInfo;
import io.github.abdurazaaqmohammed.feature.apk.ExtractedApksIndex;
import io.github.abdurazaaqmohammed.feature.apk.ExtractorIconCache;
import io.github.abdurazaaqmohammed.feature.apk.InstallPackage;
import io.github.abdurazaaqmohammed.feature.apk.InstallPackageAdapter;
import io.github.abdurazaaqmohammed.feature.apk.InstallPackageScanner;
import io.github.abdurazaaqmohammed.feature.apk.MergeUtil;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.re.apk.ApkSignatureInfo;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.main.AppRecyclerViewAdapter;
import io.github.abdurazaaqmohammed.ui.main.ExtractOptionAdapter;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import java.util.concurrent.Future;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.text.CompareUtils;
import io.github.abdurazaaqmohammed.util.text.PackageGuards;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;
import io.github.abdurazaaqmohammed.utils.LegacyUtils;



import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;


import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.InstallSourceInfo;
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
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import androidx.core.view.WindowCompat;
import androidx.preference.PreferenceManager;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import android.provider.Settings;
import android.text.Editable;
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

import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.DividerItemDecoration;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import modder.hub.dexeditor.views.FastScrollerRecyclerView;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.reandroid.apk.APKLogger;
import com.reandroid.apk.ApkBundle;
import com.reandroid.apkeditor.Util;
import com.reandroid.archive.ArchiveEntry;
import com.reandroid.archive.ArchiveFile;
import com.reandroid.archive.InputSource;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionLevel;

import org.apache.commons.collections4.Predicate;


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
        final File appFolder = new File(new File(Environment.getExternalStorageDirectory(), "MP Manager"), "Extracted APKs");
        return appFolder.exists() || appFolder.mkdirs() ? appFolder : new File(Environment.getExternalStorageDirectory(), "Download");
    }

    public static File getAppFolder(Context context) {
        try {
            String custom = UiPrefs.apkExtractDir(context, null);
            if (custom != null && !custom.trim().isEmpty()) {
                File dir = new File(custom.trim());
                if (dir.exists() || dir.mkdirs()) return dir;
            }
            String base = UiPrefs.appPathDir(context,
                    new File(Environment.getExternalStorageDirectory(), "MP Manager").getAbsolutePath());
            File dir = new File(base, "Extracted APKs");
            if (dir.exists() || dir.mkdirs()) return dir;
        } catch (Exception ignored) {
        }
        return getAppFolder();
    }

    public static String formatDate(long millis, String pattern) {
        if (pattern == null || pattern.isEmpty() || pattern.equals("default")) {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date(millis));
        }
        if (pattern.equals("locale")) return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(millis));
        try {
            return new SimpleDateFormat(pattern, Locale.getDefault()).format(new Date(millis));
        } catch (Exception e) {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date(millis));
        }
    }

    private static final Map<String, String> sigTypeCache = new ConcurrentHashMap<>();

    public static String resolveSigType(File apk) {
        if (apk == null) return "Unknown";
        String cacheKey = apk.getAbsolutePath() + "_" + apk.lastModified();
        String cached = sigTypeCache.get(cacheKey);
        if (cached != null) return cached;
        try {
            String label = ApkSignatureInfo.analyze(apk).getStatusLabel();
            if (label != null) sigTypeCache.put(cacheKey, label);
            return label;
        } catch (Exception e) {
            return "Unknown";
        }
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
        Util.deleteDir(dir);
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
        handler = new Handler(Looper.getMainLooper());
        setContentView(R.layout.activity_extractor);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setHomeAsUpIndicator(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        }
        toolbar.setNavigationOnClickListener(v -> handleBack());

        SharedPreferences settings = getSharedPreferences("set", Context.MODE_PRIVATE);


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

            SharedPreferences defaultSettings = PreferenceManager.getDefaultSharedPreferences(this);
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
                    SharedPreferences defSettings = PreferenceManager.getDefaultSharedPreferences(this);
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
            ExtractorCache.Snapshot user =
                    ExtractorCache.load(this, false, dateFormat);
            ExtractorCache.Snapshot sys =
                    ExtractorCache.load(this, true, dateFormat);
            boolean painted = false;
            if (user != null && user.sortMode == sortMode && !user.apps.isEmpty()) {
                userAppInfoList.clear();
                userAppInfoList.addAll(user.apps);
                appAdapter[0].setItems(userAppInfoList);
                painted = true;
            }
            if (sys != null && sys.sortMode == sortMode && !sys.apps.isEmpty()) {
                systemAppInfoList.clear();
                systemAppInfoList.addAll(sys.apps);
                appAdapter[1].setItems(systemAppInfoList);
                painted = true;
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

    private void loadApps() {
        if (loadingApps) return;
        loadingApps = true;
        findViewById(R.id.progressBar).setVisibility(View.VISIBLE);
        if (userAppInfoList.isEmpty() && systemAppInfoList.isEmpty()) paintCachedApps();
        AppExecutors.io().execute(() -> {
            try {
            PackageManager pm = getPackageManager();
            List<PackageInfo> apps = pm.getInstalledPackages(0);

            List<AppInfo> freshUser = Collections.synchronizedList(new ArrayList<>());
            List<AppInfo> freshSystem = Collections.synchronizedList(new ArrayList<>());
            ExecutorService executor = Executors
                    .newFixedThreadPool(Runtime.getRuntime().availableProcessors());
            for (PackageInfo app : apps) {
                if (app.applicationInfo == null) continue;
                executor.execute(() -> {
                    try {
                        String fmt = dateFormat;
                        AppInfo appInfo = new AppInfo(
                                app.applicationInfo.sourceDir,
                                app.applicationInfo.loadLabel(pm).toString(),
                                null,
                                app.packageName,
                                app.applicationInfo.enabled,
                                LegacyUtils.aboveSdk20 && app.applicationInfo.splitSourceDirs != null,
                                formatDate(app.firstInstallTime, fmt),
                                formatDate(app.lastUpdateTime, fmt),
                                app.versionCode,
                                app.versionName != null ? app.versionName : "");
                        appInfo.firstInstall = app.firstInstallTime;
                        appInfo.lastUpdate = app.lastUpdateTime;
                        appInfo.appInfo = app.applicationInfo;
                        appInfo.targetSdk = app.applicationInfo.targetSdkVersion;
                        try {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
                                appInfo.minSdk = app.applicationInfo.minSdkVersion;
                            else appInfo.minSdk = -1;
                        } catch (Exception ignored2) { appInfo.minSdk = -1; }
                        Set<String> hiddenKeys = AppDetailsConfig.getHiddenKeys(APKExtractorActivity.this);
                        boolean needSize = !hiddenKeys.contains("detail:apk_size");
                        boolean needDataDir = !hiddenKeys.contains("detail:data_dir") || !hiddenKeys.contains("action:open_data_dir");
                        boolean needExtDataDir = !hiddenKeys.contains("detail:ext_data") || !hiddenKeys.contains("action:open_ext_data_dir");
                        boolean needInstaller = !hiddenKeys.contains("detail:installer") || !hiddenKeys.contains("detail:initiator") || !hiddenKeys.contains("detail:origin");

                        if (needSize) {
                            try {
                                File base = new File(app.applicationInfo.sourceDir);
                                appInfo.baseSize = base.length();
                                appInfo.apkDir = base.getParent();
                                long total = appInfo.baseSize;
                                int splits = 0;
                                String[] splitDirs = app.applicationInfo.splitSourceDirs;
                                if (splitDirs != null) {
                                    for (String s : splitDirs) {
                                        try {
                                            total += new File(s).length();
                                            splits++;
                                        } catch (Exception ignored2) {}
                                    }
                                }
                                appInfo.totalSize = total;
                                appInfo.splitCount = splits;
                            } catch (Exception ignored2) {}
                        } else {
                            try {
                                appInfo.apkDir = new File(app.applicationInfo.sourceDir).getParent();
                            } catch (Exception ignored2) {}
                        }
                        if (needDataDir) {
                            try { appInfo.dataDir = app.applicationInfo.dataDir; } catch (Exception ignored2) {}
                        }
                        if (needExtDataDir) {
                            try {
                                appInfo.extDataDir = new File(Environment.getExternalStorageDirectory(), "Android/data/" + app.packageName).getAbsolutePath();
                            } catch (Exception ignored2) {}
                        }
                        if (needInstaller) {
                            try {
                                String inst = null;
                                String initiator = null;
                                String origin = null;
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                    try {
                                        InstallSourceInfo si = pm.getInstallSourceInfo(app.packageName);
                                        if (si != null) {
                                            inst = si.getInstallingPackageName();
                                            initiator = si.getInitiatingPackageName();
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                try {
                                                    int src = si.getPackageSource();
                                                    if (src == 1) origin = "Local file";
                                                    else if (src == 2) origin = "Downloaded file";
                                                    else if (src == 3) origin = "Other";
                                                } catch (Exception ignored3) {}
                                            }
                                        }
                                    } catch (Exception ignored2) {}
                                }
                                if (inst == null) inst = pm.getInstallerPackageName(app.packageName);
                                appInfo.installer = inst;
                                appInfo.installInitiator = initiator;
                                appInfo.installOrigin = origin;
                            } catch (Exception ignored2) {}
                        }
                        boolean isSystem = (app.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                        if (isSystem)
                            freshSystem.add(appInfo);
                        else
                            freshUser.add(appInfo);
                    } catch (Exception ignored) {
                    }
                });
            }
            executor.shutdown();
            try {
                executor.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }

            Comparator<AppInfo> comparator = buildComparator();
            Collections.sort(freshUser, comparator);
            Collections.sort(freshSystem, comparator);
            int mode = sortMode;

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
                        ExtractorCache.save(APKExtractorActivity.this, false, mode, freshUser);
                        ExtractorCache.save(APKExtractorActivity.this, true, mode, freshSystem);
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
            final List<InstallPackage> found = InstallPackageScanner.scan();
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

        if (PrivilegeManager.Root.isRootExtractorEnabled(this)
                && PrivilegeManager.Root.isRootAvailable(this)) {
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
                        Intent launchIntent = getPackageManager().getLaunchIntentForPackage(packageName);
                        if (launchIntent == null)
                            feedback(getString(R.string.cannot_launch_app));
                        else startActivity(launchIntent);
                        break;
                    case 111: // Open in Play Store
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + packageName)));
                        } catch (Exception e) {
                            try {
                                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + packageName)));
                            } catch (Exception ignored) {}
                        }
                        break;
                    case 101: // App Info
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(Uri.parse("package:" + packageName)));
                        break;
                    case 102: // Uninstall
                        Intent uninstallIntent = new Intent(Intent.ACTION_UNINSTALL_PACKAGE).setData(Uri.parse("package:" + packageName));
                        try {
                            startActivity(uninstallIntent);
                        } catch (Exception e) {
                            startActivity(uninstallIntent.setAction(Intent.ACTION_DELETE));
                        }
                        break;
                    case 103: // Choose split APK
                        File[] splits = new File(ai.filePath).getParentFile().listFiles();
                        ArrayList<File> splitting = new ArrayList<>();
                        ArrayList<String> splitties = new ArrayList<>();
                        for (File f : splits) {
                            String curr = f.getName();
                            if (curr.toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) {
                                splitting.add(f);
                                splitties.add(curr);
                            }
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
                        PackageManager pm = getPackageManager();
                        try {
                            ActivityInfo[] activities = pm.getPackageInfo(ai.packageName, PackageManager.GET_ACTIVITIES).activities;
                            if(activities == null) feedback(getString(R.string.no_launch_activities));

                            else {
                                String[] labels = new String[activities.length];
                                for (int i = 0, activitiesLength = activities.length; i < activitiesLength; i++) labels[i] = activities[i].name;
                                /*List<ResEntry> resEntries;
                                try (ZipFile zf = new ZipFile(ai.filePath); InputStream is = zf.getInputStream(zf.getFileHeader("resources.arsc"))) {
                                    resEntries = new ResourceTableParser(is).parse();
                                }

                                for (ResEntry resEntry : resEntries) {
                                    for (int i = 0, activitiesLength = activities.length; i < activitiesLength; i++) {
                                        ActivityInfo activityInfo = activities[i];
                                        if(resEntry.getResourceId() == activityInfo.labelRes) labels[i] = new StringBuilder(resEntry.getValue()).append(' ').append('(').append(activityInfo.name).append(')');
                                    }
                                }*/ //why this not working
                                List<String> labelsList = Arrays.asList(labels);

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
                                            Intent intent = new Intent().setComponent(new ComponentName(packageName, selected)).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                            startActivity(intent);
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
                                .setPositiveButton(R.string.clear_app_data, (d, w) -> executeRootAction("Clear data", () -> PrivilegeManager.Root.clearAppData(this, packageName), packageName))
                                .setNegativeButton(android.R.string.cancel, null)));
                        break;
                    case 201: // Force stop (root)
                        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                                .setTitle(R.string.force_stop)
                                .setMessage(getString(R.string.force_stop_x, ai.name))
                                .setPositiveButton(R.string.force_stop, (d, w) -> executeRootAction("Force stop", () -> PrivilegeManager.Root.forceStopApp(this, packageName), packageName))
                                .setNegativeButton(android.R.string.cancel, null)));
                        break;
                    case 202: // Enable app (root)
                        executeRootAction("Enable app", () -> PrivilegeManager.Root.enableApp(this, packageName), packageName);
                        break;
                    case 203: // Disable app (root)
                        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                                .setTitle(R.string.disable_app)
                                .setMessage(getString(R.string.disable_x, ai.name))
                                .setPositiveButton(R.string.disable, (d, w) -> executeRootAction("Disable app", () -> PrivilegeManager.Root.disableApp(this, packageName), packageName))
                                .setNegativeButton(android.R.string.cancel, null)));
                        break;
                    case 204: // uninstall (root)
                        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                                .setTitle(R.string.root_uninstall)
                                .setMessage(rss.getString(R.string.uninstall_root, ai.name))
                                .setPositiveButton(rss.getString(R.string.uninstall), (d, w) -> executeRootAction("Uninstall", () -> PrivilegeManager.Root.uninstallSilent(this, packageName), packageName))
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
        if (!PrivilegeManager.Root.isRootMode(this) || !PrivilegeManager.Root.isRootAvailable(this)) {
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

    interface RootRunnable {
        void run() throws Exception;
    }

    interface ElevatedOp {
        void run(String packageName) throws Exception;
    }

    private boolean hasElevatedShell() {
        try {
            if (PrivilegeManager.Root.isRootMode(this) && PrivilegeManager.Root.isRootAvailable(this)) return true;
            return PrivilegeManager.Root.isShizukuMode(this) && PrivilegeManager.Shizuku.ready();
        } catch (Exception e) {
            return false;
        }
    }

    private void elevatedExec(String baseCmd, String packageName, boolean guardCritical) throws Exception {
        if (!PackageGuards.isPackageNameValid(packageName)) throw new IOException("Invalid package name: " + packageName);
        if (guardCritical && PackageGuards.isCriticalPackage(packageName)) throw new IOException("Blocked: refusing to modify critical system app: " + packageName);
        String cmd = baseCmd + " " + ShellQuote.escapeShellArg(packageName);
        if (PrivilegeManager.Root.isRootMode(this) && PrivilegeManager.Root.isRootAvailable(this)) {
            ShellSession.ShellResult r = PrivilegeManager.Root.execute(this, cmd, 30);
            if (!r.isSuccess()) throw new IOException(r.error() != null && !r.error().isEmpty() ? r.error() : r.output());
        } else {
            ShellSession.Result r =
                    PrivilegeManager.shizuku().exec(cmd, 30);
            if (!r.success) throw new IOException(r.stderr != null && !r.stderr.isEmpty() ? r.stderr : "failed");
        }
    }

    private void elevatedUninstall(String packageName) throws Exception {
        if (!PackageGuards.isPackageNameValid(packageName)) throw new IOException("Invalid package name: " + packageName);
        if (PackageGuards.isCriticalPackage(packageName)) throw new IOException("Blocked: refusing to uninstall critical system app: " + packageName);
        if (PrivilegeManager.Root.isRootMode(this) && PrivilegeManager.Root.isRootAvailable(this)) {
            PrivilegeManager.Root.uninstallSilent(this, packageName);
            return;
        }
        ShellSession.Result r =
                PrivilegeManager.shizuku().exec("pm uninstall " + ShellQuote.escapeShellArg(packageName), 30);
        if (!r.success || r.stdout == null || !r.stdout.contains("Success")) throw new IOException(r.stderr != null && !r.stderr.isEmpty() ? r.stderr : r.stdout);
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
                                Intent u = new Intent(Intent.ACTION_UNINSTALL_PACKAGE).setData(Uri.parse("package:" + ai.packageName));
                                try {
                                    startActivity(u);
                                } catch (Exception e) {
                                    startActivity(u.setAction(Intent.ACTION_DELETE));
                                }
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
                .setHideable(false)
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

    // Package-private so the instrumented batch-extract regression test can
    // drive the branch directly; the multi-select UI path is the only caller.
    void performAction(int whichAction, AppRecyclerViewAdapter adapter) {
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
                        && PreferenceManager.getDefaultSharedPreferences(this).getBoolean("autosign", true);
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
                    SignWrapper.requireAuth(this, sw -> runBatchExtract(adapter, itemsToProcess, path, antisplit, singleItem, sw));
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
                        .setHideable(false)
                        .show();
                pm.setProgress(0, Math.max(1, itemsToProcessSize));
                pm.setItems(0, itemsToProcessSize);
                Future<?> future = AppExecutors.io().submit(() -> {
                    String thing = "resources.arsc";
                    String lastDestName = null;
                    boolean hadError = false;
                    try {
                        for (int i = 0; i < itemsToProcessSize; i++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            int integer = itemsToProcess.get(i);
                            AppInfo ai = adapter.filteredAppInfoList.get(integer);
                            String packageName = ai.packageName;
                            String nameToSaveFile = saveWithPkgName ? packageName : ai.name;
                            try (ArchiveFile zf = new ArchiveFile(new File(ai.filePath))) {
                                InputSource inputSource = zf.getEntrySource(thing);
                                String destName = nameToSaveFile + " v" + ai.versionName + ' ' + thing;
                                pm.setText(rss.getString(R.string.extracting, destName));
                                inputSource.write(FileUtils.getUnusedFile(appFolder, destName));
                                lastDestName = destName;
                            } catch (Exception e) {
                                hadError = true;
                                new ErrorUtil(APKExtractorActivity.this).showError(e);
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
                        .setCancellable(true)
                        .setHideable(false)
                        .show();
                pm.setProgress(0, Math.max(1, itemsToProcessSize));
                pm.setItems(0, itemsToProcessSize);
                Future<?> futureDex = AppExecutors.io().submit(() -> {
                    final String classes = "classes", dex = ".dex";
                    ZipParameters zp = MergeUtil.newPreferredZipParameters(APKExtractorActivity.this);
                    FileHeader fh;
                    String lastDestName = null;
                    boolean hadError = false;
                    try {
                        for (int j = 0; j < itemsToProcessSize; j++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            AppInfo ai = adapter.filteredAppInfoList.get(itemsToProcess.get(j));
                            String destName = (saveWithPkgName ? ai.packageName : ai.name) + " v" + ai.versionName + ' ' + classes + ".zip";
                            File outFile = FileUtils.getUnusedFile(appFolder, destName);
                            try (ZipFile izf = new ZipFile(new File(ai.filePath));
                                 ZipFile ozf = new ZipFile(outFile)) {
                                for (int i = 1; ; i++) {
                                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                                    String entryName = (i == 1) ? classes + dex : classes + i + dex;
                                    pm.setText(rss.getString(R.string.extracting_to, entryName, destName));
                                    if ((fh = izf.getFileHeader(entryName)) == null) break;
                                    else try (InputStream is = izf.getInputStream(fh)) {
                                        zp.setFileNameInZip(entryName);
                                        pm.setText(rss.getString(R.string.adding, entryName));
                                        ozf.addStream(is, zp);
                                    }
                                }
                                if (pm.isCancelling()) {
                                    outFile.delete();
                                    break;
                                }
                                lastDestName = destName;
                            } catch (Exception e) {
                                outFile.delete();
                                hadError = true;
                                new ErrorUtil(APKExtractorActivity.this).showError(e);
                            }
                            pm.setProgress(j + 1, Math.max(1, itemsToProcessSize));
                            pm.setItems(j + 1, itemsToProcessSize);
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
                        .setHideable(false)
                        .show();
                pm.setProgress(0, Math.max(1, itemsToProcessSize));
                pm.setItems(0, itemsToProcessSize);
                Future<?> futureManifest = AppExecutors.io().submit(() -> {
                    String am = "AndroidManifest.xml";
                    String lastDestName = null;
                    boolean hadError = false;
                    try {
                        for (int i = 0; i < itemsToProcessSize; i++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            int integer = itemsToProcess.get(i);
                            AppInfo ai = adapter.filteredAppInfoList.get(integer);
                            String packageName = ai.packageName;
                            try (ArchiveFile zf = new ArchiveFile(new File(ai.filePath))) {
                                String destName = singleItem ? am : (saveWithPkgName ? packageName : ai.name) + " v" + ai.versionName + ' ' + am;
                                pm.setText(rss.getString(R.string.extracting, destName));
                                zf.getEntrySource(am).write(FileUtils.getUnusedFile(appFolder, destName));
                                lastDestName = destName;
                            } catch (Exception e) {
                                hadError = true;
                                new ErrorUtil(APKExtractorActivity.this).showError(e);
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
                        .setCancellable(true)
                        .setHideable(false)
                        .show();
                pm.setProgress(0, Math.max(1, itemsToProcessSize));
                pm.setItems(0, itemsToProcessSize);
                Future<?> futureBase = AppExecutors.io().submit(() -> {
                    try {
                        for (int i = 0; i < itemsToProcessSize; i++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            int integer = itemsToProcess.get(i);
                            AppInfo ai = adapter.filteredAppInfoList.get(integer);
                            try {
                                final String pkgName = ai.packageName;
                                String name = (saveWithPkgName ? pkgName : ai.name) + " v" + ai.versionName + "_base.apk";
                                pm.setText(rss.getString(R.string.extracting, name));
                                FileUtils.copyFile(new File(ai.filePath), FileUtils.getUnusedFile(appFolder, name), pm.listener());
                            } catch (TransferCancelledException ignored) {
                                break;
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
                pm.bindFuture(futureBase);
                }
                break;

            case 6: {
                int itemsToProcessSize = itemsToProcess.size();
                ProgressManager pm = new ProgressManager(this, false)
                        .setOperation(R.string.extract_apks)
                        .setCancellable(true)
                        .setHideable(false)
                        .show();
                pm.setProgress(0, Math.max(1, itemsToProcessSize));
                pm.setItems(0, itemsToProcessSize);
                Future<?> futureLibs = AppExecutors.io().submit(() -> {
                    APKLogger logger = pm.getLogger();
                    try {
                        for (int i = 0; i < itemsToProcessSize; i++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            int integer = itemsToProcess.get(i);
                            AppInfo ai = adapter.filteredAppInfoList.get(integer);
                            try {
                                File sourceDir = new File(ai.filePath);
                                File[] files = sourceDir.getParentFile().listFiles();
                                if (files == null) {
                                    pm.setProgress(i + 1, Math.max(1, itemsToProcessSize));
                                    pm.setItems(i + 1, itemsToProcessSize);
                                    continue;
                                }
                                File outputDir = FileUtils.getUnusedFile(appFolder, (saveWithPkgName ? ai.packageName : ai.name) + " libs");
                                for (File f : files) {
                                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                                    String name = f.getName();
                                    if (name.toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) {
                                        try (ArchiveFile zf = new ArchiveFile(f)) {
                                            zf.extractAll(outputDir, (Predicate<ArchiveEntry>) archiveEntry -> archiveEntry.getName().startsWith("lib/"), loggerWithCheckpoints(logger, pm.listener()));
                                        }
                                    }
                                }
                            } catch (TransferCancelledException ignored) {
                                break;
                            } catch (Exception e) {
                                errorOccurred = true;
                                new ErrorUtil(APKExtractorActivity.this).showError(e);
                            }
                            pm.setProgress(i + 1, Math.max(1, itemsToProcessSize));
                            pm.setItems(i + 1, itemsToProcessSize);
                        }
                    } finally {
                        logger.close();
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
                        .setHideable(false)
                        .show();
                pm.setProgress(0, Math.max(1, itemsToProcessSize));
                pm.setItems(0, itemsToProcessSize);
                Future<?> futureIcons = AppExecutors.io().submit(() -> {
                    PackageManager pmgr = getPackageManager();
                    try {
                        for (int i = 0; i < itemsToProcessSize; i++) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            int integer = itemsToProcess.get(i);
                            AppInfo ai = adapter.filteredAppInfoList.get(integer);
                            String name = (saveWithPkgName ? ai.packageName : ai.name) + " v" + ai.versionName + "_icon.png";
                            pm.setText(rss.getString(R.string.extracting, name));
                            try (OutputStream os = FileUtils.getOutputStream(FileUtils.getUnusedFile(appFolder, name))) {
                                PackageInfo packageInfo = pmgr.getPackageInfo(ai.packageName, 0);

                                Bitmap bm = drawableToBitmap(packageInfo.applicationInfo.loadIcon(pmgr));

                                bm.compress(Bitmap.CompressFormat.PNG, 100, os);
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
        try {
            Map<String, List<ExtractedApksIndex.Entry>> extractedIndex = ExtractedApksIndex.scanExtractedFolder(this);
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (appAdapter[0] != null) appAdapter[0].setExtractedIndex(extractedIndex);
                if (appAdapter[1] != null) appAdapter[1].setExtractedIndex(extractedIndex);
            });
        } catch (Exception ignored) {}

        PackageManager pm = getPackageManager();
        for (int i = 0; i < apps.size(); i++) {
            AppInfo app = apps.get(i);
            try {
                if (app.icon == null && app.packageName != null) {
                    Drawable cached = iconCache.getMemory(app.packageName, app.getVersionCode());
                    if (cached == null) cached = iconCache.getDisk(this, app.packageName, app.getVersionCode());
                    if (cached != null) {
                        app.icon = cached;
                    } else {
                        ApplicationInfo info = app.appInfo;
                        if (info == null) {
                            try {
                                info = pm.getApplicationInfo(app.packageName, 0);
                                app.appInfo = info;
                            } catch (Exception ignored) {}
                        }
                        if (info != null) {
                            Drawable loaded = info.loadIcon(pm);
                            app.icon = loaded;
                            iconCache.put(this, app.packageName, app.getVersionCode(), loaded);
                        }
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
            io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector.Result prot = io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector.detect(apkDirectory);
            if (prot.isProtected) {
                applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                        .setTitle(R.string.protected_app_warning_title)
                        .setMessage(getString(R.string.antisplit_protected_warning_msg, prot.getSummary()))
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
     * Synchronous extraction core shared by the single-item path and the
     * parallel batch driver. Runs split-APK merge, split zip-pack or plain
     * base.apk copy depending on {@code ai} and {@code antisplit}, writing to
     * a fresh unused file derived from {@code output}. Blocks the calling
     * worker thread; progress UI is the caller's business. {@code listener}
     * may be null for the single path (its dialog is not controllable); the
     * batch driver passes the shared dialog's listener so a cancelled copy
     * unwinds mid-file instead of finishing a partial APK.
     *
     * <p>{@code progressManager} supplies the merge path's {@link APKLogger}
     * (created lazily, set on the bundle, closed in {@code finally}, exactly
     * like the share paths); both current callers pass their dialog so
     * single-item and batch merges log as they did before this core was
     * extracted. A null {@code progressManager} is the only logger-less
     * form, for a hypothetical caller with no progress dialog at all.
     *
     * <p>On any failure or cancellation the partial outputs registered here
     * ({@code finalOutput}, plus mergeBundle's own output file on the merge
     * path) are deleted before the exception is rethrown, so a truncated
     * APK never survives looking finished.
     */
    /**
     * Reserve an output path that no other batch worker can also pick:
     * {@code FileUtils.getUnusedFile} only avoids names already on disk, so
     * parallel workers registering before any of them creates its file
     * could all derive the same unused path. The caller passes its reserved
     * file as both {@code output} and {@code reservedOutput}; {@code
     * doExtract} then writes exactly there instead of re-deriving a name.
     * A null {@code reservedOutput} keeps the single-item behaviour
     * (derive via getUnusedFile as before).
     */
    /**
     * Output filename for an extraction, shared by the batch and single
     * paths. Both components are sanitized: {@code ai.name} is the
     * developer-controlled app label, so a '/' in it would silently turn
     * the output into a subpath (or traverse with "../"), and a null label
     * would otherwise render as the literal "null".
     */
    private String buildExtractFileName(AppInfo ai, boolean antisplit) {
        String base = sanitizeExtractComponent(saveWithPkgName ? ai.packageName : ai.name);
        String version = sanitizeExtractComponent(ai.versionName);
        StringBuilder name = new StringBuilder(base).append(' ').append('v').append(version).append(".apk");
        if (LegacyUtils.aboveSdk20 && ai.isSplit && !antisplit) name.append('s');
        return name.toString();
    }

    private static String sanitizeExtractComponent(String raw) {
        if (raw == null || raw.isEmpty()) return "app";
        return raw.replace('/', '_').replace('\\', '_');
    }

    private static File reserveUnusedFile(Set<String> reserved, File dir, String name) {
        synchronized (reserved) {
            File candidate = FileUtils.getUnusedFile(new File(dir, name));
            int n = 1;
            while (reserved.contains(candidate.getPath())) {
                String stem = name;
                String ext = "";
                int dot = name.lastIndexOf('.');
                if (dot > 0) {
                    stem = name.substring(0, dot);
                    ext = name.substring(dot);
                }
                candidate = FileUtils.getUnusedFile(new File(dir, stem + " (" + (n++) + ")" + ext));
            }
            reserved.add(candidate.getPath());
            return candidate;
        }
    }

    private File doExtract(AppInfo ai, boolean antisplit, File output,
                           FileUtils.TransferListener listener, ProgressManager progressManager,
                           File reservedOutput) throws Exception {
        File baseApk = new File(ai.filePath);
        File apkDirectory = baseApk.getParentFile();
        boolean split = LegacyUtils.aboveSdk20 && ai.isSplit;
        if (split && apkDirectory == null) throw new IOException("Cannot list " + baseApk.getPath());
        File finalOutput;
        if (split && antisplit) {
            // Register the rename target before merging so a failed or
            // cancelled merge deletes its partial output. A batch-reserved
            // path is used verbatim (no re-derivation race); otherwise keep
            // the getUnusedFile derivation.
            finalOutput = reservedOutput != null ? reservedOutput : FileUtils.getUnusedFile(output);
            // mergeBundle writes (and only returns on success) its own
            // "<package>.apk" in the extract folder, so snapshot that unused
            // name immediately before calling it: on failure that file holds
            // the partial merge and must be deleted too. On success the
            // returned file replaces the snapshot.
            File mergedOutput = null;
            boolean completed = false;
            APKLogger logger = null;
            try {
                if (listener != null) listener.checkpoint();
                try (ApkBundle bundle = new ApkBundle()) {
                    bundle.loadApkDirectory(apkDirectory, false);
                    MergeUtil.applyPreferredCompression(bundle, this);
                    logger = progressManager != null ? progressManager.getLogger() : null;
                    if (logger != null) bundle.setAPKLogger(loggerWithCheckpoints(logger, listener));
                    mergedOutput = FileUtils.getUnusedFile(getAppFolder(this), ai.packageName + ".apk");
                    File merged = MergeUtil.mergeBundle(bundle, this);
                    mergedOutput = merged;
                    // Checkpoint after the merge as well: ApkBundle exposes
                    // no checkpoint hook, so a cancel that landed during the
                    // merge (the logger checkpoints are opportunistic) is
                    // honoured here, before the merged file is promoted to
                    // finalOutput, and the merged file is deleted below.
                    if (listener != null) listener.checkpoint();
                    if (!merged.renameTo(finalOutput)) {
                        throw new IOException("Cannot move merged APK to " + finalOutput);
                    }
                    completed = true;
                }
            } catch (Exception e) {
                if (!completed) {
                    finalOutput.delete();
                    if (mergedOutput != null) mergedOutput.delete();
                }
                throw e;
            } finally {
                if (logger != null) logger.close();
            }
        }
        else {
            finalOutput = reservedOutput != null ? reservedOutput : FileUtils.getUnusedFile(output);
            if (split) {
                try (ZipFile zf = new ZipFile(finalOutput)) {
                    ZipParameters zp = MergeUtil.newPreferredZipParameters(this);
                    File[] apkFiles = apkDirectory.listFiles();
                    if (apkFiles == null) throw new IOException("Cannot list " + apkDirectory);
                    for (File f : apkFiles) {
                        String name = f.getName();
                        if (f.isFile() && name.toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) {
                            if (listener != null) listener.checkpoint();
                            zf.addFile(f, zp);
                        }
                    }
                } catch (Exception e) {
                    // The ZipFile is already closed when this catch runs;
                    // delete the truncated zip-pack so it cannot pass for a
                    // complete APK (the per-file checkpoints above only
                    // unwound the loop, they left the partial zip behind).
                    finalOutput.delete();
                    throw e;
                }
            }
            else {
                if (listener != null) listener.checkpoint();
                try {
                    FileUtils.copyFile(baseApk, finalOutput, listener);
                } catch (Exception e) {
                    // A cancelled or failed copy must not leave a truncated
                    // APK behind (copyFile already cleans its own target on
                    // failure; this covers the pre-copy errors too).
                    finalOutput.delete();
                    throw e;
                }
            }
        }
        return finalOutput;
    }

    /**
     * Checkpointing wrapper for the merge logger: every log line is a safe
     * point where batch pause/cancel can unwind a running merge. The
     * delegate is otherwise unchanged (dialog text / log file), and the
     * wrapper is returned untouched when there is no listener to checkpoint
     * (the single-item dialog is not controllable).
     */
    private static APKLogger loggerWithCheckpoints(APKLogger delegate, FileUtils.TransferListener listener) {
        if (listener == null) return delegate;
        return new APKLogger() {
            @Override public void logMessage(String s) {
                listener.checkpoint();
                delegate.logMessage(s);
            }
            @Override public void logError(String s, Throwable t) {
                delegate.logError(s, t);
            }
            @Override public void logVerbose(String s) {
                listener.checkpoint();
                delegate.logVerbose(s);
            }
            @Override public void close() {
                delegate.close();
            }
        };
    }

    private void runBatchExtract(AppRecyclerViewAdapter adapter, List<Integer> itemsToProcess,
                                   String path, boolean antisplit, boolean singleItem, SignWrapper preAuth) {
        final int total = itemsToProcess.size();
        if (total == 0) return;
        // Reset the stale-flag hazard: showFinishedDialog consumes
        // errorOccurred, so a flag left by an earlier failed action
        // must not suppress this batch's success dialog.
        errorOccurred = false;
        final AppRecyclerViewAdapter a = adapter;
        ProgressManager batch = new ProgressManager(this, false);
        batch.setOperation(R.string.extract_apks);
        batch.setTotal(total);
        batch.setProgress(0, total);
        batch.setControllable(true);
        batch.setConfirmCancel(false);
        batch.show();
        FileUtils.TransferListener listener = batch.listener();
        final int workers = Math.min(4, Math.max(1, Runtime.getRuntime().availableProcessors()));
        final java.util.concurrent.atomic.AtomicInteger workerSeq = new java.util.concurrent.atomic.AtomicInteger();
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
        // Batch autosign (grafted from PR #244): main's batch path
        // discarded doExtract's return, so multi-select extraction
        // never signed merged splits even with autosign on, unlike
        // the single-item path. Successful antisplit outputs are
        // collected under the same predicate as performExtract and
        // signed once, after the honest tail counts, below.
        final boolean batchAutosign = signApk && PreferenceManager.getDefaultSharedPreferences(this).getBoolean("autosign", true);
        final List<File> toAutoSign = Collections.synchronizedList(new ArrayList<>());
        final java.util.concurrent.atomic.AtomicReference<File> singleOutput = new java.util.concurrent.atomic.AtomicReference<>();
        // Reserved output paths for the whole batch: getUnusedFile
        // only sees files already on disk, so two workers could
        // pre-register the same path before either creates it.
        final Set<String> reservedOutputs = Collections.synchronizedSet(new HashSet<>());
        for (int i = 0; i < total; i++) {
            final AppInfo ai = a.filteredAppInfoList.get(itemsToProcess.get(i));
            batch.setText(ai.name);
            batchPool.execute(() -> {
                // Register the (unused) target path before any work so
                // a cancel/failure can delete this item's partial
                // output; the previous code only knew the output after
                // doExtract returned, so its cleanup never ran on a
                // throw. getUnusedFile guarantees target did not exist
                // at registration, so deleting it cannot remove a
                // pre-existing extraction.
                File target = null;
                try {
                    target = reserveUnusedFile(reservedOutputs, getAppFolder(this), buildExtractFileName(ai, antisplit));
                    batch.control().checkpoint();
                    File extracted = doExtract(ai, antisplit, target, listener, batch, target);
                    succeeded.incrementAndGet();
                    if (singleItem) singleOutput.compareAndSet(null, extracted);
                    if (batchAutosign && LegacyUtils.aboveSdk20 && ai.isSplit && antisplit) {
                        toAutoSign.add(extracted);
                    }
                } catch (io.github.abdurazaaqmohammed.util.io.TransferCancelledException e) {
                    cancelled.incrementAndGet();
                    if (target != null) target.delete();
                } catch (Exception e) {
                    if (io.github.abdurazaaqmohammed.util.io.TransferCancelledException.isCancellation(e)) {
                        cancelled.incrementAndGet();
                    } else {
                        failures.incrementAndGet();
                        firstError.compareAndSet(null, e);
                    }
                    if (target != null) target.delete();
                } finally {
                    batch.setProgress(finished.incrementAndGet(), total);
                    latch.countDown();
                }
            });
        }
        final String batchPath = path;
        final boolean batchSingle = singleItem;
        new Thread(() -> {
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
                // one auth (one immutable SignWrapper, as in the
                // single path). Per-file sign failures do not abort
                // the loop; the extracted files stay on disk either
                // way, and a cancelled sibling never blocks signing
                // of outputs that did complete.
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
                    SignWrapper.requireAuth(APKExtractorActivity.this,
                            sw -> signBatchOutputs(signTargets, sw, report),
                            () -> {
                                feedback(getString(R.string.log_inject_unsigned));
                                report.run();
                            });
                }
            });
        }, "apk-extract-batch-tail").start();
    }

    private void signBatchOutputs(List<File> signTargets, SignWrapper sw, Runnable report) {
        ProgressManager signPm = new ProgressManager(this, false)
                .setOperation(R.string.signing_card)
                .setCancellable(true)
                .setHideable(false);
        signPm.setProgress(0, 100);
        signPm.show();
        sw.setControl(signPm.control());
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
                        sw.signApk(toSignFile, signPm, startPct, endPct);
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
                && PreferenceManager.getDefaultSharedPreferences(this).getBoolean("autosign", true);
        if (willAutosign) {
            SignWrapper.requireAuth(this, sw -> startPerformExtract(ai, antisplit, showFinishedDialog, sw));
        } else {
            startPerformExtract(ai, antisplit, showFinishedDialog, null);
        }
    }

    private void startPerformExtract(AppInfo ai, boolean antisplit, boolean showFinishedDialog, SignWrapper preAuth) {
        String fileNameString = buildExtractFileName(ai, antisplit);
        File output = new File(getAppFolder(this), fileNameString);

        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.extract_apks)
                .setText(rss.getString(R.string.extracting, fileNameString))
                .setControllable(true)
                .setHideable(false)
                .show();

        Future<?> future = AppExecutors.io().submit(() -> {
            File finalOutput = null;
            try {
                finalOutput = doExtract(ai, antisplit, output, pm.listener(), pm, null);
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
            if (wasSplit && antisplit && signApk && PreferenceManager.getDefaultSharedPreferences(this).getBoolean("autosign", true)) {
                File toSign = finalOutput;
                Runnable signThenFinish = () -> {
                    if (showFinishedDialog) AppExecutors.runOnUiIfAlive(this, showFinishedDialog(toSign.getPath(), null));
                };
                if (preAuth != null) {
                    AppExecutors.runOnUiIfAlive(this, () -> signFilesThen(java.util.Collections.singletonList(toSign), preAuth, signThenFinish));
                } else {
                    AppExecutors.runOnUiIfAlive(this, () -> SignWrapper.requireAuth(this,
                            sw -> signFilesThen(java.util.Collections.singletonList(toSign), sw, signThenFinish)));
                }
            } else if (showFinishedDialog) {
                AppExecutors.runOnUiIfAlive(this, showFinishedDialog(finalOutput.getPath(), null));
            }
        });
        pm.bindFuture(future);
    }

    /** Signs each file in order under one progress dialog, then runs {@code onDone} on the UI thread. */
    private void signFilesThen(List<File> files, SignWrapper sw, Runnable onDone) {
        ProgressManager signPm = new ProgressManager(this, false)
                .setOperation(R.string.signing_card)
                .setCancellable(true)
                .setHideable(false)
                .setProgress(0, 100)
                .show();
        sw.setControl(signPm.control());
        int totalSign = files.size();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                for (int idx = 0; idx < totalSign; idx++) {
                    if (signPm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                    File f = files.get(idx);
                    signPm.setText(getString(R.string.signing, f.getName()));
                    int startPct = (idx * 100) / Math.max(1, totalSign);
                    int endPct = ((idx + 1) * 100) / Math.max(1, totalSign);
                    sw.signApk(f, signPm, startPct, endPct);
                    signPm.setProgress(endPct, 100);
                }
                if (!signPm.isCancelling()) {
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

    private void share(boolean antisplit, List<Integer> itemsToProcess) {
        // Authenticate before merging when the result will be autosigned.
        boolean willSign = antisplit && signApk
                && PreferenceManager.getDefaultSharedPreferences(this).getBoolean("autosign", true);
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
            SignWrapper.requireAuth(this, sw -> startShare(antisplit, itemsToProcess, sw));
        } else {
            startShare(antisplit, itemsToProcess, null);
        }
    }

    private void startShare(boolean antisplit, List<Integer> itemsToProcess, SignWrapper preAuth) {
        ProgressManager pm = new ProgressManager(this, false)
                .setOperation(R.string.share_apk)
                .setText(getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        int totalItems = itemsToProcess.size();
        pm.setProgress(0, Math.max(1, totalItems));
        pm.setItems(0, totalItems);
        ArrayList<Uri> fileUris = new ArrayList<>();
        ArrayList<File> mergedFiles = new ArrayList<>();

        Future<?> shareFuture = AppExecutors.io().submit(() -> {
            String authority = "io.github.abdurazaaqmohammed.MPManager.provider";
            try {
                for (int idx = 0; idx < totalItems; idx++) {
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                    int i = itemsToProcess.get(idx);
                    try {
                        AppInfo ai = getCurrentAdapter().filteredAppInfoList.get(i);
                        pm.setText(ai.name);
                        boolean split = ai.isSplit;

                        if (split) {
                            if (antisplit) {
                                try (ApkBundle bundle = new ApkBundle()) {
                                    bundle.loadApkDirectory(new File(ai.filePath).getParentFile());
                                    MergeUtil.applyPreferredCompression(bundle, APKExtractorActivity.this);
                                    APKLogger logger = pm.getLogger();
                                    try {
                                        bundle.setAPKLogger(loggerWithCheckpoints(logger, pm.listener()));
                                        File merged = MergeUtil.mergeBundle(bundle, APKExtractorActivity.this);
                                        if (pm.isCancelling()) {
                                            if (merged != null) merged.delete();
                                            break;
                                        }
                                        fileUris.add(FileProvider.getUriForFile(this, authority, merged));
                                        mergedFiles.add(merged);
                                    } finally {
                                        logger.close();
                                    }
                                }
                            } else {
                                File[] files = new File(ai.filePath).getParentFile().listFiles();
                                if (files != null) {
                                    for (File f : files) {
                                        if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                                        if (f.isFile() && f.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) {
                                            fileUris.add(FileProvider.getUriForFile(this, authority, f));
                                        }
                                    }
                                }
                            }
                        } else {
                            fileUris.add(FileProvider.getUriForFile(this, authority, new File(ai.filePath)));
                        }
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
            if (!mergedFiles.isEmpty() && signApk && PreferenceManager.getDefaultSharedPreferences(this).getBoolean("autosign", true)) {
                final List<File> toSign = new ArrayList<>(mergedFiles);
                if (preAuth != null) {
                    AppExecutors.runOnUiIfAlive(this, () -> signFilesThen(toSign, preAuth,
                            () -> fireMultipleShareIntent(fileUris)));
                } else {
                    AppExecutors.runOnUiIfAlive(this, () -> SignWrapper.requireAuth(this,
                            sw -> signFilesThen(toSign, sw, () -> fireMultipleShareIntent(fileUris))));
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
                && PreferenceManager.getDefaultSharedPreferences(this).getBoolean("autosign", true)) {
            try {
                willSign = getCurrentAdapter().filteredAppInfoList.get(pos).isSplit;
            } catch (Exception ignored) {
            }
        }
        if (willSign) {
            SignWrapper.requireAuth(this, sw -> startShare(pos, antisplit, sw));
        } else {
            startShare(pos, antisplit, null);
        }
    }

    private void startShare(int pos, boolean antisplit, SignWrapper preAuth) {
        ProgressManager pm = new ProgressManager(this, true)
                .setOperation(R.string.share_apk)
                .setText(getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();

        Future<?> future = AppExecutors.io().submit(() -> {
            ArrayList<Uri> fileUris = new ArrayList<>();
            boolean isMultiple = false;
            final File[] toShare = new File[1];
            boolean split = false;
            try {
                AppInfo ai = getCurrentAdapter().filteredAppInfoList.get(pos);
                split = ai.isSplit;

                if (split) {
                    if (antisplit) {
                        try (ApkBundle bundle = new ApkBundle()) {
                            bundle.loadApkDirectory(new File(ai.filePath).getParentFile());
                            MergeUtil.applyPreferredCompression(bundle, APKExtractorActivity.this);
                            APKLogger logger = pm.getLogger();
                            try {
                                bundle.setAPKLogger(loggerWithCheckpoints(logger, pm.listener()));
                                toShare[0] = MergeUtil.mergeBundle(bundle, APKExtractorActivity.this);
                            } finally {
                                logger.close();
                            }
                        }
                    } else {
                        File[] files = new File(ai.filePath).getParentFile().listFiles();
                        if (files != null) {
                            for (File f : files) {
                                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                                if (f.isFile() && f.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) {
                                    fileUris.add(FileProvider.getUriForFile(this, "io.github.abdurazaaqmohammed.MPManager.provider", f));
                                }
                            }
                        }
                        if (fileUris.size() > 1) {
                            isMultiple = true;
                        } else {
                            toShare[0] = new File(ai.filePath);
                        }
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
            if (merged && signApk && PreferenceManager.getDefaultSharedPreferences(this).getBoolean("autosign", true)) {
                File toSign = toShare[0];
                if (preAuth != null) {
                    AppExecutors.runOnUiIfAlive(this, () -> signFilesThen(java.util.Collections.singletonList(toSign), preAuth,
                            () -> fireSingleShareIntent(fileUris, shareMultiple, toSign)));
                } else {
                    AppExecutors.runOnUiIfAlive(this, () -> SignWrapper.requireAuth(this,
                            sw -> signFilesThen(java.util.Collections.singletonList(toSign), sw,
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
        SharedPreferences.Editor e = getSharedPreferences("set", Context.MODE_PRIVATE).edit()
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