package io.github.abdu.data.network.sftp;

import com.jcraft.jsch.HostKeyRepository;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import io.github.abdu.data.network.sftp.SftpClient;

/** Trust-on-first-use host key pinning, exercised without any network I/O. */
public class SftpHostKeyPinTest {
    private static byte[] key(String seed) { return ("ssh-ed25519 " + seed).getBytes(StandardCharsets.UTF_8); }

    private static int check(SftpClient.PinRepository pins, byte[] key) {
        return pins.check("host", key);
    }

    @Test public void firstUseAcceptsAndCapturesTheKey() {
        SftpClient.PinRepository pins = new SftpClient.PinRepository("");
        byte[] first = key("server-a");
        assertEquals(HostKeyRepository.OK, check(pins, first));
        assertTrue(pins.learnedNewKey());
        assertEquals(SftpClient.fingerprint(first), pins.fingerprint());
        // The learned value is the standard OpenSSH SHA-256 form with no padding.
        assertTrue(pins.fingerprint().startsWith("SHA256:"));
        assertFalse(pins.fingerprint().contains("="));
    }

    @Test public void emptyPinStillRejectsAKeyThatChangesMidSession() {
        SftpClient.PinRepository pins = new SftpClient.PinRepository("");
        assertEquals(HostKeyRepository.OK, check(pins, key("server-a")));
        // Even unpinned, the key captured at the start of the session must not change.
        assertEquals(HostKeyRepository.CHANGED, check(pins, key("server-b")));
        assertTrue(pins.learnedNewKey());
    }

    @Test public void matchingPinIsAcceptedAndReportsNoNewKey() {
        byte[] server = key("server-a");
        SftpClient.PinRepository pins = new SftpClient.PinRepository(SftpClient.fingerprint(server));
        assertEquals(HostKeyRepository.OK, check(pins, server));
        assertFalse("An unchanged key must not be reported as newly learned", pins.learnedNewKey());
        assertEquals(SftpClient.fingerprint(server), pins.fingerprint());
    }

    @Test public void changedKeyIsRejectedWhenAPinExists() {
        byte[] original = key("server-a");
        SftpClient.PinRepository pins = new SftpClient.PinRepository(SftpClient.fingerprint(original));
        assertEquals(HostKeyRepository.CHANGED, check(pins, key("impostor")));
        // The pinned fingerprint is preserved so the user can compare and re-pin deliberately.
        assertEquals(SftpClient.fingerprint(original), pins.fingerprint());
        assertFalse(pins.learnedNewKey());
    }

    @Test public void pinningIsStableAcrossReconnects() {
        byte[] server = key("server-a");
        SftpClient.PinRepository first = new SftpClient.PinRepository("");
        assertEquals(HostKeyRepository.OK, check(first, server));
        String learned = first.fingerprint();
        // A later connection reuses exactly what the first one captured.
        SftpClient.PinRepository second = new SftpClient.PinRepository(learned);
        assertEquals(HostKeyRepository.OK, check(second, server));
        assertFalse(second.learnedNewKey());
        assertEquals(HostKeyRepository.CHANGED, check(second, key("server-b")));
    }

    @Test public void fingerprintIsAStableSha256Digest() {
        byte[] value = key("digest-check");
        assertEquals(SftpClient.fingerprint(value), SftpClient.fingerprint(value.clone()));
        assertNotEquals(SftpClient.fingerprint(value), SftpClient.fingerprint(key("other")));
        // SHA-256 of the raw key blob: 32 bytes, base64, unpadded -> 43 characters.
        assertEquals("SHA256:".length() + 43, SftpClient.fingerprint(value).length());
    }
}
