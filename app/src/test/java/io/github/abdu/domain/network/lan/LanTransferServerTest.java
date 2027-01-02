package io.github.abdu.domain.network.lan;


import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.OutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.BindException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import com.google.gson.JsonParser;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.domain.network.lan.LanTransferClient;
import io.github.abdu.domain.network.lan.LanTransferProtocol;
import io.github.abdu.domain.network.lan.LanTransferServer;

/** End-to-end request handling for {@link LanTransferServer} over loopback. */
public class LanTransferServerTest {

    private static final String PIN = "482913";
    private static final String HOST = "127.0.0.1";

    private final LanTransferClient client = new LanTransferClient();
    private File root;
    private File incoming;
    private LanTransferServer server;

    @Before
    public void setUp() throws Exception {
        root = File.createTempFile("lan-transfer", ".dir");
        assertTrue(root.delete());
        assertTrue(root.mkdirs());
        incoming = new File(root, "incoming");
        server = new LanTransferServer(incoming, "Test peer", PIN, 0);
        server.start();
        assertTrue("server must bind", server.port() > 0);
    }

    @After
    public void tearDown() {
        if (server != null) server.close();
        deleteRecursively(root);
    }

    @Test
    public void infoIsPublicAndReportsProtocolRevision() throws Exception {
        LanTransferClient.Info info = client.info(HOST, server.port());

        assertEquals("Test peer", info.name());
        assertEquals(LanTransferProtocol.VERSION, info.version());
    }

    @Test
    public void sharesAreHiddenWithoutTheSessionPin() throws Exception {
        server.share(write("shared.bin", 256));
        try {
            client.shares(HOST, server.port(), "000000");
            fail("wrong PIN must be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("401"));
        }
        try {
            client.shares(HOST, server.port(), null);
            fail("missing PIN must be rejected");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("401"));
        }
        assertEquals(1, client.shares(HOST, server.port(), PIN).size());
    }

    @Test
    public void uploadStoresExactBytesAndReportsTheSavedName() throws Exception {
        File source = write("payload.bin", 96 * 1024);

        LanTransferClient.UploadResult result =
                client.upload(HOST, server.port(), PIN, source, null);

        assertEquals("payload.bin", result.name());
        assertEquals(source.length(), result.bytes());
        File saved = new File(incoming, "payload.bin");
        assertTrue(saved.isFile());
        assertArrayEquals(Files.readAllBytes(source.toPath()),
                Files.readAllBytes(saved.toPath()));
    }

    @Test
    public void uploadNamesStripPathComponents() {
        assertEquals("outside.bin", LanTransferServer.safeName("../../outside.bin"));
        assertEquals("evil.bin", LanTransferServer.safeName("..\\..\\evil.bin"));
        assertEquals("received.bin", LanTransferServer.safeName("../"));
        assertEquals("received.bin", LanTransferServer.safeName(""));
        assertTrue(LanTransferServer.safeName("a".repeat(200)).length() <= 128);
    }

    @Test
    public void repeatedNameIsStoredBesideTheExistingFile() throws Exception {
        File source = write("same.bin", 64);

        assertEquals("same.bin",
                client.upload(HOST, server.port(), PIN, source, null).name());
        assertEquals("same (1).bin",
                client.upload(HOST, server.port(), PIN, source, null).name());
        assertTrue(new File(incoming, "same.bin").isFile());
        assertTrue(new File(incoming, "same (1).bin").isFile());
    }

    @Test
    public void partThenBaseNamePreservesBothPayloads() throws Exception {
        client.uploadText(HOST, server.port(), PIN, "report.part", "first payload", null);
        client.uploadText(HOST, server.port(), PIN, "report", "second payload", null);

        assertEquals("first payload", Files.readString(new File(incoming, "report.part").toPath()));
        assertEquals("second payload", Files.readString(new File(incoming, "report").toPath()));
        assertEquals(2, incoming.list().length);
    }

