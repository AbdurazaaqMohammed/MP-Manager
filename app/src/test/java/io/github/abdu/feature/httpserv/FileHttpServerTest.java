package io.github.abdu.feature.httpserv;

import io.github.abdu.domain.network.http.HttpServerConfig;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.httpserv.FileHttpServer;

public class FileHttpServerTest {
    private File root;
    private FileHttpServer server;
    private int port;

    @Before public void setUp() throws Exception {
        root = Files.createTempDirectory("http-file-server").toFile();
        write(new File(root, "alpha.txt"), "hello world");
        write(new File(root, "a & b.txt"), "ampersand");
        write(new File(root, "quote's.txt"), "quote");
        File sub = new File(root, "sub");
        assertTrue(sub.mkdirs());
        write(new File(sub, "beta.bin"), "binary");
        server = new FileHttpServer(0, "1234", root);
        server.start();
        port = server.getPort();
    }

    @After public void tearDown() throws Exception {
        if (server != null) {
            server.close();
            assertTrue("HTTP workers did not terminate", server.awaitTermination(3000));
        }
        if (root != null) deleteTree(root);
    }

    @Test public void listsRootWithEscapedNamesAndLinks() throws Exception {
        Response response = get("/b?p=/&pin=1234");
        assertEquals(200, response.status);
        assertTrue(response.text().contains("alpha.txt"));
        assertTrue(response.text().contains("sub/"));
        assertTrue(response.text().contains("a &amp; b.txt"));
        assertTrue(response.text().contains("quote&#39;s.txt"));
        assertFalse(response.text().contains("a & b.txt"));
        assertTrue(response.text().contains("href=\"/f?p=%2Falpha.txt&amp;pin=1234\""));
    }

    @Test public void rootWithPinShowsListing() throws Exception {
        Response response = get("/?pin=1234");
        assertEquals(200, response.status);
        assertTrue(response.text().contains("alpha.txt"));
    }

    @Test public void loginFormShownWithoutPin() throws Exception {
        Response response = get("/");
        assertEquals(401, response.status);
        assertTrue(response.text().contains("<form"));
        assertTrue(response.text().contains("name=\"pin\""));
        assertFalse(response.text().contains("alpha.txt"));
    }

    @Test public void wrongPinIsRejected() throws Exception {
        Response response = get("/b?p=/&pin=9999");
        assertEquals(401, response.status);
        assertFalse(response.text().contains("alpha.txt"));
    }

    @Test public void downloadReturnsExactBytesAndType() throws Exception {
        Response response = get("/f?p=alpha.txt&pin=1234");
        assertEquals(200, response.status);
        assertEquals("text/plain; charset=utf-8", response.header("content-type"));
        assertEquals("11", response.header("content-length"));
        assertEquals("bytes", response.header("accept-ranges"));
        assertArrayEquals("hello world".getBytes(StandardCharsets.UTF_8), response.body);
    }

    @Test public void downloadPathWithSpacesAndAmpersand() throws Exception {
        Response response = get("/f?p=%2Fa+%26+b.txt&pin=1234");
        assertEquals(200, response.status);
        assertEquals("ampersand", response.text());
    }

    @Test public void headSendsHeadersWithoutBody() throws Exception {
        Response response = request("HEAD /f?p=alpha.txt&pin=1234 HTTP/1.1\r\nHost: test\r\n\r\n", false);
        assertEquals(200, response.status);
        assertEquals("11", response.header("content-length"));
        assertEquals(0, response.body.length);
    }

    @Test public void traversalOutsideRootIsRejected() throws Exception {
        File outside = new File(root.getParentFile(), root.getName() + "-secret.txt");
        try {
            write(outside, "secret");
            Response direct = get("/f?p=../" + outside.getName() + "&pin=1234");
            assertEquals(404, direct.status);
            assertFalse(direct.text().contains("secret"));
            Response encoded = get("/f?p=%2e%2e%2F" + outside.getName() + "&pin=1234");
            assertEquals(404, encoded.status);
        } finally {
            Files.deleteIfExists(outside.toPath());
        }
    }

