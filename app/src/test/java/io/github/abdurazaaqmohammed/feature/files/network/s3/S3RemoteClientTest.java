package io.github.abdurazaaqmohammed.feature.files.network.s3;

import io.github.abdu.data.network.s3.S3RemoteClient;
import io.github.abdu.data.network.s3.S3Signer;
import io.github.abdu.domain.network.common.RemoteEntry;
import io.github.abdu.feature.files.network.NetworkProfile;

import okhttp3.HttpUrl;
import okhttp3.internal.platform.Platform;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okio.Buffer;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.GZIPOutputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.files.network.s3.S3NetworkProtocol;

/** Exercises actual signed HTTP requests, including races between stat and PUT. */
public class S3RemoteClientTest {
    private MockWebServer server;
    private S3RemoteClient client;
    private Platform platform;
    private final Map<String, byte[]> objects = new TreeMap<>();
    private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
    private volatile String raceKey;
    private volatile String failCopyKey;
    private volatile String lateSourceKey;
    private volatile String listingFailure;
    private volatile String gzipKey;
    private volatile boolean malformedPagination;
    private volatile boolean repeatToken;
    private volatile int pageLimit = 2;
    private volatile boolean deleteFailure;
    private static final byte[] ORIGINAL = "original".getBytes(StandardCharsets.UTF_8);
    private static final byte[] DESTINATION = "destination".getBytes(StandardCharsets.UTF_8);

    @Before public void start() throws Exception {
        platform = Platform.Companion.get();
        Platform.Companion.resetForTests(new Platform());
        server = new MockWebServer();
        server.setDispatcher(new Dispatcher() {
            @Override public MockResponse dispatch(RecordedRequest request) {
                requests.add(request);
                synchronized (objects) {
                    return serve(request);
                }
            }
        });
        server.start();
        NetworkProfile profile = new NetworkProfile();
        profile.protocol = "s3";
        profile.address = server.url("/bucket/base").toString();
        profile.username = "access";
        profile.password = "secret";
        profile.domain = "eu-west-2";
        // Mirror prod: S3NetworkProtocol.connect parses the address, then
        // RemoteClientPortImpl.s3 constructs this client with the same args.
        S3NetworkProtocol.Target target = S3NetworkProtocol.parse(profile.address);
        client = new S3RemoteClient(target.endpoint(), target.bucket(), target.prefix(),
                profile.domain, profile.username, profile.password);
    }

    @After public void stop() throws Exception {
        if (client != null) client.close();
        if (server != null) server.shutdown();
        Platform.Companion.resetForTests(platform);
    }

    @Test public void folderStatFindsMarkersAndImpliedDirectories() throws Exception {
        objects.put("base/empty/", new byte[0]);
        objects.put("base/implied/a", ORIGINAL);
        objects.put("base/file", ORIGINAL);
        assertTrue(client.stat("empty").directory);
        assertTrue(client.stat("implied").directory);
        assertFalse(client.stat("file").directory);
        assertNull(client.stat("missing"));
        assertTrue(client.stat("").directory);
    }

    @Test public void mkdirAndDeleteRemoveTheExactMarker() throws Exception {
        client.mkdir("empty");
        assertTrue(objects.containsKey("base/empty/"));
        assertEquals("empty", client.list("").get(0).path);
        assertTrue(client.list("empty/").isEmpty());
        client.delete("empty", true);
        assertFalse(objects.containsKey("base/empty/"));
        assertTrue(client.list("").isEmpty());
        assertNull(client.stat("empty"));
    }

    @Test public void paginatedListingPreservesNamesAndNormalizesDirectory() throws Exception {
        objects.put("base/folder/", new byte[0]);
        objects.put("base/folder/ a +% &é ", ORIGINAL);
        objects.put("base/folder/b", ORIGINAL);
        objects.put("base/folder/sub/a", ORIGINAL);
        objects.put("base/folder/z", ORIGINAL);
        List<RemoteEntry> entries = client.list("/folder//");
        assertEquals(List.of("folder/ a +% &é ", "folder/b", "folder/sub", "folder/z"),
                entries.stream().map(e -> e.path).toList());
        assertTrue(entries.get(2).directory);
        assertTrue(requests.stream().anyMatch(r -> "next +/=&2".equals(
                r.getRequestUrl().queryParameter("continuation-token"))));
    }

