package io.github.abdu.data.network.sftp;

import org.junit.Assume;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.UUID;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.data.network.sftp.SftpClient;

/** Opt-in server test. Creates and cleans up only its own uniquely named folder. */
public class SftpClientIntegrationTest {
    @Test public void authenticatedRoundTripAndPinnedReconnect() throws Exception {
        String host = System.getenv("MP_TEST_SFTP_HOST");
        Assume.assumeTrue("Set MP_TEST_SFTP_HOST to enable a live SFTP test", host != null && !host.isEmpty());
        int port = Integer.parseInt(env("MP_TEST_SFTP_PORT", "22"));
        String user = env("MP_TEST_SFTP_USER", "tester");
        String password = env("MP_TEST_SFTP_PASSWORD", "");
        String fingerprint;
        try (SftpClient client = new SftpClient(host, port, user, password,
                env("MP_TEST_SFTP_FINGERPRINT", ""))) {
            fingerprint = client.hostKeyFingerprint();
            assertTrue(client.stat("").directory);
            String folder = "mp-sftp-test-" + UUID.randomUUID();
            client.mkdir(folder);
            Throwable failure = null;
            try {
                byte[] bytes = new byte[]{0, 1, 2, 3, (byte) 255};
                String source = folder + "/space + 測試.txt";
                String renamed = folder + "/renamed.txt";
                client.upload(source, new ByteArrayInputStream(bytes), bytes.length);
                assertEquals(bytes.length, client.stat(source).size);
                assertEquals(1, client.list(folder).size());
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                client.download(source, output);
                assertArrayEquals(bytes, output.toByteArray());
                assertThrows(IOException.class,
                        () -> client.upload(source, new ByteArrayInputStream(bytes), bytes.length));
                client.rename(source, renamed);
                assertNull(client.stat(source));
                client.upload(folder + "/empty", new ByteArrayInputStream(new byte[0]), 0);
                assertEquals(0, client.stat(folder + "/empty").size);
                assertThrows(IOException.class, () -> client.rename(folder + "/empty", renamed));
                client.mkdir(folder + "/nested");
                client.upload(folder + "/nested/file", new ByteArrayInputStream(bytes), bytes.length);
            } catch (Exception | AssertionError e) {
                failure = e;
                throw e;
            } finally {
                try { client.delete(folder, true); }
                catch (Exception cleanup) {
                    if (failure != null) failure.addSuppressed(cleanup);
                    else throw cleanup;
                }
            }
            assertNull(client.stat(folder));
        }
        try (SftpClient reconnected = new SftpClient(host, port, user, password, fingerprint)) {
            assertFalse(reconnected.learnedHostKey());
            assertTrue(reconnected.stat("").directory);
        }
        String wrongPin = SftpClient.fingerprint(UUID.randomUUID().toString()
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> {
            try (SftpClient ignored = new SftpClient(host, port, user, password, wrongPin)) {
                fail("An incorrect host key must be rejected");
            }
        });
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null ? fallback : value;
    }
}
