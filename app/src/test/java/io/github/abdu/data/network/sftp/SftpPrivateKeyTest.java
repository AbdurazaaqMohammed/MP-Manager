package io.github.abdu.data.network.sftp;

import com.jcraft.jsch.JSch;
import com.jcraft.jsch.KeyPair;

import org.apache.sshd.common.config.keys.AuthorizedKeyEntry;
import org.apache.sshd.common.config.keys.KeyUtils;
import org.apache.sshd.common.file.virtualfs.VirtualFileSystemFactory;
import org.apache.sshd.mina.MinaServiceFactoryFactory;
import org.apache.sshd.server.SshServer;
import org.apache.sshd.server.auth.pubkey.UserAuthPublicKeyFactory;
import org.apache.sshd.server.forward.RejectAllForwardingFilter;
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider;
import org.apache.sshd.sftp.server.SftpSubsystemFactory;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PublicKey;
import java.security.Security;
import java.util.Collections;
import java.util.Locale;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import io.github.abdu.data.network.sftp.SftpClient;

/**
 * Private-key authentication exercised against an in-process Apache SSHD server that offers
 * public-key authentication only. Keys are generated at runtime with JSch (the same library
 * the client uses), so both an unencrypted PEM and a passphrase-encrypted PEM are available
 * without external tools, fixtures or new dependencies.
 */
public class SftpPrivateKeyTest {
    private static final String USER = "alice";
    private static final String PASSPHRASE = "correct horse battery staple";

    static {
        // Match the embedded server: SSHD resolves EC parameters through BC on some JDKs.
        if (!(Security.getProvider("BC") instanceof BouncyCastleProvider)) {
            Security.removeProvider("BC");
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    private static final class TestKey {
        final byte[] plainPem;
        final byte[] encryptedPem;
        final PublicKey publicKey;

        TestKey(byte[] plainPem, byte[] encryptedPem, PublicKey publicKey) {
            this.plainPem = plainPem;
            this.encryptedPem = encryptedPem;
            this.publicKey = publicKey;
        }
    }

    private static TestKey generateKey() throws Exception {
        KeyPair pair = KeyPair.genKeyPair(new JSch(), KeyPair.RSA, 2048);
        ByteArrayOutputStream plain = new ByteArrayOutputStream();
        pair.writePrivateKey(plain);
        ByteArrayOutputStream encrypted = new ByteArrayOutputStream();
        pair.writePrivateKey(encrypted, PASSPHRASE.getBytes(StandardCharsets.UTF_8));
        ByteArrayOutputStream pub = new ByteArrayOutputStream();
        pair.writePublicKey(pub, "test@host");
        String line = new String(pub.toByteArray(), StandardCharsets.UTF_8).trim();
        PublicKey publicKey = AuthorizedKeyEntry.parseAuthorizedKeyEntry(line).resolvePublicKey(null, null);
        return new TestKey(plain.toByteArray(), encrypted.toByteArray(), publicKey);
    }

    /** The server authorizes exactly one public key, so a different key is genuinely rejected. */
    private static SshServer startServer(Path root, Path hostKeyFile, int port, PublicKey authorized)
            throws Exception {
        SshServer server = SshServer.setUpDefaultServer();
        server.setHost("127.0.0.1");
        // Same transport the embedded server uses, so this fixture behaves alike on all JDKs.
        server.setIoServiceFactoryFactory(new MinaServiceFactoryFactory());
        server.setPort(port);
        SimpleGeneratorHostKeyProvider hostKey = new SimpleGeneratorHostKeyProvider(hostKeyFile);
        hostKey.setAlgorithm("RSA");
        hostKey.setKeySize(2048);
        server.setKeyPairProvider(hostKey);
        server.setUserAuthFactories(Collections.singletonList(UserAuthPublicKeyFactory.INSTANCE));
        String expected = KeyUtils.getFingerPrint(authorized);
        server.setPublickeyAuthenticator((user, key, session) ->
                USER.equals(user) && expected.equals(KeyUtils.getFingerPrint(key)));
        server.setFileSystemFactory(new VirtualFileSystemFactory(root));
        server.setSubsystemFactories(Collections.singletonList(new SftpSubsystemFactory.Builder().build()));
        server.setShellFactory(null);
        server.setCommandFactory(null);
        server.setForwardingFilter(RejectAllForwardingFilter.INSTANCE);
        server.start();
        return server;
    }

    private static final class Fixture implements AutoCloseable {
        final int port;
        final SshServer server;
        final TestKey key;

        Fixture(int port, SshServer server, TestKey key) {
            this.port = port;
            this.server = server;
            this.key = key;
        }

        @Override public void close() throws Exception { server.stop(true); }
    }

    private static Fixture serverAuthorizing(TestKey key) throws Exception {
        Path temp = Files.createTempDirectory("sftp-private-key");
        Path root = Files.createDirectory(temp.resolve("shared"));
        int port = availablePort();
        SshServer server = startServer(root, temp.resolve("host-key"), port, key.publicKey);
        return new Fixture(port, server, key);
    }

    private static int availablePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) { return socket.getLocalPort(); }
    }