    @Test public void symlinkOutsideRootIsRejected() throws Exception {
        Path outside = Files.createTempFile("http-file-server-outside", ".txt");
        try {
            Files.writeString(outside, "secret");
            Path link = root.toPath().resolve("escape.txt");
            try {
                Files.createSymbolicLink(link, outside);
            } catch (IOException | UnsupportedOperationException | SecurityException e) {
                Assume.assumeTrue("Symbolic links are unavailable on this host", false);
            }
            Response response = get("/f?p=escape.txt&pin=1234");
            assertEquals(404, response.status);
            assertFalse(response.text().contains("secret"));
        } finally {
            Files.deleteIfExists(outside);
        }
    }

    @Test public void postIsRejectedWithAllowHeader() throws Exception {
        Response response = request("POST / HTTP/1.1\r\nHost: test\r\nContent-Length: 0\r\n\r\n", true);
        assertEquals(405, response.status);
        assertEquals("GET, HEAD", response.header("allow"));
    }

    @Test public void putCreatesFileAndReturns201() throws Exception {
        enableWrites();
        Response response = put("/f?p=upload.txt&pin=1234", "fresh bytes");
        assertEquals(201, response.status);
        assertEquals(0, response.body.length);
        assertEquals("fresh bytes", Files.readString(new File(root, "upload.txt").toPath()));
    }

    @Test public void putReplacesFileAndReturns204() throws Exception {
        enableWrites();
        Response response = put("/f?p=alpha.txt&pin=1234", "replaced");
        assertEquals(204, response.status);
        assertEquals(0, response.body.length);
        assertEquals("replaced", Files.readString(new File(root, "alpha.txt").toPath()));
    }

    @Test public void putRejectsTraversalWith404() throws Exception {
        enableWrites();
        File outside = new File(root.getParentFile(), root.getName() + "-put-target.txt");
        Response response = put("/f?p=../" + outside.getName() + "&pin=1234", "nope");
        assertEquals(404, response.status);
        assertFalse(outside.exists());
    }

    @Test public void putRequiresExistingParent() throws Exception {
        enableWrites();
        Response response = put("/f?p=no-such-dir/file.txt&pin=1234", "data");
        assertEquals(409, response.status);
        assertFalse(new File(root, "no-such-dir/file.txt").exists());
    }

    @Test public void putRequiresContentLength() throws Exception {
        enableWrites();
        Response response = request("PUT /f?p=upload.txt&pin=1234 HTTP/1.1\r\nHost: test\r\n\r\n", true);
        assertEquals(411, response.status);
        assertFalse(new File(root, "upload.txt").exists());
    }

    @Test public void putRejectsChunkedTransferEncoding() throws Exception {
        enableWrites();
        Response response = request("PUT /f?p=upload.txt&pin=1234 HTTP/1.1\r\nHost: test\r\n"
                + "Transfer-Encoding: chunked\r\n\r\n", true);
        assertEquals(411, response.status);
        assertFalse(new File(root, "upload.txt").exists());
    }

    @Test public void putRejectsBodyOverLimit() throws Exception {
        enableWrites();
        Response response = request("PUT /f?p=upload.txt&pin=1234 HTTP/1.1\r\nHost: test\r\n"
                + "Content-Length: " + (FileHttpServer.MAX_WRITE_BYTES + 1) + "\r\n\r\n", true);
        assertEquals(413, response.status);
        assertFalse(new File(root, "upload.txt").exists());
    }

    @Test public void putRefusesToReplaceRoot() throws Exception {
        enableWrites();
        Response response = put("/f?p=/&pin=1234", "data");
        assertEquals(400, response.status);
    }

    @Test public void putRequiresPin() throws Exception {
        enableWrites();
        Response response = put("/f?p=upload.txt&pin=9999", "data");
        assertEquals(401, response.status);
        assertFalse(new File(root, "upload.txt").exists());
    }

    @Test public void putOnDirectoryRouteIsRejected() throws Exception {
        enableWrites();
        Response response = put("/b?p=upload.txt&pin=1234", "data");
        assertEquals(405, response.status);
        assertFalse(new File(root, "upload.txt").exists());
    }

    @Test public void deleteRemovesFileAndReturns204() throws Exception {
        enableWrites();
        Response response = delete("/f?p=alpha.txt&pin=1234");
        assertEquals(204, response.status);
        assertFalse(new File(root, "alpha.txt").exists());
    }

