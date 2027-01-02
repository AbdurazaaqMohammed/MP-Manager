package io.github.abdurazaaqmohammed.domain.apk.flutter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import org.junit.Test;

import io.github.abdu.domain.apk.flutter.DartStringsExtractor.Category;
import io.github.abdu.domain.apk.flutter.DartStringsExtractor;

public class DartStringsExtractorTest {

    @Test
    public void extract_classification_and_dedup() throws Exception {
        File temp = File.createTempFile("dartstrings", ".bin");
        try {
            byte[] data = ("hello world\0https://flutter.dev\n\u0001\u0002dart:core\0hello world")
                    .getBytes(StandardCharsets.UTF_8);
            try (FileOutputStream fos = new FileOutputStream(temp)) {
                fos.write(data);
            }
            List<DartStringsExtractor.DartStringItem> items =
                    DartStringsExtractor.extractFromLibrary(temp, 4);
            assertEquals(3, items.size());
            assertEquals("hello world", items.get(0).text());
            assertEquals("String", items.get(0).category());
            assertEquals("https://flutter.dev", items.get(1).text());
            assertEquals("URL", items.get(1).category());
            assertEquals("dart:core", items.get(2).text());
            assertEquals("Dart Symbol", items.get(2).category());
        } finally {
            temp.delete();
        }
    }

    @Test
    public void export_to_file_format() throws Exception {
        File outTemp = File.createTempFile("dartexport", ".txt");
        try {
            List<DartStringsExtractor.DartStringItem> items = List.of(
                    new DartStringsExtractor.DartStringItem("https://flutter.dev", Category.URL),
                    new DartStringsExtractor.DartStringItem("hello world", Category.STRING));
            DartStringsExtractor.exportToFile(items, outTemp);
            String content = Files.readString(outTemp.toPath(), StandardCharsets.UTF_8);
            assertTrue(content.contains("# Total entries: 2"));
            assertTrue(content.contains("[URL] https://flutter.dev"));
            assertTrue(content.contains("[String] hello world"));
            DartStringsExtractor.exportToFile(null, outTemp);
        } finally {
            outTemp.delete();
        }
    }
}