    @Test
    public void simultaneousSameNameUploadsCommitDistinctExactFiles() throws Exception {
        byte[] first = new byte[128 * 1024];
        byte[] second = new byte[first.length];
        Arrays.fill(first, (byte) 17);
        Arrays.fill(second, (byte) 92);
        Files.write(new File(incoming, "report").toPath(), new byte[]{7, 8, 9});
        try (Socket one = beginUpload("report", first.length);
             Socket two = beginUpload("report", second.length)) {
            one.getOutputStream().write(first, 0, 1);
            two.getOutputStream().write(second, 0, 1);
            // Keep both requests incomplete until each receiver has its own staging file.
            // The former implementation shared report (1).part and fails this bound.
            long deadline = System.nanoTime() + 5_000_000_000L;
            while (incoming.list().length < 3 && System.nanoTime() < deadline) Thread.sleep(10);
            assertEquals("two independent in-flight uploads", 3, incoming.list().length);
            one.getOutputStream().write(first, 1, first.length - 1);
            two.getOutputStream().write(second, 1, second.length - 1);
            String firstName = uploadResponseName(one);
            String secondName = uploadResponseName(two);
            assertNotEquals(firstName, secondName);
            assertArrayEquals(first, Files.readAllBytes(new File(incoming, firstName).toPath()));
            assertArrayEquals(second, Files.readAllBytes(new File(incoming, secondName).toPath()));
        }
        assertArrayEquals(new byte[]{7, 8, 9}, Files.readAllBytes(new File(incoming, "report").toPath()));
        assertEquals("no staging files left", 3, incoming.list().length);
    }

    @Test
    public void truncatedUploadPreservesBaseAndPartFilesAndRemovesOnlyItsStaging() throws Exception {
        File base = new File(incoming, "report");
        File part = new File(incoming, "report.part");
        Files.writeString(base.toPath(), "existing base");
        Files.writeString(part.toPath(), "existing part");
        AtomicInteger saved = new AtomicInteger();
        server.setListener(file -> saved.incrementAndGet());
        try (Socket socket = beginUpload("report", 100)) {
            socket.getOutputStream().write(new byte[]{1, 2, 3});
            socket.shutdownOutput();
            assertEquals("failed upload has no success response", 0,
                    socket.getInputStream().readAllBytes().length);
        }
        assertEquals("existing base", Files.readString(base.toPath()));
        assertEquals("existing part", Files.readString(part.toPath()));
        assertEquals(0, saved.get());
        assertEquals("partial data cleaned", 2, incoming.list().length);
    }

    @Test
    public void closedBeforeStartCannotLaterBind() throws Exception {
        LanTransferServer queued = new LanTransferServer(incoming, "Queued", PIN, 0);
        queued.close();
        try {
            queued.start();
            fail("a queued startup must not outlive its owner");
        } catch (IOException expected) {
            assertFalse(queued.isRunning());
            assertEquals(-1, queued.port());
        }
    }

    @Test
    public void saturationRejectsExcessSocketsAndQueuedRequestsRecover() throws Exception {
        ThreadPoolExecutor pool = workerPool();
        List<Socket> admitted = new ArrayList<>();
        try {
            for (int i = 0; i < LanTransferServer.WORKER_COUNT; i++) admitted.add(connect());
            await(() -> pool.getActiveCount() == LanTransferServer.WORKER_COUNT,
                    "all workers stalled on unauthenticated headers");
            for (int i = 0; i < LanTransferServer.MAX_QUEUED_CONNECTIONS; i++) {
                Socket queued = connect();
                admitted.add(queued);
                requestInfo(queued);
            }
            await(() -> pool.getQueue().size() == LanTransferServer.MAX_QUEUED_CONNECTIONS,
                    "pending queue saturated");
            assertEquals(LanTransferServer.WORKER_COUNT + LanTransferServer.MAX_QUEUED_CONNECTIONS,
                    acceptedSockets().size());
            for (int i = 0; i < 16; i++) {
                try (Socket overflow = connect()) {
                    assertPeerClosed(overflow); // Must reject promptly, without a worker becoming free.
                }
                assertEquals(LanTransferServer.MAX_QUEUED_CONNECTIONS, pool.getQueue().size());
                assertTrue("accepted descriptors stay bounded", acceptedSockets().size()
                        <= LanTransferServer.WORKER_COUNT + LanTransferServer.MAX_QUEUED_CONNECTIONS);
            }
            assertEquals(LanTransferServer.WORKER_COUNT, pool.getLargestPoolSize());
            assertEquals(0, pool.getQueue().remainingCapacity());
            for (int i = 0; i < LanTransferServer.WORKER_COUNT; i++) admitted.get(i).close();
            for (int i = LanTransferServer.WORKER_COUNT; i < admitted.size(); i++) {
                String response = new String(admitted.get(i).getInputStream().readAllBytes(),
                        StandardCharsets.UTF_8);
                assertTrue("queued request succeeds after capacity returns: " + response,
                        response.startsWith("HTTP/1.1 200 "));
            }
            await(() -> pool.getActiveCount() == 0 && pool.getQueue().isEmpty(), "workers released");
            assertEquals("server still accepts legitimate requests", LanTransferProtocol.VERSION,
                    client.info(HOST, server.port()).version());
        } finally {
            for (Socket socket : admitted) socket.close();
        }
    }