    @Test public void deleteRemovesEmptyDirectory() throws Exception {
        enableWrites();
        File empty = new File(root, "empty-dir");
        assertTrue(empty.mkdir());
        Response response = delete("/b?p=empty-dir&pin=1234");
        assertEquals(204, response.status);
        assertFalse(empty.exists());
    }

    @Test public void deleteRefusesNonEmptyDirectory() throws Exception {
        enableWrites();
        Response response = delete("/b?p=sub&pin=1234");
        assertEquals(409, response.status);
        assertTrue(new File(root, "sub/beta.bin").exists());
    }

    @Test public void deleteRefusesRoot() throws Exception {
        enableWrites();
        Response response = delete("/b?p=/&pin=1234");
        assertEquals(400, response.status);
        assertTrue(new File(root, "alpha.txt").exists());
    }

    @Test public void deleteMissingPathIs404() throws Exception {
        enableWrites();
        assertEquals(404, delete("/f?p=missing.txt&pin=1234").status);
    }

    @Test public void mkcolCreatesDirectoryAndReturns201() throws Exception {
        enableWrites();
        Response response = mkcol("/b?p=new-dir&pin=1234");
        assertEquals(201, response.status);
        assertTrue(new File(root, "new-dir").isDirectory());
    }

    @Test public void mkcolRequiresExistingParent() throws Exception {
        enableWrites();
        Response response = mkcol("/b?p=missing/child&pin=1234");
        assertEquals(409, response.status);
        assertFalse(new File(root, "missing").exists());
    }

    @Test public void mkcolOnExistingPathIs405() throws Exception {
        enableWrites();
        assertEquals(405, mkcol("/b?p=sub&pin=1234").status);
        assertTrue(new File(root, "sub").isDirectory());
    }

    @Test public void mkcolRefusesRoot() throws Exception {
        enableWrites();
        assertEquals(405, mkcol("/b?p=/&pin=1234").status);
    }

    @Test public void mkcolOnFileRouteIsRejected() throws Exception {
        enableWrites();
        Response response = mkcol("/f?p=new-dir&pin=1234");
        assertEquals(405, response.status);
        assertFalse(new File(root, "new-dir").exists());
    }

    @Test public void rangeReturnsPartialContent() throws Exception {
        Response response = request("GET /f?p=alpha.txt&pin=1234 HTTP/1.1\r\nHost: test\r\n"
                + "Range: bytes=0-4\r\n\r\n", true);
        assertEquals(206, response.status);
        assertEquals("bytes 0-4/11", response.header("content-range"));
        assertEquals("5", response.header("content-length"));
        assertEquals("hello", response.text());
    }

    @Test public void suffixAndOpenEndedRangesWork() throws Exception {
        Response suffix = request("GET /f?p=alpha.txt&pin=1234 HTTP/1.1\r\nHost: test\r\n"
                + "Range: bytes=-5\r\n\r\n", true);
        assertEquals(206, suffix.status);
        assertEquals("world", suffix.text());
        Response open = request("GET /f?p=alpha.txt&pin=1234 HTTP/1.1\r\nHost: test\r\n"
                + "Range: bytes=6-\r\n\r\n", true);
        assertEquals(206, open.status);
        assertEquals("world", open.text());
    }

    @Test public void unsatisfiableRangeReports416() throws Exception {
        Response response = request("GET /f?p=alpha.txt&pin=1234 HTTP/1.1\r\nHost: test\r\n"
                + "Range: bytes=99-\r\n\r\n", true);
        assertEquals(416, response.status);
        assertEquals("bytes */11", response.header("content-range"));
    }

    @Test public void unknownRouteIs404() throws Exception {
        assertEquals(404, get("/nope?pin=1234").status);
    }

    @Test public void missingFileIs404() throws Exception {
        assertEquals(404, get("/f?p=missing.txt&pin=1234").status);
    }