    @Test public void paginatedFolderRenameCopiesMarkersAndDeletesOnlySnapshot() throws Exception {
        objects.put("base/from/", new byte[0]);
        objects.put("base/from/a", ORIGINAL);
        objects.put("base/from/sub/b", ORIGINAL);
        objects.put("base/from/z", ORIGINAL);
        lateSourceKey = "base/from/arrived-after-copy";
        client.rename("from", "to");
        assertArrayEquals(ORIGINAL, objects.get("base/to/a"));
        assertArrayEquals(ORIGINAL, objects.get("base/to/sub/b"));
        assertArrayEquals(ORIGINAL, objects.get("base/to/z"));
        assertTrue(objects.containsKey("base/to/"));
        assertArrayEquals(ORIGINAL, objects.get(lateSourceKey));
        assertFalse(objects.containsKey("base/from/"));
        assertFalse(objects.containsKey("base/from/a"));
        client.delete("to", true);
        assertTrue(objects.keySet().stream().noneMatch(k -> k.startsWith("base/to/")));
    }

    @Test public void existingFilesAndImpliedFoldersCannotBeOverwritten() throws Exception {
        objects.put("base/a", ORIGINAL);
        objects.put("base/b", DESTINATION);
        objects.put("base/folder/child", DESTINATION);
        assertThrows(IOException.class, () -> client.rename("a", "b"));
        assertThrows(IOException.class, () -> client.rename("a", "folder"));
        assertThrows(IOException.class, () -> client.upload("folder", new ByteArrayInputStream(ORIGINAL), -1));
        assertThrows(IOException.class, () -> client.mkdir("b"));
        assertArrayEquals(ORIGINAL, objects.get("base/a"));
        assertArrayEquals(DESTINATION, objects.get("base/b"));
        assertArrayEquals(DESTINATION, objects.get("base/folder/child"));
        assertTrue(requests.stream().noneMatch(r -> "PUT".equals(r.getMethod())));
    }

    @Test public void racingRenameConflictKeepsSourceAndDestination() {
        objects.put("base/a", ORIGINAL);
        raceKey = "base/b";
        assertThrows(IOException.class, () -> client.rename("a", "b"));
        assertArrayEquals(ORIGINAL, objects.get("base/a"));
        assertArrayEquals(DESTINATION, objects.get("base/b"));
        assertTrue(requests.stream().noneMatch(r -> "DELETE".equals(r.getMethod())));
        RecordedRequest copy = requests.stream().filter(r -> "PUT".equals(r.getMethod())).findFirst().get();
        assertEquals("*", copy.getHeader("If-None-Match"));
        assertTrue(copy.getHeader("Authorization").contains(";host;if-none-match;x-amz-content-sha256;x-amz-date"));
    }

    @Test public void racingUploadAndMarkerConflictKeepDestination() {
        raceKey = "base/upload";
        assertThrows(IOException.class, () -> client.upload("upload", new ByteArrayInputStream(ORIGINAL), ORIGINAL.length));
        assertArrayEquals(DESTINATION, objects.get("base/upload"));
        raceKey = "base/folder/";
        assertThrows(IOException.class, () -> client.mkdir("folder"));
        assertArrayEquals(DESTINATION, objects.get("base/folder/"));
    }

    @Test public void copyFailureNeverDeletesAnySourceKeys() {
        objects.put("base/from/", new byte[0]);
        objects.put("base/from/a", ORIGINAL);
        objects.put("base/from/z", ORIGINAL);
        failCopyKey = "base/to/z";
        assertThrows(IOException.class, () -> client.rename("from", "to"));
        assertTrue(objects.containsKey("base/from/"));
        assertArrayEquals(ORIGINAL, objects.get("base/from/a"));
        assertArrayEquals(ORIGINAL, objects.get("base/from/z"));
        assertTrue(requests.stream().noneMatch(r -> "POST".equals(r.getMethod()) || "DELETE".equals(r.getMethod())));
    }

    @Test public void emptyFolderRenameAndSelfDescendantGuard() throws Exception {
        objects.put("base/empty/", new byte[0]);
        assertThrows(IOException.class, () -> client.rename("empty", "empty/child"));
        client.rename("empty", "renamed");
        assertFalse(objects.containsKey("base/empty/"));
        assertTrue(client.stat("renamed").directory);
    }

    @Test public void impliedFolderRenameIncludesEveryChildWithoutInventingMarker() throws Exception {
        objects.put("base/implied/a", ORIGINAL);
        objects.put("base/implied/b", ORIGINAL);
        objects.put("base/implied/sub/c", ORIGINAL);
        client.rename("implied", "renamed");
        assertTrue(objects.keySet().stream().noneMatch(k -> k.startsWith("base/implied/")));
        assertArrayEquals(ORIGINAL, objects.get("base/renamed/sub/c"));
        assertTrue(client.stat("renamed").directory);
    }

    @Test public void perObjectDeleteErrorsAreReportedEvenWithHttpSuccess() {
        objects.put("base/folder/a", ORIGINAL);
        deleteFailure = true;
        assertThrows(IOException.class, () -> client.delete("folder", true));
        assertArrayEquals(ORIGINAL, objects.get("base/folder/a"));
    }

