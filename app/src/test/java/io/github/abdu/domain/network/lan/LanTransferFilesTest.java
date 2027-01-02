package io.github.abdu.domain.network.lan;

import org.junit.Rule;

import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;
import io.github.abdu.domain.network.lan.LanTransferFiles;

/** Explicitly covers the no-hard-link path used by emulated external storage. */
public class LanTransferFilesTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void exclusiveCopyPreservesItsWinnerOnCollision() throws Exception {
        Path source = temporary.newFile("source").toPath();
        Path target = temporary.getRoot().toPath().resolve("report");
        Files.writeString(source, "first payload");
        LanTransferFiles.copyExclusively(source, target);
        Files.writeString(source, "second payload");
        try {
            LanTransferFiles.copyExclusively(source, target);
            fail("exclusive copy must reject an existing destination");
        } catch (FileAlreadyExistsException expected) {
            assertEquals("first payload", Files.readString(target));
        }
    }

    @Test public void failedExclusiveCopyCleansOnlyItsNewDestination() throws Exception {
        Path missing = temporary.getRoot().toPath().resolve("missing");
        Path target = temporary.getRoot().toPath().resolve("report");
        try {
            LanTransferFiles.copyExclusively(missing, target);
            fail("missing source must fail");
        } catch (java.io.IOException expected) {
            assertFalse("new partial destination removed", Files.exists(target));
        }
        Files.writeString(target, "prior payload");
        try {
            LanTransferFiles.copyExclusively(missing, target);
            fail("an existing destination must never be removed on failure");
        } catch (FileAlreadyExistsException expected) {
            assertEquals("prior payload", Files.readString(target));
        }
    }
}
