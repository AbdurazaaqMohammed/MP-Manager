package io.github.abdurazaaqmohammed.feature.files.network.s3;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

import io.github.abdurazaaqmohammed.feature.files.network.RemoteClient;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteEntry;
import io.github.abdurazaaqmohammed.feature.files.network.RemotePath;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Blocking S3 client for path-style endpoints (AWS S3, Cloudflare R2, MinIO).
 * Every request is signed with {@link S3Signer} revision 4; no SDK is linked
 * in, which keeps the APK small and avoids a second OkHttp.
 *
 * <p>Paths are relative to the configured bucket/prefix. Directory semantics
 * are emulated with zero-byte marker objects and prefix listing, matching the
 * console view of object storage.</p>
 */
public final class S3RemoteClient implements RemoteClient {

    private static final MediaType OCTET_STREAM =
            MediaType.get("application/octet-stream");
    private static final int MAX_KEYS = 1000;
    private static final int BUFFER = 64 * 1024;

    private final OkHttpClient http;
    private final HttpUrl endpoint;
    private final String bucket;
    private final String prefix;
    private final String region;
    private final String accessKey;
    private final String secretKey;

    public S3RemoteClient(String endpoint, String bucket, String prefix, String region,
                          String accessKey, String secretKey) {
        if (endpoint == null || endpoint.trim().isEmpty()) {
            throw new IllegalArgumentException("Endpoint is required");
        }
        if (bucket == null || bucket.trim().isEmpty()) {
            throw new IllegalArgumentException("Bucket is required");
        }
        this.endpoint = HttpUrl.get(endpoint.trim()).newBuilder()
                .encodedPath("/").encodedQuery(null).fragment(null).build();
        this.bucket = bucket.trim();
        this.prefix = prefix == null ? "" : RemotePath.normalize(prefix);
        this.region = region == null || region.trim().isEmpty()
                ? "us-east-1" : region.trim();
        if (accessKey == null || accessKey.isEmpty()) {
            throw new IllegalArgumentException("Access key is required");
        }
        if (secretKey == null || secretKey.isEmpty()) {
            throw new IllegalArgumentException("Secret key is required");
        }
        this.accessKey = accessKey;
        this.secretKey = secretKey;
        this.http = new OkHttpClient.Builder()
                .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                .writeTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                .build();
    }

    @Override
    public List<RemoteEntry> list(String directory) throws IOException {
        String normalized = RemotePath.normalize(directory);
        String keyPrefix = normalized.isEmpty()
                ? (prefix.isEmpty() ? "" : prefix + "/")
                : objectKey(normalized) + "/";
        Map<String, RemoteEntry> entries = new LinkedHashMap<>();
        Set<String> tokens = new LinkedHashSet<>();
        String token = null;
        do {
            Map<String, String> query = new LinkedHashMap<>();
            query.put("list-type", "2");
            query.put("delimiter", "/");
            query.put("max-keys", String.valueOf(MAX_KEYS));
            if (!keyPrefix.isEmpty()) query.put("prefix", keyPrefix);
            if (token != null) query.put("continuation-token", token);

            Document document = xml(execute(signed("GET", "", query, new byte[0])));
            for (Element contents : elements(document, "Contents")) {
                String key = childText(contents, "Key");
                if (key == null || key.equals(keyPrefix)) continue;
                requirePrefix(key, keyPrefix);
                long size = parseLong(childText(contents, "Size"));
                long modified = parseDate(childText(contents, "LastModified"));
                boolean directoryEntry = key.endsWith("/");
                String path = relative(key);
                entries.put(path, new RemoteEntry(path, directoryEntry, size, modified));
            }
            for (Element common : elements(document, "CommonPrefixes")) {
                String value = childText(common, "Prefix");
                if (value == null || value.equals(keyPrefix) || !value.endsWith("/")) continue;
                requirePrefix(value, keyPrefix);
                String path = relative(value);
                entries.put(path, new RemoteEntry(path, true, 0, 0));
            }
            token = nextToken(document, tokens);
        } while (token != null);
        return new ArrayList<>(entries.values());
    }

