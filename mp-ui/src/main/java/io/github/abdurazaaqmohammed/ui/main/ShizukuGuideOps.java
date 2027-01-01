package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.File;

/**
 * W-13 pass 1 (R36): Shizuku guide dialog and root listing probe extracted
 * from MainActivity. Bodies byte-identical; instance access goes through
 * {@code main}.
 */
final class ShizukuGuideOps {
    private ShizukuGuideOps() {
    }

    static boolean canListViaRoot(MainActivity main, File folder) {
        try {
            return PrivilegeManager.Files.fileOpsOn(main) && folder != null && PrivilegeManager.Files.exists(main, folder.getAbsolutePath());
        } catch (Exception e) {
            return false;
        }
    }

    /** Nudge to install/start/grant Shizuku when the user hits an Android/data folder without it. */
    static void showShizukuGuideOnce(MainActivity main, File folder, boolean pane1) {
        ShellSession session = PrivilegeManager.shizukuExplicit();
        boolean installed = session.isInstalled(main);
        String message;
        int positiveLabel;
        Runnable onPositive;
        if (!installed) {
            message = main.rss.getString(R.string.shizuku_needed);
            positiveLabel = R.string.shizuku_install;
            onPositive = () -> session.openShizukuApp(main);
        } else if (!session.isAvailable()) {
            message = main.rss.getString(R.string.shizuku_not_running_hint);
            positiveLabel = R.string.shizuku_open;
            onPositive = () -> session.openShizukuApp(main);
        } else {
            message = main.rss.getString(R.string.shizuku_needed);
            positiveLabel = R.string.shizuku_grant;
            onPositive = () -> session.requestPermission();
        }
        // Once the binder arrives (user started Shizuku / granted), reload this folder automatically.
        session.onBinderReceived(() -> AppExecutors.runOnUiIfAlive(main, () -> {
            if (session.isGranted()) main.loadFolderInPane(folder, pane1, false);
        }));
        DialogUtil.showStyled(BaseDialog.builder(main)
                .setTitle(R.string.shizuku_mode)
                .setMessage(message)
                .setPositiveButton(positiveLabel, (d, w) -> onPositive.run())
                .setNegativeButton(android.R.string.cancel, null));
    }
}