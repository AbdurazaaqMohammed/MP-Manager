package io.github.abdurazaaqmohammed.domain.network.http;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;
import io.github.abdu.domain.network.http.HttpServerConfig;

public class HttpServerConfigTest {

    @Test public void constantTimeMatch() {
        assertTrue(HttpServerConfig.pinMatches("1234", "1234"));
        assertFalse(HttpServerConfig.pinMatches("1234", "4321"));
        assertFalse(HttpServerConfig.pinMatches("1234", null));
    }

    @Test public void portBounds() {
        HttpServerConfig.requireValidPort(0);
        HttpServerConfig.requireValidPort(65535);
        try {
            HttpServerConfig.requireValidPort(-1);
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
        }
        try {
            HttpServerConfig.requireValidPort(65536);
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
        }
    }
}