    @Test
    public void stopSignalPreventsQueuedStartupBeforeCloseRuns() throws Exception {
        LanTransferServer queued = new LanTransferServer(incoming, "Queued", PIN, 0);
        queued.requestStop();
        try {
            queued.start();
            fail("a cancellation signal must prevent binding before asynchronous close runs");
        } catch (IOException expected) {
            assertFalse(queued.isRunning());
            assertEquals(-1, queued.port());
        } finally {
            queued.close();
        }
    }

    @Test
    public void stopClosesActiveUploadsAndQueuedRequestsWithoutPublishingTheirBytes() throws Exception {
        File base = new File(incoming, "report");
        File part = new File(incoming, "report.part");
        Files.writeString(base.toPath(), "existing base");
        Files.writeString(part.toPath(), "existing part");
        AtomicInteger saved = new AtomicInteger();
        server.setListener(file -> saved.incrementAndGet());
        ThreadPoolExecutor pool = workerPool();
        Field listenerField = LanTransferServer.class.getDeclaredField("serverSocket");
        listenerField.setAccessible(true);
        ServerSocket listener = (ServerSocket) listenerField.get(server);
        assertTrue("listening socket bound before shutdown", listener.isBound());
        assertFalse(listener.isClosed());
        List<Socket> peers = new ArrayList<>();
        try {
            for (int i = 0; i < LanTransferServer.WORKER_COUNT; i++) {
                Socket active = beginUpload("report", 1024);
                peers.add(active);
                active.getOutputStream().write(1);
            }
            await(() -> pool.getActiveCount() == LanTransferServer.WORKER_COUNT
                    && incoming.list().length == 2 + LanTransferServer.WORKER_COUNT,
                    "all active uploads have independent incomplete staging");
            for (int i = 0; i < LanTransferServer.MAX_QUEUED_CONNECTIONS; i++) {
                Socket queued = beginUpload("queued-" + i, 1);
                peers.add(queued);
                queued.getOutputStream().write(42); // A complete request must never execute after Stop.
            }
            await(() -> pool.getQueue().size() == LanTransferServer.MAX_QUEUED_CONNECTIONS,
                    "complete uploads queued behind active transfers");
            List<Socket> owned = acceptedSockets();
            assertEquals(peers.size(), owned.size());
            server.close();
            server.close(); // Stop remains idempotent.
            assertFalse(server.isRunning());
            assertEquals(-1, server.port());
            assertTrue(pool.isShutdown());
            assertTrue("queued tasks removed without execution", pool.getQueue().isEmpty());
            assertTrue("active handlers terminate after socket close", pool.awaitTermination(5, TimeUnit.SECONDS));
            for (Socket socket : owned) assertTrue("active and queued sockets closed", socket.isClosed());
            for (Socket peer : peers) assertPeerClosed(peer);
            assertTrue(acceptedSockets().isEmpty());
            assertEquals("existing base", Files.readString(base.toPath()));
            assertEquals("existing part", Files.readString(part.toPath()));
            assertEquals("no queued result or incomplete staging remains", 2, incoming.list().length);
            assertEquals(0, saved.get());
            assertTrue("listening descriptor closed", listener.isClosed());
        } finally {
            for (Socket peer : peers) peer.close();
        }
    }

