package io.github.abdu.feature.epub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import io.github.abdu.feature.epub.EpubIo;

public class EpubIoTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void utf8SequencesAcrossEightAndSixteenKiBBoundariesSurvive() throws Exception {
        // InputStreamReader uses its own byte buffer; exercise both that boundary and the old 16 KiB boundary.
        for (int boundary : new int[] {8192, 16384}) {
            for (String character : new String[] {"é", "文", "😀"}) {
                for (int split = 1; split < character.getBytes(StandardCharsets.UTF_8).length; split++) {
                    String text = "a".repeat(boundary - split) + character + " tail";
                    File file = temp.newFile();
                    byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
                    Files.write(file.toPath(), bytes);
                    assertEquals(text, EpubIo.readUtf8(file, bytes.length));
                    assertThrows(IOException.class, () -> EpubIo.readUtf8(file, bytes.length - 1));
                }
            }
        }
    }

    @Test public void runtimeLimitCoversChunkReadsSingleBytesAndSkips() throws Exception {
        // These streams have no declared size, as with ZIP entries whose sizes cannot be trusted.
        try (InputStream in = EpubIo.limited(new ByteArrayInputStream(new byte[9]), 8)) {
            assertEquals(8, in.read(new byte[8]));
            assertThrows(IOException.class, in::read);
        }
        try (InputStream in = EpubIo.limited(new ByteArrayInputStream(new byte[9]), 8)) {
            assertThrows(IOException.class, () -> in.read(new byte[100]));
        }
        try (InputStream in = EpubIo.limited(new ByteArrayInputStream(new byte[9]), 8)) {
            assertEquals(8, in.skip(8));
            assertThrows(IOException.class, () -> in.skip(1));
        }
        try (InputStream in = EpubIo.limited(new ByteArrayInputStream(new byte[8]), 8)) {
            assertEquals(8, in.read(new byte[20]));
            assertEquals(-1, in.read());
        }
    }
}
