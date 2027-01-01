package io.github.abdurazaaqmohammed.ui.main;

import android.content.Context;
import android.content.Intent;

import io.github.abdurazaaqmohammed.app.UiPortsNetPlayer;
import io.github.abdurazaaqmohammed.mcp.McpServerService;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.codehasan.colorpicker.ServiceState;
import io.github.ratul.topactivity.repository.DataRepository;
import io.github.ratul.topactivity.services.PackageMonitoringService;
import io.github.abdurazaaqmohammed.ui.files.FtpController;
import io.github.abdurazaaqmohammed.ui.files.FtpForegroundService;
import io.github.abdurazaaqmohammed.ui.files.network.NetworkController;
import io.github.abdurazaaqmohammed.ui.files.network.SftpServerService;
import io.github.abdurazaaqmohammed.ui.player.media.MusicService;
import io.github.abdurazaaqmohammed.ui.system.CacheCleaner;
import io.github.abdurazaaqmohammed.ui.system.LogcatService;
import io.github.abdurazaaqmohammed.ui.system.ScreenCaptureService;
import io.github.abdurazaaqmohammed.ui.system.UpdateController;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;

/**
 * App-exit service teardown, moved verbatim from
 * MainActivity.performExitApp
 * (app/src/main/java/io/github/abdurazaaqmohammed/ui/main/MainActivity.java:5795).
 * Every method keeps the origin try/catch so one failing service cannot
 * block the rest of the teardown.
 */
public final class AppExitCoordinator {

    private AppExitCoordinator() {
    }

    /** Runs one teardown step and swallows its failure, per the origin catch. */
    private static void runQuiet(Runnable step) {
        try {
            step.run();
        } catch (Exception ignored) {
        }
    }

    /** Cancels transfers and file operations before the process exits. */
    public static void cancelProgress() {
        runQuiet(ProgressManager::cancelAll);
    }

    /** Stops the background cache cleaner. */
    public static void stopCacheCleaner() {
        runQuiet(CacheCleaner::stopQuiet);
    }

    /** Drops the queued player items and their notification. */
    public static void clearPlayerQueue() {
        runQuiet(() -> UiPortsNetPlayer.playerSession().clearQueue());
    }

    /** Stops the music foreground service. */
    public static void stopMusicService(Context context) {
        runQuiet(() -> context.stopService(new Intent(context, MusicService.class)));
    }

    /** Stops the FTP foreground service and the SFTP server service. */
    public static void stopFileServerServices(Context context) {
        try {
            context.stopService(new Intent(context, FtpForegroundService.class));
            context.stopService(new Intent(context, SftpServerService.class));
        } catch (Exception ignored) {
        }
    }

    /** Stops the FTP server socket and drops the static reference. */
    public static void stopFtpServerSocket() {
        try {
            if (FtpController.ftpServer != null) {
                FtpController.ftpServer.stop();
                FtpController.ftpServer = null;
            }
        } catch (Exception ignored) {
        }
    }

    /** Closes the FTP controller sessions. */
    public static void closeFtpController(FtpController ftp) {
        runQuiet(() -> ftp.close());
    }

    /** Stops the MCP HTTP server foreground service. */
    public static void stopMcpServerService(Context context) {
        runQuiet(() -> context.stopService(new Intent(context, McpServerService.class)));
    }

    /** Stops the logcat capture service. */
    public static void stopLogcatService(Context context) {
        runQuiet(() -> LogcatService.stop(context));
    }

    /** Stops the screen recording foreground service. */
    public static void stopScreenCapture(Context context) {
        runQuiet(() -> context.startService(new Intent(context, ScreenCaptureService.class)
                .setAction(ScreenCaptureService.ACTION_STOP)));
    }

    /** Stops the color picker overlay and media projection. */
    public static void stopColorPicker(Context context) {
        runQuiet(() -> ServiceState.getInstance().stopColorPickerService(context));
    }

    /** Stops the layout inspector polling and hides its notification. */
    public static void stopLayoutInspector() {
        runQuiet(() -> DataRepository.getInstance().updateStatus(false));
    }

    /** Stops the package monitoring foreground service. */
    public static void stopPackageMonitoring(Context context) {
        runQuiet(() -> context.stopService(new Intent(context, PackageMonitoringService.class)));
    }

    /** Closes the remote/SMB/WebDAV sessions and their worker pool. */
    public static void closeNetwork(NetworkController network) {
        runQuiet(() -> network.close());
    }

    /** Unregisters the update controller receivers. */
    public static void unregisterUpdates(UpdateController updates) {
        runQuiet(updates::unregister);
    }

    /** Cleans the staging area. */
    public static void cleanupStaging(Context context) {
        runQuiet(() -> PrivilegeManager.Staging.cleanup(context, 0L));
    }
}
