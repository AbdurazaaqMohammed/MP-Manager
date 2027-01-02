package io.github.abdu.re.diff;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import io.github.abdu.re.diff.LegacyAxmlTextSource;

public class AxmlTextSourceLifecycleTest {

    @Test
    public void legacySourceRejectsReadsAfterCloseAndCloseIsIdempotent() throws Exception {
        File zipFile = File.createTempFile("axml-source", ".zip");
        zipFile.deleteOnExit();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zipFile))) {
            out.putNextEntry(new ZipEntry("AndroidManifest.xml"));
            out.write("<manifest/>".getBytes(StandardCharsets.UTF_8));
            out.closeEntry();
        }

        LegacyAxmlTextSource source = new LegacyAxmlTextSource(zipFile);
        assertEquals("<manifest/>", source.read("AndroidManifest.xml"));

        source.close();
        source.close(); // second close must be a no-op, not a failure

        try {
            source.read("AndroidManifest.xml");
            fail("read after close must fail");
        } catch (IOException expected) {
            // Contract: a closed source reports unusable instead of reading
            // from the closed archive underneath a racing worker.
        }
    }
}
