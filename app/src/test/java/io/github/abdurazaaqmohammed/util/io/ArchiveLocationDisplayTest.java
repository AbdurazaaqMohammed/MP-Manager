package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.File;
import io.github.abdu.util.io.ArchiveLocationDisplay;

public class ArchiveLocationDisplayTest {

    private final File archive = new File("/sdcard/a.zip");

    @Test
    public void innerPathAppendsAfterArchive() {
        assertEquals(archive.getPath() + "!res/values",
                ArchiveLocationDisplay.format(archive, "res/values"));
    }

    @Test
    public void rootShowsArchiveAlone() {
        assertEquals(archive.getPath(), ArchiveLocationDisplay.format(archive, null));
        assertEquals(archive.getPath(), ArchiveLocationDisplay.format(archive, ""));
        assertEquals(archive.getPath(), ArchiveLocationDisplay.format(archive, "/"));
    }

    @Test
    public void separatorsNormalize() {
        assertEquals(archive.getPath() + "!res/values",
                ArchiveLocationDisplay.format(archive, "/res/values/"));
        assertEquals(archive.getPath() + "!res/values",
                ArchiveLocationDisplay.format(archive, "res\\values"));
    }
}
