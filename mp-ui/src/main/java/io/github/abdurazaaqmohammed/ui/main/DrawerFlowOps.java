package io.github.abdurazaaqmohammed.ui.main;

import android.Manifest;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.core.view.GravityCompat;

import io.github.abdurazaaqmohammed.ui.system.BatteryMonitorHelper;

import static io.github.abdurazaaqmohammed.util.io.FileUtils.doesNotHaveStoragePerm;

/**
 * W-13 pass 2 (R07): drawer flow and storage-permission launch helpers
 * extracted from MainActivity. Bodies byte-identical; instance access goes
 * through {@code main}.
 */
public final class DrawerFlowOps {
    private DrawerFlowOps() {
    }

    /**
     * Runs a drawer item action immediately. If it launches another Activity,
     * keeps the drawer open behind the transition and closes it silently in
     * {@link #onStop()} instead of animating or snapping the drawer in front
     * of the user before the destination opens.
     */
    static void runFromDrawer(MainActivity main, int drawerGravity, Runnable action) {
        if (action == null) return;
        boolean wasOpen = main.drawerLayout != null && main.drawerLayout.isDrawerOpen(drawerGravity);
        if (!wasOpen) {
            action.run();
            return;
        }
        main.trackingDrawerLaunch = true;
        main.drawerLaunchedActivity = false;
        try {
            action.run();
        } finally {
            main.trackingDrawerLaunch = false;
        }
        if (main.drawerLaunchedActivity) {
            main.pendingBackgroundDrawerClose |= drawerGravity;
        } else {
            closeDrawerByGravity(main, drawerGravity, true);
        }
    }

    static void closeDrawerByGravity(MainActivity main, int gravity, boolean animate) {
        try {
            if ((gravity & GravityCompat.START) == GravityCompat.START) {
                if (main.drawerLayout != null && main.drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    main.drawerLayout.closeDrawer(GravityCompat.START, animate);
                }
                main.isSidebarDrawerOpen = false;
                if (main.sidebar != null) {
                    main.sidebar.setDrawerVisible(false);
                    main.sidebar.exitOrganizeModeIfActive();
                }
            }
            if ((gravity & GravityCompat.END) == GravityCompat.END) {
                if (main.drawerLayout != null && main.drawerLayout.isDrawerOpen(GravityCompat.END)) {
                    main.drawerLayout.closeDrawer(GravityCompat.END, animate);
                }
                main.isRightDrawerOpen = false;
                BatteryMonitorHelper.stopBatteryMonitor(main.handler, main.batteryTicker);
                if (main.rightMenu != null) {
                    main.rightMenu.setDrawerVisible(false);
                    main.rightMenu.exitOrganizeModeIfActive();
                }
            }
        } catch (Exception ignored) {
        }
    }

    static void openSidebarDrawer(MainActivity main) {
        main.pendingBackgroundDrawerClose &= ~GravityCompat.START;
        BookmarksLazyInitOps.ensureSidebarReady(main);
        try {
            main.drawerLayout.openDrawer(GravityCompat.START);
        } catch (Exception ignored) {
        }
        main.isSidebarDrawerOpen = true;
    }

    public static void closeSidebarDrawer(MainActivity main) {
        main.pendingBackgroundDrawerClose &= ~GravityCompat.START;
        closeDrawerByGravity(main, GravityCompat.START, true);
    }

    static void checkStoragePerm(MainActivity main) {
        if (doesNotHaveStoragePerm(main)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                main.startActivityForResult(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + main.getPackageName())), 0);
            } else if (Build.VERSION.SDK_INT > 22) main.requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 0);
        }
    }
}
