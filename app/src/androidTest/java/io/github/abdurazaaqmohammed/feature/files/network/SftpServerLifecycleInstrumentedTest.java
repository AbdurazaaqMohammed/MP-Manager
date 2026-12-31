package io.github.abdurazaaqmohammed.feature.files.network;

import io.github.abdurazaaqmohammed.ui.files.network.SftpServerService;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;

import androidx.core.content.ContextCompat;
import androidx.test.platform.app.InstrumentationRegistry;

import io.github.abdurazaaqmohammed.data.network.sftp.SftpClient;
import io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerConfig;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Exercises the real foreground {@link SftpServerService} from the target context rather than a
 * JVM double: the app's own host key, notification start and async starter thread are all involved.
 *
 * <p>Every share root and port is created for this test class alone. The app-owned host key at
 * {@code filesDir/sftp-host-key} is deliberately never deleted — retaining it is part of what the
 * restart test verifies.
 */
public final class SftpServerLifecycleInstrumentedTest {
    private static final String TAG = "SftpLifecycleTest";
    private static final String USERNAME = "lifecycle";
    private static final String PASSWORD = "lifecycle-password-123";
    private static final long START_TIMEOUT_MS = 30_000;
    private static final long STOP_TIMEOUT_MS = 15_000;

    private Context context;
    private final List<File> ownRoots = new ArrayList<>();
    private final Set<Integer> ownPorts = new HashSet<>();
    private ServerSocket conflictSocket;

    @Before public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    @After public void tearDown() {
        cleanup();
    }

    @Test public void startWaitsForRunningAndServesRealClient() throws Exception {
        SftpServerConfig config = startOnDisposableRoot("start");
        assertTrue("the listener must be reachable while running", !isPortClosed(config.port));
        assertTrue(SftpServerService.isRunning());
        assertEquals("", SftpServerService.getLastError());

        roundTrip(config);
        assertTrue("a client round trip must not stop the service", SftpServerService.isRunning());
    }

    @Test public void stopWaitsForInactiveStateAndClosedSocket() throws Exception {
        SftpServerConfig config = startOnDisposableRoot("stop");
        assertFalse(isPortClosed(config.port));

        stopAndWait(config.port);
        assertEquals("stopped", SftpServerService.getState());
        assertFalse(SftpServerService.isActive());
        assertTrue(isPortClosed(config.port));
    }

    @Test public void restartKeepsTheAppsHostKeyFingerprint() throws Exception {
        SftpServerConfig first = startOnDisposableRoot("fingerprint-first");
        String fingerprint;
        try (SftpClient client = new SftpClient("127.0.0.1", first.port,
                first.username, first.password)) {
            fingerprint = client.hostKeyFingerprint();
            assertFalse("the first connection must learn a fingerprint", fingerprint.isEmpty());
            assertTrue(client.learnedHostKey());
            assertTrue(client.list("/").isEmpty());
        }
        File hostKey = new File(context.getFilesDir(), "sftp-host-key");
        assertTrue("the service must keep its key in app-private storage", hostKey.isFile());
        stopAndWait(first.port);

        SftpServerConfig second = startOnDisposableRoot("fingerprint-second");
        try (SftpClient client = new SftpClient("127.0.0.1", second.port,
                second.username, second.password, fingerprint)) {
            assertFalse("a restarted server must reuse the app host key", client.learnedHostKey());
            assertEquals(fingerprint, client.hostKeyFingerprint());
            assertTrue(client.list("/").isEmpty());
        }
        assertTrue("the test must not remove the app host key", hostKey.isFile());
    }

    @Test public void bindConflictReportsErrorThenRecoversAfterPortIsFreed() throws Exception {
        int port = reservePort();
        File root = disposableRoot("conflict");
        SftpServerConfig config = new SftpServerConfig(port, USERNAME, PASSWORD, root);
        conflictSocket = new ServerSocket(port);
        assertFalse("the blocker must hold the conflicting port", isPortClosed(port));

        ContextCompat.startForegroundService(context, SftpServerService.startIntent(context, config));
        await("bind conflict moves the service to error",
                () -> "error".equals(SftpServerService.getState()), START_TIMEOUT_MS);
        assertFalse(SftpServerService.isActive());
        String error = SftpServerService.getLastError();
        assertTrue("the bind failure must be reported", error != null && !error.isEmpty());

        // failStart() self-stops on the main thread. A second start delivered while that
        // instance is still the owner is ignored, so wait for onDestroy before recovering.
        await("failed service instance released",
                SftpServerLifecycleInstrumentedTest::ownerReleased, STOP_TIMEOUT_MS);

        conflictSocket.close();
        conflictSocket = null;
        await("conflicting port becomes free", () -> isPortClosed(port), STOP_TIMEOUT_MS);

        ContextCompat.startForegroundService(context, SftpServerService.startIntent(context, config));
        await("service recovers on the freed port",
                () -> SftpServerService.isRunning(), START_TIMEOUT_MS);
        assertEquals(port, SftpServerService.getActivePort());
        assertEquals("", SftpServerService.getLastError());
        assertFalse(isPortClosed(port));
        roundTrip(config);
    }

