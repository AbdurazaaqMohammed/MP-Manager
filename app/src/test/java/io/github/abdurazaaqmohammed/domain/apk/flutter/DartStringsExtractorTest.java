package io.github.abdurazaaqmohammed.domain.apk.flutter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** JVM fixture tests for Flutter library selection and stream scanning. */
public class DartStringsExtractorTest {

    @Test
    public void scansUniqueStringsAndSkipsDecoyLibraries() throws Exception {
        File dir = Files.createTempDirectory("dart-strings").toFile();
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("lib/arm64-v8a/libapp.so", library(
                "package:fixture/app.dart",
                "hello flutter",
                "hello flutter",
                "abc",
                "/api/items"));
        entries.put("lib/arm64-v8a/libflutter.so", library("engine text"));
        entries.put("assets/notlibapp.so", library("decoy text"));
        entries.put("lib/arm64-v8a/libapp.so.bak", library("backup text"));
        File apk = apk(dir, "flutter.apk", entries);

        List<DartStringsExtractor.DartStringItem> items =
                DartStringsExtractor.extractFromApk(apk, 4);
        List<String> texts = new ArrayList<>();
        List<String> categories = new ArrayList<>();
        for (DartStringsExtractor.DartStringItem item : items) {
            texts.add(item.text());
            categories.add(item.category());
        }
        assertEquals(List.of("package:fixture/app.dart", "hello flutter",
                "/api/items", "engine text"), texts);
        assertEquals(List.of("Dart Symbol", "String", "Endpoint", "String"),
                categories);
        assertFalse(texts.contains("decoy text"));
        assertFalse(texts.contains("backup text"));
        assertFalse(texts.contains("abc"));
    }

    @Test
    public void scanStreamReportsUniqueStringsAndCheckpoints() throws IOException {
        byte[] data = library("first", "first", "second-long");
        List<String> values = new ArrayList<>();
        int[] checkpoints = {0};
        DartStringsExtractor.scanStream(new ByteArrayInputStream(data), 4,
                () -> checkpoints[0]++,
                values::add);
        assertEquals(List.of("first", "second-long"), values);
        assertTrue(checkpoints[0] > 0);

        List<String> shortOnly = new ArrayList<>();
        DartStringsExtractor.scanStream(new ByteArrayInputStream(library("abc")), 4,
                null, shortOnly::add);
        assertTrue(shortOnly.isEmpty());

        List<String> withoutConsumer = new ArrayList<>();
        DartStringsExtractor.scanStream(new ByteArrayInputStream(data), 4,
                () -> withoutConsumer.add("checked"), null);
        assertEquals(1, withoutConsumer.size());
    }

    private static byte[] library(String... strings) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(1);
        for (String value : strings) {
            out.write(value.getBytes(StandardCharsets.UTF_8));
            out.write(0);
        }
        return out.toByteArray();
    }

    private static File apk(File dir, String name, Map<String, byte[]> entries)
            throws IOException {
        File out = new File(dir, name);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(out))) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        }
        return out;
    }
}
