package io.github.abdurazaaqmohammed.domain.network.lan;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.feature.lan.LanTransferNsd;
import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.TextView;

import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.network.lan.LanTransferPermission;
import io.github.abdurazaaqmohammed.domain.network.lan.LanTransferProtocol;
import io.github.abdurazaaqmohammed.domain.network.lan.LanTransferServer;
import io.github.abdurazaaqmohammed.ui.network.lan.LanTransferActivity;

/** A held commit must delay terminal close without ever delaying Android's main looper. */
public final class LanTransferShutdownInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<LanTransferActivity> launched = new ArrayList<>();
    private final AtomicInteger creations = new AtomicInteger();
    private final CountDownLatch publicationEntered = new CountDownLatch(1);
    private final CountDownLatch allowPublication = new CountDownLatch(1);
    private Context context;
    private File root;
    private int port;
    private volatile boolean granted = true;
    private LanTransferServer receiver;
    private LanTransferActivity activity;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        if (Build.VERSION.SDK_INT >= 37 && context.checkSelfPermission(LanTransferPermission.NAME)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            instrumentation.getUiAutomation().grantRuntimePermission(context.getPackageName(), LanTransferPermission.NAME);
        }
        root = Files.createTempDirectory(context.getCacheDir().toPath(), "lan-shutdown-").toFile();
        try (ServerSocket free = new ServerSocket(0)) { port = free.getLocalPort(); }
        launch();
    }

    @After public void tearDown() throws Exception {
        // Release before touching the main looper so the regression also fails cleanly
        // against the old synchronous close, rather than hanging instrumentation.
        allowPublication.countDown();
        for (LanTransferActivity launchedActivity : launched) {
            if (!launchedActivity.isDestroyed()) instrumentation.runOnMainSync(launchedActivity::finish);
        }
        instrumentation.waitForIdleSync();
        shutdown().get(10, TimeUnit.SECONDS);
        if (receiver != null) receiver.close();
        if (root != null) deleteTree(root);
    }

    @Test public void stopDuringFallbackPublicationKeepsMainResponsiveAndGatesRestart() throws Exception {
        heldPublication(StopAction.SWITCH);
    }

    @Test public void destructionDuringFallbackPublicationKeepsMainResponsiveAndGatesNextScreen() throws Exception {
        heldPublication(StopAction.DESTROY);
    }

    @Test public void permissionRevocationDuringFallbackPublicationKeepsMainResponsive() throws Exception {
        heldPublication(StopAction.REVOKE);
    }

    private void heldPublication(StopAction action) throws Exception {
        instrumentation.runOnMainSync(() -> receive(activity).setChecked(true));
        awaitOnMain(() -> receive(activity).isEnabled() && receive(activity).isChecked(), "receiver starts");
        assertNotNull(receiver);
        LanTransferServer original = receiver;
        byte[] payload = new byte[128 * 1024 + 1];
        Arrays.fill(payload, (byte) 79);
        File saved = new File(root, "held.bin");
        try (Socket peer = new Socket()) {
            peer.connect(new InetSocketAddress("127.0.0.1", port), 2_000);
            peer.setSoTimeout(3_000);
            peer.getOutputStream().write(("POST " + LanTransferProtocol.API_PREFIX
                    + "/upload?name=held.bin HTTP/1.1\r\nHost: localhost\r\nContent-Length: " + payload.length
                    + "\r\n" + LanTransferProtocol.PIN_HEADER + ": " + original.pin() + "\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            peer.getOutputStream().write(payload);
            peer.getOutputStream().flush();
            assertTrue("commit holds the lifecycle monitor", publicationEntered.await(5, TimeUnit.SECONDS));

            CountDownLatch heartbeat = new CountDownLatch(1);
            LanTransferActivity stopping = activity;
            Application application = stopping.getApplication();
            Application.ActivityLifecycleCallbacks destroyed = new DestroyedHeartbeat(stopping, heartbeat);
            if (action == StopAction.DESTROY) application.registerActivityLifecycleCallbacks(destroyed);
            try {
                // Never runOnMainSync here: the heartbeat has a bounded wait and the
                // finally releases publication even if synchronous close regresses.
                main.post(() -> {
                    if (action == StopAction.DESTROY) stopping.finish();
                    else {
                        if (action == StopAction.REVOKE) {
                            granted = false;
                            stopping.onResume();
                        } else receive(stopping).setChecked(false);
                        main.post(heartbeat::countDown);
                    }
                });
                assertTrue("main looper must process a heartbeat while publication is held",
                        heartbeat.await(2, TimeUnit.SECONDS));
                assertFalse("cancellation is signalled without the commit monitor", original.isRunning());
                assertFalse("terminal close still waits for publication", shutdown().isDone());
                assertFalse(saved.exists());
                if (action != StopAction.DESTROY) assertStopping(stopping);

                // A separate screen must also respect ownership of the closing receiver.
                granted = true;
                launch();
                assertStopping(activity);
                instrumentation.runOnMainSync(() -> receive(activity).setChecked(true));
                assertStopping(activity);
                assertEquals("no restart may be created during close", 1, creations.get());

                allowPublication.countDown();
                shutdown().get(10, TimeUnit.SECONDS);
                awaitOnMain(() -> receive(activity).isEnabled(), "terminal close enables a new receiver");
                assertArrayEquals("admitted fallback finishes before terminal close", payload,
                        Files.readAllBytes(saved.toPath()));
                try (ServerSocket rebound = new ServerSocket(port)) { assertEquals(port, rebound.getLocalPort()); }
                assertArrayEquals("bytes stay stable after close", payload, Files.readAllBytes(saved.toPath()));
                instrumentation.runOnMainSync(() -> receive(activity).setChecked(true));
                awaitOnMain(() -> receive(activity).isEnabled() && receive(activity).isChecked(), "restart after close");
                assertEquals(2, creations.get());
            } finally {
                allowPublication.countDown();
                if (action == StopAction.DESTROY) application.unregisterActivityLifecycleCallbacks(destroyed);
            }
        }
    }

    private void launch() {
        // MULTIPLE_TASK: a plain NEW_TASK reuses the still-resumed stopping screen's
        // task (standard launchMode, same affinity) without creating a new instance,
        // so startActivitySync would wait 45s for a creation that never happens.
        activity = (LanTransferActivity) instrumentation.startActivitySync(new Intent(context, LanTransferActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
        launched.add(activity);
        instrumentation.runOnMainSync(() -> {
            activity.permissionAccess = new LanTransferActivity.PermissionAccess() {
                @Override public boolean isGranted() { return granted; }
                @Override public void request() { throw new AssertionError("permission already controlled"); }
            };
            activity.networkServices = new LanTransferActivity.NetworkServices() {
                @Override public LanTransferNsd.Registration register(Context ignored, String name, int boundPort) {
                    return () -> {};
                }
                @Override public LanTransferNsd.Registration discover(Context ignored, LanTransferNsd.DiscoveryListener listener) {
                    return () -> {};
                }
            };
            LanTransferTestPort.install(activity, (directory, name, pin, requestedPort) -> {
                creations.incrementAndGet();
                receiver = new LanTransferServer(root, name, pin, requestedPort, (target, source) -> {
                    // Hold the production commit monitor at the forced-copy boundary.
                    // After release the real CREATE_NEW fallback copies all payload bytes.
                    publicationEntered.countDown();
                    try {
                        if (!allowPublication.await(15, TimeUnit.SECONDS)) throw new IOException("Publication not released");
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new IOException(interrupted);
                    }
                    throw new UnsupportedOperationException("Force actual exclusive-copy fallback");
                });
                return receiver;
            });
            ((TextInputEditText) activity.findViewById(R.id.lanPortInput)).setText(String.valueOf(port));
        });
        instrumentation.waitForIdleSync();
    }

    private void assertStopping(LanTransferActivity screen) {
        instrumentation.runOnMainSync(() -> {
            assertFalse("Receive remains off", receive(screen).isChecked());
            assertFalse("Receive cannot restart while close is pending", receive(screen).isEnabled());
            assertEquals(screen.getString(R.string.lan_server_stopping),
                    ((TextView) screen.findViewById(R.id.lanServerStatus)).getText().toString());
        });
    }

    private static MaterialSwitch receive(LanTransferActivity screen) { return screen.findViewById(R.id.lanServerSwitch); }

    private static CompletableFuture<?> shutdown() throws ReflectiveOperationException {
        Field field = LanTransferActivity.class.getDeclaredField("receiverShutdown");
        field.setAccessible(true);
        return (CompletableFuture<?>) field.get(null);
    }

    private void awaitOnMain(BooleanSupplier condition, String description) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 5_000;
        AtomicReference<Boolean> ready = new AtomicReference<>(false);
        do {
            instrumentation.runOnMainSync(() -> ready.set(condition.getAsBoolean()));
            if (ready.get()) return;
            Thread.sleep(10);
        } while (SystemClock.uptimeMillis() < deadline);
        assertTrue(description, ready.get());
    }

    private enum StopAction { SWITCH, DESTROY, REVOKE }

    private final class DestroyedHeartbeat implements Application.ActivityLifecycleCallbacks {
        private final Activity target;
        private final CountDownLatch heartbeat;
        DestroyedHeartbeat(Activity target, CountDownLatch heartbeat) { this.target = target; this.heartbeat = heartbeat; }
        @Override public void onActivityDestroyed(Activity destroyed) {
            if (destroyed == target) main.post(heartbeat::countDown);
        }
        @Override public void onActivityCreated(Activity ignored, Bundle state) {}
        @Override public void onActivityStarted(Activity ignored) {}
        @Override public void onActivityResumed(Activity ignored) {}
        @Override public void onActivityPaused(Activity ignored) {}
        @Override public void onActivityStopped(Activity ignored) {}
        @Override public void onActivitySaveInstanceState(Activity ignored, Bundle state) {}
    }

    private static void deleteTree(File file) throws IOException {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        Files.deleteIfExists(file.toPath());
    }
}
