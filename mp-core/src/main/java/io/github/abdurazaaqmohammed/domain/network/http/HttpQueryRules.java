package io.github.abdurazaaqmohammed.domain.network.http;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Query-string helpers extracted verbatim from
 * feature/httpserv/FileHttpServer.java:796-802 and :810-821.
 */
public final class HttpQueryRules {

    private HttpQueryRules() {}

    /** Parsed from feature/httpserv/FileHttpServer.java:810-821. */
    public static Map<String, String> parseQuery(String query) {
        Map<String, String> values = new LinkedHashMap<>();
        if (query == null || query.isEmpty()) return values;
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) continue;
            int equals = pair.indexOf('=');
            String key = decodeQuery(equals < 0 ? pair : pair.substring(0, equals));
            String value = equals < 0 ? "" : decodeQuery(pair.substring(equals + 1));
            values.putIfAbsent(key, value);
        }
        return values;
    }

    /** Parsed from feature/httpserv/FileHttpServer.java:796-802. */
    public static String decodeQuery(String value) {
        try {
            return URLDecoder.decode(value, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }
}