    @Test
    public void stopRejectsACompleteUploadWaitingToPublish() throws Exception {
        ThreadPoolExecutor pool = workerPool();
        ThreadFactory factory = pool.getThreadFactory();
        AtomicReference<Thread> worker = new AtomicReference<>();
        CountDownLatch workerCreated = new CountDownLatch(1);
        pool.setThreadFactory(task -> {
            Thread thread = factory.newThread(task);
            worker.set(thread);
            workerCreated.countDown();
            return thread;
        });
        File target = new File(incoming, "after-stop.bin");
        try (Socket peer = beginUpload(target.getName(), 1)) {
            assertTrue("upload worker created", workerCreated.await(5, TimeUnit.SECONDS));
            synchronized (server) {
                peer.getOutputStream().write(42);
                peer.getOutputStream().flush();
                // upload() reaches this held monitor only after staging the full body.
                awaitBlockedIn(worker.get(), "upload");
                assertFalse(target.exists());
                server.close();
                assertFalse(target.exists());
            }
            assertTrue("stopped upload releases its staging", pool.awaitTermination(5, TimeUnit.SECONDS));
            assertPeerClosed(peer);
            assertEquals("complete but uncommitted upload removed", 0, incoming.list().length);
        }
    }

    @Test
    public void stopWaitsForAnAdmittedPublication() throws Exception {
        assertStopWaitsForPublication(false);
    }

    @Test
    public void stopWaitsForAnAdmittedExclusiveCopyPublication() throws Exception {
        assertStopWaitsForPublication(true);
    }

