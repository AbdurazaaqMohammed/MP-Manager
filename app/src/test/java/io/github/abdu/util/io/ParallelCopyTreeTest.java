package io.github.abdu.util.io;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.ParallelCopyTree;
import io.github.abdu.util.io.TransferCancelledException;

public class ParallelCopyTreeTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test(timeout = 15_000)
    public void copiesNestedTreeWithManySmallFilesAndEmptyDirs() throws IOException {
        File src = tmp.newFolder("src_nested");
        File dst = new File(tmp.getRoot(), "dst_nested");
        File emptyDir = new File(src, "empty_branch/deep_empty");
        assertTrue(emptyDir.mkdirs());

        int totalFiles = 0;
        long totalBytes = 0L;
        for (int d = 0; d < 4; d++) {
            File sub = new File(src, "sub_" + d);
            assertTrue(sub.mkdirs());
            for (int f = 0; f < 30; f++) {
                File item = new File(sub, "f_" + f + ".txt");
                byte[] data = ("payload-" + d + "-" + f + "-content").getBytes(StandardCharsets.UTF_8);
                Files.write(item.toPath(), data);
                totalFiles++;
                totalBytes += data.length;
            }
        }

        AtomicInteger counted = new AtomicInteger();
        AtomicLong bytes = new AtomicLong();
        List<String> pinnedLabels = Collections.synchronizedList(new ArrayList<>());
        FileUtils.TransferListener listener = new FileUtils.TransferListener() {
            @Override
            public void onFile(File source, File destination) {
                fail("onFile should not be used when supportsPinnedProgress() is true");
            }

            @Override
            public boolean supportsPinnedProgress() {
                return true;
            }

            @Override
            public void onPinnedFile(File source, File destination, long size) {
                pinnedLabels.add(source.getName());
            }

            @Override
            public void onFileCounted(File source, File destination) {
                counted.incrementAndGet();
            }

            @Override
            public void onBytes(long count) {
                bytes.addAndGet(count);
            }
        };

        FileUtils.copyFolder(src, dst, listener);

        assertTrue(new File(dst, "empty_branch/deep_empty").isDirectory());
        assertEquals(totalFiles, counted.get());
        assertEquals(totalBytes, bytes.get());
        assertTrue(!pinnedLabels.isEmpty());
        for (int d = 0; d < 4; d++) {
            for (int f = 0; f < 30; f++) {
                File s = new File(src, "sub_" + d + "/f_" + f + ".txt");
                File c = new File(dst, "sub_" + d + "/f_" + f + ".txt");
                assertTrue(c.isFile());
                assertArrayEquals(Files.readAllBytes(s.toPath()), Files.readAllBytes(c.toPath()));
            }
        }
    }

    @Test
    public void copiesSingleFileToDirectoryAndToExactPath() throws IOException {
        File src = tmp.newFile("single.bin");
        byte[] data = "hello-copy".getBytes(StandardCharsets.UTF_8);
        Files.write(src.toPath(), data);

        File targetDir = tmp.newFolder("dest_dir");
        FileUtils.copyFolder(src, targetDir);
        assertArrayEquals(data, Files.readAllBytes(new File(targetDir, "single.bin").toPath()));

        File exactTarget = new File(tmp.getRoot(), "renamed.bin");
        FileUtils.copyFolder(src, exactTarget);
        assertArrayEquals(data, Files.readAllBytes(exactTarget.toPath()));
    }

    @Test
    public void copiesSmallFlatDirectorySequentially() throws IOException {
        File src = tmp.newFolder("small_flat");
        File dst = new File(tmp.getRoot(), "small_flat_dst");
        assertTrue(ParallelCopyTree.isSmallFlatDir(src));

        long expectedBytes = 0L;
        for (int i = 0; i < 5; i++) {
            byte[] data = ("flat-" + i).getBytes(StandardCharsets.UTF_8);
            Files.write(new File(src, "a" + i + ".txt").toPath(), data);
            expectedBytes += data.length;
        }
        assertTrue(ParallelCopyTree.isSmallFlatDir(src));

        AtomicInteger onFileCount = new AtomicInteger();
        AtomicLong bytes = new AtomicLong();
        FileUtils.copyFolder(src, dst, new FileUtils.TransferListener() {
            @Override
            public void onFile(File source, File destination) {
                onFileCount.incrementAndGet();
            }

            @Override
            public void onBytes(long count) {
                bytes.addAndGet(count);
            }
        });

        assertEquals(5, onFileCount.get());
        assertEquals(expectedBytes, bytes.get());
        for (int i = 0; i < 5; i++) {
            assertArrayEquals(
                    Files.readAllBytes(new File(src, "a" + i + ".txt").toPath()),
                    Files.readAllBytes(new File(dst, "a" + i + ".txt").toPath()));
        }
    }

    @Test(timeout = 10_000)
    public void cancellationAbortsWithoutHangingPool() throws IOException {
        File src = tmp.newFolder("cancel_src");
        File dst = new File(tmp.getRoot(), "cancel_dst");
        for (int d = 0; d < 3; d++) {
            File sub = new File(src, "d" + d);
            assertTrue(sub.mkdirs());
            for (int f = 0; f < 20; f++) {
                Files.write(new File(sub, "f" + f + ".bin").toPath(), new byte[1024]);
            }
        }

        AtomicInteger checkpoints = new AtomicInteger();
        try {
            FileUtils.copyFolder(src, dst, new FileUtils.TransferListener() {
                @Override
                public void onFile(File source, File destination) {
                }

                @Override
                public void onBytes(long count) {
                }

                @Override
                public void checkpoint() throws TransferCancelledException {
                    if (checkpoints.incrementAndGet() >= 5) {
                        throw new TransferCancelledException();
                    }
                }
            });
            fail("Expected TransferCancelledException");
        } catch (TransferCancelledException expected) {
            // Original cancellation exception must propagate unwrapped.
        }
    }

    @Test(timeout = 15_000)
    public void pinsDisplayedFilenameToLargestActiveFileAndBreaksTiesAlphabetically() {
        List<String> shownNames = new ArrayList<>();
        List<Long> shownSizes = new ArrayList<>();
        AtomicLong totalBytes = new AtomicLong();

        FileUtils.TransferListener pinned = new FileUtils.TransferListener() {
            @Override
            public void onFile(File source, File destination) {
                fail("onFile should not be used when supportsPinnedProgress() is true");
            }

            @Override
            public boolean supportsPinnedProgress() {
                return true;
            }

            @Override
            public void onPinnedFile(File source, File destination, long size) {
                shownNames.add(source.getName());
                shownSizes.add(size);
            }

            @Override
            public void onBytes(long count) {
                totalBytes.addAndGet(count);
            }
        };

        ParallelCopyTree.PinnedProgressTracker tracker = new ParallelCopyTree.PinnedProgressTracker(pinned);
        long idSmall = tracker.onFileStart(new File("/d/small.bin"), new File("/o/small.bin"), 1_000L);
        long idMedB = tracker.onFileStart(new File("/d/b_med.bin"), new File("/o/b_med.bin"), 4_000L);
        // Larger file with alphabetically smaller name replaces current pin.
        long idMedA = tracker.onFileStart(new File("/d/a_med.bin"), new File("/o/a_med.bin"), 4_000L);
        // Larger file takes over.
        long idLarge = tracker.onFileStart(new File("/d/z_large.bin"), new File("/o/z_large.bin"), 16_000L);
        // Chunks never flicker the pinned label.
        tracker.onBytes(512L);
        tracker.onBytes(1024L);
        // Smaller finishes while large is active: no switch.
        tracker.onFileFinish(idSmall);
        assertEquals(Arrays.asList("small.bin", "b_med.bin", "a_med.bin", "z_large.bin"), shownNames);
        // Large finishes: hands pin off to largest remaining tie-broken alphabetically (a_med.bin).
        tracker.onFileFinish(idLarge);
        // a_med finishes: hands pin off to b_med.bin.
        tracker.onFileFinish(idMedA);
        tracker.onFileFinish(idMedB);

        assertEquals(Arrays.asList("small.bin", "b_med.bin", "a_med.bin", "z_large.bin", "a_med.bin", "b_med.bin"),
                shownNames);
        assertEquals(Arrays.asList(1_000L, 4_000L, 4_000L, 16_000L, 4_000L, 4_000L), shownSizes);
        assertEquals(1536L, totalBytes.get());
    }

    @Test(timeout = 15_000)
    public void flatDirectoryAboveThresholdCopiesAllFilesAccurately() throws IOException {
        File src = tmp.newFolder("flat_big");
        File dst = new File(tmp.getRoot(), "flat_big_dst");
        int count = 25;
        long expectedBytes = 0L;
        for (int i = 0; i < count; i++) {
            byte[] data = ("item-" + i + "-xyz").getBytes(StandardCharsets.UTF_8);
            Files.write(new File(src, "file_" + i + ".dat").toPath(), data);
            expectedBytes += data.length;
        }
        assertTrue(!ParallelCopyTree.isSmallFlatDir(src));

        AtomicInteger counted = new AtomicInteger();
        AtomicLong bytes = new AtomicLong();
        FileUtils.copyFolder(src, dst, new FileUtils.TransferListener() {
            @Override
            public void onFile(File source, File destination) {
                fail("Expected pinned callbacks");
            }

            @Override
            public boolean supportsPinnedProgress() {
                return true;
            }

            @Override
            public void onPinnedFile(File source, File destination, long size) {
            }

            @Override
            public void onFileCounted(File source, File destination) {
                counted.incrementAndGet();
            }

            @Override
            public void onBytes(long n) {
                bytes.addAndGet(n);
            }
        });

        assertEquals(count, counted.get());
        assertEquals(expectedBytes, bytes.get());
        for (int i = 0; i < count; i++) {
            assertArrayEquals(
                    Files.readAllBytes(new File(src, "file_" + i + ".dat").toPath()),
                    Files.readAllBytes(new File(dst, "file_" + i + ".dat").toPath()));
        }
    }

    @Test(timeout = 15_000)
    public void legacyListenerStillGetsOneOnFileCallbackPerFileInParallelTree() throws IOException {
        File src = tmp.newFolder("legacy_src");
        File dst = new File(tmp.getRoot(), "legacy_dst");
        int count = 0;
        long expectedBytes = 0L;
        for (int d = 0; d < 3; d++) {
            File sub = new File(src, "dir_" + d);
            assertTrue(sub.mkdirs());
            for (int f = 0; f < 10; f++) {
                byte[] data = ("legacy-" + d + "-" + f).getBytes(StandardCharsets.UTF_8);
                Files.write(new File(sub, "f_" + f + ".txt").toPath(), data);
                count++;
                expectedBytes += data.length;
            }
        }
        assertTrue(!ParallelCopyTree.isSmallFlatDir(src));

        AtomicInteger onFileCount = new AtomicInteger();
        AtomicInteger onFileSizeCount = new AtomicInteger();
        AtomicLong bytes = new AtomicLong();
        FileUtils.copyFolder(src, dst, new FileUtils.TransferListener() {
            @Override
            public void onFile(File source, File destination) {
                onFileCount.incrementAndGet();
            }

            @Override
            public void onFileSize(long totalBytes) {
                onFileSizeCount.incrementAndGet();
            }

            @Override
            public void onBytes(long n) {
                bytes.addAndGet(n);
            }
        });

        assertEquals(count, onFileCount.get());
        assertEquals(count, onFileSizeCount.get());
        assertEquals(expectedBytes, bytes.get());
    }
}
