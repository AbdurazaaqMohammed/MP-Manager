// ArscEditorPlusActivity boot and restore flow. Bodies move verbatim from ArscEditorPlusActivity.
package io.github.abdu.ui.apk;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;

import io.github.abdu.feature.apk.ApkEditorSwitchTargets;
import io.github.abdu.util.misc.AppExecutors;

import java.io.File;

public final class ArscPlusLifecycleOps {

    private ArscPlusLifecycleOps() {
    }

    public static void onCreate(ArscEditorPlusActivity host, Bundle savedInstanceState) {
        // Restore the strings filter from the last session so it applies to
        // the freshly loaded strings, not only after re-opening the dialog.
        SharedPreferences bootPrefs = host.getSharedPreferences("search_prefs", host.MODE_PRIVATE);
        host.stringsFilterQuery = bootPrefs.getString("arsc_strings_filter_query", host.stringsFilterQuery);
        host.stringsMatchCase = bootPrefs.getBoolean("arsc_strings_filter_case", host.stringsMatchCase);
        host.stringsRegex = bootPrefs.getBoolean("arsc_strings_filter_regex", host.stringsRegex);
        host.stringsExact = bootPrefs.getBoolean("arsc_strings_filter_exact", host.stringsExact);
        host.mode = host.getIntent().getStringExtra("arscMode");
        if (host.mode == null) host.mode = host.MODE_PLUS;
        String path = host.getIntent().getStringExtra("path");
        String apkPath = host.getIntent().getStringExtra("apkPath");
        String entryPath = host.getIntent().getStringExtra("zipEntryPath");
        host.sourceFilePath = host.getIntent().getStringExtra("sourceFilePath");
        if (path == null) {
            host.finish();
            return;
        }
        String name = new File(path).getName();
        ArscPlusChromeOps.buildShell(host, name);
        ArscEditorPlusActivity.ParkedArscPlusState parked = host.takeParkedStateCompat();
        if (parked != null && parked.data != null) {
            host.data = parked.data;
            host.dirty = parked.dirty;
            host.batchRemove = parked.batchRemove;
            host.savedThisSession = parked.savedThisSession;
            if (parked.lastSearchQuery != null) host.lastSearchQuery = parked.lastSearchQuery;
            if (parked.lastSearchType != null) host.lastSearchType = parked.lastSearchType;
            if (parked.lastSearchPath != null) host.lastSearchPath = parked.lastSearchPath;
            host.lastSearchSubfolders = parked.lastSearchSubfolders;
            host.lastMatchCase = parked.lastMatchCase;
            host.lastIsRegex = parked.lastIsRegex;
            if (parked.stringsFilterQuery != null) host.stringsFilterQuery = parked.stringsFilterQuery;
            host.stringsMatchCase = parked.stringsMatchCase;
            host.stringsRegex = parked.stringsRegex;
            host.stringsExact = parked.stringsExact;
            if (host.dirty) ArscPlusDocLifecycleOps.markDirty(host);
            else host.toolbar.setSubtitle(name);
            ArscPlusDocLifecycleOps.rebuildTree(host);
            ArscPlusStringIoOps.refreshStrings(host);
            host.historyAdapter.refresh();
            if (host.pager != null && parked.selectedTab >= 0) {
                host.pager.setCurrentItem(parked.selectedTab, false);
            }
        } else {
            ArscPlusDocLifecycleOps.loadAsync(host, new File(path), apkPath == null ? null : new File(apkPath), entryPath);
        }
        final File initialArscFile = new File(path);
        final File initialApkFile = (host.data != null && host.data.apkFile() != null)
                ? host.data.apkFile()
                : (apkPath == null ? null : new File(apkPath));
        final Intent launchIntent = host.getIntent();
        AppExecutors.io().execute(() -> {
            ApkEditorSwitchTargets.Target target = ApkEditorSwitcher.resolveDexFromArsc(
                    launchIntent, initialArscFile, initialApkFile);
            if (target != null) {
                AppExecutors.runOnUiIfAlive(host, () -> ArscPlusChromeOps.enableDexSwitchDrawer(host, target));
            }
        });
    }
}
