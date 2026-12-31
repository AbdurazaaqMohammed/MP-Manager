package io.github.abdurazaaqmohammed.feature.httpserv;

import io.github.abdurazaaqmohammed.ui.network.http.HttpFileServerService;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.checkbox.MaterialCheckBox;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.network.http.HttpFileServerActivity;

/** Real form -> foreground service -> HTTP socket acceptance; no server or service doubles. */
public final class HttpFileServerActivityInstrumentedTest {
    private static final String PIN = "482913";
    private static final byte[] ORIGINAL = "original cache fixture".getBytes(StandardCharsets.UTF_8);
    private static final byte[] REPLACEMENT = "explicitly allowed replacement".getBytes(StandardCharsets.UTF_8);
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final List<HttpFileServerActivity> launched = new ArrayList<>();
    private Context context;
    private SharedPreferences preferences;
    private Map<String, ?> preferencesBefore;
    private File root;
    private File fixture;
    private File defaultRoot;
    private boolean defaultRootExisted;
    private boolean ownsService;
    private HttpFileServerActivity activity;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        assertFalse("Do not replace an existing HTTP session", HttpFileServerService.isActive());
        // Grant only the isolated package's start prerequisites, avoiding system dialogs.
        if (Build.VERSION.SDK_INT >= 33) grant("android.permission.POST_NOTIFICATIONS");
        if (Build.VERSION.SDK_INT >= 37) grant("android.permission.ACCESS_LOCAL_NETWORK");
        preferences = context.getSharedPreferences("http_server_settings", Context.MODE_PRIVATE);
        preferencesBefore = new HashMap<>(preferences.getAll());
        root = Files.createTempDirectory(context.getCacheDir().toPath(), "http-activity-").toFile();
        fixture = new File(root, "fixture.txt");
        Files.write(fixture.toPath(), ORIGINAL);
        File external = context.getExternalFilesDir(null);
        defaultRoot = new File(external == null ? context.getFilesDir() : external, "HttpShared");
        defaultRootExisted = defaultRoot.exists();
    }

    @After public void tearDown() throws Exception {
        try {
            if (ownsService) {
                context.stopService(new Intent(context, HttpFileServerService.class));
                await("service stops during cleanup", () -> !HttpFileServerService.isActive());
            }
            for (HttpFileServerActivity launchedActivity : launched) {
                if (!launchedActivity.isDestroyed()) instrumentation.runOnMainSync(launchedActivity::finish);
            }
            instrumentation.waitForIdleSync();
        } finally {
            if (preferencesBefore != null) restorePreferences();
            if (root != null) deleteTree(root);
            // onCreate evaluates defaultRoot() even when a saved root exists. Remove
            // only its newly created, empty directory; never traverse an existing one.
            if (defaultRoot != null && !defaultRootExisted && defaultRoot.isDirectory()) {
                assertTrue("remove empty default folder created by the Activity", defaultRoot.delete());
            }
        }
    }

    @Test public void defaultReadOnlyStartShowsReachableUrlAndStopClosesActiveDownload() throws Exception {
        launch();
        int port = unusedPort();
        configure(port);
        assertFalse(ui().writable);
        URI url = start(false, port);
        Response listing = request(url, "GET", "/?pin=" + PIN, new byte[0]);
        assertEquals(200, listing.status);
        assertTrue(new String(listing.body, StandardCharsets.UTF_8).contains(fixture.getName()));
        Response download = request(url, "GET", filePath(), new byte[0]);
        assertEquals(200, download.status);
        assertArrayEquals(ORIGINAL, download.body);
        assertEquals(403, request(url, "PUT", filePath(), REPLACEMENT).status);
        assertArrayEquals("default service cannot replace bytes", ORIGINAL, Files.readAllBytes(fixture.toPath()));

        File large = new File(root, "active-download.bin");
        try (RandomAccessFile bytes = new RandomAccessFile(large, "rw")) { bytes.setLength(64L * 1024 * 1024); }
        try (Socket active = connect(url)) {
            send(active, "GET", "/f?pin=" + PIN + "&p=" + large.getName(), new byte[0]);
            String headers = readHeaders(active.getInputStream());
            assertTrue(headers, headers.startsWith("HTTP/1.1 200 "));
            assertTrue("response body has begun", active.getInputStream().read() >= 0);
            stop(url);
            long received = 1;
            try {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = active.getInputStream().read(buffer)) != -1) received += count;
            } catch (SocketTimeoutException timeout) {
                throw new AssertionError("Stop left the active connection open", timeout);
            } catch (SocketException reset) {
                // Reset and EOF both establish that the service closed the active socket.
            }
            assertTrue("Stop interrupts the download before all bytes arrive", received < large.length());
        }
    }

    @Test public void explicitWritesBelongToStartedServiceAcrossRecreationAndActivityExit() throws Exception {
        launch();
        int port = unusedPort();
        configure(port);
        assertFalse(ui().writable);
        instrumentation.runOnMainSync(() -> {
            // MaterialCheckBox has no OnClickListener, so performClick() returns false
            // without toggling; only a real touch drives CompoundButton toggling.
            tap(activity.findViewById(R.id.httpServerWritable));
        });
        assertTrue(ui().writable);
        assertFalse("editing the option does not start a service", HttpFileServerService.isActive());
        assertListenerClosed(new URI("http://127.0.0.1:" + port));
        URI url = start(true, port);
        assertEquals(204, request(url, "PUT", filePath(), REPLACEMENT).status);
        assertArrayEquals(REPLACEMENT, Files.readAllBytes(fixture.toPath()));

        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                HttpFileServerActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(activity::recreate);
            Activity recreated = instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("configuration Activity recreated", recreated);
            activity = (HttpFileServerActivity) recreated;
            launched.add(activity);
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        await("recreated screen reports its running service", () -> ui().running(true));
        assertEquals(port, new URI(ui().address).getPort());
        assertEquals(root.getCanonicalPath(), new File(ui().root).getCanonicalPath());
        assertArrayEquals(REPLACEMENT, request(url, "GET", filePath(), new byte[0]).body);
        instrumentation.runOnMainSync(activity::finish);
        instrumentation.waitForIdleSync();
        assertArrayEquals("service outlives the configuration screen", REPLACEMENT,
                request(url, "GET", filePath(), new byte[0]).body);

        launch();
        await("reopened screen attaches to writable service", () -> ui().running(true));
        stop(url);
        instrumentation.runOnMainSync(activity::finish);
        instrumentation.waitForIdleSync();
        launch();
        assertFalse("write permission requires a new explicit choice, not saved preferences", ui().writable);
        int readOnlyPort = unusedPort();
        configure(readOnlyPort);
        URI readOnly = start(false, readOnlyPort);
        assertEquals(403, request(readOnly, "PUT", filePath(), ORIGINAL).status);
        assertArrayEquals(REPLACEMENT, Files.readAllBytes(fixture.toPath()));
        stop(readOnly);
    }

    private static void tap(View view) {
        long now = SystemClock.uptimeMillis();
        MotionEvent.PointerProperties[] properties = { new MotionEvent.PointerProperties() };
        properties[0].id = 0;
        properties[0].toolType = MotionEvent.TOOL_TYPE_FINGER;
        MotionEvent.PointerCoords[] coordinates = { new MotionEvent.PointerCoords() };
        coordinates[0].x = view.getWidth() / 2f;
        coordinates[0].y = view.getHeight() / 2f;
        coordinates[0].pressure = 1f;
        coordinates[0].size = 1f;
        MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 1,
                properties, coordinates, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        MotionEvent up = MotionEvent.obtain(now, now + 50, MotionEvent.ACTION_UP, 1,
                properties, coordinates, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        try {
            view.dispatchTouchEvent(down);
            view.dispatchTouchEvent(up);
        } finally {
            down.recycle();
            up.recycle();
        }
    }

    private void launch() {
        activity = (HttpFileServerActivity) instrumentation.startActivitySync(
                new Intent(context, HttpFileServerActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        launched.add(activity);
        instrumentation.waitForIdleSync();
    }

    private void configure(int port) {
        instrumentation.runOnMainSync(() -> {
            ((EditText) activity.findViewById(R.id.httpServerPort)).setText(String.valueOf(port));
            ((EditText) activity.findViewById(R.id.httpServerRoot)).setText(root.getAbsolutePath());
            ((EditText) activity.findViewById(R.id.httpServerPin)).setText(PIN);
        });
    }

    private URI start(boolean writable, int port) throws Exception {
        ownsService = true;
        instrumentation.runOnMainSync(() -> assertTrue(activity.findViewById(R.id.httpServerToggle).performClick()));
        await("service binds configured port", () -> "running".equals(HttpFileServerService.getState()));
        await("screen shows URL, Stop and locked running configuration", () -> ui().running(writable));
        URI url = new URI(ui().address);
        assertEquals("http", url.getScheme());
        assertNotNull(url.getHost());
        assertEquals(port, url.getPort());
        return url;
    }

    private void stop(URI url) {
        instrumentation.runOnMainSync(() -> assertTrue(activity.findViewById(R.id.httpServerToggle).performClick()));
        await("Stop ends the service", () -> "stopped".equals(HttpFileServerService.getState()));
        await("screen returns to editable stopped configuration", () -> ui().stopped());
        assertListenerClosed(url);
        instrumentation.waitForIdleSync();
        ownsService = false;
    }

    private Ui ui() {
        AtomicReference<Ui> result = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> result.set(new Ui(activity)));
        return result.get();
    }

    private static final class Ui {
        final String address;
        final String root;
        final String status;
        final String toggle;
        final boolean writable;
        final boolean editable;
        final boolean locked;
        final HttpFileServerActivity activity;
        Ui(HttpFileServerActivity activity) {
            this.activity = activity;
            address = ((TextView) activity.findViewById(R.id.httpServerAddress)).getText().toString();
            root = ((EditText) activity.findViewById(R.id.httpServerRoot)).getText().toString();
            status = ((TextView) activity.findViewById(R.id.httpServerStatus)).getText().toString();
            toggle = ((TextView) activity.findViewById(R.id.httpServerToggle)).getText().toString();
            MaterialCheckBox changes = activity.findViewById(R.id.httpServerWritable);
            writable = changes.isChecked();
            editable = changes.isEnabled() && activity.findViewById(R.id.httpServerPort).isEnabled()
                    && activity.findViewById(R.id.httpServerRoot).isEnabled()
                    && activity.findViewById(R.id.httpServerPin).isEnabled();
            locked = !changes.isEnabled() && !activity.findViewById(R.id.httpServerPort).isEnabled()
                    && !activity.findViewById(R.id.httpServerRoot).isEnabled()
                    && !activity.findViewById(R.id.httpServerPin).isEnabled();
        }
        boolean running(boolean expectedWritable) {
            return locked && writable == expectedWritable
                    && toggle.equals(activity.getString(R.string.http_server_stop))
                    && status.equals(activity.getString(expectedWritable
                    ? R.string.http_server_status_writable : R.string.http_server_status_running));
        }
        boolean stopped() {
            return editable && toggle.equals(activity.getString(R.string.http_server_start))
                    && status.equals(activity.getString(R.string.http_server_status_stopped));
        }
    }

    private String filePath() { return "/f?pin=" + PIN + "&p=" + fixture.getName(); }

    private static int unusedPort() throws IOException {
        try (ServerSocket reservation = new ServerSocket(0)) { return reservation.getLocalPort(); }
    }

    private static Socket connect(URI url) throws IOException {
        Socket socket = new Socket();
        socket.setReceiveBufferSize(4096);
        socket.connect(new InetSocketAddress(url.getHost(), url.getPort()), 2_000);
        socket.setSoTimeout(3_000);
        return socket;
    }

    private static void send(Socket socket, String method, String path, byte[] body) throws IOException {
        socket.getOutputStream().write((method + " " + path + " HTTP/1.1\r\nHost: localhost\r\n"
                + "Connection: close\r\nContent-Length: " + body.length + "\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII));
        socket.getOutputStream().write(body);
        socket.getOutputStream().flush();
    }

    private static Response request(URI url, String method, String path, byte[] body) throws IOException {
        try (Socket socket = connect(url)) {
            send(socket, method, path, body);
            String headers = readHeaders(socket.getInputStream());
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            int remaining = -1;
            for (String line : headers.split("\r\n")) {
                if (line.regionMatches(true, 0, "Content-Length:", 0, 15)) {
                    remaining = Integer.parseInt(line.substring(15).trim());
                }
            }
            if (remaining < 0) throw new IOException("Missing HTTP response length");
            byte[] buffer = new byte[4096];
            while (remaining > 0) {
                int count = socket.getInputStream().read(buffer, 0, Math.min(buffer.length, remaining));
                if (count < 0) throw new IOException("Truncated HTTP response");
                bytes.write(buffer, 0, count);
                remaining -= count;
            }
            return new Response(Integer.parseInt(headers.split(" ", 3)[1]), bytes.toByteArray());
        }
    }

    private record Response(int status, byte[] body) {}

    private static String readHeaders(InputStream input) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int matched = 0;
        byte[] delimiter = {'\r', '\n', '\r', '\n'};
        while (bytes.size() < 32 * 1024) {
            int next = input.read();
            if (next < 0) throw new IOException("EOF before HTTP headers");
            bytes.write(next);
            matched = next == delimiter[matched] ? matched + 1 : next == '\r' ? 1 : 0;
            if (matched == delimiter.length) return bytes.toString(StandardCharsets.US_ASCII.name());
        }
        throw new IOException("HTTP headers exceed test bound");
    }

    private static void assertListenerClosed(URI url) {
        try (Socket ignored = connect(url)) {
            fail("Stop left a listening socket at " + url);
        } catch (SocketTimeoutException timeout) {
            throw new AssertionError("Expected refused connection after Stop", timeout);
        } catch (java.net.ConnectException refused) {
            // A refused connection proves listener closure independently of service state.
        } catch (IOException other) {
            throw new AssertionError("Could not verify listener closure", other);
        }
    }

    private static void await(String description, BooleanSupplier condition) {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (!condition.getAsBoolean()) {
            if (SystemClock.uptimeMillis() >= deadline) fail(description + ": state="
                    + HttpFileServerService.getState() + ", error=" + HttpFileServerService.getLastError());
            SystemClock.sleep(50);
        }
    }

    private void grant(String permission) {
        if (context.checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            instrumentation.getUiAutomation().grantRuntimePermission(context.getPackageName(), permission);
        }
    }

    @SuppressWarnings("unchecked")
    private void restorePreferences() {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : preferencesBefore.entrySet()) {
            Object value = entry.getValue();
            String key = entry.getKey();
            if (value instanceof String) edit.putString(key, (String) value);
            else if (value instanceof Integer) edit.putInt(key, (Integer) value);
            else if (value instanceof Boolean) edit.putBoolean(key, (Boolean) value);
            else if (value instanceof Long) edit.putLong(key, (Long) value);
            else if (value instanceof Float) edit.putFloat(key, (Float) value);
            else if (value instanceof Set) edit.putStringSet(key, new HashSet<>((Set<String>) value));
        }
        assertTrue("HTTP preferences restored", edit.commit());
    }

    private static void deleteTree(File file) throws IOException {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        Files.deleteIfExists(file.toPath());
    }
}
