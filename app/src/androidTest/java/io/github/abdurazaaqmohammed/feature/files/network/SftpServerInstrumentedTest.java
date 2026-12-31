package io.github.abdurazaaqmohammed.feature.files.network;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SftpException;

import io.github.abdurazaaqmohammed.data.network.sftp.SftpClient;
import io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerConfig;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Runs the actual Android crypto and filesystem providers, which JVM tests cannot cover. */
public class SftpServerInstrumentedTest {
    @Test public void servesAppExternalStorageAndRetainsHostIdentity() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File external = context.getExternalFilesDir(null);
        assertNotNull(external);
        roundTrip(external);
    }

    @Test public void servesAppInternalStorageAndRetainsHostIdentity() throws Exception {
        roundTrip(InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir());
    }

    @Test public void confinesRawRequestsAndRefusesLinks() throws Exception {
        File cache = InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir();
        File temp = Files.createTempDirectory(cache.toPath(), "sftp-confinement-").toFile();
        File root = new File(temp, "shared");
        assertTrue(root.mkdir());
        File outside = new File(temp, "outside.txt");
        byte[] secret = "private outside share".getBytes(StandardCharsets.UTF_8);
        Files.write(outside.toPath(), secret);
        Files.createSymbolicLink(new File(root, "escape").toPath(), outside.toPath());
        File outsideDir = new File(temp, "outside-dir");
        assertTrue(outsideDir.mkdir());
        byte[] dirVictim = "victim inside outside dir".getBytes(StandardCharsets.UTF_8);
        File victim = new File(outsideDir, "victim.txt");
        Files.write(victim.toPath(), dirVictim);
        Files.createSymbolicLink(new File(root, "escape-dir").toPath(), outsideDir.toPath());
        int port;
        try (ServerSocket socket = new ServerSocket(0)) { port = socket.getLocalPort(); }
        SftpServerConfig config = new SftpServerConfig(port, "tester", "android-sftp-regression", root);
        try (SftpServer server = new SftpServer(config, new File(temp, "host-key"))) {
            server.start();
            Session session = new JSch().getSession(config.username, "127.0.0.1", port);
            session.setPassword(config.password);
            session.setConfig("StrictHostKeyChecking", "no");
            try {
                session.connect(10_000);
                ChannelSftp channel = (ChannelSftp) session.openChannel("sftp");
                try {
                    channel.connect(10_000);
                    assertNull(channel.getExtension(SftpClient.HARDLINK_EXTENSION));
                    assertThrows(SftpException.class, () -> channel.get("/escape"));
                    assertThrows(SftpException.class,
                            () -> channel.symlink("/../outside.txt", "/new-link"));
                    try {
                        channel.put(new ByteArrayInputStream(new byte[]{1, 2, 3}), "/../outside.txt");
                    } catch (SftpException allowed) {
                        // Rejecting traversal and confining it to the share are both safe.
                    }
                    assertArrayEquals(secret, Files.readAllBytes(outside.toPath()));
                    // A symlinked directory inside the share must not let mutation hooks
                    // escape through parent components (NOFOLLOW_LINKS checks only the leaf).
                    assertThrows(SftpException.class, () -> channel.mkdir("/escape-dir/made"));
                    assertThrows(SftpException.class, () -> channel.rm("/escape-dir/victim.txt"));
                    assertThrows(SftpException.class,
                            () -> channel.rename("/escape-dir/victim.txt", "/escape-dir/moved.txt"));
                    assertThrows(SftpException.class,
                            () -> channel.chmod(0644, "/escape-dir/victim.txt"));
                    assertThrows(SftpException.class,
                            () -> channel.setMtime("/escape-dir/victim.txt", 1_000_000_000));
                    assertTrue(victim.exists());
                    assertArrayEquals(dirVictim, Files.readAllBytes(victim.toPath()));
                    assertFalse(new File(outsideDir, "made").exists());
                    assertFalse(new File(outsideDir, "moved.txt").exists());
                } finally {
                    channel.disconnect();
                }
            } finally {
                session.disconnect();
            }
        } finally {
            deleteTree(temp);
        }
    }

    private void roundTrip(File parent) throws Exception {
        File temp = Files.createTempDirectory(parent.toPath(), "sftp-regression-").toFile();
        File root = new File(temp, "shared");
        assertTrue(root.mkdir());
        File hostKey = new File(temp, "host-key");
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        SftpServerConfig config = new SftpServerConfig(port, "tester", "android-sftp-regression", root);
        String fingerprint;
        try {
            try (SftpServer server = new SftpServer(config, hostKey)) {
                server.start();
                assertTrue(server.isRunning());
                try (SftpClient client = new SftpClient("127.0.0.1", port, config.username, config.password)) {
                    fingerprint = client.hostKeyFingerprint();
                    assertTrue(client.list("/").isEmpty());
                    client.mkdir("/roundtrip");
                    byte[] bytes = new byte[1024 * 1024];
                    for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) (i * 31);
                    String path = "/roundtrip/space + 測試.bin";
                    client.upload(path, new ByteArrayInputStream(bytes), bytes.length);
                    assertEquals(bytes.length, client.stat(path).size);
                    ByteArrayOutputStream downloaded = new ByteArrayOutputStream();
                    client.download(path, downloaded);
                    assertArrayEquals(bytes, downloaded.toByteArray());
                    assertThrows(IOException.class,
                            () -> client.upload(path, new ByteArrayInputStream(bytes), bytes.length));
                    client.rename(path, "/roundtrip/renamed.bin");
                    assertNull(client.stat(path));
                    client.upload("/roundtrip/empty", new ByteArrayInputStream(new byte[0]), 0);
                    assertEquals(0, client.stat("/roundtrip/empty").size);
                    client.delete("/roundtrip", true);
                    assertTrue(client.list("/").isEmpty());
                }
                assertThrows(IOException.class, () -> {
                    try (SftpClient ignored = new SftpClient("127.0.0.1", config.port,
                            config.username, "incorrect-password")) {
                        fail("Incorrect password must not authenticate");
                    }
                });
            }
            try (SftpServer restarted = new SftpServer(config, hostKey)) {
                restarted.start();
                try (SftpClient client = new SftpClient("127.0.0.1", port,
                        config.username, config.password, fingerprint)) {
                    assertFalse(client.learnedHostKey());
                    assertTrue(client.list("/").isEmpty());
                }
            }
        } finally {
            deleteTree(temp);
        }
    }

    private static void deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        file.delete();
    }
}