    @Test public void configValidatesPortPinAndRoot() throws Exception {
        File folder = root;
        HttpServerConfig config = new HttpServerConfig(8090, "0042", folder);
        assertEquals(folder.getCanonicalFile(), config.root);
        assertFalse(config.writable);
        assertTrue(new HttpServerConfig(8090, "0042", folder, true).writable);
        org.junit.Assert.assertThrows(IllegalArgumentException.class,
                () -> new HttpServerConfig(80, "0042", folder));
        org.junit.Assert.assertThrows(IllegalArgumentException.class,
                () -> new HttpServerConfig(8090, "12", folder));
        org.junit.Assert.assertThrows(IllegalArgumentException.class,
                () -> new HttpServerConfig(8090, "abcd", folder));
    }

    @Test public void defaultReadOnlyRejectsEveryWriteWithoutConsumingBody() throws Exception {
        assertFalse(server.isWritable());
        for (String line : new String[]{
                "PUT /f?p=alpha.txt&pin=1234", "PUT /b?p=alpha.txt&pin=1234",
                "DELETE /f?p=alpha.txt&pin=1234", "DELETE /b?p=sub&pin=1234",
                "MKCOL /b?p=created&pin=1234", "MKCOL /f?p=created&pin=1234"}) {
            Response response = request(line + " HTTP/1.1\r\nHost: test\r\n"
                    + "Content-Length: 100000\r\n\r\n", true);
            assertEquals(line, 403, response.status);
            assertEquals("GET, HEAD", response.header("allow"));
        }
        assertEquals("hello world", Files.readString(new File(root, "alpha.txt").toPath()));
        assertTrue(new File(root, "sub/beta.bin").isFile());
        assertFalse(new File(root, "created").exists());
        assertEquals(0, uploadFiles().length);
        assertTrue(get("/?pin=1234").text().contains("Read-only access"));
    }

    @Test public void writableListingAndAllowHeaderReportEnabledChanges() throws Exception {
        enableWrites();
        assertTrue(server.isWritable());
        String listing = get("/?pin=1234").text();
        assertTrue(listing.contains("Writable access"));
        assertTrue(listing.contains("upload, replace and delete"));
        assertFalse(listing.contains("Read-only"));
        Response response = request("POST / HTTP/1.1\r\nHost: test\r\n\r\n", true);
        assertEquals(405, response.status);
        assertEquals("GET, HEAD, PUT, DELETE, MKCOL", response.header("allow"));
    }

    @Test public void activeDocumentsAreAttachmentsForGetHeadAndRange() throws Exception {
        String payload = "<!doctype html><script>fetch('/f?p=alpha.txt&pin='"
                + "+new URL(location.href).searchParams.get('pin'))</script>";
        for (String name : new String[]{"malicious.html", "malicious.HTM", "malicious.svg", "payload"}) {
            write(new File(root, name), payload);
            for (String method : new String[]{"GET", "HEAD"}) {
                for (boolean partial : new boolean[]{false, true}) {
                    Response response = request(method + " /f?p=" + name
                            + "&pin=1234 HTTP/1.1\r\nHost: test\r\n"
                            + (partial ? "Range: bytes=0-19\r\n" : "") + "\r\n", !"HEAD".equals(method));
                    assertEquals(partial ? 206 : 200, response.status);
                    assertTrue(response.header("content-disposition").startsWith("attachment;"));
                    assertTrue(response.header("content-disposition").contains("filename*=UTF-8''" + name));
                    String policy = response.header("content-security-policy");
                    assertTrue(policy.contains("sandbox;"));
                    assertTrue(policy.contains("default-src 'none'"));
                    assertTrue(policy.contains("form-action 'none'"));
                    assertFalse(policy.contains("allow-same-origin"));
                    assertFalse(policy.contains("allow-scripts"));
                    assertEquals("nosniff", response.header("x-content-type-options"));
                    assertEquals("no-referrer", response.header("referrer-policy"));
                    if ("HEAD".equals(method)) assertEquals(0, response.body.length);
                    else assertEquals(partial ? payload.substring(0, 20) : payload, response.text());
                }
            }
        }
        Response listing = get("/?pin=1234");
        assertEquals("text/html; charset=utf-8", listing.header("content-type"));
        assertFalse(listing.headers.containsKey("content-disposition"));
        assertTrue(listing.text().contains("href=\"/f?p=%2Fmalicious.html&amp;pin=1234\""));
    }

