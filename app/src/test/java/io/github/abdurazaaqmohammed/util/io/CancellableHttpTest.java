package io.github.abdurazaaqmohammed.util.io;

import org.junit.Rule;
import org.junit.Test;
import org.junit.Before;
import org.junit.After;
import okhttp3.internal.platform.Platform;
import org.junit.rules.TemporaryFolder;
import java.io.File;
import java.io.IOException;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;
import io.github.abdu.util.io.CancellableHttp;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.io.TransferControl;

public class CancellableHttpTest {
    private Platform previousPlatform;

    @Before public void useJvmPlatform() {
        previousPlatform = Platform.Companion.get();
        Platform.Companion.resetForTests(new Platform());
    }

    @After public void restorePlatform() {
        if (previousPlatform != null) Platform.Companion.resetForTests(previousPlatform);
    }

    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void strictHttpsRejectsHttpAndRemovesStaging() throws Exception {
        File file = temp.newFile("staging.apk");
        try {
            CancellableHttp.downloadHttps("http://127.0.0.1:1/pack", file, null, null);
            fail("Expected HTTPS rejection");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("HTTPS"));
        }
        assertFalse(file.exists());
    }

    @Test public void strictHttpsHonorsPreCancellation() throws Exception {
        TransferControl control = new TransferControl();
        control.cancel();
        File file = new File(temp.getRoot(), "absent.apk");
        try {
            CancellableHttp.downloadHttps("https://127.0.0.1:1/pack", file, control, null);
            fail("Expected cancellation");
        } catch (TransferCancelledException expected) {
            assertFalse(file.exists());
        }
    }

    @Test public void cancelDisconnectsBlockedReadAndRemovesPartialFile() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            server.setSoTimeout(5000);
            CountDownLatch headersSent = new CountDownLatch(1);
            CountDownLatch progressSeen = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            AtomicReference<Throwable> serverError = new AtomicReference<>();
            Thread responder = new Thread(() -> {
                try (Socket socket = server.accept()) {
                    socket.setSoTimeout(5000);
                    BufferedReader request = new BufferedReader(new InputStreamReader(
                            socket.getInputStream(), StandardCharsets.US_ASCII));
                    String line;
                    while ((line = request.readLine()) != null && !line.isEmpty()) { }
                    socket.getOutputStream().write(("HTTP/1.1 200 OK\r\n"
                            + "Content-Length: 100000\r\nConnection: close\r\n\r\n")
                            .getBytes(StandardCharsets.US_ASCII));
                    socket.getOutputStream().write(new byte[65536]);
                    socket.getOutputStream().flush();
                    headersSent.countDown();
                    release.await(10, TimeUnit.SECONDS);
                } catch (Throwable error) {
                    serverError.set(error);
                }
            });
            TransferControl control = new TransferControl();
            File file = new File(temp.getRoot(), "partial.apk");
            AtomicReference<Throwable> failure = new AtomicReference<>();
            CountDownLatch finished = new CountDownLatch(1);
            Thread worker = new Thread(() -> {
                try {
                    CancellableHttp.download("http://127.0.0.1:" + server.getLocalPort(), file, control,
                            (done, total) -> progressSeen.countDown());
                } catch (Throwable error) {
                    failure.set(error);
                } finally {
                    finished.countDown();
                }
            });
            responder.setDaemon(true);
            worker.setDaemon(true);
            responder.start();
            worker.start();
            try {
                assertTrue(headersSent.await(5, TimeUnit.SECONDS));
                assertTrue("Worker must read body bytes before cancellation", progressSeen.await(5, TimeUnit.SECONDS));
                java.util.concurrent.FutureTask<Void> cancel = new java.util.concurrent.FutureTask<>(() -> {
                    control.cancel();
                    return null;
                });
                Thread canceller = new Thread(cancel);
                canceller.setDaemon(true);
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                canceller.start();
                cancel.get(Math.max(1, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
                assertTrue("Cancellation must not wait for the server release",
                        finished.await(Math.max(1, deadline - System.nanoTime()), TimeUnit.NANOSECONDS));
                assertTrue("Expected cancellation, actual failure: " + failure.get(),
                        TransferCancelledException.isCancellation(failure.get()));
                assertFalse(file.exists());
            } finally {
                release.countDown();
                worker.join(5000);
                responder.join(5000);
            }
            assertNull(serverError.get());
        }
    }
}