    /** A successful handshake must yield a working SFTP session, not merely an open socket. */
    private static void assertSftpWorks(SftpClient client) throws IOException {
        assertTrue(client.stat("/").directory);
        byte[] bytes = "private key payload".getBytes(StandardCharsets.UTF_8);
        client.upload("/probe.txt", new ByteArrayInputStream(bytes), bytes.length);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        client.download("/probe.txt", out);
        assertArrayEquals(bytes, out.toByteArray());
        assertEquals(1, client.list("/").size());
    }

    @Test public void unencryptedKeyAuthenticatesAndServesSftp() throws Exception {
        try (Fixture fixture = serverAuthorizing(generateKey())) {
            try (SftpClient client = new SftpClient("127.0.0.1", fixture.port, USER,
                    fixture.key.plainPem, null, "laptop key", "")) {
                assertTrue(client.learnedHostKey());
                assertTrue(client.hostKeyFingerprint().startsWith("SHA256:"));
                assertSftpWorks(client);
            }
        }
    }

    @Test public void encryptedKeyAuthenticatesWithPassphrase() throws Exception {
        try (Fixture fixture = serverAuthorizing(generateKey())) {
            try (SftpClient client = new SftpClient("127.0.0.1", fixture.port, USER,
                    fixture.key.encryptedPem, PASSPHRASE.getBytes(StandardCharsets.UTF_8),
                    "encrypted key", "")) {
                assertSftpWorks(client);
            }
        }
    }

    @Test public void wrongPassphraseIsReportedWithoutSecrets() throws Exception {
        TestKey key = generateKey();
        // The key is parsed locally, so no server is needed to reach this failure.
        IOException failure = assertThrows(IOException.class, () -> new SftpClient("127.0.0.1", 22, USER,
                key.encryptedPem, "wrong-pass".getBytes(StandardCharsets.UTF_8), "key", ""));
        assertTrue(failure.getMessage(), failure.getMessage().toLowerCase(Locale.ROOT).contains("passphrase"));
        assertFalse(failure.getMessage().contains(PASSPHRASE));
        assertFalse(failure.getMessage().contains("PRIVATE KEY"));
    }

    @Test public void encryptedKeyWithoutPassphraseFailsClearly() throws Exception {
        TestKey key = generateKey();
        IOException failure = assertThrows(IOException.class, () -> new SftpClient("127.0.0.1", 22, USER,
                key.encryptedPem, null, "key", ""));
        assertTrue(failure.getMessage(), failure.getMessage().toLowerCase(Locale.ROOT).contains("passphrase"));
        assertFalse(failure.getMessage().contains(PASSPHRASE));
    }

    @Test public void malformedKeyIsRejectedWithoutEchoingContents() {
        byte[] bogus = "not a private key at all".getBytes(StandardCharsets.UTF_8);
        IOException failure = assertThrows(IOException.class, () -> new SftpClient("127.0.0.1", 22, USER,
                bogus, null, "key", ""));
        assertTrue(failure.getMessage(), failure.getMessage().contains("private key"));
        assertFalse(failure.getMessage().contains("not a private key"));
    }

    @Test public void rejectedKeyIsReportedAsIOException() throws Exception {
        TestKey authorized = generateKey();
        TestKey intruder = generateKey();
        try (Fixture fixture = serverAuthorizing(authorized)) {
            IOException failure = assertThrows(IOException.class, () -> new SftpClient("127.0.0.1",
                    fixture.port, USER, intruder.plainPem, null, "intruder", ""));
            assertNotNullMessage(failure);
            assertFalse(failure.getMessage().contains("BEGIN RSA PRIVATE KEY"));
        }
    }

    private static void assertNotNullMessage(IOException failure) {
        assertTrue("A rejected key must produce a descriptive failure",
                failure.getMessage() != null && failure.getMessage().contains("SFTP"));
    }

    @Test public void hostKeyPinIsUnchangedByPrivateKeyAuthentication() throws Exception {
        try (Fixture fixture = serverAuthorizing(generateKey())) {
            String learned;
            try (SftpClient first = new SftpClient("127.0.0.1", fixture.port, USER,
                    fixture.key.plainPem, null, "key", "")) {
                assertTrue(first.learnedHostKey());
                learned = first.hostKeyFingerprint();
                assertTrue(learned.startsWith("SHA256:"));
            }
            try (SftpClient again = new SftpClient("127.0.0.1", fixture.port, USER,
                    fixture.key.plainPem, null, "key", learned)) {
                assertFalse(again.learnedHostKey());
                assertEquals(learned, again.hostKeyFingerprint());
                assertSftpWorks(again);
            }
            String wrongPin = SftpClient.fingerprint("another-server".getBytes(StandardCharsets.UTF_8));
            IOException failure = assertThrows(IOException.class, () -> new SftpClient("127.0.0.1",
                    fixture.port, USER, fixture.key.plainPem, null, "key", wrongPin));
            assertTrue(failure.getMessage(), failure.getMessage().contains("pinned key"));
        }
    }
}
