package io.github.abdu.ui.files;


import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.ui.files.FileOpener;

public class FileOpenerAppReadableTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void appReadableChecksActualReadabilityForPlainFiles() throws Exception {
        assertFalse(FileOpenerClickDispatch.appReadable(null));
        assertFalse(FileOpenerClickDispatch.appReadable(new File("/data/local/tmp/nonexistent_video_12345.mp4")));

        File readable = tempFolder.newFile("sample.mp4");
        assertTrue(FileOpenerClickDispatch.appReadable(readable));
    }
}
