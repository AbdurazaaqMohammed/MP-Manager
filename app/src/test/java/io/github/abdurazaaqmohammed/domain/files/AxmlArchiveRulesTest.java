package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.abdu.util.io.TransferCancelledException;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import io.github.abdu.domain.files.AxmlArchiveRules;
import io.github.abdu.domain.files.AxmlReplaceProgress;

/** SD.md cases 13-14 and 19-22 for AxmlArchiveRules (card AXML-1b-2). */
public class AxmlArchiveRulesTest {

    @Rule
    public final TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void flagsPollCancel() {
        AxmlArchiveRules.Counting counting = new AxmlArchiveRules.Counting();
        AxmlReplaceProgress progress = new AxmlReplaceProgress() {
            @Override
            public void onFile(String entryName, int scanned) {
            }

            @Override
            public boolean isCancelled() {
                return true;
            }
        };
        assertTrue(AxmlArchiveRules.checkpoint(progress, counting));
        assertTrue(counting.cancelled);
    }

    @Test
    public void flagsCheckpointThrow() {
        AxmlArchiveRules.Counting counting = new AxmlArchiveRules.Counting();
        AxmlReplaceProgress progress = new AxmlReplaceProgress() {
            @Override
            public void onFile(String entryName, int scanned) {
            }

            @Override
            public void checkpoint() {
                throw new TransferCancelledException();
            }
        };
        assertTrue(AxmlArchiveRules.checkpoint(progress, counting));
        assertTrue(counting.cancelled);
    }

    @Test
    public void namePatternRejected() {
        assertTrue(AxmlArchiveRules.isSplitArchive(
                new File("x.zip.001"), Collections.emptyList()));
    }

    @Test
    public void capExceededReturnsNull() throws IOException {
        byte[] data = new byte[10];
        assertNull(AxmlArchiveRules.readBounded(new ByteArrayInputStream(data), 8));
    }

    @Test
    public void withinCapReturnsBytes() throws IOException {
        byte[] data = "0123456789".getBytes(StandardCharsets.US_ASCII);
        assertArrayEquals(data,
                AxmlArchiveRules.readBounded(new ByteArrayInputStream(data), 64));
    }

    @Test
    public void stagesAndCleansUp() throws IOException {
        File archive = new File(temporaryFolder.newFolder(), "archive.xml");
        byte[] bytes = {1, 2, 3};
        File staged = AxmlArchiveRules.stageChangedBytes(archive, bytes);
        assertTrue(staged.exists());
        assertArrayEquals(bytes, Files.readAllBytes(staged.toPath()));
        assertTrue(staged.delete());
    }
}