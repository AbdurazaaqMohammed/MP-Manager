package io.github.abdurazaaqmohammed.feature.lan;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import io.github.abdurazaaqmohammed.domain.network.lan.LanTransferClient;
import io.github.abdurazaaqmohammed.domain.network.lan.LanTransferServer;

import org.junit.Rule;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

public class LanTransferClientTest {
    private static final String HOST = "127.0.0.1";
    private static final String PIN = "482913";
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    private final LanTransferClient client = new LanTransferClient();
    private LanTransferServer server;
    private File downloads;

    @Before public void setUp() throws Exception {
        downloads = temporary.newFolder("downloads");
        server = new LanTransferServer(temporary.newFolder("incoming"), "Test", PIN, 0);
        server.start();
    }

    @After public void tearDown() {
        if (server != null) server.close();
    }

    @Test public void partThenBaseDownloadsPreserveBothPayloads() throws Exception {
        LanTransferClient.Share first = share("first", new byte[]{1, 3, 5});
        LanTransferClient.Share second = share("second", new byte[]{2, 4, 6, 8});
        File part = client.download(HOST, server.port(), PIN, first,
                new File(downloads, "report.part"), null);
        File base = client.download(HOST, server.port(), PIN, second,
                new File(downloads, "report"), null);
        assertArrayEquals(new byte[]{1, 3, 5}, Files.readAllBytes(part.toPath()));
        assertArrayEquals(new byte[]{2, 4, 6, 8}, Files.readAllBytes(base.toPath()));
        assertEquals(2, downloads.list().length);
    }

    @Test public void concurrentDownloadsKeepExistingFilesAndCommitDistinctExactPayloads() throws Exception {
        byte[] first = new byte[96 * 1024];
        byte[] second = new byte[first.length];
        Arrays.fill(first, (byte) 23);
        Arrays.fill(second, (byte) 91);
        LanTransferClient.Share one = share("one", first);
        LanTransferClient.Share two = share("two", second);
        File requested = new File(downloads, "report");
        File part = new File(downloads, "report.part");
        Files.writeString(requested.toPath(), "original");
        Files.writeString(part.toPath(), "prior sidecar");
        CyclicBarrier readyToCommit = new CyclicBarrier(2);
        LanTransferClient.Progress progress = (done, total) -> {
            if (done == total) {
                try {
                    readyToCommit.await(5, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new AssertionError(e);
                }
            }
        };
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Future<File> firstResult = workers.submit(() -> client.download(HOST, server.port(), PIN,
                    one, requested, progress));
            Future<File> secondResult = workers.submit(() -> client.download(HOST, server.port(), PIN,
                    two, requested, progress));
            File savedOne = firstResult.get(10, TimeUnit.SECONDS);
            File savedTwo = secondResult.get(10, TimeUnit.SECONDS);
            assertNotEquals(savedOne, savedTwo);
            assertNotEquals(requested, savedOne);
            assertNotEquals(requested, savedTwo);
            assertArrayEquals(first, Files.readAllBytes(savedOne.toPath()));
            assertArrayEquals(second, Files.readAllBytes(savedTwo.toPath()));
        } finally {
            workers.shutdownNow();
        }
        assertEquals("original", Files.readString(requested.toPath()));
        assertEquals("prior sidecar", Files.readString(part.toPath()));
        assertEquals("both results, both originals, no staging", 4, downloads.list().length);
    }

    @Test public void truncatedContentLengthPreservesPriorFilesAndCleansStaging() throws Exception {
        assertTruncationRejected(10, 10);
    }

    @Test public void missingContentLengthStillChecksTheListedSize() throws Exception {
        assertTruncationRejected(-1, 10);
    }

    @Test public void changedLengthFromTheShareListingCannotCommit() throws Exception {
        assertTruncationRejected(3, 10);
    }

    @Test public void interruptedDownloadCleansStagingWithoutChangingPriorBytes() throws Exception {
        LanTransferClient.Share share = share("interrupted", new byte[128 * 1024]);
        File requested = new File(downloads, "report");
        Files.writeString(requested.toPath(), "original");
        try {
            client.download(HOST, server.port(), PIN, share, requested,
                    (done, total) -> { throw new IllegalStateException("cancelled"); });
            fail("cancelled download must fail");
        } catch (IllegalStateException expected) {
            assertEquals("cancelled", expected.getMessage());
        }
        assertEquals("original", Files.readString(requested.toPath()));
        assertEquals("no partial destination or staging", 1, downloads.list().length);
    }

    private void assertTruncationRejected(long contentLength, long listedSize) throws Exception {
        File requested = new File(downloads, "report");
        File part = new File(downloads, "report.part");
        Files.writeString(requested.toPath(), "original");
        Files.writeString(part.toPath(), "prior part");
        try (ResponsePeer peer = new ResponsePeer(contentLength)) {
            try {
                client.download(HOST, peer.port(), PIN,
                        new LanTransferClient.Share("token", "report", listedSize), requested, null);
                fail("incomplete or changed download must fail");
            } catch (IOException expected) {
                assertNotNull(expected.getMessage());
            }
        }
        assertEquals("original", Files.readString(requested.toPath()));
        assertEquals("prior part", Files.readString(part.toPath()));
        assertEquals("no staging or failed destination", 2, downloads.list().length);
    }

    private LanTransferClient.Share share(String name, byte[] bytes) throws IOException {
        File file = temporary.newFile(name);
        Files.write(file.toPath(), bytes);
        LanTransferServer.Share shared = server.share(file);
        return new LanTransferClient.Share(shared.token(), name, bytes.length);
    }

    /** Sends exactly three bytes then EOF, optionally advertising a larger response. */
    private static final class ResponsePeer implements AutoCloseable {
        private final ServerSocket listener;
        private final Thread thread;
        private final AtomicReference<Throwable> failure = new AtomicReference<>();

        ResponsePeer(long length) throws IOException {
            listener = new ServerSocket(0);
            listener.setSoTimeout(5_000);
            thread = new Thread(() -> {
                try (Socket socket = listener.accept()) {
                    socket.setSoTimeout(5_000);
                    BufferedReader in = new BufferedReader(new InputStreamReader(
                            socket.getInputStream(), StandardCharsets.US_ASCII));
                    String line;
                    while ((line = in.readLine()) != null && !line.isEmpty()) { }
                    OutputStream out = socket.getOutputStream();
                    out.write(("HTTP/1.1 200 OK\r\nConnection: close\r\n"
                            + (length >= 0 ? "Content-Length: " + length + "\r\n" : "")
                            + "\r\nabc").getBytes(StandardCharsets.US_ASCII));
                    out.flush();
                } catch (Throwable e) {
                    failure.set(e);
                }
            }, "lan-test-response");
            thread.setDaemon(true);
            thread.start();
        }

        int port() { return listener.getLocalPort(); }

        @Override public void close() throws Exception {
            listener.close();
            thread.join(5_000);
            assertFalse("response fixture terminated", thread.isAlive());
            if (failure.get() != null) throw new AssertionError(failure.get());
        }
    }
}
