package io.github.abdu.data.network.sftp;

import io.github.abdu.feature.files.network.NetworkProfile;

import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.HostKeyRepository;
import com.jcraft.jsch.SftpException;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.data.network.sftp.SftpClient;

/**
 * Path escaping, cancellation and pin-matching rules of {@link SftpClient}, exercised
 * without any network I/O or SSH session.
 */
public class SftpClientTest {
    private static byte[] key(String seed) {
        return ("ssh-ed25519 " + seed).getBytes(StandardCharsets.UTF_8);
    }

    // --- glob escaping ------------------------------------------------------------------

    @Test public void plainNamesAreNotEscaped() {
        // A path with no metacharacters must be sent byte-for-byte; escaping it would break
        // ordinary uploads and listings.
        assertEquals("/home/u/notes.txt", SftpClient.escapeGlob("/home/u/notes.txt"));
        assertEquals("/", SftpClient.escapeGlob("/"));
        assertEquals("/home/u/a b.txt", SftpClient.escapeGlob("/home/u/a b.txt"));
    }

    @Test public void globMetacharactersBecomeLiterals() {
        // JSch expands '*' and '?' against the parent directory, so they must be backslash-escaped.
        assertEquals("/home/u/a\\*b.txt", SftpClient.escapeGlob("/home/u/a*b.txt"));
        assertEquals("/home/u/what\\?.txt", SftpClient.escapeGlob("/home/u/what?.txt"));
        assertEquals("/home/u/\\*\\*\\*", SftpClient.escapeGlob("/home/u/***"));
    }

    @Test public void backslashIsEscapedToo() {
        // A backslash is JSch's own quote character, so a literal one has to be doubled.
        assertEquals("/home/u/a\\\\b", SftpClient.escapeGlob("/home/u/a\\b"));
        assertEquals("/home/\\\\\\*mix", SftpClient.escapeGlob("/home/\\*mix"));
    }

    @Test public void escapingIsIdempotentlyCheckedAgainstOnlyRealMetacharacters() {
        // Guards against double-escaping: escaping an escaped string adds another backslash,
        // which is exactly why upload() builds the staging path from the raw directory.
        String once = SftpClient.escapeGlob("/home/u/a*b");
        assertNotEquals("Escaping must be a single pass over raw input",
                once, SftpClient.escapeGlob(once));
        assertTrue(once.startsWith("/home/u/"));
    }

    @Test public void homeDirectoryMetacharactersAreEscapedAsWell() {
        // The absolute path is escaped as a whole, so a home directory that itself contains
        // '*' or '?' (possible on some servers) is protected too, not just the leaf name.
        assertEquals("/srv/we\\*ird/notes.txt", SftpClient.escapeGlob("/srv/we*ird/notes.txt"));
        assertEquals("/srv/we\\*ird/a\\?b", SftpClient.escapeGlob("/srv/we*ird/a?b"));
    }

    @Test public void hardlinkExtensionKeyMatchesJsch() {
        // JSch keys extensions by the exact server-advertised name; a typo here would silently
        // disable the race-free publish path on every server and silently rely on rename.
        assertNotNull(SftpClient.HARDLINK_EXTENSION);
        assertEquals("hardlink", SftpClient.HARDLINK_EXTENSION.substring(0, 8));
        assertEquals(20, SftpClient.HARDLINK_EXTENSION.length());
        // A vendor extension name is "<name>@<domain>"; the separator must be a plain '@'.
        assertEquals('@', SftpClient.HARDLINK_EXTENSION.charAt(8));
        assertTrue(SftpClient.HARDLINK_EXTENSION.endsWith(".com"));
    }

    @Test public void hardlinkIsPreferredOnlyWhenAdvertisedAsOne() {
        assertEquals(SftpClient.PublishMode.HARDLINK, SftpClient.publishMode("1"));
        // Anything else must fall back: a missing, empty or unexpected value means the server
        // did not promise no-overwrite semantics.
        assertEquals(SftpClient.PublishMode.RENAME, SftpClient.publishMode(null));
        assertEquals(SftpClient.PublishMode.RENAME, SftpClient.publishMode(""));
        assertEquals(SftpClient.PublishMode.RENAME, SftpClient.publishMode("0"));
        assertEquals(SftpClient.PublishMode.RENAME, SftpClient.publishMode("2"));
        assertEquals(SftpClient.PublishMode.RENAME, SftpClient.publishMode("true"));
    }

    // --- staging directory derivation ----------------------------------------------------

    @Test public void parentDirectoryOfTopLevelFileIsRoot() {
        // Used to place the staging file; must not produce "" or a trailing slash.
        assertEquals("/", SftpClient.parentDirectory("/a.txt"));
        assertEquals("/home/u", SftpClient.parentDirectory("/home/u/a.txt"));
        assertEquals("/home/u/deep", SftpClient.parentDirectory("/home/u/deep/x"));
    }

    // --- upload cancellation ------------------------------------------------------------

    @Test public void cancelledTransferStopsBeforeReadingMoreData() throws Exception {
        InputStream source = new ByteArrayInputStream(new byte[1024]);
        SftpClient.CancelAwareInputStream guarded = new SftpClient.CancelAwareInputStream(source);
        Thread.currentThread().interrupt();
        try {
            guarded.read(new byte[16], 0, 16);
            fail("An interrupted thread must abort the upload instead of streaming more data");
        } catch (InterruptedIOException expected) {
            assertTrue(expected.getMessage().contains("cancelled"));
        } finally {
            Thread.interrupted(); // clear the flag so JUnit's thread is reusable
        }
    }

