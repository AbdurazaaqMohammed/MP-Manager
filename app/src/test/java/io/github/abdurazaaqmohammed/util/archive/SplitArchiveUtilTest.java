package io.github.abdurazaaqmohammed.util.archive;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.archive.SplitArchiveUtil;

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
    public void gapsMissingFirstPartAndDuplicatesAreRejected() throws Exception {
        // Gaps would merge into a corrupt archive.
        assertFalse(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("gap.part1.zip"), touch("gap.part3.zip"))));
        assertFalse(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("gapzip.zip.001"), touch("gapzip.zip.003"))));
        assertFalse(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("gapz.z01"), touch("gapz.z03"), touch("gapz.zip"))));
        // Missing first part (minimum above the family start).
        assertFalse(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("late.part2.zip"), touch("late.part3.zip"))));
        assertFalse(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("latezip.zip.002"), touch("latezip.zip.003"))));
        assertFalse(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("latez.z02"), touch("latez.zip"))));
        assertFalse(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("later.r01"), touch("later.r02"))));
        // Duplicate part number under a different zero-padding.
        assertFalse(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("dup.part1.zip"), touch("dup.part01.zip"))));
        // Contiguous sequences from the family start stay accepted,
        // including the old-format sentinels and 0-start alphanumeric splits.
        assertTrue(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("ok.part1.zip"), touch("ok.part2.zip"), touch("ok.part3.zip"))));
        assertTrue(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("okz.z01"), touch("okz.z02"), touch("okz.zip"))));
        assertTrue(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("okr.rar"), touch("okr.r00"), touch("okr.r01"))));
        assertTrue(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("okr0.r00"), touch("okr0.r01"))));
        assertTrue(SplitArchiveUtil.areMergeableParts(Arrays.asList(
                touch("okw.win000"), touch("okw.win001"))));
    }

    @Test
    public void mergePartsDeletesPartialOutputOnCancel() throws Exception {
        File p1 = touch("cancel.zip.001");
        File p2 = touch("cancel.zip.002");
        File out = tmpDir.resolve("cancelled_merge.zip").toFile();
        FileUtils.TransferListener cancelling = new FileUtils.TransferListener() {
            @Override public void onFile(File source, File destination) {}
            @Override public void onBytes(long count) {}
            @Override public void checkpoint() { throw new TransferCancelledException(); }
        };
        boolean thrown = false;
        try {
            SplitArchiveUtil.mergeParts(
                    SplitArchiveUtil.sortParts(Arrays.asList(p1, p2)), out, cancelling);
        } catch (TransferCancelledException expected) {
            thrown = true;
        }
        assertTrue(thrown);
        assertFalse(out.exists());
    }

    @Test
    public void zipDirectoryRefusesSymlinksAndDeletesOutput() throws Exception {
        File folder = newSubDir("withlink");
        File real = new File(folder, "real.txt");
        try (FileOutputStream fos = new FileOutputStream(real)) {
            fos.write("real".getBytes(StandardCharsets.UTF_8));
        }
        File link = new File(folder, "link.txt");
        try {
            Files.createSymbolicLink(link.toPath(), real.toPath());
        } catch (Exception e) {
            // No symlink privilege on this host: nothing to verify here.
            org.junit.Assume.assumeNoException(e);
            return;
        }
        File outZip = tmpDir.resolve("withlink.zip").toFile();
        boolean thrown = false;
        try {
            SplitArchiveUtil.zipDirectory(folder, outZip, null);
        } catch (IOException expected) {
            thrown = true;
        }
        assertTrue(thrown);
        assertFalse(outZip.exists());
    }

    @Test
    public void zipDirectoryThenSplitAndMergeRoundTrips() throws Exception {
        File folder = newSubDir("myfolder");
        File sub = new File(folder, "sub");
        assertTrue(sub.mkdirs());
        File emptyDir = new File(folder, "empty");
        assertTrue(emptyDir.mkdirs());
        File sample = new File(sub, "hello.txt");
        // Incompressible payload: a repeated byte deflates to a few hundred
        // bytes, which can never satisfy the >1024B zip / 1536B split sizes.
        byte[] payload = new byte[16 * 1024];
        new Random(42L).nextBytes(payload);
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