    @Override
    public RemoteEntry stat(String path) throws IOException {
        String normalized = RemotePath.normalize(path);
        if (normalized.isEmpty()) return new RemoteEntry("", true, 0, 0);
        Response response = execute(signed("HEAD", objectKey(normalized), null, new byte[0]));
        try {
            if (response.code() != 404) {
                requireSuccess(response, "stat " + normalized);
                long size = parseLong(response.headers().get("Content-Length"));
                long modified = response.headers().getDate("Last-Modified") == null
                        ? 0 : response.headers().getDate("Last-Modified").getTime();
                return new RemoteEntry(normalized, false, size, modified);
            }
        } finally {
            response.close();
        }
        // A folder may have only a marker, only descendants, or both. HEAD on
        // the unsuffixed key cannot distinguish any of these from a missing path.
        String keyPrefix = objectKey(normalized) + "/";
        Map<String, String> query = new LinkedHashMap<>();
        query.put("list-type", "2");
        query.put("prefix", keyPrefix);
        query.put("max-keys", "1");
        Set<String> tokens = new LinkedHashSet<>();
        String token;
        do {
            Document document = xml(execute(signed("GET", "", query, new byte[0])));
            for (Element contents : elements(document, "Contents")) {
                String key = childText(contents, "Key");
                if (key != null) {
                    requirePrefix(key, keyPrefix);
                    return new RemoteEntry(normalized, true, 0, 0);
                }
            }
            token = nextToken(document, tokens);
            if (token != null) query.put("continuation-token", token);
        } while (token != null);
        return null;
    }

    @Override
    public void download(String path, OutputStream destination) throws IOException {
        String normalized = RemotePath.normalize(path);
        if (normalized.isEmpty()) throw new IOException("Cannot download the bucket root");
        // Download stored object bytes even when its metadata says gzip.
        Response response = execute(signed("GET", objectKey(normalized), null, new byte[0],
                Map.of("Accept-Encoding", "identity")));
        try {
            if (response.code() == 404) throw new IOException("Not found: " + normalized);
            requireSuccess(response, "download " + normalized);
            ResponseBody body = response.body();
            if (body == null) throw new IOException("Empty response");
            try (InputStream in = new BufferedInputStream(body.byteStream())) {
                byte[] buffer = new byte[BUFFER];
                int read;
                while ((read = in.read(buffer)) > 0) destination.write(buffer, 0, read);
            }
            destination.flush();
        } finally {
            response.close();
        }
    }

    @Override
    public void upload(String path, InputStream source, long size) throws IOException {
        String normalized = RemotePath.normalize(path);
        if (normalized.isEmpty()) throw new IOException("Cannot upload to the bucket root");
        String key = objectKey(normalized);
        RemoteEntry existing = stat(normalized);
        if (existing != null) throw new IOException("Already exists: " + normalized);
        putObjectIfAbsent(key, source, size, new LinkedHashMap<>());
    }

    private void putObjectIfAbsent(String key, InputStream source, long size,
                                   Map<String, String> metadata) throws IOException {
        // Signing needs the payload digest, so spool once; this keeps memory flat
        // for multi-gigabyte objects while allowing an exact Content-Length.
        File spool = File.createTempFile("s3-upload-", ".bin");
        try {
            byte[] hash = new byte[32];
            try (OutputStream out = new BufferedOutputStream(new FileOutputStream(spool))) {
                java.security.MessageDigest digest = sha256();
                byte[] buffer = new byte[BUFFER];
                long total = 0;
                int read;
                while ((read = source.read(buffer)) > 0) {
                    out.write(buffer, 0, read);
                    digest.update(buffer, 0, read);
                    total += read;
                }
                if (size >= 0 && total != size) {
                    throw new IOException("Source changed while uploading: expected "
                            + size + " bytes, read " + total);
                }
                System.arraycopy(digest.digest(), 0, hash, 0, 32);
            }
            RequestBody body = new RequestBody() {
                @Override public MediaType contentType() {
                    String type = metadata.get("content-type");
                    return type == null ? OCTET_STREAM : MediaType.get(type);
                }
                @Override public long contentLength() { return spool.length(); }
                @Override public void writeTo(okio.BufferedSink sink) throws IOException {
                    try (InputStream in = new FileInputStream(spool)) {
                        byte[] buffer = new byte[BUFFER];
                        int read;
                        while ((read = in.read(buffer)) > 0) sink.write(buffer, 0, read);
                    }
                }
            };
            Map<String, String> headers = new LinkedHashMap<>(metadata);
            headers.put("If-None-Match", "*");
            Response response = execute(signed("PUT", key, null, body, hex(hash), headers));
            try {
                requireSuccess(response, "upload " + key);
            } finally {
                response.close();
            }
        } finally {
            if (!spool.delete()) spool.deleteOnExit();
        }
    }

