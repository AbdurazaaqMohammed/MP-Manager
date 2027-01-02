package io.github.abdurazaaqmohammed.re.diff;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import io.github.abdu.re.diff.AxmlArchiveDiff;

public class AxmlArchiveDiffTest {

    @Test
    public void classifiesModifiedAddedRemovedAndSkipsUnchanged() throws Exception {
        Map<String, String> left = new LinkedHashMap<>();
        left.put("AndroidManifest.xml", "<manifest a=\"1\"/>");
        left.put("res/layout/main.xml", "<layout old=\"1\"/>");
        left.put("res/layout/same.xml", "<same/>");
        left.put("res/drawable/icon.png", "not xml");
        left.put("assets/notes.xml", "<ignored/>");

        Map<String, String> right = new LinkedHashMap<>();
        right.put("AndroidManifest.xml", "<manifest a=\"1\"/>");
        right.put("res/layout/main.xml", "<layout new=\"2\"/>");
        right.put("res/layout/same.xml", "<same/>");
        right.put("res/layout/added.xml", "<added/>");
        right.put("res/drawable/icon.png", "changed but not xml");
        right.put("assets/notes.xml", "<ignored changed=\"1\"/>");

        try (ZipFile a = new ZipFile(zip(left)); ZipFile b = new ZipFile(zip(right))) {
            AxmlArchiveDiff.Result result = AxmlArchiveDiff.compare(a, b);
            assertEquals(1, result.modified);
            assertEquals(1, result.added);
            assertEquals(0, result.removed);
            assertEquals(2, result.unchanged);
            assertEquals(2, result.files.size());
            assertEquals("res/layout/main.xml", result.files.get(0).path);
            assertEquals(AxmlArchiveDiff.Kind.MODIFIED, result.files.get(0).kind);
            assertEquals("res/layout/added.xml", result.files.get(1).path);
            assertEquals(AxmlArchiveDiff.Kind.ADDED, result.files.get(1).kind);
        }
    }

    @Test
    public void reportsRemovedEntriesAndCounts() throws Exception {
        Map<String, String> left = new LinkedHashMap<>();
        left.put("res/layout/removed.xml", "<old/>");
        left.put("res/layout/keep.xml", "<keep/>");
        Map<String, String> right = new LinkedHashMap<>();
        right.put("res/layout/keep.xml", "<keep/>");

        try (ZipFile a = new ZipFile(zip(left)); ZipFile b = new ZipFile(zip(right))) {
            AxmlArchiveDiff.Result result = AxmlArchiveDiff.compare(a, b);
            assertEquals(1, result.removed);
            assertEquals(0, result.added);
            assertEquals(0, result.modified);
            assertEquals(1, result.unchanged);
            assertEquals(AxmlArchiveDiff.Kind.REMOVED, result.files.get(0).kind);
        }
    }

    @Test
    public void identicalArchivesHaveNoChanges() throws Exception {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("AndroidManifest.xml", "<manifest/>");
        entries.put("res/xml/prefs.xml", "<prefs/>");
        try (ZipFile a = new ZipFile(zip(entries)); ZipFile b = new ZipFile(zip(entries))) {
            AxmlArchiveDiff.Result result = AxmlArchiveDiff.compare(a, b);
            assertFalse(result.hasChanges());
            assertEquals(0, result.files.size());
            assertEquals(2, result.unchanged);
        }
    }

    @Test
    public void reportListsEveryChangedFile() {
        Map<String, String> left = new LinkedHashMap<>();
        left.put("res/layout/old.xml", "<old/>");
        left.put("res/layout/main.xml", "<main a=\"1\"/>");
        Map<String, String> right = new LinkedHashMap<>();
        right.put("res/layout/new.xml", "<new/>");
        right.put("res/layout/main.xml", "<main a=\"2\"/>");
        try (ZipFile a = new ZipFile(zip(left)); ZipFile b = new ZipFile(zip(right))) {
            AxmlArchiveDiff.Result result = AxmlArchiveDiff.compare(a, b);
            String report = AxmlArchiveDiff.report(result, "a.apk", "b.apk");
            assertTrue(report.contains("a.apk -> b.apk"));
            assertTrue(report.contains("+ res/layout/new.xml"));
            assertTrue(report.contains("- res/layout/old.xml"));
            assertTrue(report.contains("~ res/layout/main.xml"));
        } catch (Exception error) {
            throw new AssertionError(error);
        }
    }

    @Test
    public void candidateScopeMatchesManifestAndResXml() {
        assertTrue(AxmlArchiveDiff.isCandidate("AndroidManifest.xml"));
        assertTrue(AxmlArchiveDiff.isCandidate("res/layout/activity_main.xml"));
        assertTrue(AxmlArchiveDiff.isCandidate("res/xml/prefs.XML"));
        assertFalse(AxmlArchiveDiff.isCandidate("res/layout/activity_main.png"));
        assertFalse(AxmlArchiveDiff.isCandidate("assets/data.xml"));
        assertFalse(AxmlArchiveDiff.isCandidate("lib/AndroidManifest.xml"));
        assertFalse(AxmlArchiveDiff.isCandidate("res/"));
    }

    @Test
    public void refineMovesTextIdenticalFilesToUnchanged() throws Exception {
        Map<String, String> left = new LinkedHashMap<>();
        left.put("AndroidManifest.xml", "<manifest a=\"1\"/>");
        left.put("res/layout/main.xml", "<main a=\"1\"/>");
        left.put("res/layout/same-bytes-only.xml", "<x a=\"1\"/>");
        Map<String, String> right = new LinkedHashMap<>();
        right.put("AndroidManifest.xml", "<manifest a=\"2\"/>");
        right.put("res/layout/main.xml", "<main a=\"2\"/>");
        right.put("res/layout/same-bytes-only.xml", "<x a=\"2\"/>");

        try (ZipFile a = new ZipFile(zip(left)); ZipFile b = new ZipFile(zip(right))) {
            AxmlArchiveDiff.Result base = AxmlArchiveDiff.compare(a, b);
            assertEquals(3, base.modified);
            assertEquals(0, base.unchanged);
            java.util.Set<String> identical = new java.util.LinkedHashSet<>();
            identical.add("res/layout/same-bytes-only.xml");
            AxmlArchiveDiff.Result refined = AxmlArchiveDiff.refine(base, identical);
            assertEquals(2, refined.modified);
            assertEquals(1, refined.unchanged);
            assertEquals(2, refined.files.size());
            assertEquals("AndroidManifest.xml", refined.files.get(0).path);
            assertEquals("res/layout/main.xml", refined.files.get(1).path);
            assertTrue(refined.hasChanges());
        }
    }

    @Test
    public void refineWithoutMatchesReturnsInput() throws Exception {
        Map<String, String> left = new LinkedHashMap<>();
        left.put("res/layout/a.xml", "<a/>");
        Map<String, String> right = new LinkedHashMap<>();
        right.put("res/layout/a.xml", "<b/>");
        try (ZipFile a = new ZipFile(zip(left)); ZipFile b = new ZipFile(zip(right))) {
            AxmlArchiveDiff.Result base = AxmlArchiveDiff.compare(a, b);
            assertSame(base, AxmlArchiveDiff.refine(base, java.util.Collections.emptySet()));
        }
    }

    private static File zip(Map<String, String> entries) throws Exception {
        File file = File.createTempFile("axml-diff", ".zip");
        file.deleteOnExit();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(file))) {
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        return file;
    }
}