    @Test public void downloadFilenameIsEncodedWithoutHeaderInjection() throws Exception {
        String name = "a \u00e9.html";
        write(new File(root, name), "<script>alert(1)</script>");
        Response response = get("/f?p=" + URLEncoder.encode(name, "UTF-8") + "&pin=1234");
        assertEquals(200, response.status);
        assertEquals("attachment; filename=\"download\"; filename*=UTF-8''a%20%C3%A9.html",
                response.header("content-disposition"));
    }

    @Test public void truncatedPutPreservesExistingBytesAndUserTempFiles() throws Exception {
        enableWrites();
        File sentinel = new File(root, ".upload-owned.tmp");
        write(sentinel, "existing user temp file");
        write(new File(root, "alpha.txt.part"), "existing sibling");
        try (Socket socket = beginUpload("alpha.txt", 50, "short")) {
            socket.shutdownOutput();
            assertEquals(400, readResponse(socket.getInputStream(), true).status);
        }
        await(() -> server.connectionCount() == 0);
        assertEquals("hello world", Files.readString(new File(root, "alpha.txt").toPath()));
        assertEquals("existing sibling", Files.readString(new File(root, "alpha.txt.part").toPath()));
        assertEquals("existing user temp file", Files.readString(sentinel.toPath()));
        assertEquals(1, uploadFiles().length);
    }

    @Test public void truncatedNewFileNeverPublishesPartialBytes() throws Exception {
        enableWrites();
        try (Socket socket = beginUpload("new.txt", 50, "short")) {
            socket.shutdownOutput();
            assertEquals(400, readResponse(socket.getInputStream(), true).status);
        }
        await(() -> server.connectionCount() == 0);
        assertFalse(new File(root, "new.txt").exists());
        assertEquals(0, uploadFiles().length);
    }

    @Test public void simultaneousUploadsUsePrivateUniqueStaging() throws Exception {
        enableWrites();
        try (Socket first = beginUpload("alpha.txt", 6, "one");
             Socket second = beginUpload("alpha.txt", 6, "two")) {
            await(() -> uploadFiles().length == 2);
            String listing = get("/?pin=1234").text();
            for (File stage : uploadFiles()) {
                assertFalse(listing.contains(stage.getName()));
                String path = URLEncoder.encode(stage.getName(), "UTF-8");
                assertEquals(404, get("/f?p=" + path + "&pin=1234").status);
                assertEquals(404, delete("/f?p=" + path + "&pin=1234").status);
                assertEquals(404, put("/f?p=" + path + "&pin=1234", "tamper").status);
            }
            first.shutdownOutput();
            assertEquals(400, readResponse(first.getInputStream(), true).status);
            assertEquals("hello world", Files.readString(new File(root, "alpha.txt").toPath()));
            second.getOutputStream().write("two".getBytes(StandardCharsets.UTF_8));
            second.getOutputStream().flush();
            assertEquals(204, readResponse(second.getInputStream(), true).status);
        }
        await(() -> server.connectionCount() == 0);
        assertEquals("twotwo", Files.readString(new File(root, "alpha.txt").toPath()));
        assertEquals(0, uploadFiles().length);
    }

    @Test public void saturationClosesExcessSocketsAndStopClosesActiveAndQueued() throws Exception {
        List<Socket> held = new ArrayList<>();
        try {
            for (int i = 0; i < FileHttpServer.MAX_CONNECTIONS; i++) held.add(connect());
            await(() -> server.connectionCount() == FileHttpServer.MAX_CONNECTIONS);
            for (int i = 0; i < 20; i++) {
                try (Socket excess = connect()) {
                    assertPeerClosed(excess);
                }
                assertEquals(FileHttpServer.MAX_CONNECTIONS, server.connectionCount());
            }
            server.close();
            assertFalse(server.isRunning());
            for (Socket socket : held) assertPeerClosed(socket);
            assertTrue(server.awaitTermination(3000));
            assertEquals(0, server.connectionCount());
            org.junit.Assert.assertThrows(IllegalStateException.class, server::start);
        } finally {
            for (Socket socket : held) socket.close();
        }
    }