    @Override
    public void mkdir(String path) throws IOException {
        String normalized = RemotePath.normalize(path);
        if (normalized.isEmpty()) return;
        if (stat(normalized) != null) throw new IOException("Already exists: " + normalized);
        String key = objectKey(normalized) + "/";
        Response response = execute(signed("PUT", key, null, new byte[0],
                Map.of("If-None-Match", "*")));
        try {
            requireSuccess(response, "mkdir " + normalized);
        } finally {
            response.close();
        }
    }

    @Override
    public void rename(String path, String destination) throws IOException {
        String from = RemotePath.normalize(path);
        String to = RemotePath.normalize(destination);
        if (from.isEmpty() || to.isEmpty()) throw new IOException("Cannot rename the root");
        if (from.equals(to)) return;
        RemoteEntry entry = stat(from);
        if (entry == null) throw new IOException("Not found: " + from);
        if (entry.directory && to.startsWith(from + "/")) {
            throw new IOException("Cannot move a folder into itself");
        }
        if (stat(to) != null) throw new IOException("Already exists: " + to);
        if (!entry.directory) {
            copyObject(objectKey(from), objectKey(to));
            deleteObject(objectKey(from));
            return;
        }
        List<String> sourceKeys = keysUnder(objectKey(from) + "/");
        for (String key : sourceKeys) {
            String target = objectKey(to) + key.substring(objectKey(from).length());
            copyObject(key, target);
        }
        // Do not re-list after copying: newly arriving source objects were not
        // copied and must never be included in the delete batch.
        deleteKeys(sourceKeys);
    }

    @Override
    public void delete(String path, boolean directory) throws IOException {
        String normalized = RemotePath.normalize(path);
        if (normalized.isEmpty()) throw new IOException("Cannot delete the bucket root");
        if (!directory) {
            deleteObject(objectKey(normalized));
            return;
        }
        List<String> keys = keysUnder(objectKey(normalized) + "/");
        deleteKeys(keys);
    }

    @Override
    public void close() {
        http.dispatcher().executorService().shutdown();
        http.connectionPool().evictAll();
    }

    // ------------------------------------------------------------------
    // object operations

    private void copyObject(String fromKey, String toKey) throws IOException {
        // CopyObject destination preconditions are not supported by every S3
        // provider (R2 documents source conditions only). Conditional PutObject
        // provides the atomic create-if-absent operation on both AWS and R2.
        // Spooling bounds memory and permits payload signing without trusting
        // a provider to honour an unsupported CopyObject header.
        try (Response response = execute(signed("GET", fromKey, null, new byte[0],
                Map.of("Accept-Encoding", "identity")))) {
            requireSuccess(response, "read rename source " + fromKey);
            ResponseBody body = response.body();
            if (body == null) throw new IOException("Empty rename source response");
            Map<String, String> metadata = new LinkedHashMap<>();
            for (String name : response.headers().names()) {
                String lower = name.toLowerCase(Locale.ROOT);
                if (lower.startsWith("x-amz-meta-") || lower.equals("content-type")
                        || lower.equals("cache-control") || lower.equals("content-disposition")
                        || lower.equals("content-encoding") || lower.equals("content-language")
                        || lower.equals("expires")) {
                    metadata.put(lower, response.header(name));
                }
            }
            putObjectIfAbsent(toKey, body.byteStream(), body.contentLength(), metadata);
        }
    }

    private void deleteObject(String key) throws IOException {
        Response response = execute(signed("DELETE", key, null, new byte[0]));
        try {
            if (response.code() == 404) return;
            requireSuccess(response, "delete " + key);
        } finally {
            response.close();
        }
    }

