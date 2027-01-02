package io.github.abdu.privilege.internal;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeFalse;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import io.github.abdu.privilege.internal.AccessManager;

public class AccessManagerAccessibilityTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static boolean runningAsRoot() {
        return System.getProperty("user.name").equals("root")
                || new File("/proc/1").canWrite();
    }

    @Test
    public void readableWritableFileIsDirectlyAccessible() throws Exception {
        File f = tmp.newFile("ok.txt");
        assertTrue(AccessManager.isDirectlyAccessible(f));
    }

    @Test
    public void readableOnlyFileIsNotDirectlyAccessible() throws Exception {
        assumeFalse("root bypasses file permission bits", runningAsRoot());
        File f = tmp.newFile("ro.txt");
        assertTrue(f.setWritable(false));
        assertFalse(AccessManager.isDirectlyAccessible(f));
    }

    @Test
    public void missingFileIsNotDirectlyAccessible() {
        assertFalse(AccessManager.isDirectlyAccessible(
                new File(tmp.getRoot(), "gone.txt")));
    }

    @Test
    public void directoryMissingWriteAccessIsNotDirectlyAccessible() throws Exception {
        assumeFalse("root bypasses file permission bits", runningAsRoot());
        File d = tmp.newFolder("rodir");
        // Windows hosts reject the write bit on directories / keep canWrite() set.
        d.setWritable(false);
        assumeFalse("host honors directory write bit", d.canWrite());
        assertFalse(AccessManager.isDirectlyAccessible(d));
    }
}
