package io.github.abdurazaaqmohammed.ui.files;

import android.view.View;
import android.widget.TextView;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.files.CacheCleanupRules;
import io.github.abdurazaaqmohammed.domain.settings.BackupIntervalRules;
import io.github.abdurazaaqmohammed.feature.files.SettingsHost;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.io.InstallStagingCleanup;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.text.FileSize;

import java.io.File;

/** Clear-cache card for the settings other page. */
final class SettingsCacheOps {

    private SettingsCacheOps() {
    }

    static void setupClearCache(BaseActivity activity, SettingsHost host, SettingsController.ViewFinder root) {
        View btnClear = root.findViewById(R.id.btnClearCache);
        TextView cacheDesc = root.findViewById(R.id.cacheSizeText);
        if (btnClear == null) return;

        updateCacheSizeDisplay(activity, cacheDesc);

        btnClear.setOnClickListener(v -> {
            AppExecutors.io().execute(() -> {
                long totalBytes = calculateTotalCacheBytes(activity);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (totalBytes <= 0) {
                        MpFeedback.show(activity, activity.getString(R.string.clear_cache_empty), null);
                        return;
                    }
                    String formatted = FileSize.getHumanReadableFileSize(totalBytes);
                    DialogUtil.showStyled(BaseDialog.builder(activity)
                            .setTitle(R.string.clear_cache_confirm_title)
                            .setMessage(activity.getString(R.string.clear_cache_confirm_msg, formatted))
                            .setPositiveButton(R.string.clear_cache, (dialog, which) -> performClearCache(activity, host, cacheDesc))
                            .setNegativeButton(android.R.string.cancel, null));
                });
            });
        });
    }

    static void updateCacheSizeDisplay(BaseActivity activity, TextView cacheDesc) {
        if (cacheDesc == null) return;
        AppExecutors.io().execute(() -> {
            long totalBytes = calculateTotalCacheBytes(activity);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (totalBytes > 0) {
                    cacheDesc.setText(activity.getString(R.string.clear_cache_desc) + " (" + FileSize.getHumanReadableFileSize(totalBytes) + ")");
                } else {
                    cacheDesc.setText(R.string.clear_cache_desc);
                }
            });
        });
    }

    static long calculateTotalCacheBytes(BaseActivity activity) {
        long total = 0L;
        try {
            File internal = activity.getCacheDir();
            if (internal != null && internal.exists()) total += getCleanableDirectorySize(internal);
            File external = activity.getExternalCacheDir();
            if (external != null && external.exists()) total += getCleanableDirectorySize(external);
        } catch (Exception ignored) {
        }
        return total;
    }

    /**
     * Delegates to {@link CacheCleanupRules#isProtectedCacheItem(File)}.
     * The protection list lives in the domain layer.
     */
    static boolean isProtectedCacheItem(File file) {
        return CacheCleanupRules.defaultInstance.isProtectedCacheItem(file);
    }
    static long getCleanableDirectorySize(File dir) {
        return CacheCleanupRules.defaultInstance.getCleanableDirectorySize(dir);
    }
    static void deleteCleanableDirContents(File dir) {
        CacheCleanupRules.defaultInstance.deleteCleanableDirContents(dir);
    }
    static void performClearCache(BaseActivity activity, SettingsHost host, TextView cacheDesc) {
        AppExecutors.io().execute(() -> {
            long before = calculateTotalCacheBytes(activity);
            try {
                deleteCleanableDirContents(activity.getCacheDir());
                deleteCleanableDirContents(activity.getExternalCacheDir());
                ArchiveStagingStore.pruneMissingFromDisk();
                InstallStagingCleanup.sweepAppStaging(activity);
                InstallStagingCleanup.sweepShellTmp(activity);
            } catch (Exception ignored) {
            }
            long after = calculateTotalCacheBytes(activity);
            long freed = BackupIntervalRules.defaultInstance.clampFreedBytes(before, after);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                String freedStr = FileSize.getHumanReadableFileSize(freed > 0 ? freed : before);
                MpFeedback.show(activity, activity.getString(R.string.clear_cache_success, freedStr), null);
                updateCacheSizeDisplay(activity, cacheDesc);
                if (host == activity) {
                    host.updateArchiveSaveButtons();
                }
            });
        });
    }
}
