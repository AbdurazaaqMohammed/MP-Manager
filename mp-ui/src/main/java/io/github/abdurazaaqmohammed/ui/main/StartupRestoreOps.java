package io.github.abdurazaaqmohammed.ui.main;

import android.os.Bundle;
import android.text.TextUtils;

import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.main.StartupFolderRules;
import io.github.abdurazaaqmohammed.domain.main.StartupRestoreRules;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

import java.io.File;

/**
 * W-13 pass 2 (R18): startup folder resolution and pane restore extracted
 * from MainActivity. Bodies byte-identical; instance access via {@code main}.
 */
final class StartupRestoreOps {
    private StartupRestoreOps() {
    }

    static File resolveStartupFolder(MainActivity main, boolean pane1, File home) {
        try {
            String startupMode = main.uiPrefs().startupMode(pane1);
            String saved = UiPortsPrefs.appSettingsPrefs()
                    .getString(pane1 ? "last_path_1" : "last_path_2", null);
            boolean savedUsable = io.github.abdurazaaqmohammed.domain.main.StartupFolderRules.MODE_LAST
                    .equals(startupMode) && !TextUtils.isEmpty(saved)
                    && (new File(saved).isDirectory() || PrivilegeManager.Files.exists(main, saved));
            String chosen = StartupFolderRules.defaultInstance
                    .resolveStartupPath(startupMode, saved, savedUsable,
                            home != null ? home.getAbsolutePath() : null);
            return chosen != null ? new File(chosen) : home;
        } catch (Exception ignored) {
        }
        return home;
    }

    /**
     * Restores both panes after a configuration recreation (rotation, multi-window,
     * night-mode change). Returns true when at least one pane was restored, so the
     * caller can skip the default startup-folder load that would drop the user
     * back at the home directory and cancel in-progress dialogs.
     */
    static boolean restorePanesFromSavedState(MainActivity main, Bundle saved) {
        boolean ok = false;
        try {
            int last = saved.getInt("last_pane", main.lastPaneSelected);
            if (StartupRestoreRules.defaultInstance.isValidLastPane(last)) main.lastPaneSelected = last;
        } catch (Exception ignored) {
        }
        try {
            String p1 = saved.getString("pane1_path", null);
            if (!TextUtils.isEmpty(p1)) {
                File f1 = new File(p1);
                if (saved.getBoolean("pane1_in_zip", false)) {
                    String zp = saved.getString("pane1_zip_path", "");
                    if (f1.isFile()) {
                        main.loadZipFolderInPane(f1, zp == null ? "" : zp, true, false);
                        ok = true;
                    } else main.loadFolderInPane(resolveStartupFolder(main, true, main.homeDir1), true, false);
                } else if (f1.isDirectory() || f1.getAbsolutePath().equals("/") || PrivilegeManager.Files.exists(main, p1)) {
                    main.loadFolderInPane(f1, true, false);
                    ok = true;
                } else main.loadFolderInPane(resolveStartupFolder(main, true, main.homeDir1), true, false);
            } else {
                main.initialPane1Loaded = true;
            }
        } catch (Exception ignored) {
            main.initialPane1Loaded = true;
        }
        try {
            String p2 = saved.getString("pane2_path", null);
            if (!TextUtils.isEmpty(p2)) {
                File f2 = new File(p2);
                if (saved.getBoolean("pane2_in_zip", false)) {
                    String zp = saved.getString("pane2_zip_path", "");
                    if (f2.isFile()) {
                        main.loadZipFolderInPane(f2, zp == null ? "" : zp, false, false);
                        ok = true;
                    } else main.loadFolderInPane(resolveStartupFolder(main, false, main.homeDir2), false, false);
                } else if (f2.isDirectory() || f2.getAbsolutePath().equals("/") || PrivilegeManager.Files.exists(main, p2)) {
                    main.loadFolderInPane(f2, false, false);
                    ok = true;
                } else main.loadFolderInPane(resolveStartupFolder(main, false, main.homeDir2), false, false);
            } else {
                main.initialPane2Loaded = true;
            }
        } catch (Exception ignored) {
            main.initialPane2Loaded = true;
        }
        try {
            main.paneStateOps.setCurrentPane(main.lastPaneSelected);
        } catch (Exception ignored) {
        }
        if (!ok) {
            main.initialPane1Loaded = false;
            main.initialPane2Loaded = false;
        }
        return ok;
    }
}
