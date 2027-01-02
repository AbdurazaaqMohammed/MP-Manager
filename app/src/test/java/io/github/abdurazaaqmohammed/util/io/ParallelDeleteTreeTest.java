package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.concurrent.atomic.AtomicInteger;
import io.github.abdu.util.io.ParallelDeleteTree;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.io.TransferControl;

/**
 * Unit tests for ParallelDeleteTree covering nested/flat parallel unlinks,
 * symlink non-traversal, and cooperative TransferControl cancellation.
 */
public class ParallelDeleteTreeTest {

    private static final ParallelDeleteTree.StatProvider NIO_STAT = (file, outSize) -> {
        try {
            BasicFileAttributes attrs = Files.readAttributes(
                    file.toPath(), BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (attrs.isSymbolicLink()) {
                if (outSize != null && outSize.length > 0) outSize[0] = 0L;
                return ParallelDeleteTree.StatProvider.TYPE_LINK;
            }
            if (attrs.isDirectory()) {
                if (outSize != null && outSize.length > 0) outSize[0] = 0L;
                return ParallelDeleteTree.StatProvider.TYPE_DIR;
            }
            if (outSize != null && outSize.length > 0) outSize[0] = attrs.size();
            return ParallelDeleteTree.StatProvider.TYPE_FILE;
        } catch (Exception e) {
            if (outSize != null && outSize.length > 0) outSize[0] = 0L;
            return ParallelDeleteTree.StatProvider.TYPE_UNKNOWN;
        }
    };

    private static void writeTiny(File f, byte[] data) throws Exception {
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(data);
        }
    }

    private static void forceCleanup(File f) {
        if (f == null) return;
        File[] kids = f.listFiles();
        if (kids != null && !Files.isSymbolicLink(f.toPath())) {
            for (File k : kids) forceCleanup(k);
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    @Test
    public void parallelDeleteRemovesFlatAndNestedTreesWithExactCounts() throws Exception {
        Path rootPath = Files.createTempDirectory("pdel-tree");
        File root = rootPath.toFile();
        try {
            byte[] payload = new byte[]{1, 2, 3, 4, 5};
            for (int i = 0; i < 1500; i++) {
                writeTiny(new File(root, "flat_" + i + ".bin"), payload);
            }
            int subFiles = 0;
            for (int d = 0; d < 20; d++) {
                File sub = new File(root, "sub_" + d);
                assertTrue(sub.mkdir());
                for (int j = 0; j < 10; j++) {
                    writeTiny(new File(sub, "f_" + j + ".dat"), payload);
                    subFiles++;
                }
            }
            int expectedEntries = 1500 + 20 + subFiles + 1;
            AtomicInteger count = new AtomicInteger();
            AtomicInteger bytes = new AtomicInteger();

            boolean ok = ParallelDeleteTree.delete(root, NIO_STAT, new ParallelDeleteTree.Callbacks() {
                @Override
                public void onDeleted(File file, long size) {
                    count.incrementAndGet();
                    bytes.addAndGet((int) size);
                }
            }, true);

            assertTrue(ok);
            assertFalse(root.exists());
            assertEquals(expectedEntries, count.get());
            assertEquals((1500 + subFiles) * payload.length, bytes.get());
        } finally {
            forceCleanup(root);
        }
    }

    @Test
    public void parallelDeleteDoesNotFollowSymlinkToExternalDirectory() throws Exception {
        Path outerPath = Files.createTempDirectory("pdel-outer");
        Path rootPath = Files.createTempDirectory("pdel-sym");
        File outer = outerPath.toFile();
        File root = rootPath.toFile();
        try {
            File keep = new File(outer, "keep.txt");
            writeTiny(keep, new byte[]{7, 8});
            for (int i = 0; i < 20; i++) {
                writeTiny(new File(root, "f_" + i), new byte[]{1});
            }
            Path link = new File(root, "ext_link").toPath();
            Files.createSymbolicLink(link, outerPath);

            boolean ok = ParallelDeleteTree.delete(root, NIO_STAT, (f, s) -> {}, true);
            assertTrue(ok);
            assertFalse(root.exists());
            assertTrue(outer.exists());
            assertTrue(keep.exists());
        } finally {
            forceCleanup(root);
            forceCleanup(outer);
        }
    }

    @Test
    public void parallelDeleteHonorsCancellationWithoutHanging() throws Exception {
        Path rootPath = Files.createTempDirectory("pdel-cancel");
        File root = rootPath.toFile();
        try {
            for (int d = 0; d < 10; d++) {
                File sub = new File(root, "d_" + d);
                assertTrue(sub.mkdir());
                for (int i = 0; i < 40; i++) {
                    writeTiny(new File(sub, "item_" + i), new byte[]{1});
                }
            }
            TransferControl control = new TransferControl();
            AtomicInteger deleted = new AtomicInteger();

            try {
                ParallelDeleteTree.delete(root, NIO_STAT, new ParallelDeleteTree.Callbacks() {
                    @Override
                    public void onDeleted(File file, long size) {
                        if (deleted.incrementAndGet() >= 40) {
                            control.cancel();
                        }
                    }

                    @Override
                    public void checkpoint() {
                        control.checkpoint();
                    }
                }, true);
                fail("Expected TransferCancelledException");
            } catch (TransferCancelledException expected) {
                assertTrue(control.isCancelled());
            }

            assertTrue(root.exists());
            assertTrue(deleted.get() < 410);
        } finally {
            forceCleanup(root);
        }
    }
}
