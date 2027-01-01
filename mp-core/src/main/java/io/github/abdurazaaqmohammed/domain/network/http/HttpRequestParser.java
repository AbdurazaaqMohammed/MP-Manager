package io.github.abdurazaaqmohammed.domain.network.http;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Request head reader extracted verbatim from
 * feature/httpserv/FileHttpServer.java:823-877 and :924-947.
 */
public final class HttpRequestParser {
    /** Request line ceiling; ordinary browsers stay far below this. */
    private static final int MAX_REQUEST_LINE_BYTES = 8 * 1024;
    /** Combined header ceiling, including the request line. */
    private static final int MAX_HEADER_BYTES = 32 * 1024;

    private HttpRequestParser() {}

    /** Parsed from feature/httpserv/FileHttpServer.java:823-856. */
    public static Request readRequest(InputStream stream) throws IOException, RequestException {
        ByteArrayOutputStream total = new ByteArrayOutputStream(512);
        String requestLine = readLine(stream, MAX_REQUEST_LINE_BYTES, total);
        if (requestLine == null) return null;
        String[] parts = requestLine.split(" ");
        if (parts.length != 3) throw new RequestException(400, "Bad request");
        Request request = new Request();
        request.method = parts[0];
        request.target = parts[1];
        if (!"HTTP/1.0".equals(parts[2]) && !"HTTP/1.1".equals(parts[2])) {
            throw new RequestException(400, "Unsupported HTTP version");
        }
        if (!request.target.startsWith("/")) {
            throw new RequestException(400, "Bad request target");
        }
        int question = request.target.indexOf('?');
        request.path = question < 0 ? request.target : request.target.substring(0, question);
        request.query = question < 0 ? "" : request.target.substring(question + 1);
        request.headers = new LinkedHashMap<>();
        while (true) {
            String line = readLine(stream, MAX_HEADER_BYTES, total);
            if (line == null) throw new RequestException(400, "Incomplete request");
            if (line.isEmpty()) break;
            if (line.charAt(0) == ' ' || line.charAt(0) == '\t') {
                throw new RequestException(400, "Bad header");
            }
            int colon = line.indexOf(':');
            if (colon <= 0) throw new RequestException(400, "Bad header");
            String key = line.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String value = line.substring(colon + 1).trim();
            request.headers.putIfAbsent(key, value);
        }
        return request;
    }

    /** Parsed from feature/httpserv/FileHttpServer.java:858-877. */
    private static String readLine(InputStream stream, int maxLine, ByteArrayOutputStream total)
            throws IOException, RequestException {
        ByteArrayOutputStream line = new ByteArrayOutputStream(128);
        int value;
        while ((value = stream.read()) != -1) {
            if (value == '\n') {
                byte[] bytes = line.toByteArray();
                int length = bytes.length;
                if (length > 0 && bytes[length - 1] == '\r') length--;
                return new String(bytes, 0, length, StandardCharsets.ISO_8859_1);
            }
            line.write(value);
            total.write(value);
            if (line.size() > maxLine || total.size() > MAX_HEADER_BYTES) {
                throw new RequestException(431, "Request headers too large");
            }
        }
        if (line.size() == 0) return null;
        return new String(line.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    /** Parsed from feature/httpserv/FileHttpServer.java:924-938; bodyStream(Socket) dropped. */
    public static final class Request {
        public String method;
        public String target;
        public String path;
        public String query;
        public Map<String, String> headers;
    }

    /** Parsed from feature/httpserv/FileHttpServer.java:940-947. */
    public static final class RequestException extends Exception {
        public final int status;

        RequestException(int status, String message) {
            super(message);
            this.status = status;
        }
    }
}