    @Test public void stopDuringUploadPreservesPriorBytesAndForbidsLateCommit() throws Exception {
        enableWrites();
        try (Socket socket = beginUpload("alpha.txt", 6, "new")) {
            await(() -> uploadFiles().length == 1);
            server.close();
            try {
                socket.getOutputStream().write("end".getBytes(StandardCharsets.UTF_8));
                socket.getOutputStream().flush();
            } catch (IOException expected) {
                // Stop can reset the connection before the remaining bytes are sent.
            }
            assertPeerClosed(socket);
            assertTrue(server.awaitTermination(3000));
        }
        assertEquals("hello world", Files.readString(new File(root, "alpha.txt").toPath()));
        assertEquals(0, uploadFiles().length);
    }

    @Test public void stopDuringDownloadTerminatesBlockedWorker() throws Exception {
        try (RandomAccessFile file = new RandomAccessFile(new File(root, "large.bin"), "rw")) {
            file.setLength(64L * 1024 * 1024);
        }
        try (Socket socket = connect()) {
            socket.getOutputStream().write(("GET /f?p=large.bin&pin=1234 HTTP/1.1\r\n"
                    + "Host: test\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
            socket.getOutputStream().flush();
            Response response = readResponse(socket.getInputStream(), false);
            assertEquals(200, response.status);
            assertEquals("67108864", response.header("content-length"));
            assertEquals(1, server.connectionCount());
            server.close();
            assertTrue("Blocked download survived Stop", server.awaitTermination(3000));
            assertEquals(0, server.connectionCount());
        }
    }

    @Test public void stopAfterBodyArrivesStillPreventsReplacementCommit() throws Exception {
        enableWrites();
        try (Socket socket = beginUpload("alpha.txt", 6, "new")) {
            await(() -> uploadFiles().length == 1);
            File staged = uploadFiles()[0];
            // Hold the lifecycle lock while the final bytes arrive: Stop wins before commit.
            synchronized (server) {
                socket.getOutputStream().write("end".getBytes(StandardCharsets.UTF_8));
                socket.getOutputStream().flush();
                await(() -> staged.length() == 6);
                server.close();
            }
            assertPeerClosed(socket);
            assertTrue(server.awaitTermination(3000));
        }
        assertEquals("hello world", Files.readString(new File(root, "alpha.txt").toPath()));
        assertEquals(0, uploadFiles().length);
    }

    @Test public void stopDiscardsQueuedWritesWithoutPublishingThem() throws Exception {
        enableWrites();
        List<Socket> held = new ArrayList<>();
        try {
            for (int i = 0; i < FileHttpServer.WORKER_THREADS; i++) held.add(connect());
            await(() -> server.connectionCount() == FileHttpServer.WORKER_THREADS);
            held.add(beginUpload("alpha.txt", 3, "new"));
            held.add(connect());
            held.get(held.size() - 1).getOutputStream().write(
                    "DELETE /f?p=sub/beta.bin&pin=1234 HTTP/1.1\r\nHost: test\r\n\r\n"
                            .getBytes(StandardCharsets.ISO_8859_1));
            held.add(connect());
            held.get(held.size() - 1).getOutputStream().write(
                    "MKCOL /b?p=queued&pin=1234 HTTP/1.1\r\nHost: test\r\n\r\n"
                            .getBytes(StandardCharsets.ISO_8859_1));
            await(() -> server.connectionCount() == FileHttpServer.WORKER_THREADS + 3);
            server.close();
            for (Socket socket : held) assertPeerClosed(socket);
            assertTrue(server.awaitTermination(3000));
        } finally {
            for (Socket socket : held) socket.close();
        }
        assertEquals("hello world", Files.readString(new File(root, "alpha.txt").toPath()));
        assertTrue(new File(root, "sub/beta.bin").isFile());
        assertFalse(new File(root, "queued").exists());
        assertEquals(0, uploadFiles().length);
    }

    private void enableWrites() throws Exception {
        server.close();
        assertTrue(server.awaitTermination(3000));
        server = new FileHttpServer(0, "1234", root, true);
        server.start();
        port = server.getPort();
    }

    private Socket connect() throws IOException {
        Socket socket = new Socket();
        socket.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 3000);
        socket.setSoTimeout(3000);
        return socket;
    }

    private Socket beginUpload(String name, long length, String prefix) throws IOException {
        Socket socket = connect();
        OutputStream out = socket.getOutputStream();
        out.write(("PUT /f?p=" + name + "&pin=1234 HTTP/1.1\r\nHost: test\r\n"
                + "Content-Length: " + length + "\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1));
        out.write(prefix.getBytes(StandardCharsets.UTF_8));
        out.flush();
        return socket;
    }

    private File[] uploadFiles() {
        File[] uploads = root.listFiles((directory, name) -> name.startsWith(".upload-"));
        return uploads == null ? new File[0] : uploads;
    }

    private static void await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) Thread.sleep(5);
        assertTrue("Timed out waiting for HTTP server state", condition.getAsBoolean());
    }

    private static void assertPeerClosed(Socket socket) throws IOException {
        try {
            assertEquals("Socket remained open after rejection/Stop", -1, socket.getInputStream().read());
        } catch (SocketException expected) {
            // A reset and orderly EOF both establish that the server closed the socket.
        }
    }

    private static void deleteTree(File file) throws IOException {
        if (file.isDirectory() && !Files.isSymbolicLink(file.toPath())) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteTree(child);
        }
        Files.deleteIfExists(file.toPath());
    }