    private void assertStopWaitsForPublication(boolean forceCopy) throws Exception {
        server.close();
        CountDownLatch publicationEntered = new CountDownLatch(1);
        CountDownLatch allowPublication = new CountDownLatch(1);
        // Pause after the running check, before any path is published. Forcing link
        // failure exercises the actual exclusive-copy fallback on any host filesystem.
        server = new LanTransferServer(incoming, "Test peer", PIN, 0, (target, source) -> {
            publicationEntered.countDown();
            try {
                if (!allowPublication.await(5, TimeUnit.SECONDS)) {
                    throw new IOException("Publication was not released");
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IOException("Publication interrupted", interrupted);
            }
            if (forceCopy) throw new UnsupportedOperationException("Hard links disabled by test");
            Files.createLink(target, source);
        });
        server.start();
        ThreadPoolExecutor pool = workerPool();
        File base = new File(incoming, "report");
        File part = new File(incoming, "report.part");
        Files.writeString(base.toPath(), "existing base");
        Files.writeString(part.toPath(), "existing part");
        File received = new File(incoming, "report (1)");
        byte[] payload = new byte[128 * 1024 + 1];
        Arrays.fill(payload, (byte) 73);
        FutureTask<byte[]> stopped = new FutureTask<>(() -> {
            server.close();
            // Snapshot as soon as Stop returns to detect incomplete or late publication.
            return Files.readAllBytes(received.toPath());
        });
        Thread stopper = new Thread(stopped, "mp-lan-stop-test");
        stopper.setDaemon(true);
        try (Socket peer = beginUpload("report", payload.length)) {
            peer.getOutputStream().write(payload);
            peer.getOutputStream().flush();
            assertTrue("publication reached", publicationEntered.await(5, TimeUnit.SECONDS));
            stopper.start();
            // The publication latch holds the lifecycle monitor. Observe close()
            // blocked at entry to prove the Stop thread has reached that monitor.
            awaitBlockedIn(stopper, "close");
            assertFalse("Stop has not returned during publication", stopped.isDone());
            assertFalse("publication is still paused", received.exists());
            allowPublication.countDown();
            assertArrayEquals("all bytes exist when Stop returns", payload,
                    stopped.get(5, TimeUnit.SECONDS));
            assertTrue("upload worker released", pool.awaitTermination(5, TimeUnit.SECONDS));
            assertEquals("existing base", Files.readString(base.toPath()));
            assertEquals("existing part", Files.readString(part.toPath()));
            assertEquals("no staging remains", 3, incoming.list().length);
        } finally {
            allowPublication.countDown();
            stopper.join(5_000);
        }
    }

    @Test
    public void stopInterruptsAnInProgressDownloadAndReleasesItsWorker() throws Exception {
        File shared = write("large-shared.bin", 8 * 1024 * 1024);
        LanTransferServer.Share share = server.share(shared);
        ThreadPoolExecutor pool = workerPool();
        try (Socket peer = new Socket()) {
            peer.setReceiveBufferSize(1024);
            peer.connect(new InetSocketAddress(HOST, server.port()), 2_000);
            peer.setSoTimeout(2_000);
            await(() -> pool.getActiveCount() == 1, "download worker admitted");
            List<Socket> owned = acceptedSockets();
            assertEquals(1, owned.size());
            owned.get(0).setSendBufferSize(1024);
            peer.getOutputStream().write(("GET " + LanTransferProtocol.API_PREFIX + "/file/"
                    + share.token() + " HTTP/1.1\r\nHost: localhost\r\n"
                    + LanTransferProtocol.PIN_HEADER + ": " + PIN + "\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            InputStream in = peer.getInputStream();
            int matched = 0;
            byte[] delimiter = "\r\n\r\n".getBytes(StandardCharsets.US_ASCII);
            while (matched < delimiter.length) {
                int next = in.read();
                assertTrue("download response header received", next >= 0);
                matched = next == delimiter[matched] ? matched + 1 : next == '\r' ? 1 : 0;
            }
            assertEquals("large response still occupies its worker", 1, pool.getActiveCount());
            server.close();
            assertTrue("blocked writer terminates", pool.awaitTermination(5, TimeUnit.SECONDS));
            assertTrue(owned.get(0).isClosed());
            long received = 0;
            try {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) received += read;
            } catch (SocketException reset) {
                // Closing with unread data may reset the connection on some platforms.
            }
            assertTrue("Stop prevents the full download", received < shared.length());
            assertTrue(acceptedSockets().isEmpty());
        }
    }

    @Test
    public void sharedFileDownloadsBackWithMatchingBytes() throws Exception {
        File shared = write("remote.bin", 200 * 1024);
        server.share(shared);
        LanTransferClient.Share listed =
                client.shares(HOST, server.port(), PIN).get(0);
        File destination = new File(root, "downloaded.bin");

        client.download(HOST, server.port(), PIN, listed, destination, (done, total) -> {
            assertTrue(done <= total || total < 0);
        });

        assertArrayEquals(Files.readAllBytes(shared.toPath()),
                Files.readAllBytes(destination.toPath()));
    }

    @Test
    public void textUploadUsesAUTF8Payload() throws Exception {
        String text = "line one\nline two — ünïcode\n";

        LanTransferClient.UploadResult result = client.uploadText(
                HOST, server.port(), PIN, "note.txt", text, null);

        assertEquals("note.txt", result.name());
        assertEquals(text, new String(
                Files.readAllBytes(new File(incoming, "note.txt").toPath()),
                StandardCharsets.UTF_8));
    }

    @Test
    public void unshareRemovesTheDownload() throws Exception {
        File shared = write("gone.bin", 128);
        LanTransferServer.Share token = server.share(shared);
        server.unshare(token.token());

        assertTrue(client.shares(HOST, server.port(), PIN).isEmpty());
        try {
            client.download(HOST, server.port(), PIN,
                    new LanTransferClient.Share(token.token(), "gone.bin", shared.length()),
                    new File(root, "gone-download.bin"), null);
            fail("removed share must not download");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("404"));
        }
    }

    @Test
    public void needsPinWithAtLeastFourCharacters() {
        try {
            new LanTransferServer(incoming, "x", "123", 0);
            fail("short PIN must be refused");
        } catch (IllegalArgumentException expected) {
            assertNotEquals("", expected.getMessage());
        }
    }

    @Test
    public void closingTheServerReleasesThePort() throws Exception {
        int port = server.port();
        server.close();
        assertFalse(server.isRunning());
        LanTransferServer restarted = new LanTransferServer(incoming, "Test peer", PIN, port);
        long deadline = System.nanoTime() + 2_000_000_000L;
        while (true) {
            try {
                restarted.start();
                break;
            } catch (BindException e) {
                // An unrelated local socket can take the port while the suite runs.
                if (System.nanoTime() >= deadline) throw e;
                Thread.sleep(25);
            }
        }
        try {
            assertTrue(restarted.isRunning());
            assertEquals(LanTransferProtocol.VERSION,
                    client.info(HOST, restarted.port()).version());
        } finally {
            restarted.close();
        }
    }

    private File write(String name, int bytes) throws IOException {
        File file = new File(root, name);
        try (RandomAccessFile out = new RandomAccessFile(file, "rw")) {
            byte[] chunk = new byte[1024];
            for (int i = 0; i < chunk.length; i++) chunk[i] = (byte) (i * 31);
            int remaining = bytes;
            while (remaining > 0) {
                int size = Math.min(remaining, chunk.length);
                out.write(chunk, 0, size);
                remaining -= size;
            }
        }
        return file;
    }

    private Socket beginUpload(String name, int length) throws IOException {
        Socket socket = connect();
        OutputStream out = socket.getOutputStream();
        out.write(("POST " + LanTransferProtocol.API_PREFIX + "/upload?name=" + name
                + " HTTP/1.1\r\nHost: localhost\r\nContent-Length: " + length + "\r\n"
                + LanTransferProtocol.PIN_HEADER + ": " + PIN + "\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII));
        out.flush();
        return socket;
    }

    private Socket connect() throws IOException {
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(HOST, server.port()), 2_000);
        socket.setSoTimeout(2_000);
        return socket;
    }

    private static void requestInfo(Socket socket) throws IOException {
        socket.getOutputStream().write(("GET " + LanTransferProtocol.API_PREFIX
                + "/info HTTP/1.1\r\nHost: localhost\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
    }

    private static void assertPeerClosed(Socket socket) throws IOException {
        try {
            assertEquals("peer sees immediate EOF", -1, socket.getInputStream().read());
        } catch (SocketException reset) {
            // EOF and connection reset both prove closure; a read timeout fails the test.
        }
    }

    private ThreadPoolExecutor workerPool() throws ReflectiveOperationException {
        Field field = LanTransferServer.class.getDeclaredField("workers");
        field.setAccessible(true);
        return (ThreadPoolExecutor) field.get(server);
    }

    @SuppressWarnings("unchecked")
    private List<Socket> acceptedSockets() throws ReflectiveOperationException {
        synchronized (server) {
            Field field = LanTransferServer.class.getDeclaredField("clients");
            field.setAccessible(true);
            return new ArrayList<>((Set<Socket>) field.get(server));
        }
    }

    private static void awaitBlockedIn(Thread thread, String method) {
        // Callers keep the lifecycle monitor held directly or via a publication latch.
        // The blocked frame distinguishes monitor entry from socket, executor or latch waits.
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        Thread.State state;
        StackTraceElement[] stack;
        do {
            state = thread.getState();
            stack = thread.getStackTrace();
            if (state == Thread.State.BLOCKED && stack.length > 0
                    && LanTransferServer.class.getName().equals(stack[0].getClassName())
                    && method.equals(stack[0].getMethodName())
                    && thread.getState() == Thread.State.BLOCKED) return;
            if (!thread.isAlive()) break;
            Thread.yield();
        } while (System.nanoTime() < deadline);
        fail("Expected " + thread.getName() + " blocked entering LanTransferServer." + method
                + ", observed: " + state + " " + Arrays.toString(stack));
    }

    private static void await(BooleanSupplier condition, String description) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) Thread.sleep(10);
        assertTrue(description, condition.getAsBoolean());
    }

    private static String uploadResponseName(Socket socket) throws IOException {
        String response = new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(response, response.startsWith("HTTP/1.1 200 "));
        return JsonParser.parseString(response.substring(response.indexOf("\r\n\r\n") + 4))
                .getAsJsonObject().get("name").getAsString();
    }

    private static void deleteRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteRecursively(child);
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }
}
