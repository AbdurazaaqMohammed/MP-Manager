package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.util.archive.ZipCompat;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

/**
 * Regression coverage for searching inside legacy Chinese zip archives: the
 * search loops must go through ZipCompat's per-entry charset decode, because
 * java.util.zip opens archives by decoding every name up front and fails (or
 * garbles) on legacy GBK entries — the search must never touch it. The same
 * archives exercise name search, content search, XML search and the
 * result-to-open consistency (a hit's fullPath must open through ZipCompat).
 */
public class FileSearchTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private static void assumeGbk() {
        boolean gbk;
        try {
            Charset.forName("GBK");
            gbk = true;
        } catch (Exception e) {
            gbk = false;
        }
        Assume.assumeTrue("GBK charset not available on this host", gbk);
    }

    private static Charset gbk() {
        return Charset.forName("GBK");
    }

    private static byte[] payload(int size) {
        byte[] data = new byte[size];
        for (int i = 0; i < size; i++) data[i] = (byte) ('a' + (i % 26));
        return data;
    }

    private static byte[] deflate(byte[] data) throws IOException {
        Deflater deflater = new Deflater(Deflater.BEST_SPEED, true);
        try {
            deflater.setInput(data);
            deflater.finish();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            while (!deflater.finished()) {
                int n = deflater.deflate(buf);
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    private static final class Spec {
        final byte[] nameBytes;
        final boolean utf8Flag;
        final byte[] compressed;
        final byte[] data;

        Spec(byte[] nameBytes, boolean utf8Flag, byte[] compressed, byte[] data) {
            this.nameBytes = nameBytes;
            this.utf8Flag = utf8Flag;
            this.compressed = compressed; // null for directory entries
            this.data = data;
        }
    }

    private static Spec dir(String name, Charset cs) throws IOException {
        return new Spec(name.getBytes(cs), false, null, null);
    }

    private static Spec file(String name, Charset cs, byte[] content) throws IOException {
        return new Spec(name.getBytes(cs), false, deflate(content), content);
    }

    /**
     * Writes an archive by hand so the stored name encoding and the UTF-8
     * flag can be controlled exactly (standard writers refuse legacy encodings).
     */
    private static void writeZip(File zip, List<Spec> specs) throws IOException {
        long[] offsets = new long[specs.size()];
        CRC32 crc = new CRC32();
        try (RandomAccessFile raf = new RandomAccessFile(zip, "rw")) {
            raf.setLength(0);
            for (int i = 0; i < specs.size(); i++) {
                Spec s = specs.get(i);
                offsets[i] = raf.getFilePointer();
                int flags = s.utf8Flag ? 0x800 : 0;
                int method = s.compressed == null ? 0 : 8;
                byte[] compressed = s.compressed == null ? new byte[0] : s.compressed;
                byte[] data = s.data == null ? new byte[0] : s.data;
                crc.reset();
                crc.update(data);
                raf.write(new byte[]{
                        0x50, 0x4B, 3, 4, 20, 0,
                        (byte) flags, (byte) (flags >> 8),
                        (byte) method, (byte) (method >> 8),
                        0, 0, 0x21, 0,
                        (byte) crc.getValue(), (byte) (crc.getValue() >>> 8),
                        (byte) (crc.getValue() >>> 16), (byte) (crc.getValue() >>> 24),
                        (byte) compressed.length, (byte) (compressed.length >>> 8),
                        (byte) (compressed.length >>> 16), (byte) (compressed.length >>> 24),
                        (byte) data.length, (byte) (data.length >>> 8),
                        (byte) (data.length >>> 16), (byte) (data.length >>> 24),
                        (byte) s.nameBytes.length, (byte) (s.nameBytes.length >>> 8),
                        0, 0});
                raf.write(s.nameBytes);
                if (method != 0) raf.write(compressed);
                else if (s.data != null && s.data.length > 0) raf.write(s.data);
            }
            long centralOffset = raf.getFilePointer();
            for (int i = 0; i < specs.size(); i++) {
                Spec s = specs.get(i);
                int flags = s.utf8Flag ? 0x800 : 0;
                int method = s.compressed == null ? 0 : 8;
                byte[] compressed = s.compressed == null ? new byte[0] : s.compressed;
                byte[] data = s.data == null ? new byte[0] : s.data;
                crc.reset();
                crc.update(data);
                raf.write(new byte[]{
                        0x50, 0x4B, 1, 2, 20, 0, 20, 0,
                        (byte) flags, (byte) (flags >> 8),
                        (byte) method, (byte) (method >> 8),
                        0, 0, 0x21, 0,
                        (byte) crc.getValue(), (byte) (crc.getValue() >>> 8),
                        (byte) (crc.getValue() >>> 16), (byte) (crc.getValue() >>> 24),
                        (byte) compressed.length, (byte) (compressed.length >>> 8),
                        (byte) (compressed.length >>> 16), (byte) (compressed.length >>> 24),
                        (byte) data.length, (byte) (data.length >>> 8),
                        (byte) (data.length >>> 16), (byte) (data.length >>> 24),
                        (byte) s.nameBytes.length, (byte) (s.nameBytes.length >>> 8),
                        0, 0, 0, 0, 0, 0, 0, 0,
                        0, 0, 0, (byte) 0x81,
                        (byte) offsets[i], (byte) (offsets[i] >>> 8),
                        (byte) (offsets[i] >>> 16), (byte) (offsets[i] >>> 24)});
                raf.write(s.nameBytes);
            }
            long centralSize = raf.getFilePointer() - centralOffset;
            raf.write(new byte[]{
                    0x50, 0x4B, 5, 6, 0, 0, 0, 0,
                    (byte) specs.size(), (byte) (specs.size() >>> 8),
                    (byte) specs.size(), (byte) (specs.size() >>> 8),
                    (byte) centralSize, (byte) (centralSize >>> 8),
                    (byte) (centralSize >>> 16), (byte) (centralSize >>> 24),
                    (byte) centralOffset, (byte) (centralOffset >>> 8),
                    (byte) (centralOffset >>> 16), (byte) (centralOffset >>> 24),
                    0, 0});
        }
        if (zip.length() == 0) throw new IOException("empty zip written");
    }

    private static String names(List<ZipEntryInfo> results) {
        StringBuilder sb = new StringBuilder();
        for (ZipEntryInfo r : results) sb.append('[').append(r.getFullPath()).append("] ");
        return sb.toString();
    }

    /** Name search inside a legacy GBK archive: hits carry openable full paths. */
    @Test
    public void searchZipEntriesFindsLegacyGbkNames() throws Exception {
        assumeGbk();
        File zip = folder.newFile("gbk-names.zip");
        writeZip(zip, Arrays.asList(
                dir("中文文件夹/", gbk()),
                file("中文文件夹/测试文件.txt", gbk(), payload(64)),
                file("另一个文件.log", gbk(), payload(64))));

        List<ZipEntryInfo> results = FileSearch.searchZipEntries(zip, "", "测试", true, false, false,
                null, -1, -1, null);
        assertEquals("expected one name hit, got: " + names(results), 1, results.size());
        ZipEntryInfo hit = results.get(0);
        assertEquals("中文文件夹/测试文件.txt", hit.getFullPath());
        assertEquals("测试文件.txt", hit.getName());
        assertFalse(hit.isDirectory());
        // Timestamp must be a plausible epoch (the writer stores DOS
        // 1980-01-01), not a raw DOS packing or a double-converted value.
        assertTrue("implausible timestamp: " + hit.getLastModified(),
                hit.getLastModified() >= 0 && hit.getLastModified() < 4102444800000L);

        // The invariant that makes search results usable: the reported fullPath
        // must open through ZipCompat — java.util.zip would fail to even list.
        try (java.io.InputStream in = ZipCompat.openEntry(zip, hit.getFullPath())) {
            assertTrue(in.read() >= 0);
        }
    }

    /** Content search (textInside) matches bytes inside a GBK-named entry. */
    @Test
    public void searchZipEntriesTextInsideReadsGbkNamedEntry() throws Exception {
        assumeGbk();
        File zip = folder.newFile("gbk-text.zip");
        byte[] content = "hello 中文 world\nsecond line\n".getBytes(StandardCharsets.UTF_8);
        writeZip(zip, Arrays.asList(
                file("笔记.txt", gbk(), content),
                file("无命中.txt", gbk(), "nothing here\n".getBytes(StandardCharsets.UTF_8))));

        List<ZipEntryInfo> results = FileSearch.searchZipEntries(zip, "", "", false, false, false,
                "hello 中文", -1, -1, null);
        assertEquals("expected only the matching entry, got: " + names(results), 1, results.size());
        assertEquals("笔记.txt", results.get(0).getFullPath());
    }

    /** Size filtering works with the per-entry decode in place. */
    @Test
    public void searchZipEntriesFiltersBySize() throws Exception {
        assumeGbk();
        File zip = folder.newFile("gbk-size.zip");
        writeZip(zip, Arrays.asList(
                file("大文件.bin", gbk(), payload(5000)),
                file("小文件.bin", gbk(), payload(10))));

        List<ZipEntryInfo> results = FileSearch.searchZipEntries(zip, "", "", false, false, false,
                null, 1000, -1, null);
        assertEquals(1, results.size());
        assertEquals("大文件.bin", results.get(0).getFullPath());
        assertEquals(5000, results.get(0).getSize());
    }

    /** Content search via findInArchiveFiles: hit records the decoded name. */
    @Test
    public void findInArchiveFilesMatchesInsideGbkNamedEntry() throws Exception {
        assumeGbk();
        File zip = folder.newFile("gbk-content.zip");
        writeZip(zip, Arrays.asList(
                file("说明文档.txt", gbk(), "第一行\nneedle here\n".getBytes(StandardCharsets.UTF_8)),
                file("图片占位.png", gbk(), new byte[]{1, 2, 3, 4})));

        List<ContentHit> hits = new java.util.ArrayList<>();
        FileSearch.findInArchiveFiles(zip, "needle", false, false, false, null,
                hits, new int[1], null);
        assertEquals(1, hits.size());
        assertEquals("说明文档.txt", hits.get(0).displayPath());
        assertTrue(hits.get(0).snippet().contains("needle"));
    }

    /** XML content search via searchInArchiveXml: plain XML and hit naming. */
    @Test
    public void searchInArchiveXmlMatchesInsideGbkNamedXml() throws Exception {
        assumeGbk();
        File zip = folder.newFile("gbk-xml.zip");
        byte[] xml = "<?xml version=\"1.0\"?><resources><name>中文标签</name></resources>\n"
                .getBytes(StandardCharsets.UTF_8);
        writeZip(zip, Arrays.asList(
                file("布局配置.xml", gbk(), xml),
                file("普通文本.txt", gbk(), "中文标签\n".getBytes(StandardCharsets.UTF_8))));

        List<ContentHit> hits = new java.util.ArrayList<>();
        FileSearch.searchInArchiveXml(zip, "中文标签", false, false, false, null,
                hits, new int[1], null);
        assertEquals(1, hits.size());
        assertEquals("布局配置.xml", hits.get(0).displayPath());
        assertTrue(hits.get(0).snippet().contains("中文标签"));
    }

    /** Sub-path scoping: only entries under the prefix are searched. */
    @Test
    public void searchZipEntriesRespectsSubPathPrefix() throws Exception {
        assumeGbk();
        File zip = folder.newFile("gbk-prefix.zip");
        writeZip(zip, Arrays.asList(
                dir("中文文件夹/", gbk()),
                file("中文文件夹/测试文件.txt", gbk(), payload(64)),
                file("测试文件.txt", gbk(), payload(64))));

        List<ZipEntryInfo> results = FileSearch.searchZipEntries(zip, "中文文件夹", "测试", false, false, false,
                null, -1, -1, null);
        assertEquals("prefix scoping should exclude the root-level twin, got: " + names(results),
                1, results.size());
        assertEquals("中文文件夹/测试文件.txt", results.get(0).getFullPath());
    }

    /** A non-archive file yields no results and no exception. */
    @Test
    public void searchZipEntriesToleratesNonArchive() throws Exception {
        File notZip = folder.newFile("plain.bin");
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(notZip)) {
            out.write(payload(64));
        }
        List<ZipEntryInfo> results = FileSearch.searchZipEntries(notZip, "", "x", false, false, false,
                null, -1, -1, null);
        assertNotNull(results);
        assertTrue(results.isEmpty());
    }

    /** Pattern-based name search (wildcards) still routes through the decode. */
    @Test
    public void searchZipEntriesWildcardPatternMatchesGbkName() throws Exception {
        assumeGbk();
        File zip = folder.newFile("gbk-wildcard.zip");
        writeZip(zip, Arrays.asList(
                file("测试文件.txt", gbk(), payload(64)),
                file("别的.log", gbk(), payload(64))));

        List<ZipEntryInfo> results = FileSearch.searchZipEntries(zip, "", "*.txt", false, false, false,
                null, -1, -1, null);
        assertEquals("expected the .txt entry only, got: " + names(results), 1, results.size());
        assertEquals("测试文件.txt", results.get(0).getFullPath());

        Pattern pattern = FileSearch.compilePattern("*.txt", false, false);
        assertNotNull(pattern);
    }

    /** Guard: content search inside a GBK archive must not touch java.util.zip. */
    @Test
    public void gbkArchiveContentSearchWorksEndToEnd() throws Exception {
        assumeGbk();
        File zip = folder.newFile("gbk-open.zip");
        writeZip(zip, Arrays.asList(file("中文文件夹/测试文件.txt", gbk(), "abc\n".getBytes(StandardCharsets.UTF_8))));
        // If anything in the search path still touched java.util.zip for
        // listing or reading, this would throw or garble before matching.
        List<ZipEntryInfo> results = FileSearch.searchZipEntries(zip, "", "测试", true, false, false,
                "abc", -1, -1, null);
        assertEquals(1, results.size());
        try (java.io.InputStream in = ZipCompat.openEntry(zip, results.get(0).getFullPath())) {
            assertEquals('a', in.read());
        }
    }

    /** Multi-chunk plain XML inside an archive must read without InputStream.readAllBytes(). */
    @Test
    public void searchInArchiveXmlReadsMultiChunkPlainXml() throws Exception {
        File zip = folder.newFile("plain-large-xml.apk");
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
        for (int i = 0; i < 200; i++) {
            xml.append("<!-- padding comment block to exceed 8192 bytes buffer chunk -->\n");
        }
        xml.append("<resources><string name=\"gen\">Generate dictionary</string></resources>\n");
        byte[] content = xml.toString().getBytes(StandardCharsets.UTF_8);
        assertTrue(content.length > 8192);

        writeZip(zip, Arrays.asList(
                file("res/values/strings.xml", StandardCharsets.UTF_8, content)));

        List<ContentHit> hits = FileSearch.searchInXmlFiles(zip, "Generate dictionary", true, false, false, null);
        assertEquals(1, hits.size());
        assertTrue(hits.get(0).snippet().contains("Generate dictionary"));
    }

    /** If a binary-AXML-prefixed entry fails decode, fallback keeps the full entry bytes. */
    @Test
    public void searchInArchiveXmlFallsBackToFullBytesWhenBinaryMagicFailsDecode() throws Exception {
        File zip = folder.newFile("bad-axml-fallback.apk");
        byte[] body = "\n<tag>fallback-xml-hit</tag>\n".getBytes(StandardCharsets.UTF_8);
        byte[] content = new byte[4 + body.length];
        content[0] = 0x03;
        content[1] = 0x00;
        content[2] = 0x08;
        content[3] = 0x00;
        System.arraycopy(body, 0, content, 4, body.length);

        writeZip(zip, Arrays.asList(
                file("bad.xml", StandardCharsets.UTF_8, content)));

        List<ContentHit> hits = FileSearch.searchInXmlFiles(zip, "fallback-xml-hit", false, false, false, null);
        assertEquals(1, hits.size());
        assertTrue(hits.get(0).snippet().contains("fallback-xml-hit"));
    }

    /** Guard: bounded stream reader caps reads at maxBytes and returns full stream below limit. */
    @Test
    public void readBoundedBytesCapsAtLimit() throws Exception {
        byte[] data = payload(20000);
        byte[] capped = FileSearch.readBoundedBytes(new ByteArrayInputStream(data), 10000);
        assertEquals(10000, capped.length);
        assertTrue(Arrays.equals(Arrays.copyOf(data, 10000), capped));

        byte[] full = FileSearch.readBoundedBytes(new ByteArrayInputStream(data), 25000);
        assertEquals(20000, full.length);
        assertTrue(Arrays.equals(data, full));
    }

    /** Cancelling via Progress aborts archive XML scanning immediately after the cancelled file. */
    @Test
    public void searchInXmlFilesHonorsProgressCancellation() throws Exception {
        File zip = folder.newFile("cancel-xml.apk");
        byte[] a = "<resources><string name=\"a\">target</string></resources>\n".getBytes(StandardCharsets.UTF_8);
        byte[] b = "<resources><string name=\"b\">target</string></resources>\n".getBytes(StandardCharsets.UTF_8);
        byte[] c = "<resources><string name=\"c\">target</string></resources>\n".getBytes(StandardCharsets.UTF_8);
        writeZip(zip, Arrays.asList(
                file("res/values/a.xml", StandardCharsets.UTF_8, a),
                file("res/values/b.xml", StandardCharsets.UTF_8, b),
                file("res/values/c.xml", StandardCharsets.UTF_8, c)));

        final int[] count = {0};
        final int[] knownTotal = {0};
        List<ContentHit> hits = FileSearch.searchInXmlFiles(zip, "target", true, false, false,
                new FileSearch.Progress() {
                    @Override
                    public void onTotalKnown(int totalFiles) {
                        knownTotal[0] = totalFiles;
                    }

                    @Override
                    public void onProgress(int scannedFiles) {
                        count[0] = scannedFiles;
                    }

                    @Override
                    public boolean isCancelled() {
                        return count[0] >= 1;
                    }
                });
        assertEquals(3, knownTotal[0]);
        assertEquals(1, count[0]);
        assertEquals(1, hits.size());
    }

    @Test
    public void nameMatchModesMatchMtSemanticsIncludingLiteralWildcardsInContains() throws Exception {
        File dir = folder.newFolder("modes");
        writeFile(new File(dir, "alpha_beta.txt"), "hello");
        writeFile(new File(dir, "beta_only.txt"), "hello");
        File upperCaseFile = new File(dir, "Alpha_Beta.TXT");
        writeFile(upperCaseFile, "hello");
        boolean caseSensitiveFs = !new File(dir, "alpha_beta.txt").getCanonicalFile()
                .equals(upperCaseFile.getCanonicalFile());
        // Windows rejects '*' and '?' in file names. Skip that case there.
        boolean literalWildcardNameSupported;
        try {
            writeFile(new File(dir, "a*b?.log"), "hello");
            literalWildcardNameSupported = true;
        } catch (IOException e) {
            literalWildcardNameSupported = false;
        }

        List<File> prefixCase = findNames(dir, new FileSearch.SearchCriteria(
                "alpha_", FileSearch.NameMatchMode.PREFIX, false, true, "", false,
                -1L, -1L, false, -1L, -1L, true, 100));
        assertEquals(1, prefixCase.size());
        assertEquals("alpha_beta.txt", prefixCase.get(0).getName());

        List<File> prefixIgnoreCase = findNames(dir, new FileSearch.SearchCriteria(
                "alpha_", FileSearch.NameMatchMode.PREFIX, false, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100));
        assertEquals(caseSensitiveFs ? 2 : 1, prefixIgnoreCase.size());

        List<File> suffixHits = FileSearch.searchByName(dir, new FileSearch.SearchCriteria(
                ".txt", FileSearch.NameMatchMode.SUFFIX, false, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100), null, null, null);
        assertEquals(caseSensitiveFs ? 3 : 2, suffixHits.size());

        List<File> exactHits = FileSearch.searchByName(dir, new FileSearch.SearchCriteria(
                "alpha_beta.txt", FileSearch.NameMatchMode.EXACT, false, true, "", false,
                -1L, -1L, false, -1L, -1L, true, 100), null, null, null);
        assertEquals(1, exactHits.size());
        assertEquals("alpha_beta.txt", exactHits.get(0).getName());

        // CONTAINS treats '*' and '?' literally, unlike WILDCARD.
        if (literalWildcardNameSupported) {
            List<File> containsLiteral = FileSearch.searchByName(dir, new FileSearch.SearchCriteria(
                    "a*b?", FileSearch.NameMatchMode.CONTAINS, false, false, "", false,
                    -1L, -1L, false, -1L, -1L, true, 100), null, null, null);
            assertEquals(1, containsLiteral.size());
            assertEquals("a*b?.log", containsLiteral.get(0).getName());
        }

        // WILDCARD requires full-name match (a?b does not match a*b?.log, while *beta.txt matches alpha_beta & Alpha_Beta).
        List<File> wildcardFull = FileSearch.searchByName(dir, new FileSearch.SearchCriteria(
                "*beta.txt", FileSearch.NameMatchMode.WILDCARD, false, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100), null, null, null);
        assertEquals(caseSensitiveFs ? 2 : 1, wildcardFull.size());
    }

    @Test
    public void directoriesExcludedWhenSizeOrContentFilterActiveAndEmptyQueryAllowed() throws Exception {
        File dir = folder.newFolder("size_dir");
        File sub = new File(dir, "empty_sub");
        assertTrue(sub.mkdir());
        File emptyFile = new File(dir, "empty.txt");
        writeFile(emptyFile, "");
        File nested = new File(sub, "inside.txt");
        writeFile(nested, "needle-99");

        // 0B filter must match empty.txt, NOT directory empty_sub.
        FileSearch.SearchCriteria zeroOpts = new FileSearch.SearchCriteria(
                "", FileSearch.NameMatchMode.CONTAINS, true, false, "", false,
                FileSearch.SizePreset.ZERO.minBytes, FileSearch.SizePreset.ZERO.maxBytes,
                FileSearch.SizePreset.ZERO.maxExclusive, -1L, -1L, true, 100);
        List<File> zeroHits = FileSearch.searchByName(dir, zeroOpts, null, null, null);
        assertEquals(1, zeroHits.size());
        assertEquals("empty.txt", zeroHits.get(0).getName());

        // Content regex with empty filename must still descend into sub/ while skipping sub itself.
        FileSearch.SearchCriteria contentOpts = new FileSearch.SearchCriteria(
                "", FileSearch.NameMatchMode.CONTAINS, true, true, "needle-\\d+", true,
                -1L, -1L, false, -1L, -1L, true, 100);
        List<File> contentHits = FileSearch.searchByName(dir, contentOpts, null, null, null);
        assertEquals(1, contentHits.size());
        assertEquals("inside.txt", contentHits.get(0).getName());
    }

    @Test
    public void timePresetsComputeDeterministicBoundsAndFilterLastModified() throws Exception {
        TimeZone utc = TimeZone.getTimeZone("UTC");
        Calendar ref = Calendar.getInstance(utc, Locale.US);
        // 2026-06-14 (Sunday) 15:30:00 UTC -> exercises Sunday first-day-of-week edge with US (Sun) & FRANCE (Mon).
        ref.set(2026, Calendar.JUNE, 14, 15, 30, 0);
        ref.set(Calendar.MILLISECOND, 0);
        long now = ref.getTimeInMillis();

        long[] today = FileSearch.computeTimeRange(FileSearch.TimePreset.TODAY, now, utc, Locale.US);
        long[] yesterday = FileSearch.computeTimeRange(FileSearch.TimePreset.YESTERDAY, now, utc, Locale.US);
        assertEquals(today[0], yesterday[1]);
        assertEquals(24L * 3600L * 1000L, today[1] - today[0]);

        long[] franceWeek = FileSearch.computeTimeRange(FileSearch.TimePreset.THIS_WEEK, now, utc, Locale.FRANCE);
        assertTrue("Sunday 2026-06-14 must fall inside Mon-Sun week for Locale.FRANCE",
                franceWeek[0] <= now && now < franceWeek[1]);
        long[] franceLastWeek = FileSearch.computeTimeRange(FileSearch.TimePreset.LAST_WEEK, now, utc, Locale.FRANCE);
        assertEquals(franceWeek[0], franceLastWeek[1]);

        File dir = folder.newFolder("time_filter");
        File oldFile = new File(dir, "old.txt");
        File newFile = new File(dir, "new.txt");
        writeFile(oldFile, "a");
        writeFile(newFile, "b");
        assertTrue(oldFile.setLastModified(yesterday[0] + 1000L));
        assertTrue(newFile.setLastModified(today[0] + 1000L));

        FileSearch.SearchCriteria todayOpts = new FileSearch.SearchCriteria(
                "", FileSearch.NameMatchMode.CONTAINS, false, false, "", false,
                -1L, -1L, false, today[0], today[1], true, 100);
        List<File> todayHits = FileSearch.searchByName(dir, todayOpts, null, null, null);
        assertEquals(1, todayHits.size());
        assertEquals("new.txt", todayHits.get(0).getName());
    }

    @Test
    public void searchZipEntriesSubfoldersFalseDoesNotLeakNestedDirectories() throws Exception {
        assumeGbk();
        File zip = folder.newFile("zip-subdirs.zip");
        writeZip(zip, Arrays.asList(
                dir("topdir/", gbk()),
                dir("topdir/nested/", gbk()),
                file("topdir/nested/deep.txt", gbk(), "target".getBytes(StandardCharsets.UTF_8)),
                file("root.txt", gbk(), "target".getBytes(StandardCharsets.UTF_8))));

        FileSearch.SearchCriteria noSub = new FileSearch.SearchCriteria(
                "", FileSearch.NameMatchMode.CONTAINS, false, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        List<ZipEntryInfo> hits = FileSearch.searchZipEntries(zip, "", noSub, null);
        Set<String> paths = new HashSet<>();
        for (ZipEntryInfo info : hits) paths.add(info.getFullPath());
        assertTrue(paths.contains("topdir/"));
        assertTrue(paths.contains("root.txt"));
        assertFalse("nested subdir should not leak when subfolders=false", paths.contains("topdir/nested/"));
        assertFalse(paths.contains("topdir/nested/deep.txt"));
    }

    @Test
    public void maxHitsStopsScanAndTriggersLimitCallback() throws Exception {
        File dir = folder.newFolder("limit_dir");
        writeFile(new File(dir, "f1.txt"), "x");
        writeFile(new File(dir, "f2.txt"), "x");
        writeFile(new File(dir, "f3.txt"), "x");
        final boolean[] limitHit = {false};
        FileSearch.SearchCriteria opts = new FileSearch.SearchCriteria(
                "f", FileSearch.NameMatchMode.CONTAINS, false, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 2);
        List<File> hits = FileSearch.searchByName(dir, opts, null, null, new FileSearch.SearchCallback() {
            @Override public void onFolderEntered(File folder) {}
            @Override public void onFileChecking(File file) {}
            @Override public void onFileFound(File file, int totalFound) {}
            @Override public boolean isCancelled() { return false; }
            @Override public void onLimitReached() { limitHit[0] = true; }
        });
        assertEquals(2, hits.size());
        assertTrue(limitHit[0]);
    }

    @Test
    public void exclusionSkipsSelectedFolderAndItsSubtree() throws Exception {
        File root = folder.newFolder("scope_root");
        File keep = folder.newFolder("scope_root/keep");
        File skip = folder.newFolder("scope_root/skip");
        File skipNested = folder.newFolder("scope_root/skip/nested");
        writeFile(new File(keep, "hit.txt"), "x");
        writeFile(new File(skip, "hit.txt"), "x");
        writeFile(new File(skipNested, "hit2.txt"), "x");

        FileSearch.SearchCriteria opts = new FileSearch.SearchCriteria(
                "hit", FileSearch.NameMatchMode.CONTAINS, true, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        Set<String> excluded = new HashSet<>();
        excluded.add(skip.getAbsolutePath());
        List<File> hits = FileSearch.searchByName(root, opts, null, null, null, excluded);

        assertEquals(1, hits.size());
        assertEquals("hit.txt", hits.get(0).getName());
        assertTrue(hits.get(0).getParentFile().equals(keep));
    }

    @Test
    public void selectedScopeSearchesEachRootOnly() throws Exception {
        File selected = folder.newFolder("scope_selected");
        File other = folder.newFolder("scope_other");
        writeFile(new File(selected, "hit.txt"), "x");
        writeFile(new File(other, "hit.txt"), "x");

        FileSearch.SearchCriteria opts = new FileSearch.SearchCriteria(
                "hit", FileSearch.NameMatchMode.CONTAINS, true, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        List<File> hits = FileSearch.searchByName(selected, opts, null, null, null);
        assertEquals(1, hits.size());
        assertEquals(selected, hits.get(0).getParentFile());
    }

    @Test
    public void nativeRoutingHelpersHandlePosixEscapingUnicodeAndLengthLimits() {
        FileSearch.SearchCriteria prefix = new FileSearch.SearchCriteria(
                "app(v1).apk", FileSearch.NameMatchMode.PREFIX, true, true, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        assertEquals("^app\\(v1\\)\\.apk", FileSearch.buildNativeQuery(prefix));
        assertEquals(1 | 2 | 4, FileSearch.buildNativeFlags(prefix));
        assertTrue(FileSearch.canUseNativeSearch(prefix));

        FileSearch.SearchCriteria unicodeCi = new FileSearch.SearchCriteria(
                "ملف", FileSearch.NameMatchMode.CONTAINS, true, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        assertFalse(FileSearch.canUseNativeSearch(unicodeCi));

        FileSearch.SearchCriteria unicodeCs = new FileSearch.SearchCriteria(
                "ملف", FileSearch.NameMatchMode.CONTAINS, true, true, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        assertTrue(FileSearch.canUseNativeSearch(unicodeCs));

        FileSearch.SearchCriteria javaRegex = new FileSearch.SearchCriteria(
                "foo\\d+", FileSearch.NameMatchMode.REGEX, true, true, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        assertTrue(FileSearch.usesJavaOnlyRegex(javaRegex));
        assertFalse(FileSearch.canUseNativeSearch(javaRegex));

        StringBuilder dots = new StringBuilder();
        for (int i = 0; i < 600; i++) dots.append('.');
        FileSearch.SearchCriteria longEscaped = new FileSearch.SearchCriteria(
                dots.toString(), FileSearch.NameMatchMode.EXACT, true, true, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        assertFalse(FileSearch.canUseNativeSearch(longEscaped));
    }

    @Test
    public void unicodeCaseInsensitiveRegexAndWildcardMatchNonAsciiNames() throws Exception {
        File dir = folder.newFolder("unicode_modes");
        writeFile(new File(dir, "ПРИВЕТ.txt"), "x");
        writeFile(new File(dir, "café_doc.md"), "x");

        List<File> wildHits = findNames(dir, new FileSearch.SearchCriteria(
                "привет.*", FileSearch.NameMatchMode.WILDCARD, false, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100));
        assertEquals(1, wildHits.size());
        assertEquals("ПРИВЕТ.txt", wildHits.get(0).getName());

        List<File> regexHits = findNames(dir, new FileSearch.SearchCriteria(
                "CAFÉ", FileSearch.NameMatchMode.REGEX, false, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100));
        assertEquals(1, regexHits.size());
        assertEquals("café_doc.md", regexHits.get(0).getName());
    }

    @Test
    public void contentSearchSupportsUtf16Utf8BomAndMultilineRegex() throws Exception {
        File dir = folder.newFolder("encoding_content");
        File utf16Le = new File(dir, "le.txt");
        try (FileOutputStream fos = new FileOutputStream(utf16Le)) {
            fos.write(new byte[]{(byte) 0xFF, (byte) 0xFE});
            fos.write("alpha\nneedle_le".getBytes(StandardCharsets.UTF_16LE));
        }
        File utf16Be = new File(dir, "be.txt");
        try (FileOutputStream fos = new FileOutputStream(utf16Be)) {
            fos.write(new byte[]{(byte) 0xFE, (byte) 0xFF});
            fos.write("needle_be".getBytes(StandardCharsets.UTF_16BE));
        }
        File utf8Bom = new File(dir, "bom.txt");
        try (FileOutputStream fos = new FileOutputStream(utf8Bom)) {
            fos.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
            fos.write("firstLine\nsecondLine".getBytes(StandardCharsets.UTF_8));
        }

        List<File> leHits = findNames(dir, new FileSearch.SearchCriteria(
                "", FileSearch.NameMatchMode.CONTAINS, false, false, "NEEDLE_LE", false,
                -1L, -1L, false, -1L, -1L, true, 100));
        assertEquals(1, leHits.size());
        assertEquals("le.txt", leHits.get(0).getName());

        List<File> beHits = findNames(dir, new FileSearch.SearchCriteria(
                "", FileSearch.NameMatchMode.CONTAINS, false, false, "needle_be", false,
                -1L, -1L, false, -1L, -1L, true, 100));
        assertEquals(1, beHits.size());
        assertEquals("be.txt", beHits.get(0).getName());

        List<File> bomAnchorHits = findNames(dir, new FileSearch.SearchCriteria(
                "", FileSearch.NameMatchMode.CONTAINS, false, true, "^firstLine$", true,
                -1L, -1L, false, -1L, -1L, true, 100));
        assertEquals(1, bomAnchorHits.size());
        assertEquals("bom.txt", bomAnchorHits.get(0).getName());

        List<File> multiHits = findNames(dir, new FileSearch.SearchCriteria(
                "", FileSearch.NameMatchMode.CONTAINS, false, true, "firstLine\\nsecondLine", true,
                -1L, -1L, false, -1L, -1L, true, 100));
        assertEquals(1, multiHits.size());
        assertEquals("bom.txt", multiHits.get(0).getName());
    }

    @Test
    public void searchByNameSelectedRootsOnlySearchesSelectedFoldersAndFiles() throws Exception {
        File root = folder.newFolder("scope_selected");
        File dcim = new File(root, "DCIM");
        File dcimSub = new File(dcim, "sub");
        File android = new File(root, "Android");
        File other = new File(root, "Other");
        assertTrue(dcim.mkdir() && dcimSub.mkdir() && android.mkdir() && other.mkdir());
        File photo = new File(dcim, "photo.jpg");
        File nested = new File(dcimSub, "nested.jpg");
        File appData = new File(android, "data.jpg");
        File otherFile = new File(other, "other.jpg");
        File loose = new File(root, "loose.jpg");
        writeFile(photo, "x");
        writeFile(nested, "x");
        writeFile(appData, "x");
        writeFile(otherFile, "x");
        writeFile(loose, "x");

        FileSearch.SearchCriteria criteria = new FileSearch.SearchCriteria(
                ".jpg", FileSearch.NameMatchMode.SUFFIX, true, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        List<File> hits = FileSearch.searchByName(
                Arrays.asList(dcim, android, loose), criteria, Collections.emptyList(),
                null, null, null);
        Set<String> hitPaths = new HashSet<>();
        for (File hit : hits) hitPaths.add(hit.getAbsolutePath());
        Set<String> expected = new HashSet<>(Arrays.asList(
                photo.getAbsolutePath(), nested.getAbsolutePath(),
                appData.getAbsolutePath(), loose.getAbsolutePath()));
        assertEquals("selected folders and files must be the only roots", expected, hitPaths);

        // A selected folder is the scope boundary, not itself a result.
        FileSearch.SearchCriteria folderName = new FileSearch.SearchCriteria(
                "DCIM", FileSearch.NameMatchMode.CONTAINS, true, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        List<File> folderHits = FileSearch.searchByName(
                Collections.singletonList(dcim), folderName, Collections.emptyList(),
                null, null, null);
        assertTrue("selected folder itself must not be matched", folderHits.isEmpty());

        // Without subfolders, the selected folder searches only direct children.
        FileSearch.SearchCriteria directOnly = new FileSearch.SearchCriteria(
                ".jpg", FileSearch.NameMatchMode.SUFFIX, false, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        List<File> directHits = FileSearch.searchByName(
                Collections.singletonList(dcim), directOnly, Collections.emptyList(),
                null, null, null);
        Set<String> directPaths = new HashSet<>();
        for (File hit : directHits) directPaths.add(hit.getAbsolutePath());
        assertEquals(new HashSet<>(Collections.singletonList(photo.getAbsolutePath())), directPaths);
    }

    @Test
    public void searchByNameTreatsUnstatableRootAsDirectoryThroughLister() throws Exception {
        File dir = folder.newFolder("lister_root");
        File hit = new File(dir, "found.txt");
        writeFile(hit, "x");
        File virtualRoot = new File(dir, "protected") {
            @Override public boolean isDirectory() { return false; }
            @Override public boolean isFile() { return false; }
            @Override public File[] listFiles() { return null; }
        };
        FileSearch.SearchCriteria criteria = new FileSearch.SearchCriteria(
                "found", FileSearch.NameMatchMode.CONTAINS, true, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        List<File> hits = FileSearch.searchByName(
                Collections.singletonList(virtualRoot), criteria, Collections.emptyList(),
                d -> d == virtualRoot ? new File[]{hit} : null, null, null);
        assertEquals(Collections.singletonList(hit), hits);
    }

    @Test
    public void searchByNameCurrentPathCompletelySkipsSelectedFoldersAndFiles() throws Exception {
        File root = folder.newFolder("scope_current");
        File dcim = new File(root, "DCIM");
        File dcimSub = new File(dcim, "sub");
        File android = new File(root, "Android");
        assertTrue(dcim.mkdir() && dcimSub.mkdir() && android.mkdir());
        File photo = new File(dcim, "photo.jpg");
        File nested = new File(dcimSub, "nested.jpg");
        File appData = new File(android, "data.jpg");
        File loose = new File(root, "loose.jpg");
        File keep = new File(root, "keep.jpg");
        writeFile(photo, "x");
        writeFile(nested, "x");
        writeFile(appData, "x");
        writeFile(loose, "x");
        writeFile(keep, "x");

        FileSearch.SearchCriteria criteria = new FileSearch.SearchCriteria(
                ".jpg", FileSearch.NameMatchMode.SUFFIX, true, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        List<File> visited = new ArrayList<>();
        List<File> entered = new ArrayList<>();
        FileSearch.SearchCallback callback = new FileSearch.SearchCallback() {
            @Override public void onFolderEntered(File folder) { entered.add(folder); }
            @Override public void onFileChecking(File file) { visited.add(file); }
            @Override public void onFileFound(File file, int totalFound) {}
            @Override public boolean isCancelled() { return false; }
        };
        List<File> hits = FileSearch.searchByName(Collections.singletonList(root), criteria,
                Arrays.asList(dcim, loose), null, null, callback);
        Set<String> hitPaths = new HashSet<>();
        for (File hit : hits) hitPaths.add(hit.getAbsolutePath());
        Set<String> expected = new HashSet<>(Arrays.asList(
                appData.getAbsolutePath(), keep.getAbsolutePath()));
        assertEquals("current-path search must skip selected folders and files", expected, hitPaths);
        for (File file : visited) {
            String path = file.getAbsolutePath();
            assertFalse("selected file was checked: " + path, path.equals(loose.getAbsolutePath()));
            assertFalse("selected folder contents were checked: " + path,
                    path.startsWith(dcim.getAbsolutePath() + File.separator));
        }
        for (File dir : entered) {
            assertFalse("selected folder was descended into: " + dir.getAbsolutePath(),
                    dir.getAbsolutePath().equals(dcim.getAbsolutePath()));
        }
    }

    @Test
    public void searchZipEntriesCurrentPathSkipsSelectedArchiveEntries() throws Exception {
        assumeGbk();
        File zip = folder.newFile("zip-scope-current.zip");
        writeZip(zip, Arrays.asList(
                dir("DCIM/", gbk()),
                dir("DCIM/sub/", gbk()),
                file("DCIM/photo.jpg", gbk(), "x".getBytes(StandardCharsets.UTF_8)),
                file("DCIM/sub/deep.jpg", gbk(), "x".getBytes(StandardCharsets.UTF_8)),
                dir("Android/", gbk()),
                file("Android/app.jpg", gbk(), "x".getBytes(StandardCharsets.UTF_8)),
                file("loose.jpg", gbk(), "x".getBytes(StandardCharsets.UTF_8)),
                file("skip.jpg", gbk(), "x".getBytes(StandardCharsets.UTF_8))));

        FileSearch.SearchCriteria criteria = new FileSearch.SearchCriteria(
                "jpg", FileSearch.NameMatchMode.CONTAINS, true, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        ZipEntryInfo selectedDir = new ZipEntryInfo("DCIM", "DCIM/", true, 0L, 0L, zip);
        ZipEntryInfo selectedFile = new ZipEntryInfo("skip.jpg", "skip.jpg", false, 1L, 0L, zip);
        List<String> visited = new ArrayList<>();
        List<ZipEntryInfo> hits = FileSearch.searchZipEntries(zip, "", criteria,
                Arrays.asList(selectedDir, selectedFile), new FileSearch.SearchCallback() {
                    @Override public void onFolderEntered(File folder) { visited.add(folder.getPath()); }
                    @Override public void onFileChecking(File file) { visited.add(file.getPath()); }
                    @Override public void onFileFound(File file, int totalFound) {}
                    @Override public boolean isCancelled() { return false; }
                });
        Set<String> paths = new HashSet<>();
        for (ZipEntryInfo info : hits) paths.add(info.getFullPath());
        assertEquals(new HashSet<>(Arrays.asList("Android/app.jpg", "loose.jpg")), paths);
        for (String path : visited) {
            assertFalse("selected archive folder was entered: " + path, path.startsWith("DCIM/"));
            assertFalse("selected archive file was checked: " + path, path.equals("skip.jpg"));
        }
    }

    @Test
    public void searchZipEntriesInSelectionSearchesOnlySelectedFoldersAndFiles() throws Exception {
        assumeGbk();
        File zip = folder.newFile("zip-scope-selected.zip");
        writeZip(zip, Arrays.asList(
                dir("DCIM/", gbk()),
                dir("DCIM/sub/", gbk()),
                file("DCIM/photo.jpg", gbk(), "x".getBytes(StandardCharsets.UTF_8)),
                file("DCIM/sub/deep.jpg", gbk(), "x".getBytes(StandardCharsets.UTF_8)),
                dir("Android/", gbk()),
                file("Android/app.jpg", gbk(), "x".getBytes(StandardCharsets.UTF_8)),
                file("loose.jpg", gbk(), "x".getBytes(StandardCharsets.UTF_8))));

        ZipEntryInfo selectedDir = new ZipEntryInfo("DCIM", "DCIM/", true, 0L, 0L, zip);
        ZipEntryInfo selectedFile = new ZipEntryInfo("app.jpg", "Android/app.jpg", false, 1L, 0L, zip);

        FileSearch.SearchCriteria withSub = new FileSearch.SearchCriteria(
                "jpg", FileSearch.NameMatchMode.CONTAINS, true, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        List<ZipEntryInfo> allHits = FileSearch.searchZipEntriesInSelection(
                zip, Arrays.asList(selectedDir, selectedFile), withSub, null);
        Set<String> allPaths = new HashSet<>();
        for (ZipEntryInfo info : allHits) allPaths.add(info.getFullPath());
        assertEquals(new HashSet<>(Arrays.asList(
                "DCIM/photo.jpg", "DCIM/sub/deep.jpg", "Android/app.jpg")), allPaths);

        FileSearch.SearchCriteria noSub = new FileSearch.SearchCriteria(
                "jpg", FileSearch.NameMatchMode.CONTAINS, false, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        List<ZipEntryInfo> directHits = FileSearch.searchZipEntriesInSelection(
                zip, Arrays.asList(selectedDir, selectedFile), noSub, null);
        Set<String> directPaths = new HashSet<>();
        for (ZipEntryInfo info : directHits) directPaths.add(info.getFullPath());
        assertEquals(new HashSet<>(Arrays.asList("DCIM/photo.jpg", "Android/app.jpg")), directPaths);

        // A selected folder is the scope boundary, not itself a result.
        FileSearch.SearchCriteria anyName = new FileSearch.SearchCriteria(
                "", FileSearch.NameMatchMode.CONTAINS, true, false, "", false,
                -1L, -1L, false, -1L, -1L, true, 100);
        List<ZipEntryInfo> folderHits = FileSearch.searchZipEntriesInSelection(
                zip, Collections.singletonList(selectedDir), anyName, null);
        Set<String> folderPaths = new HashSet<>();
        for (ZipEntryInfo info : folderHits) folderPaths.add(info.getFullPath());
        assertFalse("selected folder itself must not be matched", folderPaths.contains("DCIM/"));
        assertTrue(folderPaths.contains("DCIM/sub/"));
    }

    private static List<File> findNames(File dir, FileSearch.SearchCriteria opts) {
        return FileSearch.searchByName(dir, opts, null, null, null);
    }

    private static void writeFile(File file, String content) throws IOException {
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }
}
