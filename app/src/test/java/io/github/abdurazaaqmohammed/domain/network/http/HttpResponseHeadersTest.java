package io.github.abdurazaaqmohammed.domain.network.http;

import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.network.http.HttpResponseHeaders;

public class HttpResponseHeadersTest {

    @Test public void partialContentHeaders() {
        String head = HttpResponseHeaders.render(206, "text/plain; charset=utf-8", 42, true,
                new String[]{"Content-Range", "bytes 0-41/99"});
        assertTrue(head.startsWith("HTTP/1.1 206 Partial Content\r\n"));
        assertTrue(head.contains("Accept-Ranges: bytes\r\n"));
        assertTrue(head.contains("Content-Range: bytes 0-41/99\r\n"));
        assertTrue(head.contains("Connection: close\r\n"));
        assertTrue(head.endsWith("\r\n\r\n"));
    }
}