    @Test public void paginationMustNotSilentlyTruncateOrLoop() {
        objects.put("base/from/a", ORIGINAL);
        objects.put("base/from/b", ORIGINAL);
        objects.put("base/from/c", ORIGINAL);
        malformedPagination = true;
        assertThrows(IOException.class, () -> client.list("from"));
        assertThrows(IOException.class, () -> client.delete("from", true));
        malformedPagination = false;
        repeatToken = true;
        assertThrows(IOException.class, () -> client.list("from"));
        assertTrue(objects.containsKey("base/from/a"));
        assertTrue(requests.stream().noneMatch(r -> "POST".equals(r.getMethod())));
    }

    @Test public void largeFolderDeletePagesAndBatchesAtOneThousandKeys() throws Exception {
        pageLimit = 600;
        objects.put("base/large/", new byte[0]);
        for (int i = 0; i < 1202; i++) objects.put("base/large/file-" + i, ORIGINAL);
        client.delete("large", true);
        assertTrue(objects.isEmpty());
        List<RecordedRequest> deletes = requests.stream().filter(r -> "POST".equals(r.getMethod())).toList();
        assertEquals(2, deletes.size());
        assertEquals(1000, deletes.get(0).getBody().clone().readUtf8().split("<Object>", -1).length - 1);
        assertEquals(203, deletes.get(1).getBody().clone().readUtf8().split("<Object>", -1).length - 1);
    }

    @Test public void authorizationFailuresAreNotMissingFolders() {
        listingFailure = "AccessDenied";
        assertThrows(IOException.class, () -> client.stat("missing"));
        assertThrows(IOException.class, () -> client.list(""));
    }

    @Test public void signedRequestsCarryConfiguredRegionAndExactEncodedKeys() throws Exception {
        String name = "測試 + 100% # &.txt";
        client.upload(name, new ByteArrayInputStream(ORIGINAL), ORIGINAL.length);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        client.download(name, output);
        assertArrayEquals(ORIGINAL, output.toByteArray());
        client.rename(name, "renamed");
        RecordedRequest source = requests.stream().filter(r -> "GET".equals(r.getMethod())
                && r.getRequestUrl().queryParameter("list-type") == null).findFirst().get();
        assertEquals("/bucket/base/" + S3Signer.uriEncode(name, false), source.getRequestUrl().encodedPath());
        RecordedRequest copied = requests.stream().filter(r -> "PUT".equals(r.getMethod())
                && r.getRequestUrl().encodedPath().endsWith("/renamed")).findFirst().get();
        assertEquals("text/plain", copied.getHeader("Content-Type"));
        assertEquals("preserved", copied.getHeader("x-amz-meta-note"));
        assertTrue(requests.stream().anyMatch(r -> "GET".equals(r.getMethod())
                && "identity".equals(r.getHeader("Accept-Encoding"))));
        for (RecordedRequest request : requests) {
            String auth = request.getHeader("Authorization");
            assertTrue(auth.contains("/eu-west-2/s3/aws4_request"));
            String signedNames = auth.substring(auth.indexOf("SignedHeaders=") + 14, auth.indexOf(", Signature="));
            Map<String, String> headers = new LinkedHashMap<>();
            for (String header : signedNames.split(";")) headers.put(header, request.getHeader(header));
            Map<String, String> query = new LinkedHashMap<>();
            for (String key : request.getRequestUrl().queryParameterNames()) {
                query.put(key, request.getRequestUrl().queryParameter(key));
            }
            String payloadHash = S3Signer.sha256Hex(request.getBody().clone().readByteArray());
            assertEquals(payloadHash, request.getHeader("x-amz-content-sha256"));
            assertEquals(S3Signer.sign(request.getMethod(), request.getRequestUrl().encodedPath(), query,
                    headers, payloadHash, "eu-west-2", "access", "secret", request.getHeader("x-amz-date")).authorization(), auth);
        }
    }

    @Test public void downloadPreservesGzipEncodedObjectBytesAndListedSize() throws Exception {
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(compressed)) {
            gzip.write("compressible object contents\n".repeat(100).getBytes(StandardCharsets.UTF_8));
        }
        byte[] stored = compressed.toByteArray();
        gzipKey = "base/encoded.gz";
        objects.put(gzipKey, stored);
        RemoteEntry listed = client.list("").get(0);
        assertEquals("encoded.gz", listed.path);
        assertEquals(stored.length, listed.size);

        ByteArrayOutputStream downloaded = new ByteArrayOutputStream();
        client.download(listed.path, downloaded);