    private SftpServerConfig startOnDisposableRoot(String label) throws Exception {
        int port = reservePort();
        File root = disposableRoot(label);
        SftpServerConfig config = new SftpServerConfig(port, USERNAME, PASSWORD, root);
        ContextCompat.startForegroundService(context, SftpServerService.startIntent(context, config));
        await("service reaches running", () -> SftpServerService.isRunning(), START_TIMEOUT_MS);
        assertEquals(port, SftpServerService.getActivePort());
        assertEquals(USERNAME, SftpServerService.getActiveUsername());
        assertEquals(root.getCanonicalPath(),
                new File(SftpServerService.getActiveRoot()).getCanonicalPath());
        return config;
    }

    private void stopAndWait(int port) {
        context.stopService(new Intent(context, SftpServerService.class));
        await("service becomes inactive after stop",
                () -> !SftpServerService.isActive(), STOP_TIMEOUT_MS);
        // The service can publish "stopped" from onDestroy before the single starter thread has
        // actually closed the listener, so socket closure is awaited independently.
        await("listener socket closes on port " + port, () -> isPortClosed(port), STOP_TIMEOUT_MS);
        await("service instance released after stop",
                SftpServerLifecycleInstrumentedTest::ownerReleased, STOP_TIMEOUT_MS);
    }

    private void roundTrip(SftpServerConfig config) throws IOException {
        try (SftpClient client = new SftpClient("127.0.0.1", config.port,
                config.username, config.password)) {
            assertTrue("a fresh share must be empty", client.list("/").isEmpty());
            client.mkdir("/lifecycle");
            byte[] payload = new byte[4096];
            for (int i = 0; i < payload.length; i++) payload[i] = (byte) (i * 31);
            String path = "/lifecycle/round trip 測試.bin";
            client.upload(path, new ByteArrayInputStream(payload), payload.length);
            assertEquals(payload.length, client.stat(path).size);
            ByteArrayOutputStream downloaded = new ByteArrayOutputStream();
            client.download(path, downloaded);
            assertArrayEquals(payload, downloaded.toByteArray());
            client.delete("/lifecycle", true);
            assertTrue(client.list("/").isEmpty());
        }
    }

    private int reservePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            int port = socket.getLocalPort();
            ownPorts.add(port);
            return port;
        }
    }

    private File disposableRoot(String label) throws IOException {
        File root = Files.createTempDirectory(context.getCacheDir().toPath(),
                "sftp-lifecycle-" + label + "-").toFile();
        ownRoots.add(root);
        return root;
    }

    /** A refused TCP connect means no listener remains on the loopback port. */
    private static boolean isPortClosed(int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 200);
            return false;
        } catch (IOException e) {
            return true;
        }
    }

    /**
     * The service keeps its current instance in a private static field; after a failed start that
     * instance self-stops asynchronously and would swallow a following start intent. Polling this
     * field is the only deterministic way to know a fresh instance will receive the recovery start.
     */
    private static boolean ownerReleased() {
        try {
            Field owner = SftpServerService.class.getDeclaredField("owner");
            owner.setAccessible(true);
            return owner.get(null) == null;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot inspect SftpServerService.owner", e);
        }
    }

    private interface Condition {
        boolean met();
    }

    private static void await(String description, Condition condition, long timeoutMs) {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (!condition.met()) {
            if (SystemClock.uptimeMillis() >= deadline) {
                fail(description + " within " + timeoutMs + " ms (state="
                        + SftpServerService.getState() + ", error="
                        + SftpServerService.getLastError() + ")");
            }
            SystemClock.sleep(50);
        }
    }

    private void cleanup() {
        if (conflictSocket != null) {
            try { conflictSocket.close(); } catch (IOException ignored) {}
            conflictSocket = null;
        }
        if (context != null) {
            context.stopService(new Intent(context, SftpServerService.class));
            try {
                await("service inactive during cleanup",
                        () -> !SftpServerService.isActive(), STOP_TIMEOUT_MS);
                await("service instance released during cleanup",
                        SftpServerLifecycleInstrumentedTest::ownerReleased, STOP_TIMEOUT_MS);
                for (int port : ownPorts) {
                    await("port " + port + " closed during cleanup",
                            () -> isPortClosed(port), STOP_TIMEOUT_MS);
                }
            } catch (AssertionError e) {
                Log.w(TAG, "SFTP service did not settle during cleanup", e);
            }
        }
        // Only the roots created by this class are removed; the app host key is left untouched.
        for (File root : ownRoots) deleteTree(root);
        ownRoots.clear();
        ownPorts.clear();
    }

    private static void deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        if (!file.delete()) Log.w(TAG, "Could not remove test file " + file);
    }
}
