package io.github.abdurazaaqmohammed.domain.network.http;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.network.http.HttpContentTypes;

public class HttpContentTypesTest {

    @Test public void extensionMap() {
        assertEquals("text/html; charset=utf-8", HttpContentTypes.contentType("page.html"));
        assertEquals("application/json; charset=utf-8", HttpContentTypes.contentType("data.json"));
        assertEquals("application/octet-stream", HttpContentTypes.contentType("classes.dex"));
        assertEquals("text/plain; charset=utf-8", HttpContentTypes.contentType("notes.md"));
    }
}