    @Test public void interruptionRaisedWhileReadingIsReportedImmediately() throws Exception {
        // The interrupt can arrive in the middle of a chunk; it must not wait for the next call.
        final Thread self = Thread.currentThread();
        InputStream interruptsOnSecondRead = new InputStream() {
            private int reads;
            @Override public int read() {
                if (++reads == 2) self.interrupt();
                return 7;
            }
        };
        SftpClient.CancelAwareInputStream guarded =
                new SftpClient.CancelAwareInputStream(interruptsOnSecondRead);
        try {
            assertEquals(7, guarded.read(new byte[4], 0, 4));
            guarded.read(new byte[4], 0, 4);
            fail("The interrupt raised during a read must surface as a cancellation");
        } catch (InterruptedIOException expected) {
            // expected
        } finally {
            Thread.interrupted();
        }
    }

    @Test public void cleanStreamIsPassedThroughUntouched() throws Exception {
        byte[] payload = "hello".getBytes(StandardCharsets.UTF_8);
        SftpClient.CancelAwareInputStream guarded =
                new SftpClient.CancelAwareInputStream(new ByteArrayInputStream(payload));
        byte[] out = new byte[payload.length];
        int n = 0;
        while (n < out.length) {
            int read = guarded.read(out, n, out.length - n);
            if (read < 0) break;
            n += read;
        }
        assertArrayEquals(payload, out);
    }

    // --- error mapping ------------------------------------------------------------------

    @Test public void wrappedInterruptionIsUnwrappedAsCancellation() {
        // JSch put()/get() wrap every stream exception in SftpException; the cancellation
        // must still reach the caller as an InterruptedIOException.
        InterruptedIOException cancellation = new InterruptedIOException("Transfer cancelled");
        SftpException wrapped = new SftpException(ChannelSftp.SSH_FX_FAILURE, "put failed", cancellation);
        IOException mapped = SftpClient.error("upload", wrapped);
        assertTrue(mapped instanceof InterruptedIOException);
        assertSame(cancellation, mapped);
    }

    @Test public void socketTimeoutInsideFailureIsNotReportedAsCancellation() {
        // A read timeout is technically an InterruptedIOException but is a real failure.
        SocketTimeoutException timeout = new SocketTimeoutException("read timed out");
        IOException mapped = SftpClient.error("upload",
                new SftpException(ChannelSftp.SSH_FX_FAILURE, "put failed", timeout));
        assertFalse(mapped instanceof InterruptedIOException);
        assertTrue(mapped.getMessage().contains("SFTP upload failed"));
    }

    @Test public void protocolErrorStillBecomesDescriptiveIoException() {
        IOException mapped = SftpClient.error("delete",
                new SftpException(ChannelSftp.SSH_FX_PERMISSION_DENIED, "denied"));
        assertFalse(mapped instanceof InterruptedIOException);
        assertTrue(mapped.getMessage().contains("denied"));
        assertNotNull(mapped.getCause());
    }

    // --- legacy MD5 pins ----------------------------------------------------------------

    @Test public void md5FingerprintMatchesOpenSshLayout() {
        String md5 = SftpClient.fingerprintMd5(key("server-a"));
        // "MD5:" then 16 lowercase colon-separated hex pairs, as ssh-keygen -E md5 prints.
        assertTrue(md5, md5.startsWith("MD5:"));
        assertTrue(md5, md5.matches("MD5:([0-9a-f]{2}:){15}[0-9a-f]{2}"));
        // The profile parser must accept exactly what the client generates, or a legacy pin
        // would fail validation before any connection is attempted.
        assertEquals(md5, NetworkProfile.fingerprintOf(md5));
        assertEquals(md5, SftpClient.fingerprintMd5(key("server-a")));
        assertNotEquals(md5, SftpClient.fingerprintMd5(key("server-b")));
    }

    @Test public void md5PinIsHonouredRatherThanLockingTheUserOut() {
        byte[] server = key("server-a");
        SftpClient.PinRepository pins = new SftpClient.PinRepository(SftpClient.fingerprintMd5(server));
        assertEquals(HostKeyRepository.OK, pins.check("host", server));
        assertFalse("A matching stored pin is not a newly learned key", pins.learnedNewKey());
        // The connection still reports the legacy form it was pinned with.
        assertEquals(SftpClient.fingerprintMd5(server), pins.fingerprint());
        // A different key is still rejected.
        assertEquals(HostKeyRepository.CHANGED, pins.check("host", key("impostor")));
    }

    @Test public void md5PinDoesNotWeakenSha256Pins() {
        byte[] server = key("server-a");
        // A SHA-256 pin never falls back to MD5: a collision in the weaker digest must not
        // let a different key in.
        SftpClient.PinRepository pins =
                new SftpClient.PinRepository(SftpClient.fingerprint(server));
        assertEquals(HostKeyRepository.OK, pins.check("host", server));
        assertFalse(pins.fingerprint().startsWith("MD5:"));
        assertFalse(pins.learnedNewKey());
        assertEquals(HostKeyRepository.CHANGED, pins.check("host", key("server-b")));
    }

    @Test public void newlyLearnedKeysAreAlwaysSha256() {
        SftpClient.PinRepository pins = new SftpClient.PinRepository("");
        assertEquals(HostKeyRepository.OK, pins.check("host", key("server-a")));
        assertTrue("New pins must be recorded with SHA-256, not the legacy MD5 form",
                pins.learnedNewKey() && pins.fingerprint().startsWith("SHA256:"));
    }

    @Test public void unpinnedRepositoryRejectsAnMd5OnlyMatch() {
        // With no stored pin the first key is captured; there is nothing to fall back to.
        SftpClient.PinRepository pins = new SftpClient.PinRepository("");
        pins.check("host", key("server-a"));
        pins.check("host", key("server-a"));
        assertEquals(HostKeyRepository.CHANGED, pins.check("host", key("server-b")));
    }
}
