package io.github.abdurazaaqmohammed.domain.network.http;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;

import org.junit.Test;
import io.github.abdu.domain.network.http.HttpPathGuard;

public class HttpPathGuardTest {

    @Test public void insideRootOk() throws Exception {
        File resolved = HttpPathGuard.canonicalInsideRoot(new File("/data/root"), "sub/a.txt");
        assertEquals("/data/root/sub/a.txt", resolved.getPath());
        assertTrue(resolved.getPath().startsWith("/data/root" + File.separator));
    }

    @Test public void traversalRejected() throws Exception {
        try {
            HttpPathGuard.canonicalInsideRoot(new File("/data/root"), "../escape");
            fail("Expected SecurityException");
        } catch (SecurityException expected) {
            assertEquals("Path outside root", expected.getMessage());
        }
    }

    @Test public void nulByteRejected() throws Exception {
        try {
            HttpPathGuard.canonicalInsideRoot(new File("/data/root"), "a\u0000b");
            fail("Expected SecurityException");
        } catch (SecurityException expected) {
            assertEquals("Invalid path", expected.getMessage());
        }
    }
}