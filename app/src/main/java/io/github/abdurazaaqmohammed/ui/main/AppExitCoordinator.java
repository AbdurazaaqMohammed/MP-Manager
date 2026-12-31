package io.github.abdurazaaqmohammed.ui.main;

import android.content.Context;
import android.content.Intent;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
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

    /** Cancels transfers and file operations before the process exits. */
    public static void cancelProgress() {
        try {
            ProgressManager.cancelAll();
        } catch (Exception ignored) {
        }
    }

    /** Stops the background cache cleaner. */
    public static void stopCacheCleaner() {
        try {
            CacheCleaner.stopQuiet();
        } catch (Exception ignored) {
        }
    }

    /** Drops the queued player items and their notification. */
    public static void clearPlayerQueue() {
        try {
            ServiceLocator.get().playerSession().clearQueue();
        } catch (Exception ignored) {
        }
    }

    /** Stops the music foreground service. */
    public static void stopMusicService(Context context) {
        try {
            context.stopService(new Intent(context, MusicService.class));
        } catch (Exception ignored) {
        }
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
        try {
            ftp.close();
        } catch (Exception ignored) {
        }
    }

    /** Stops the MCP HTTP server foreground service. */
    public static void stopMcpServerService(Context context) {
        try {
            context.stopService(new Intent(context, McpServerService.class));
        } catch (Exception ignored) {
        }
    }

    /** Stops the logcat capture service. */
    public static void stopLogcatService(Context context) {
        try {
            LogcatService.stop(context);
        } catch (Exception ignored) {
        }
    }

    /** Stops the screen recording foreground service. */
    public static void stopScreenCapture(Context context) {
        try {
            context.startService(new Intent(context, ScreenCaptureService.class)
                    .setAction(ScreenCaptureService.ACTION_STOP));
        } catch (Exception ignored) {
        }
    }

    /** Stops the color picker overlay and media projection. */
    public static void stopColorPicker(Context context) {
        try {
            ServiceState.getInstance().stopColorPickerService(context);
        } catch (Exception ignored) {
        }
    }

    /** Stops the layout inspector polling and hides its notification. */
    public static void stopLayoutInspector() {
        try {
            DataRepository.getInstance().updateStatus(false);
        } catch (Exception ignored) {
        }
    }

    /** Stops the package monitoring foreground service. */
    public static void stopPackageMonitoring(Context context) {
        try {
            context.stopService(new Intent(context, PackageMonitoringService.class));
        } catch (Exception ignored) {
        }
    }

    /** Closes the remote/SMB/WebDAV sessions and their worker pool. */
    public static void closeNetwork(NetworkController network) {
        try {
            network.close();
        } catch (Exception ignored) {
        }
    }

    /** Unregisters the update controller receivers. */
    public static void unregisterUpdates(UpdateController updates) {
        try {
            updates.unregister();
        } catch (Exception ignored) {
        }
    }

    /** Cleans the staging area. */
    public static void cleanupStaging(Context context) {
        try {
            PrivilegeManager.Staging.cleanup(context, 0L);
        } catch (Exception ignored) {
        }
    }
}