    private void deleteKeys(List<String> keys) throws IOException {
        for (int start = 0; start < keys.size(); start += MAX_KEYS) {
            List<String> batch = keys.subList(start, Math.min(start + MAX_KEYS, keys.size()));
            StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>");
            xml.append("<Delete><Quiet>true</Quiet>");
            for (String key : batch) {
                xml.append("<Object><Key>").append(escapeXml(key)).append("</Key></Object>");
            }
            xml.append("</Delete>");
            byte[] body = xml.toString().getBytes(StandardCharsets.UTF_8);
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("Content-MD5", Base64.getEncoder().encodeToString(md5(body)));
            Map<String, String> query = new LinkedHashMap<>();
            query.put("delete", "");
            Document result = xml(execute(signed("POST", "", query, body, headers)));
            if (!elements(result, "Error").isEmpty()) throw new IOException("S3 object deletion failed");
        }
    }

    /** All object keys under {@code keyPrefix}, paging through ListObjectsV2. */
    private List<String> keysUnder(String keyPrefix) throws IOException {
        Set<String> keys = new LinkedHashSet<>();
        Set<String> tokens = new LinkedHashSet<>();
        String token = null;
        do {
            Map<String, String> query = new LinkedHashMap<>();
            query.put("list-type", "2");
            query.put("max-keys", String.valueOf(MAX_KEYS));
            query.put("prefix", keyPrefix);
            if (token != null) query.put("continuation-token", token);
            Document document = xml(execute(signed("GET", "", query, new byte[0])));
            for (Element contents : elements(document, "Contents")) {
                String key = childText(contents, "Key");
                if (key != null) {
                    requirePrefix(key, keyPrefix);
                    keys.add(key); // Includes the exact directory marker.
                }
            }
            token = nextToken(document, tokens);
        } while (token != null);
        return new ArrayList<>(keys);
    }

    private static String nextToken(Document document, Set<String> seen) throws IOException {
        Element root = document.getDocumentElement();
        if (!"true".equalsIgnoreCase(String.valueOf(childText(root, "IsTruncated")).trim())) {
            return null;
        }
        String token = childText(root, "NextContinuationToken");
        if (token == null || token.isEmpty() || !seen.add(token)) {
            throw new IOException("Invalid S3 listing continuation token");
        }
        return token;
    }

    private static void requirePrefix(String key, String keyPrefix) throws IOException {
        if (!key.startsWith(keyPrefix)) throw new IOException("S3 returned a key outside the requested folder");
    }

    // ------------------------------------------------------------------
    // request signing

    private Request signed(String method, String key, Map<String, String> query,
                                   byte[] body) throws IOException {
        return signed(method, key, query, body, null);
    }

    private Request signed(String method, String key, Map<String, String> query,
                                   byte[] body, Map<String, String> extraHeaders)
            throws IOException {
        return signed(method, key, query, RequestBody.create(body, OCTET_STREAM),
                S3Signer.sha256Hex(body), extraHeaders);
    }

    private Request signed(String method, String key, Map<String, String> query,
                                   RequestBody body, String payloadHash)
            throws IOException {
        return signed(method, key, query, body, payloadHash, null);
    }

    private Request signed(String method, String key, Map<String, String> query,
                                   RequestBody body, String payloadHash,
                                   Map<String, String> extraHeaders) throws IOException {
        String encodedPath = "/" + S3Signer.uriEncode(bucket, false);
        if (key != null && !key.isEmpty()) {
            encodedPath += "/" + S3Signer.uriEncode(key, false);
        }
        Map<String, String> effectiveQuery = query == null ? new LinkedHashMap<>() : query;
        HttpUrl url = endpoint.newBuilder()
                .encodedPath(encodedPath)
                .encodedQuery(effectiveQuery.isEmpty()
                        ? null : S3Signer.canonicalQuery(effectiveQuery))
                .build();
        String amzDate = amzDate();
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("host", hostHeader(url));
        headers.put("x-amz-content-sha256", payloadHash);
        headers.put("x-amz-date", amzDate);
        if (extraHeaders != null) headers.putAll(extraHeaders);
        S3Signer.Signed signed = S3Signer.sign(method, encodedPath, effectiveQuery,
                headers, payloadHash, region, accessKey, secretKey, amzDate);
        Request.Builder builder = new Request.Builder()
                .url(url)
                .header("x-amz-date", amzDate)
                .header("x-amz-content-sha256", payloadHash)
                .header("Authorization", signed.authorization());
        if (extraHeaders != null) {
            for (Map.Entry<String, String> entry : extraHeaders.entrySet()) {
                builder.header(entry.getKey(), entry.getValue());
            }
        }
        builder.method(method, "GET".equals(method) || "HEAD".equals(method)
                || "DELETE".equals(method) ? null : body);
        return builder.build();
    }

