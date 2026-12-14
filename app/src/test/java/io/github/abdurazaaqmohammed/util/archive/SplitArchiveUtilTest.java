package io.github.abdurazaaqmohammed.util.archive;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Unit tests for strict multi-part merge validation and folder zip-then-split flow. */
public class SplitArchiveUtilTest {

    private Path tmpDir;

    @Before
    public void setUp() throws Exception {
        tmpDir = Files.createTempDirectory("split_archive_test_");
    }

    @After
    public void tearDown() throws Exception {
        if (tmpDir != null && Files.exists(tmpDir)) {
            try (Stream<Path> walk = Files.walk(tmpDir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }
    }

    private File touch(String name) throws Exception {
        File f = tmpDir.resolve(name).toFile();
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write("dummy".getBytes(StandardCharsets.UTF_8));
        }
        return f;
    }

    private File newSubDir(String name) {
        File d = tmpDir.resolve(name).toFile();
        assertTrue(d.mkdirs());
        return d;
    }

    @Test
    public void singleFileIsNeverMergeable() throws Exception {
        File p1 = touch("archive.zip.001");
        assertFalse(SplitArchiveUtil.areMergeableParts(Collections.singletonList(p1)));
        assertFalse(SplitArchiveUtil.areMergeableParts(Collections.emptyList()));
    }

    @Test
    public void sameTypeSameSeriesPartsAreAccepted() throws Exception {
        assertTrue(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("backup.zip.001"), touch("backup.zip.002"))));
        assertTrue(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("backup.part1.zip"), touch("backup.part2.zip"))));
        assertTrue(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("backup.part1.rar"), touch("backup.part2.rar"))));
        assertTrue(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("backup.z01"), touch("backup.zip"))));
        assertTrue(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("backup.rar"), touch("backup.r00"))));
        assertEquals("backup.tar", SplitArchiveUtil.getMergedFileName(touch("backup_part01.tar")));
        assertEquals("archive.zip", SplitArchiveUtil.getMergedFileName(touch("archive.part01.zip")));
    }

    @Test
    public void mixedTypesDifferentBasesOrPlainArchivesAreRejected() throws Exception {
        assertFalse(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("a.part1.zip"), touch("a.part2.rar"))));
        assertFalse(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("a.zip.001"), touch("b.zip.002"))));
        assertFalse(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("a.7z.001"), touch("a.zip.002"))));
        assertFalse(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("one.zip"), touch("two.zip"))));
        assertFalse(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("photo_01.jpg"), touch("photo_02.jpg"))));
        assertFalse(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("app.apk.001"), touch("app.apk.002"))));
    }

    @Test
    public void zipDirectoryThenSplitAndMergeRoundTrips() throws Exception {
        File folder = newSubDir("myfolder");
        File sub = new File(folder, "sub");
        assertTrue(sub.mkdirs());
        File emptyDir = new File(folder, "empty");
        assertTrue(emptyDir.mkdirs());
        File sample = new File(sub, "hello.txt");
        byte[] payload = new byte[4096];
        Arrays.fill(payload, (byte) 'A');
        try (FileOutputStream fos = new FileOutputStream(sample)) {
            fos.write(payload);
        }

        File rootDir = tmpDir.toFile();
        File cacheZip = new File(rootDir, "myfolder.zip");
        SplitArchiveUtil.zipDirectory(folder, cacheZip, null);
        assertTrue(cacheZip.isFile() && cacheZip.length() > 1024);

        List<File> parts = SplitArchiveUtil.splitFile(cacheZip, rootDir, 1536, "part_ext", null);
        assertTrue(parts.size() >= 2);
        assertTrue(SplitArchiveUtil.areMergeableParts(parts));

        File merged = new File(rootDir, "merged.zip");
        SplitArchiveUtil.mergeParts(SplitArchiveUtil.sortParts(parts), merged, null);
        assertEquals(cacheZip.length(), merged.length());

        try (ZipFile zf = new ZipFile(merged)) {
            ZipEntry fileEntry = zf.getEntry("myfolder/sub/hello.txt");
            ZipEntry emptyEntry = zf.getEntry("myfolder/empty/");
            assertTrue(fileEntry != null && fileEntry.getSize() == payload.length);
            assertTrue(emptyEntry != null && emptyEntry.isDirectory());
        }
    }
}
