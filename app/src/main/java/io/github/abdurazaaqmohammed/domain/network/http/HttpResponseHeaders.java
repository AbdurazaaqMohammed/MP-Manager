package io.github.abdurazaaqmohammed.domain.network.http;

import io.github.abdurazaaqmohammed.domain.network.FileHttpServerRules;

/**
 * Response head builder extracted verbatim from
 * feature/httpserv/FileHttpServer.java:700-715 (reason via
 * domain/network/FileHttpServerRules per SC.md row 10).
 */
public final class HttpResponseHeaders {

    private HttpResponseHeaders() {}

    /** Parsed from feature/httpserv/FileHttpServer.java:700-715. */
    public static String render(int status, String contentType,
                                long length, boolean ranges, String[] extraHeaders) {
        StringBuilder head = new StringBuilder(256);
        head.append("HTTP/1.1 ").append(status).append(' ')
                .append(FileHttpServerRules.defaultInstance.reason(status)).append("\r\n");
        head.append("Content-Type: ").append(contentType).append("\r\n");
        head.append("Content-Length: ").append(length).append("\r\n");
        head.append("Cache-Control: no-store\r\n");
        head.append("X-Content-Type-Options: nosniff\r\n");
        head.append("Referrer-Policy: no-referrer\r\n");
        head.append("Server: MP-Manager\r\n");
        head.append("Connection: close\r\n");
        if (ranges) head.append("Accept-Ranges: bytes\r\n");
        if (extraHeaders != null) {
            for (int i = 0; i + 1 < extraHeaders.length; i += 2) {
                head.append(extraHeaders[i]).append(": ").append(extraHeaders[i + 1]).append("\r\n");
            }
        }
        head.append("\r\n");
        return head.toString();
    }
}