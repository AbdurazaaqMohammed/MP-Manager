package io.github.abdurazaaqmohammed.data.network.s3;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.RequestBody;

/**
 * Request signing core and header helpers extracted from {@link S3RemoteClient}
 * unchanged (AGENTS 5.6): public static methods with explicit parameters and
 * byte-identical method bodies.
 */
public final class S3RequestOps {

    private S3RequestOps() {
    }

    public static Request signed(HttpUrl endpoint, String bucket, String region,
                                 String accessKey, String secretKey,
                                 String method, String key, Map<String, String> query,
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

    public static String hostHeader(HttpUrl url) {
        int port = url.port();
        boolean defaultPort = (url.isHttps() && port == 443) || (!url.isHttps() && port == 80);
        return defaultPort ? url.host() : url.host() + ":" + port;
    }

    public static String amzDate() {
        SimpleDateFormat format = new SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date());
    }
}