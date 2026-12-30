package io.github.abdurazaaqmohammed.feature.files.network;

import io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerConfig;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class SftpServerConfigTest {
    @Test public void acceptsSecureConfigurationAndCanonicalizesRoot() throws Exception {
        File root = Files.createTempDirectory("sftp-server-config").toFile();
        SftpServerConfig config = new SftpServerConfig(2222, "alice", "a-long-enough-password", root);
        assertEquals(2222, config.port);
        assertEquals(root.getCanonicalFile(), config.root);
    }

    @Test public void rejectsUnsafeOrUnusableSettings() throws Exception {
        File root = Files.createTempDirectory("sftp-server-config").toFile();
        assertThrows(IllegalArgumentException.class,
                () -> new SftpServerConfig(22, "alice", "a-long-enough-password", root));
        assertThrows(IllegalArgumentException.class,
                () -> new SftpServerConfig(2222, "alice user", "a-long-enough-password", root));
        assertThrows(IllegalArgumentException.class,
                () -> new SftpServerConfig(2222, "alice", "short", root));
        assertThrows(IllegalArgumentException.class,
                () -> new SftpServerConfig(2222, "alice", "a-long-enough-password", new File(root, "missing")));
    }
}
