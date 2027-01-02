package io.github.abdurazaaqmohammed.domain.network.http;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.Test;
import io.github.abdu.domain.network.http.HttpStreamUtils;

public class HttpStreamUtilsTest {

    @Test public void skipPastEof() throws Exception {
        try {
            HttpStreamUtils.skipFully(
                    new ByteArrayInputStream("hello".getBytes(StandardCharsets.UTF_8)), 10);
            fail("Expected IOException");
        } catch (IOException expected) {
            assertEquals("Unexpected end of file", expected.getMessage());
        }
    }

    @Test public void exactCopy() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        HttpStreamUtils.copyLimited(
                new ByteArrayInputStream("0123456789".getBytes(StandardCharsets.UTF_8)), out, 10);
        assertEquals("0123456789", out.toString(StandardCharsets.UTF_8.name()));
    }

    @Test public void shortBodyEof() throws Exception {
        try {
            HttpStreamUtils.copyRequired(
                    new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8)),
                    new ByteArrayOutputStream(), 5);
            fail("Expected EOFException");
        } catch (EOFException expected) {
            assertEquals("Body ended before Content-Length", expected.getMessage());
        }
    }
}