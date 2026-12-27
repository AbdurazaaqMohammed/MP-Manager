package io.github.abdurazaaqmohammed.feature.reader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Pure-JVM check that OfficeDocEngine exposes its reflowable session directory and chapters via ReaderEngine. */
public class OfficeDocEngineSessionDirTest {
    @Test
    public void sessionDirAndChaptersWorkThroughReaderEngineInterface() throws Exception {
        File cacheRoot = Files.createTempDirectory("office-engine-jvm").toFile();
        try {
            File sessionDir = new File(cacheRoot, "session");
            assertTrue(sessionDir.mkdirs());
            Constructor<OfficeDocEngine> ctor = OfficeDocEngine.class.getDeclaredConstructor(
                    io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat.class, String.class, File.class);
            ctor.setAccessible(true);
            OfficeDocEngine concrete = ctor.newInstance(
                    io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat.XLSX, "book", sessionDir);
            concrete.addUnit("Sheet1", "<p>hello</p>", "hello", null);

            io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine engine = concrete;
            assertEquals(sessionDir, engine.sessionDir());
            assertNotNull(engine.sessionDir());
            assertEquals(1, engine.unitCount());
            assertEquals("hello", engine.unitText(0));
            File chapter = engine.chapterFile(0);
            assertTrue(chapter.isFile());
            assertTrue(chapter.getParentFile().equals(engine.sessionDir()));
            String html = new String(Files.readAllBytes(chapter.toPath()), StandardCharsets.UTF_8);
            assertTrue(html.contains("<!--READER_STYLE-->"));
            assertTrue(html.contains("<p>hello</p>"));
        } finally {
            ReaderStore.deleteTree(cacheRoot);
        }
    }
}
