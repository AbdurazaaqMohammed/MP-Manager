package io.github.abdu.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsApkExtract;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.feature.apk.ExtractorIconCache;
import io.github.abdu.ui.apk.InstallPackageAdapter;
import io.github.abdu.domain.apk.extract.ApkSigningConfig;
import io.github.abdu.domain.apk.extract.OperationProgress;
import io.github.abdu.domain.apk.extract.PackageDetails;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.ui.common.base.BaseActivity;
import io.github.abdu.ui.apk.AppRecyclerViewAdapter;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import android.content.Context;
import android.content.res.Resources;
import android.os.Bundle;
import android.os.Handler;
import com.reandroid.apk.APKLogger;
import java.io.File;
import java.util.ArrayList;
import java.util.List;





public class APKExtractorActivity extends BaseActivity {
    final AppRecyclerViewAdapter[] appAdapter = new AppRecyclerViewAdapter[2];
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
    boolean signApk;
    List<PackageDetails> userAppInfoList;
    List<PackageDetails> systemAppInfoList;
    boolean showLaunchActivities;
    boolean loadingApps;
    InstallPackageAdapter packageAdapter;
    boolean loadingPackages;
    boolean packagesTab;

    public static File getAppFolder() { return APKExtractorPortOps.getAppFolder(); }
    public static File getAppFolder(Context context) { return APKExtractorPortOps.getAppFolder(context); }
    public static String formatDate(long millis, String pattern) { return APKExtractorPortOps.formatDate(millis, pattern); }

    private void handleBack() { APKExtractorNavOps.handleBack(this); }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        APKExtractorSetupOps.onCreate(this, savedInstanceState);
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

    public Runnable showFinishedDialog(String outputPath) { return APKExtractorNavOps.showFinishedDialog(this, outputPath); }
    public Runnable showFinishedDialog(String outputPath, ProgressManager pm) { return APKExtractorNavOps.showFinishedDialog(this, outputPath, pm); }



    void reloadListView() { APKExtractorAppListOps.reloadListView(this); }
    private void refreshApps() { APKExtractorAppListOps.refreshApps(this); }



    public static final class AppActions {
        public final List<String> displayList = new ArrayList<>();
        public final List<Integer> iconList = new ArrayList<>();
        public final List<Integer> actionIds = new ArrayList<>();
    }



    void feedback(CharSequence message) { APKExtractorAppActionOps.feedback(this, message); }

    void executeRootAction(String actionName, RootRunnable action, String packageName) { APKExtractorAppActionOps.executeRootAction(this, actionName, action, packageName); }

    public interface RootRunnable {
        void run() throws Exception;
    }

    interface ElevatedOp {
        void run(String packageName) throws Exception;
    }






    private void confirmBatchUninstall(List<PackageDetails> targets) { APKExtractorAppActionOps.confirmBatchUninstall(this, targets); }





    public final ExtractorIconCache iconCache = new ExtractorIconCache();


    public void extract(int pos, boolean antisplit, boolean showFinishedDialog) { APKExtractorExtractOps.extract(this, pos, antisplit, showFinishedDialog); }

    /** Output filename for an extraction, shared by the batch and single paths. */
    String buildExtractFileName(PackageDetails ai, boolean antisplit) {
        return UiPortsApkExtract.apkExtractOperations().buildExtractFileName(
                ai.name, ai.packageName, ai.versionName, ai.isSplit, antisplit, saveWithPkgName);
    }


    private OperationProgress operationProgress(ProgressManager pm, boolean forwardMessages) { return operationProgress(pm, forwardMessages, false, false); }

    private OperationProgress operationProgress(ProgressManager pm, boolean forwardMessages, boolean reportBytes) { return operationProgress(pm, forwardMessages, reportBytes, false); }

    private OperationProgress operationProgress(ProgressManager pm, boolean forwardMessages,
                                                boolean reportBytes, boolean formatExtracting) {
        return APKExtractorExtractOps.operationProgress(this, pm, forwardMessages, reportBytes, formatExtracting);
    }







    OperationProgress controlProgress(ProgressManager signPm) {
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

    OperationProgress signingProgress(ProgressManager signPm) {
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

    interface SigningConfigCallback {
        void onAuthenticated(ApkSigningConfig config);
    }

    private void requireSigningAuth(SigningConfigCallback callback) { APKExtractorSigningAuthOps.requireSigningAuth(this, callback); }

    private void requireSigningAuth(SigningConfigCallback callback, Runnable onAbandoned) { APKExtractorSigningAuthOps.requireSigningAuth(this, callback, onAbandoned); }





    private void share(boolean antisplit, List<Integer> itemsToProcess) { APKExtractorShareOps.share(this, antisplit, itemsToProcess); }

    private void startShare(boolean antisplit, List<Integer> itemsToProcess, ApkSigningConfig preAuth) { APKExtractorShareOps.startShare(this, antisplit, itemsToProcess, preAuth); }


    public void share(int pos, boolean antisplit) { APKExtractorShareOps.share(this, pos, antisplit); }

    private void startShare(int pos, boolean antisplit, ApkSigningConfig preAuth) { APKExtractorShareOps.startShare(this, pos, antisplit, preAuth); }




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
        UiStorePort.Store.Editor e = UiPortsPrefs.uiStore().open("set").edit()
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
    private AppRecyclerViewAdapter getCurrentAdapter() { return APKExtractorAdapterOps.getCurrentAdapter(this); }
}