        assertArrayEquals(stored, downloaded.toByteArray());
        assertEquals(listed.size, downloaded.size());
        RecordedRequest download = requests.stream().filter(r -> "GET".equals(r.getMethod())
                && r.getRequestUrl().encodedPath().endsWith("/encoded.gz")).findFirst().get();
        assertEquals("identity", download.getHeader("Accept-Encoding"));
        assertTrue(download.getHeader("Authorization").contains("SignedHeaders=accept-encoding;"));
    }

    private MockResponse serve(RecordedRequest request) {
        HttpUrl url = request.getRequestUrl();
        String key = URI.create(url.toString()).getPath().substring("/bucket".length());
        if (key.startsWith("/")) key = key.substring(1);
        switch (request.getMethod()) {
            case "HEAD":
                return new MockResponse().setResponseCode(objects.containsKey(key) ? 200 : 404)
                        .setHeader("Content-Length", objects.containsKey(key) ? objects.get(key).length : 0);
            case "GET":
                if ("2".equals(url.queryParameter("list-type"))) return listing(url);
                if (!objects.containsKey(key)) return reply(404, "");
                MockResponse object = new MockResponse().setBody(new Buffer().write(objects.get(key)))
                        .setHeader("Content-Type", "text/plain").setHeader("x-amz-meta-note", "preserved");
                if (key.equals(gzipKey)) object.setHeader("Content-Encoding", "gzip");
                return object;
            case "PUT":
                if (key.equals(raceKey)) objects.put(key, DESTINATION);
                if (!"*".equals(request.getHeader("If-None-Match"))) return reply(400, "Missing destination precondition");
                if (objects.containsKey(key)) return reply(412, "Already exists");
                if (key.equals(failCopyKey)) return reply(500, "write failed");
                objects.put(key, request.getBody().clone().readByteArray());
                if (lateSourceKey != null) objects.put(lateSourceKey, ORIGINAL);
                return reply(200, "");
            case "DELETE":
                objects.remove(key);
                return reply(204, "");
            case "POST":
                if (deleteFailure) return reply(200, "<DeleteResult xmlns='http://s3.amazonaws.com/doc/2006-03-01/'>"
                        + "<Error xmlns='http://s3.amazonaws.com/doc/2006-03-01/'><Code>AccessDenied</Code></Error></DeleteResult>");
                String body = request.getBody().clone().readUtf8();
                java.util.regex.Matcher keys = java.util.regex.Pattern.compile("<Key>(.*?)</Key>").matcher(body);
                while (keys.find()) objects.remove(unescape(keys.group(1)));
                return reply(200, "<DeleteResult/>");
            default:
                return reply(405, "");
        }
    }

    private MockResponse listing(HttpUrl url) {
        if (listingFailure != null) return reply(403, listingFailure);
        String prefix = url.queryParameter("prefix");
        if (prefix == null) prefix = "";
        boolean delimited = "/".equals(url.queryParameter("delimiter"));
        Map<String, Boolean> found = new TreeMap<>();
        for (String key : objects.keySet()) {
            if (!key.startsWith(prefix)) continue;
            int slash = key.indexOf('/', prefix.length());
            if (delimited && slash >= 0) found.put(key.substring(0, slash + 1), true);
            else found.put(key, false);
        }
        List<String> keys = new ArrayList<>(found.keySet());
        String continuation = url.queryParameter("continuation-token");
        int offset = continuation == null ? 0 : Integer.parseInt(continuation.substring(continuation.lastIndexOf('&') + 1));
        int pageSize = Math.min(pageLimit, Integer.parseInt(url.queryParameter("max-keys")));
        int end = Math.min(offset + pageSize, keys.size());
        StringBuilder xml = new StringBuilder("<ListBucketResult xmlns='http://s3.amazonaws.com/doc/2006-03-01/'>");
        for (int i = offset; i < end; i++) {
            String key = keys.get(i);
            if (found.get(key)) xml.append("<CommonPrefixes><Prefix>").append(escape(key)).append("</Prefix></CommonPrefixes>");
            else xml.append("<Contents><Key>").append(escape(key)).append("</Key><Size>")
                    .append(objects.get(key).length).append("</Size></Contents>");
        }
        boolean more = end < keys.size();
        xml.append("<IsTruncated>").append(more).append("</IsTruncated>");
        if (more && !malformedPagination) xml.append("<NextContinuationToken>")
                .append(escape("next +/=&" + (repeatToken ? 0 : end))).append("</NextContinuationToken>");
        return reply(200, xml.append("</ListBucketResult>").toString());
    }

    private static MockResponse reply(int status, String body) {
        return new MockResponse().setResponseCode(status).setHeader("Content-Type", "application/xml").setBody(body);
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String unescape(String value) {
        return value.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&");
    }
}
