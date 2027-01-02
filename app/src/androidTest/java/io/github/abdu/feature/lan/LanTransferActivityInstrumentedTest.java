package io.github.abdu.feature.lan;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.widget.TextView;

import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.domain.network.lan.LanReceiverSession;
import io.github.abdu.domain.network.lan.LanTransferPermission;
import io.github.abdu.ui.network.lan.LanTransferActivity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.lan.LanTransferNsd;

/** Real screen/socket lifecycle, with permission decisions and NSD callbacks controlled locally. */
public class LanTransferActivityInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Permission permission = new Permission();
    private final Services services = new Services();
    private final List<Runnable> startups = new ArrayList<>();
    private LanTransferActivity activity;
    private int port;

    @Before public void setUp() throws Exception {
        Context context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        try (ServerSocket free = new ServerSocket(0)) {
            port = free.getLocalPort();
        }
        activity = (LanTransferActivity) instrumentation.startActivitySync(
                new Intent(context, LanTransferActivity.class).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.runOnMainSync(() -> {
            assertEquals("tests exercise the actual target-37 build", 37,
                    activity.getApplicationInfo().targetSdkVersion);
            permission.targetSdk = activity.getApplicationInfo().targetSdkVersion;
            activity.permissionAccess = permission;
            activity.networkServices = services;
            activity.receiverExecutor = startups::add;
            ((TextInputEditText) activity.findViewById(R.id.lanPortInput)).setText(String.valueOf(port));
        });
    }

    @After public void tearDown() throws Exception {
        if (activity != null && !activity.isDestroyed()) {
            instrumentation.runOnMainSync(activity::finish);
            awaitOnMain(() -> activity.isDestroyed(), "activity destruction");
        }
        shutdown().get(5, TimeUnit.SECONDS);
    }

    @Test public void deniedReceiveDiscoverBrowseAndSendNeverStartNetworkWork() {
        int[] actions = {R.id.lanServerSwitch, R.id.lanDiscover, R.id.lanBrowse,
                R.id.lanSendFile, R.id.lanSendText};
        for (int id : actions) {
            instrumentation.runOnMainSync(() -> {
                activity.findViewById(id).performClick();
                assertEquals("no startup before grant", 0, startups.size());
                assertEquals(0, services.advertisements);
                assertEquals(0, services.discoveries.size());
                activity.onLocalNetworkPermissionResult(false);
                MaterialSwitch receive = activity.findViewById(R.id.lanServerSwitch);
                assertFalse(receive.isChecked());
                assertTrue(receive.isEnabled());
                assertEquals(activity.getString(R.string.lan_permission_denied), status());
            });
        }
        assertEquals("each explicit retry can request permission", actions.length, permission.requests);
    }

    @Test public void grantResumesOnlyThePendingDiscoveryOnce() {
        instrumentation.runOnMainSync(() -> {
            activity.discoveryWindowMillis = 60_000;
            activity.findViewById(R.id.lanDiscover).performClick();
            assertEquals(1, permission.requests);
            assertEquals(0, services.discoveries.size());
            permission.granted = true;
            activity.onLocalNetworkPermissionResult(true);
            activity.onLocalNetworkPermissionResult(true);
            assertEquals(1, services.discoveries.size());
            assertEquals(activity.getString(R.string.lan_searching), status());
        });
    }

    @Test public void closingBeforeQueuedStartupPreventsAnyLaterBind() throws Exception {
        AtomicReference<LanReceiverSession> owned = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            permission.granted = true;
            receive().setChecked(true);
            owned.set(server());
            assertNotNull("owned before worker executes", owned.get());
            assertFalse(owned.get().isRunning());
            activity.finish();
        });
        awaitOnMain(() -> activity.isDestroyed(), "activity destruction before startup");
        assertEquals(1, startups.size());
        startups.get(0).run();
        assertFalse(owned.get().isRunning());
        assertEquals(-1, owned.get().port());
        assertEquals(0, services.advertisements);
        assertPortReleased();
    }

    @Test public void grantResumesPendingReceiveOnceAndAdvertisesAfterStartup() throws Exception {
        AtomicReference<LanReceiverSession> owned = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            receive().setChecked(true);
            assertEquals(1, permission.requests);
            assertTrue(startups.isEmpty());
            permission.granted = true;
            activity.onLocalNetworkPermissionResult(true);
            activity.onLocalNetworkPermissionResult(true);
            assertEquals(1, startups.size());
            owned.set(server());
            assertNotNull(owned.get());
            assertFalse(receive().isEnabled());
        });
        startups.get(0).run();
        awaitOnMain(() -> receive().isEnabled(), "receiver startup callback");
        instrumentation.runOnMainSync(() -> {
            assertTrue(receive().isChecked());
            assertTrue(owned.get().isRunning());
            assertSame(owned.get(), server());
            assertEquals(1, services.advertisements);
            assertEquals(activity.getString(R.string.lan_server_running, port),
                    ((TextView) activity.findViewById(R.id.lanServerStatus)).getText().toString());
        });
    }

    @Test public void stopBeforeQueuedStartupCannotReplaceOrCloseTheNextReceiver() throws Exception {
        AtomicReference<LanReceiverSession> stopped = new AtomicReference<>();
        AtomicReference<LanReceiverSession> replacement = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            permission.granted = true;
            receive().setChecked(true);
            stopped.set(server());
            receive().setChecked(false); // Explicit Stop while its startup task is still queued.
            assertFalse("restart waits for terminal close", receive().isEnabled());
            assertSame("shutdown retains ownership", stopped.get(), server());
        });
        awaitOnMain(() -> receive().isEnabled(), "queued receiver closed");
        instrumentation.runOnMainSync(() -> {
            receive().setChecked(true);
            replacement.set(server());
            assertNotSame(stopped.get(), replacement.get());
            assertEquals(2, startups.size());
        });
        startups.get(1).run();
        awaitOnMain(() -> receive().isEnabled(), "replacement startup callback");
        startups.get(0).run(); // Deliberately execute the obsolete startup after its replacement.
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            assertSame(replacement.get(), server());
            assertTrue(replacement.get().isRunning());
            assertFalse(stopped.get().isRunning());
            assertEquals(-1, stopped.get().port());
            assertEquals("only the replacement advertised", 1, services.advertisements);
            assertTrue(receive().isChecked());
            receive().setChecked(false);
            assertFalse(replacement.get().isRunning());
            assertTrue(services.advertisementStopped);
        });
        shutdown().get(5, TimeUnit.SECONDS);
        assertPortReleased();
    }

    @Test public void destroyedBeforePostedOwnershipCallbackStillClosesStartedReceiver() throws Exception {
        AtomicReference<LanReceiverSession> owned = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            permission.granted = true;
            receive().setChecked(true);
            owned.set(server());
            // Hold the main thread until startup has posted its UI callback, then finish.
            // runOnUiIfAlive drops that callback, reproducing the original leak window.
            Thread startup = new Thread(startups.get(0), "lan-instrumented-start");
            startup.start();
            try {
                startup.join(5_000);
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
            assertFalse("startup worker completed", startup.isAlive());
            assertTrue("socket started while its UI callback is queued", owned.get().isRunning());
            assertEquals(0, services.advertisements);
            activity.finish();
        });
        awaitOnMain(() -> activity.isDestroyed(), "activity destruction after startup");
        shutdown().get(5, TimeUnit.SECONDS);
        assertFalse("receiver closed despite dropped callback", owned.get().isRunning());
        assertEquals(0, services.advertisements);
        assertPortReleased();
    }

    @Test public void revocationOnResumeClosesReceiverAdvertisementAndDiscovery() throws Exception {
        AtomicReference<LanReceiverSession> owned = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            permission.granted = true;
            activity.receiverExecutor = Runnable::run;
            activity.discoveryWindowMillis = 60_000;
            receive().setChecked(true);
            owned.set(server());
            assertTrue(owned.get().isRunning());
            assertEquals(1, services.advertisements);
            activity.findViewById(R.id.lanDiscover).performClick();
            permission.granted = false;
            // Same production hook used when returning from the system permission settings.
            activity.onResume();
            assertFalse(receive().isChecked());
            assertFalse("shutdown is asynchronous", receive().isEnabled());
            assertTrue(services.advertisementStopped);
            assertTrue(services.discoveries.get(0).stopped);
            assertEquals(activity.getString(R.string.lan_permission_denied), status());
        });
        awaitOnMain(() -> receive().isEnabled(), "revoked receiver closed");
        assertFalse(owned.get().isRunning());
        assertPortReleased();
    }

    @Test public void noPeerCallbacksStillFinishDiscoveryAndIgnoreLateResults() throws Exception {
        instrumentation.runOnMainSync(() -> {
            permission.granted = true;
            activity.discoveryWindowMillis = 50;
            activity.findViewById(R.id.lanDiscover).performClick();
        });
        awaitOnMain(() -> status().equals(activity.getString(R.string.lan_no_peers)), "empty discovery");
        instrumentation.runOnMainSync(() -> {
            Discovery finished = services.discoveries.get(0);
            assertTrue(finished.stopped);
            finished.listener.onPeer("late", "127.0.0.1", port);
            finished.listener.onError("late failure");
        });
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            assertEquals(activity.getString(R.string.lan_no_peers), status());
            assertTrue(peers().isEmpty());
        });
    }

    @Test public void synchronousDiscoveryErrorCancelsTimeoutAndOldGenerationCannotChangeRetry() throws Exception {
        instrumentation.runOnMainSync(() -> {
            permission.granted = true;
            services.errorOnStart = "controlled discovery failure";
            activity.discoveryWindowMillis = 50;
            activity.findViewById(R.id.lanDiscover).performClick();
        });
        awaitOnMain(() -> status().contains("controlled discovery failure"), "discovery error");
        Thread.sleep(150); // Beyond the configured deadline: error must not become 'no devices'.
        instrumentation.runOnMainSync(() -> {
            assertTrue(services.discoveries.get(0).stopped);
            assertTrue(status().contains("controlled discovery failure"));
            services.errorOnStart = null;
            activity.discoveryWindowMillis = 60_000;
            activity.findViewById(R.id.lanDiscover).performClick();
            Discovery previous = services.discoveries.get(0);
            previous.listener.onPeer("stale", "127.0.0.1", port);
            previous.listener.onError("stale error");
            services.discoveries.get(1).listener.onPeer("current", "127.0.0.2", port);
        });
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            assertEquals(activity.getString(R.string.lan_searching), status());
            assertEquals(1, peers().size());
            assertTrue(peers().containsKey("127.0.0.2:" + port));
            assertFalse(services.discoveries.get(1).stopped);
        });
    }

    private MaterialSwitch receive() { return activity.findViewById(R.id.lanServerSwitch); }

    private String status() {
        return ((TextView) activity.findViewById(R.id.lanSendStatus)).getText().toString();
    }

    private LanReceiverSession server() { return (LanReceiverSession) field("server"); }

    private java.util.Map<?, ?> peers() { return (java.util.Map<?, ?>) field("peers"); }

    private Object field(String name) {
        try {
            Field field = LanTransferActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(activity);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private CompletableFuture<?> shutdown() throws ReflectiveOperationException {
        Field field = LanTransferActivity.class.getDeclaredField("receiverShutdown");
        field.setAccessible(true);
        return (CompletableFuture<?>) field.get(null);
    }

    private void assertPortReleased() throws Exception {
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (true) {
            try (ServerSocket rebound = new ServerSocket(port)) {
                assertEquals(port, rebound.getLocalPort());
                return;
            } catch (java.net.BindException pending) {
                if (SystemClock.uptimeMillis() >= deadline) throw pending;
                Thread.sleep(10);
            }
        }
    }

    private void awaitOnMain(BooleanSupplier condition, String description) throws Exception {
        await(() -> {
            AtomicReference<Boolean> value = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> value.set(condition.getAsBoolean()));
            return value.get();
        }, description);
    }

    private static void await(BooleanSupplier condition, String description) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 5_000;
        while (!condition.getAsBoolean() && SystemClock.uptimeMillis() < deadline) Thread.sleep(10);
        assertTrue(description, condition.getAsBoolean());
    }

    private static final class Permission implements LanTransferActivity.PermissionAccess {
        // Simulate the device boundary, retaining the real app target and production policy.
        // This establishes controlled grant/deny behavior on older test hardware, not API-37 OS enforcement.
        final int deviceSdk = 37;
        int targetSdk = 37;
        boolean granted;
        int requests;
        @Override public boolean isGranted() {
            return LanTransferPermission.hasAccess(deviceSdk, targetSdk, granted);
        }
        @Override public void request() { requests++; }
    }

    private static final class Discovery {
        final LanTransferNsd.DiscoveryListener listener;
        boolean stopped;
        Discovery(LanTransferNsd.DiscoveryListener listener) { this.listener = listener; }
    }

    private static final class Services implements LanTransferActivity.NetworkServices {
        int advertisements;
        boolean advertisementStopped;
        String errorOnStart;
        final List<Discovery> discoveries = new ArrayList<>();

        @Override public LanTransferNsd.Registration register(Context context, String name, int port) {
            advertisements++;
            return () -> advertisementStopped = true;
        }

        @Override public LanTransferNsd.Registration discover(Context context,
                LanTransferNsd.DiscoveryListener listener) {
            Discovery discovery = new Discovery(listener);
            discoveries.add(discovery);
            if (errorOnStart != null) listener.onError(errorOnStart);
            return () -> discovery.stopped = true;
        }
    }
}
