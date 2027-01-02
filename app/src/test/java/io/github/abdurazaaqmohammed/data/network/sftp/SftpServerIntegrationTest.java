package io.github.abdurazaaqmohammed.data.network.sftp;

import com.jcraft.jsch.ChannelSftp;

import io.github.abdu.domain.network.sftp.SftpServerConfig;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;

import io.github.abdu.feature.files.network.SftpServer;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import io.github.abdu.data.network.sftp.SftpClient;

/** Exercises the embedded listener with the same SFTP client used by the file manager. */
public class SftpServerIntegrationTest {
    @Test public void servesFilesAndKeepsTheVirtualRootConfined() throws Exception {
        Path temp = Files.createTempDirectory("sftp-server-integration");
        Path root = Files.createDirectory(temp.resolve("shared"));
        Path outside = temp.resolve("outside.txt");
        Files.writeString(outside, "private", StandardCharsets.UTF_8);
        Path escape = root.resolve("outside-link");
        Files.createSymbolicLink(escape, outside);
        Path outsideDir = Files.createDirectory(temp.resolve("outside-dir"));
        Path victim = Files.writeString(outsideDir.resolve("victim.txt"), "victim", StandardCharsets.UTF_8);
        Files.createSymbolicLink(root.resolve("outside-dir-link"), outsideDir);
        int port = availablePort();
        SftpServerConfig config = new SftpServerConfig(port, "tester", "correct-horse-battery", root.toFile());

        try (SftpServer server = new SftpServer(config, temp.resolve("host-key").toFile())) {
            server.start();
            try (SftpClient client = new SftpClient("127.0.0.1", port, config.username, config.password)) {
                assertTrue(client.list("/").isEmpty());
                byte[] content = "hello over sftp".getBytes(StandardCharsets.UTF_8);
                client.upload("/hello.txt", new ByteArrayInputStream(content), content.length);
                assertEquals("hello over sftp", Files.readString(root.resolve("hello.txt"), StandardCharsets.UTF_8));
                ByteArrayOutputStream downloaded = new ByteArrayOutputStream();
                client.download("/hello.txt", downloaded);
                assertEquals("hello over sftp", downloaded.toString(StandardCharsets.UTF_8));
                assertTrue(client.list("/").stream().noneMatch(entry -> entry.name().equals("outside-link")));
            }

            // Test path traversal through a raw SFTP request; the public client normalizes paths
            // before sending them, so it cannot establish server-side confinement on its own.
            JSch jsch = new JSch();
            Session session = jsch.getSession(config.username, "127.0.0.1", port);
            session.setPassword(config.password);
            Properties properties = new Properties();
            properties.setProperty("StrictHostKeyChecking", "no");
            session.setConfig(properties);
            session.connect(10_000);
            ChannelSftp channel = (ChannelSftp) session.openChannel("sftp");
            try {
                channel.connect(10_000);
                assertNull("Do not advertise the hardlink operation that the server refuses",
                        channel.getExtension(SftpClient.HARDLINK_EXTENSION));
                assertThrows(com.jcraft.jsch.SftpException.class,
                        () -> channel.hardlink("/hello.txt", "/hard-link"));
                assertThrows(com.jcraft.jsch.SftpException.class,
                        () -> channel.symlink("/hello.txt", "/symbolic-link"));
                try {
                    channel.put(new ByteArrayInputStream("overwritten".getBytes(StandardCharsets.UTF_8)), "/../outside.txt");
                } catch (Exception expected) {
                    // The provider may reject traversal outright; if it normalizes it, the write
                    // must still remain inside the virtual root.
                }
                try {
                    channel.put(new ByteArrayInputStream("overwritten".getBytes(StandardCharsets.UTF_8)), "/outside-link");
                    throw new AssertionError("SFTP upload followed a symbolic link out of the share");
                } catch (com.jcraft.jsch.SftpException expected) {
                    // The file-system accessor refuses to open symlink paths.
                }
                // A symlinked directory inside the share must not let mutations reach the
                // linked target: NOFOLLOW_LINKS only protects the leaf path component.
                assertThrows(com.jcraft.jsch.SftpException.class, () -> channel.mkdir("/outside-dir-link/made"));
                assertThrows(com.jcraft.jsch.SftpException.class, () -> channel.rm("/outside-dir-link/victim.txt"));
                assertThrows(com.jcraft.jsch.SftpException.class,
                        () -> channel.rename("/outside-dir-link/victim.txt", "/outside-dir-link/moved.txt"));
                assertThrows(com.jcraft.jsch.SftpException.class,
                        () -> channel.chmod(0644, "/outside-dir-link/victim.txt"));
                assertThrows(com.jcraft.jsch.SftpException.class,
                        () -> channel.setMtime("/outside-dir-link/victim.txt", 1_000_000_000));
                assertEquals("victim", Files.readString(victim, StandardCharsets.UTF_8));
                assertFalse(Files.exists(outsideDir.resolve("made")));
                assertFalse(Files.exists(outsideDir.resolve("moved.txt")));
                assertEquals("private", Files.readString(outside, StandardCharsets.UTF_8));
                assertEquals("overwritten", Files.readString(root.resolve("outside.txt"), StandardCharsets.UTF_8));
            } finally {
                channel.disconnect();
                session.disconnect();
            }
        }
    }

    private static int availablePort() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }
}
