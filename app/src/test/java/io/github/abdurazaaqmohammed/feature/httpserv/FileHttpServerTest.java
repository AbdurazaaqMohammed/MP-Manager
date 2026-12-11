package io.github.abdurazaaqmohammed.feature.httpserv;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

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

    @After public void tearDown() {
        if (server != null) server.close();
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
        write(outside, "secret");
        Response direct = get("/f?p=../" + outside.getName() + "&pin=1234");
        assertEquals(404, direct.status);
        assertFalse(direct.text().contains("secret"));
        Response encoded = get("/f?p=%2e%2e%2F" + outside.getName() + "&pin=1234");
        assertEquals(404, encoded.status);
    }

    @Test public void symlinkOutsideRootIsRejected() throws Exception {
        Path outside = Files.createTempFile("http-file-server-outside", ".txt");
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
    }

    @Test public void postIsRejectedWithAllowHeader() throws Exception {
        Response response = request("POST / HTTP/1.1\r\nHost: test\r\nContent-Length: 0\r\n\r\n", true);
        assertEquals(405, response.status);
        assertEquals("GET, HEAD", response.header("allow"));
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
        File folder = Files.createTempDirectory("http-config").toFile();
        HttpServerConfig config = new HttpServerConfig(8090, "0042", folder);
        assertEquals(folder.getCanonicalFile(), config.root);
        org.junit.Assert.assertThrows(IllegalArgumentException.class,
                () -> new HttpServerConfig(80, "0042", folder));
        org.junit.Assert.assertThrows(IllegalArgumentException.class,
                () -> new HttpServerConfig(8090, "12", folder));
        org.junit.Assert.assertThrows(IllegalArgumentException.class,
                () -> new HttpServerConfig(8090, "abcd", folder));
    }

    private Response get(String target) throws IOException {
        return request("GET " + target + " HTTP/1.1\r\nHost: test\r\n\r\n", true);
    }

    private Response request(String raw, boolean readBody) throws IOException {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
            socket.setSoTimeout(5000);
            OutputStream out = socket.getOutputStream();
            out.write(raw.getBytes(StandardCharsets.ISO_8859_1));
            out.flush();
            InputStream in = socket.getInputStream();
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
