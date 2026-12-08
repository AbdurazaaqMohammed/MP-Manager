package io.github.abdurazaaqmohammed.feature.files;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BatchPrivilegeFileOpsTest {

    @Test
    public void validatesModesOwnersAndBuildsEscapedCommands() {
        assertTrue(BatchPrivilegeFileOps.isValidOctalMode("0755"));
        assertTrue(BatchPrivilegeFileOps.isValidOctalMode("644"));
        assertFalse(BatchPrivilegeFileOps.isValidOctalMode("999"));
        assertFalse(BatchPrivilegeFileOps.isValidOctalMode("755; rm -rf /"));

        assertTrue(BatchPrivilegeFileOps.isValidOwnerSpec("root:shell"));
        assertTrue(BatchPrivilegeFileOps.isValidOwnerSpec("1000"));
        assertFalse(BatchPrivilegeFileOps.isValidOwnerSpec("root;id"));

        String ln = BatchPrivilegeFileOps.buildSymlinkCommand("/data/local/tmp/a b", "/data/local/tmp/link");
        assertTrue(ln.startsWith("ln -sn "));
        assertTrue(ln.contains("a b"));
        assertTrue(BatchPrivilegeFileOps.buildSymlinkCommand("a", "b", true).startsWith("ln -snf "));

        String chmod = BatchPrivilegeFileOps.buildBatchChmodCommand(
                "0755", Arrays.asList("/data/local/tmp/1.sh", "/data/local/tmp/my script.sh"), true);
        assertEquals("chmod -R 0755 /data/local/tmp/1.sh '/data/local/tmp/my script.sh'", chmod);

        String chown = BatchPrivilegeFileOps.buildBatchChownCommand(
                "0:0", Arrays.asList("/data/local/tmp/1.sh"), false);
        assertEquals("chown 0:0 /data/local/tmp/1.sh", chown);
    }
}
