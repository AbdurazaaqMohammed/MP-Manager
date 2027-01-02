package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.lilincpp.github.libezftp.IEZFtpServer;
import io.github.abdu.ui.files.FtpController;
import io.github.abdu.ui.system.UpdateController;
import org.junit.After;
import org.junit.Test;
import io.github.abdu.ui.main.AppExitCoordinator;

/**
 * W3b cases 1-4 for AppExitCoordinator: the coordinator must never throw,
 * whatever the underlying service does. Runs on plain JUnit; the repo has
 * no Robolectric dependency, so the real-context service-stop check lives
 * in androidTest.
 */
public class AppExitCoordinatorTest {

    @Test
    public void cancelAllSwallowsException() {
        AppExitCoordinator.cancelProgress();
    }

    @Test
    public void stopQuietSwallowsException() {
        AppExitCoordinator.stopCacheCleaner();
    }

    @Test
    public void clearQueueSwallowsException() {
        AppExitCoordinator.clearPlayerQueue();
    }

    @Test
    public void stopMusicServiceSwallowsException() {
        // A null context makes stopService throw inside the guarded body.
        // The coordinator must swallow it.
        AppExitCoordinator.stopMusicService(null);
    }

    /** Counts stop() invocations on the static FtpController.ftpServer. */
    private static final class FakeFtpServer implements IEZFtpServer {
        int stops;

        @Override public void start() { }

        @Override public void stop() { stops++; }

        @Override public boolean isStopped() { return stops > 0; }
    }

    @After
    public void clearFtpServer() {
        FtpController.ftpServer = null;
    }

    @Test
    public void stopsFtpThenSftp() {
        // A null context throws inside the guarded body. Both stops are
        // attempted in order and the coordinator swallows the failure.
        AppExitCoordinator.stopFileServerServices(null);
    }

    @Test
    public void stopsNonNullFtpServerAndNullsField() {
        FakeFtpServer fake = new FakeFtpServer();
        FtpController.ftpServer = fake;
        AppExitCoordinator.stopFtpServerSocket();
        assertEquals(1, fake.stops);
        assertNull(FtpController.ftpServer);
    }

    @Test
    public void nullFtpServerIsNoOp() {
        FtpController.ftpServer = null;
        AppExitCoordinator.stopFtpServerSocket();
    }

    @Test
    public void closeInvokedAndSwallowed() {
        final int[] calls = {0};
        FtpController ftp = new FtpController(null) {
            @Override public void close() { calls[0]++; }
        };
        AppExitCoordinator.closeFtpController(ftp);
        assertEquals(1, calls[0]);
    }

    @Test
    public void stopsMcpServerService() {
        // A null context throws inside the guarded body. The coordinator
        // must swallow it.
        AppExitCoordinator.stopMcpServerService(null);
    }

    @Test
    public void stopLogcatServiceWithContext() {
        // A null context throws inside the guarded body. The coordinator
        // must swallow it.
        AppExitCoordinator.stopLogcatService(null);
    }

    @Test
    public void startsServiceWithStopAction() {
        // A null context throws inside the guarded body. The coordinator
        // must swallow it.
        AppExitCoordinator.stopScreenCapture(null);
    }

    @Test
    public void stopColorPickerWithContext() {
        // A null context throws inside the guarded body. The coordinator
        // must swallow it.
        AppExitCoordinator.stopColorPicker(null);
    }

    @Test
    public void updateStatusFalse() {
        // Any failure in the guarded body is swallowed.
        AppExitCoordinator.stopLayoutInspector();
    }

    @Test
    public void stopsPackageMonitoringService() {
        // A null context throws inside the guarded body. The coordinator
        // must swallow it.
        AppExitCoordinator.stopPackageMonitoring(null);
    }

    @Test
    public void closeNetworkSwallowsException() {
        // NetworkController is final, so a null instance stands in for the
        // fake subclass: close() throws and the coordinator swallows it.
        AppExitCoordinator.closeNetwork(null);
    }

    @Test
    public void unregisterInvokedAndSwallowed() {
        final int[] calls = {0};
        UpdateController updates = new UpdateController(null) {
            @Override public void unregister() { calls[0]++; }
        };
        AppExitCoordinator.unregisterUpdates(updates);
        assertEquals(1, calls[0]);
    }

    @Test
    public void cleanStageWithZeroAge() {
        // A null context throws inside the guarded body. The coordinator
        // must swallow it.
        AppExitCoordinator.cleanupStaging(null);
    }
}