    private Response put(String target, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        return requestBytes(("PUT " + target + " HTTP/1.1\r\nHost: test\r\n"
                + "Content-Length: " + bytes.length + "\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1),
                bytes, true);
    }

    private Response delete(String target) throws IOException {
        return request("DELETE " + target + " HTTP/1.1\r\nHost: test\r\n\r\n", true);
    }

    private Response mkcol(String target) throws IOException {
        return request("MKCOL " + target + " HTTP/1.1\r\nHost: test\r\n\r\n", true);
    }

    private Response get(String target) throws IOException {
        return request("GET " + target + " HTTP/1.1\r\nHost: test\r\n\r\n", true);
    }

    private Response request(String raw, boolean readBody) throws IOException {
        return requestBytes(raw.getBytes(StandardCharsets.ISO_8859_1), new byte[0], readBody);
    }

    private Response requestBytes(byte[] head, byte[] body, boolean readBody) throws IOException {
        try (Socket socket = connect()) {
            OutputStream out = socket.getOutputStream();
            out.write(head);
            if (body.length > 0) out.write(body);
            out.flush();
            return readResponse(socket.getInputStream(), readBody);
        }
    }

    private static Response readResponse(InputStream in, boolean readBody) throws IOException {
        ByteArrayOutputStream headers = new ByteArrayOutputStream();
        int current;
        while ((current = in.read()) != -1) {
            headers.write(current);
            byte[] tail = headers.toByteArray();
            int length = tail.length;
            if (length >= 4 && tail[length - 4] == '\r' && tail[length - 3] == '\n'
                    && tail[length - 2] == '\r' && tail[length - 1] == '\n') {
                break;
            }
        }
        String rawHeaders = new String(headers.toByteArray(), StandardCharsets.ISO_8859_1);
        String[] lines = rawHeaders.split("\r\n");
        String statusLine = lines.length == 0 ? "" : lines[0];
        String[] statusParts = statusLine.split(" ");
        Response response = new Response();
        response.status = statusParts.length > 1 ? Integer.parseInt(statusParts[1]) : 0;
        for (int i = 1; i < lines.length; i++) {
            int colon = lines[i].indexOf(':');
            if (colon <= 0) continue;
            response.headers.put(lines[i].substring(0, colon).trim().toLowerCase(Locale.ROOT),
                    lines[i].substring(colon + 1).trim());
        }
        long contentLength = 0;
        try {
            contentLength = Long.parseLong(response.headers.getOrDefault("content-length", "0"));
        } catch (NumberFormatException ignored) {
        }
        if (readBody && contentLength > 0) {
            response.body = in.readNBytes((int) Math.min(Integer.MAX_VALUE, contentLength));
        }
        return response;
    }

    private static void write(File file, String content) throws IOException {
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
    }

    private static final class Response {
        int status;
        final Map<String, String> headers = new HashMap<>();
        byte[] body = new byte[0];

        String header(String name) {
            return headers.get(name);
        }

        String text() {
            return new String(body, StandardCharsets.UTF_8);
        }
    }
}
