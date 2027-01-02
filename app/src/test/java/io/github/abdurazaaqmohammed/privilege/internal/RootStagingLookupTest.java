package io.github.abdurazaaqmohammed.privilege.internal;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.privilege.internal.RootStaging;

public class RootStagingLookupTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void canReadDirectlyVerifiesAnActualOpen() throws Exception {
        assertFalse(RootStaging.canReadDirectly(null));
        assertFalse(RootStaging.canReadDirectly(new File(tempFolder.getRoot(), "missing")));
        assertFalse(RootStaging.canReadDirectly(tempFolder.getRoot()));

        File readable = tempFolder.newFile("readable.bin");
        assertTrue(RootStaging.canReadDirectly(readable));
    }

    @Test
    public void originOfReturnsRegisteredSourcePath() throws Exception {
        File staged = tempFolder.newFile("staged.bin");
        String origin = "/data/local/tmp/source.bin";
        RootStaging.registerStaged(origin, staged);
        assertEquals(origin, RootStaging.originOf(staged));
        assertEquals(origin, RootStaging.originOf(staged.getAbsolutePath()));
        assertNull(RootStaging.originOf(tempFolder.newFile("plain.bin")));
    }
}
