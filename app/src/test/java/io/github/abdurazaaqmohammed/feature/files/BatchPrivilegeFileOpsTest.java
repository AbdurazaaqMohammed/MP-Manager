package io.github.abdurazaaqmohammed.feature.files;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.feature.files.BatchPrivilegeFileOps;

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

    @Test
    public void rejectsOptionLikeOwnerSpecs() {
        // A leading '-' would turn the owner argument of chown into a flag.
        assertFalse(BatchPrivilegeFileOps.isValidOwnerSpec("-R"));
        assertFalse(BatchPrivilegeFileOps.isValidOwnerSpec("--reference=/tmp/x"));
        assertFalse(BatchPrivilegeFileOps.isValidOwnerSpec("-root"));
        assertFalse(BatchPrivilegeFileOps.isValidOwnerSpec("root:-shell"));
        assertFalse(BatchPrivilegeFileOps.isValidOwnerSpec(".root"));
        assertFalse(BatchPrivilegeFileOps.isValidOwnerSpec(":shell"));
        assertFalse(BatchPrivilegeFileOps.isValidOwnerSpec("root:"));
        assertFalse(BatchPrivilegeFileOps.isValidOwnerSpec(""));
        assertFalse(BatchPrivilegeFileOps.isValidOwnerSpec(null));

        // Ordinary specs continue to pass.
        assertTrue(BatchPrivilegeFileOps.isValidOwnerSpec("root:shell"));
        assertTrue(BatchPrivilegeFileOps.isValidOwnerSpec("1000:1000"));
        assertTrue(BatchPrivilegeFileOps.isValidOwnerSpec("_cfg"));
        assertTrue(BatchPrivilegeFileOps.isValidOwnerSpec("system:app_class"));

        try {
            BatchPrivilegeFileOps.buildBatchChownCommand(
                    "-R", Arrays.asList("/data/local/tmp/1.sh"), false);
            fail("option-like owner must be rejected");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    @Test
    public void rejectsOptionLikeModes() {
        assertFalse(BatchPrivilegeFileOps.isValidOctalMode(""));
        assertFalse(BatchPrivilegeFileOps.isValidOctalMode("-R"));
        assertFalse(BatchPrivilegeFileOps.isValidOctalMode("888"));
        assertFalse(BatchPrivilegeFileOps.isValidOctalMode("75"));
        try {
            BatchPrivilegeFileOps.buildBatchChmodCommand(
                    "-R", Arrays.asList("/data/local/tmp/1.sh"), false);
            fail("option-like mode must be rejected");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }
}