    private Response execute(Request request) throws IOException {
        return http.newCall(request).execute();
    }

    private static String hostHeader(HttpUrl url) {
        int port = url.port();
        boolean defaultPort = (url.isHttps() && port == 443) || (!url.isHttps() && port == 80);
        return defaultPort ? url.host() : url.host() + ":" + port;
    }

    private static String amzDate() {
        SimpleDateFormat format = new SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date());
    }

    // ------------------------------------------------------------------
    // responses

    private static Document xml(Response response) throws IOException {
        try (ResponseBody body = response.body()) {
            requireSuccess(response, "request");
            if (body == null) throw new IOException("Empty response");
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            try {
                factory.setFeature(
                        "http://apache.org/xml/features/disallow-doctype-decl", true);
            } catch (Exception ignored) {
                // Older parsers may not expose the feature; defaults still apply.
            }
            DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(new ByteArrayInputStream(body.bytes()));
        } catch (javax.xml.parsers.ParserConfigurationException
                 | org.xml.sax.SAXException e) {
            throw new IOException("Cannot parse the S3 response", e);
        }
    }

    private static void requireSuccess(Response response, String what) throws IOException {
        if (response.isSuccessful()) return;
        String detail = "";
        ResponseBody body = response.body();
        if (body != null) {
            try (InputStream in = body.byteStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[512];
                int read;
                while ((read = in.read(buffer)) > 0 && out.size() < 4096) {
                    out.write(buffer, 0, read);
                }
                detail = out.toString("UTF-8");
            } catch (Exception ignored) {
            }
        }
        throw new IOException("S3 " + response.code() + " on " + what
                + (detail.isEmpty() ? "" : ": " + detail));
    }

    private static List<Element> elements(Document document, String name) {
        NodeList nodes = document.getElementsByTagNameNS("*", name);
        List<Element> result = new ArrayList<>(nodes.getLength());
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node instanceof Element) result.add((Element) node);
        }
        return result;
    }

    private static String childText(Element parent, String name) {
        if (parent == null) return null;
        NodeList nodes = parent.getElementsByTagNameNS("*", name);
        if (nodes.getLength() == 0) return null;
        String text = nodes.item(0).getTextContent();
        return text;
    }

    private static long parseLong(String value) {
        if (value == null) return 0;
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static long parseDate(String value) {
        if (value == null || value.isEmpty()) return 0;
        String[] patterns = {"yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'"};
        for (String pattern : patterns) {
            SimpleDateFormat format = new SimpleDateFormat(pattern, Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            try {
                return format.parse(value).getTime();
            } catch (ParseException ignored) {
            }
        }
        return 0;
    }

    private String objectKey(String path) {
        String normalized = RemotePath.normalize(path);
        return prefix.isEmpty() ? normalized
                : (normalized.isEmpty() ? prefix : prefix + "/" + normalized);
    }

    private String relative(String key) {
        String result = key;
        if (!prefix.isEmpty() && result.startsWith(prefix + "/")) {
            result = result.substring(prefix.length() + 1);
        }
        return RemotePath.normalize(result);
    }

    private static byte[] md5(byte[] data) {
        try {
            return java.security.MessageDigest.getInstance("MD5").digest(data);
        } catch (Exception e) {
            throw new IllegalStateException("MD5 unavailable", e);
        }
    }

    private static java.security.MessageDigest sha256() {
        try {
            return java.security.MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String hex(byte[] data) {
        char[] digits = "0123456789abcdef".toCharArray();
        char[] out = new char[data.length * 2];
        for (int i = 0; i < data.length; i++) {
            int c = data[i] & 0xFF;
            out[i * 2] = digits[c >> 4];
            out[i * 2 + 1] = digits[c & 0x0F];
        }
        return new String(out);
    }

    private static String escapeXml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
