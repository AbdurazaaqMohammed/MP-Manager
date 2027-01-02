package io.github.abdurazaaqmohammed.domain.network.http;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.junit.Test;
import io.github.abdu.domain.network.http.HttpRequestParser;

public class HttpRequestParserTest {

    @Test public void getRequestParse() throws Exception {
        HttpRequestParser.Request request = HttpRequestParser.readRequest(
                new ByteArrayInputStream(
                        "GET /f?p=a HTTP/1.1\r\nHost: h\r\nContent-Length: 3\r\n\r\n"
                                .getBytes(StandardCharsets.ISO_8859_1)));
        assertEquals("GET", request.method);
        assertEquals("/f?p=a", request.target);
        assertEquals("/f", request.path);
        assertEquals("p=a", request.query);
        assertEquals("3", request.headers.get("content-length"));
        assertEquals("h", request.headers.get("host"));
    }

    @Test public void unsupportedVersion() throws Exception {
        try {
            HttpRequestParser.readRequest(new ByteArrayInputStream(
                    "GET / HTTP/2\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1)));
            fail("Expected RequestException");
        } catch (HttpRequestParser.RequestException expected) {
            assertEquals(400, expected.status);
        }
    }

    @Test public void oversizedRequestLine() throws Exception {
        String line = "GET /" + "a".repeat(9 * 1024) + " HTTP/1.1\r\n\r\n";
        try {
            HttpRequestParser.readRequest(
                    new ByteArrayInputStream(line.getBytes(StandardCharsets.ISO_8859_1)));
            fail("Expected RequestException");
        } catch (HttpRequestParser.RequestException expected) {
            assertEquals(431, expected.status);
        }
    }
}