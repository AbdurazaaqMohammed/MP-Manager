package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.os.SystemClock;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Exercise the Android HTTP transport without external servers or native packs. */
public final class CancellableHttpInstrumentedTest {
    private static final int PREFIX_BYTES = 65_536;
    private ExecutorService workers;
    private File root;

    @Before public void setUp() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        root = Files.createTempDirectory(context.getCacheDir().toPath(), "http-cancellation-").toFile();
        workers = AppExecutors.fixedWorkerPool(3);
    }

    @After public void tearDown() throws Exception {
        if (workers != null) {
            workers.shutdownNow();
            assertTrue("HTTP test workers must stop", workers.awaitTermination(5, TimeUnit.SECONDS));
        }
        if (root != null) {
            File[] files = root.listFiles();
            if (files != null) {
                for (File file : files) Files.delete(file.toPath());
            }
            Files.delete(root.toPath());
        }
    }

    @Test public void successfulDownloadPreservesExactBytesAndFinalProgress() throws Exception {
        byte[] expected = payload(PREFIX_BYTES + 137);
        File destination = new File(root, "complete.bin");
        AtomicLong done = new AtomicLong(-1);
        AtomicLong total = new AtomicLong(-1);
        try (LoopbackResponse server = new LoopbackResponse(expected, false)) {
            Future<?> download = workers.submit(() -> {
                CancellableHttp.download(server.url(), destination, new TransferControl(), (count, size) -> {
                    done.set(count);
                    total.set(size);
                });
                return null;
            });
            download.get(10, TimeUnit.SECONDS);
            server.finished.get(5, TimeUnit.SECONDS);
            assertArrayEquals(expected, Files.readAllBytes(destination.toPath()));
            assertEquals(expected.length, done.get());
            assertEquals(expected.length, total.get());
        }
    }

    @Test public void httpsOnlyDownloadRejectsHttpBeforeConnecting() throws Exception {
        File destination = new File(root, "rejected.bin");
        try (ServerSocket listener = loopbackListener()) {
            Future<?> download = workers.submit(() -> {
                CancellableHttp.downloadHttps(url(listener), destination, new TransferControl(), null);
                return null;
            });
            Throwable failure = failureOf(download);
            assertTrue("HTTP must fail with an I/O error", failure instanceof IOException);
            assertFalse("HTTP rejection is not cancellation", failure instanceof TransferCancelledException);
            assertFalse("Rejected download must not create a file", destination.exists());
            listener.setSoTimeout(250);
            try (Socket unexpected = listener.accept()) {
                fail("HTTPS-only download must not connect to an HTTP server");
            } catch (SocketTimeoutException expected) {
                // No connection reached the HTTP listener.
            }
        }
    }

    @Test public void cancellationUnblocksStalledBodyBeforeServerReleaseAndDeletesPartial() throws Exception {
        File destination = new File(root, "partial.bin");
        TransferControl control = new TransferControl();
        CountDownLatch progress = new CountDownLatch(1);
        AtomicReference<Thread> downloadThread = new AtomicReference<>();
        try (LoopbackResponse server = new LoopbackResponse(payload(PREFIX_BYTES), true)) {
            Future<?> download = workers.submit(() -> {
                downloadThread.set(Thread.currentThread());
                CancellableHttp.download(server.url(), destination, control, (done, total) -> {
                    if (done >= PREFIX_BYTES) progress.countDown();
                });
                return null;
            });
            assertTrue("Server must flush the body prefix", server.prefixSent.await(5, TimeUnit.SECONDS));
            assertTrue("Download must write at least 64 KiB", progress.await(5, TimeUnit.SECONDS));
            assertTrue("Partial file must exist before cancellation", destination.isFile());
            assertTrue("Partial file must contain the prefix", destination.length() >= PREFIX_BYTES);
            awaitSocketRead(downloadThread.get());
            assertFalse("Held body must prevent normal completion", download.isDone());

            // Keep cancellation off the instrumentation thread so a blocking listener cannot hang the test.
            Future<?> cancellation = workers.submit(control::cancel);
            cancellation.get(2, TimeUnit.SECONDS);
            Throwable failure = failureOf(download);
            assertTrue("Download must report cancellation, not a socket error: " + failure,
                    failure instanceof TransferCancelledException);
            assertTrue("Control must retain cancellation", control.isCancelled());
            assertFalse("Cancellation must delete the partial file", destination.exists());
            assertEquals("Server must remain held until both workers finish", 1L, server.release.getCount());
            assertFalse("Server must not close the stalled response first", server.finished.isDone());
        }
    }

    private static Throwable failureOf(Future<?> task) throws Exception {
        try {
            task.get(3, TimeUnit.SECONDS);
            throw new AssertionError("Download must fail");
        } catch (ExecutionException failure) {
            return failure.getCause();
        }
    }

    private static void awaitSocketRead(Thread worker) {
        long deadline = SystemClock.uptimeMillis() + 5_000;
        do {
            for (StackTraceElement frame : worker.getStackTrace()) {
                String owner = frame.getClassName();
                String method = frame.getMethodName();
                if ((owner.contains("SocketInputStream") || owner.contains("NioSocketImpl"))
                        && (method.contains("read") || method.contains("Read"))) return;
            }
            SystemClock.sleep(10);
        } while (SystemClock.uptimeMillis() < deadline);
        fail("Download must enter a socket read after reporting the prefix");
    }

    private static byte[] payload(int size) {
        byte[] bytes = new byte[size];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) (i * 31 + 7);
        return bytes;
    }

    private static ServerSocket loopbackListener() throws IOException {
        return new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
    }

    private static String url(ServerSocket listener) {
        return "http://127.0.0.1:" + listener.getLocalPort() + "/payload";
    }

    private final class LoopbackResponse implements AutoCloseable {
        final ServerSocket listener = loopbackListener();
        final CountDownLatch prefixSent = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final AtomicReference<Socket> connection = new AtomicReference<>();
        final AtomicBoolean closing = new AtomicBoolean();
        final Future<?> finished;

        LoopbackResponse(byte[] body, boolean stalled) throws IOException {
            listener.setSoTimeout(10_000);
            finished = workers.submit(() -> {
                try (Socket socket = listener.accept()) {
                    connection.set(socket);
                    if (closing.get()) return null;
                    socket.setSoTimeout(5_000);
                    BufferedReader request = new BufferedReader(new InputStreamReader(
                            socket.getInputStream(), StandardCharsets.US_ASCII));
                    String line;
                    int headerBytes = 0;
                    while ((line = request.readLine()) != null && !line.isEmpty()) {
                        headerBytes += line.length();
                        if (headerBytes > 16_384) throw new IOException("Request headers exceed test limit");
                    }
                    if (line == null) throw new IOException("Request ended before headers");
                    OutputStream response = socket.getOutputStream();
                    int length = body.length + (stalled ? PREFIX_BYTES : 0);
                    response.write(("HTTP/1.1 200 OK\r\nContent-Length: " + length
                            + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    response.write(body);
                    response.flush();
                    prefixSent.countDown();
                    if (stalled && !release.await(30, TimeUnit.SECONDS)) {
                        throw new IOException("Stalled response exceeded test limit");
                    }
                } catch (IOException failure) {
                    if (!closing.get()) throw failure;
                }
                return null;
            });
        }

        String url() {
            return CancellableHttpInstrumentedTest.url(listener);
        }

        @Override public void close() throws Exception {
            closing.set(true);
            release.countDown();
            try {
                listener.close();
            } finally {
                Socket socket = connection.get();
                if (socket != null) socket.close();
                finished.get(5, TimeUnit.SECONDS);
            }
        }
    }
}
