package io.github.abdurazaaqmohammed.feature.files.network.s3;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.TreeMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * AWS Signature Version 4 for S3-compatible endpoints (AWS S3, Cloudflare R2,
 * MinIO). Compact enough to avoid pulling a full S3 SDK; the signing inputs are
 * pure functions so they can be checked against AWS's published examples.
 */
public final class S3Signer {

    public static final String ALGORITHM = "AWS4-HMAC-SHA256";
    private static final String SERVICE = "s3";
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    public record Signed(String authorization, String canonicalRequest,
                         String stringToSign, String signature) {
    }

    private S3Signer() {
    }

    /**
     * Signs one request. {@code headers} must contain {@code host},
     * {@code x-amz-content-sha256} and {@code x-amz-date}; every entry supplied
     * is included in the signed-header set.
     */
    public static Signed sign(String method, String canonicalUri,
                              Map<String, String> query, Map<String, String> headers,
                              String payloadHash, String region, String accessKey,
                              String secretKey, String amzDate) {
        String canonicalQuery = canonicalQuery(query);
        TreeMap<String, String> sortedHeaders = new TreeMap<>();
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            sortedHeaders.put(entry.getKey().toLowerCase(java.util.Locale.ROOT),
                    entry.getValue().trim());
        }
        StringBuilder canonicalHeaders = new StringBuilder();
        StringBuilder signedHeaders = new StringBuilder();
        for (Map.Entry<String, String> entry : sortedHeaders.entrySet()) {
            if (canonicalHeaders.length() > 0) signedHeaders.append(';');
            signedHeaders.append(entry.getKey());
            canonicalHeaders.append(entry.getKey()).append(':')
                    .append(collapseSpaces(entry.getValue())).append('\n');
        }
        String canonicalRequest = method + "\n"
                + (canonicalUri.isEmpty() ? "/" : canonicalUri) + "\n"
                + canonicalQuery + "\n"
                + canonicalHeaders + "\n"
                + signedHeaders + "\n"
                + payloadHash;
        String dateStamp = amzDate.substring(0, 8);
        String scope = dateStamp + "/" + region + "/" + SERVICE + "/aws4_request";
        String stringToSign = ALGORITHM + "\n" + amzDate + "\n" + scope + "\n"
                + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));
        byte[] key = signingKey(secretKey, dateStamp, region);
        String signature = hex(hmac(key, stringToSign));
        String authorization = ALGORITHM + " Credential=" + accessKey + "/" + scope
                + ", SignedHeaders=" + signedHeaders + ", Signature=" + signature;
        return new Signed(authorization, canonicalRequest, stringToSign, signature);
    }

    public static String canonicalQuery(Map<String, String> query) {
        if (query == null || query.isEmpty()) return "";
        TreeMap<String, String> encoded = new TreeMap<>();
        for (Map.Entry<String, String> entry : query.entrySet()) {
            String name = uriEncode(entry.getKey(), true);
            String value = entry.getValue() == null ? "" : uriEncode(entry.getValue(), true);
            encoded.put(name, value);
        }
        StringBuilder result = new StringBuilder();
        for (Map.Entry<String, String> entry : encoded.entrySet()) {
            if (result.length() > 0) result.append('&');
            result.append(entry.getKey()).append('=').append(entry.getValue());
        }
        return result.toString();
    }

    /** RFC 3986 encoding; S3 keeps '/' unencoded in object keys. */
    public static String uriEncode(String value, boolean encodeSlash) {
        StringBuilder result = new StringBuilder();
        for (byte raw : value.getBytes(StandardCharsets.UTF_8)) {
            int c = raw & 0xFF;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_'
                    || c == '.' || c == '~' || (c == '/' && !encodeSlash)) {
                result.append((char) c);
            } else {
                result.append('%').append(Character.toUpperCase(HEX[c >> 4]))
                        .append(Character.toUpperCase(HEX[c & 0x0F]));
            }
        }
        return result.toString();
    }

    public static String sha256Hex(byte[] data) {
        try {
            return hex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static String emptyPayloadHash() {
        return sha256Hex(new byte[0]);
    }

    private static byte[] signingKey(String secretKey, String dateStamp, String region) {
        byte[] date = hmac(("AWS4" + secretKey).getBytes(StandardCharsets.UTF_8), dateStamp);
        byte[] regional = hmac(date, region);
        byte[] service = hmac(regional, SERVICE);
        return hmac(service, "aws4_request");
    }

    private static byte[] hmac(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }

    private static String hex(byte[] data) {
        char[] out = new char[data.length * 2];
        for (int i = 0; i < data.length; i++) {
            int c = data[i] & 0xFF;
            out[i * 2] = HEX[c >> 4];
            out[i * 2 + 1] = HEX[c & 0x0F];
        }
        return new String(out);
    }

    private static String collapseSpaces(String value) {
        return value.trim().replaceAll(" +", " ");
    }
}
