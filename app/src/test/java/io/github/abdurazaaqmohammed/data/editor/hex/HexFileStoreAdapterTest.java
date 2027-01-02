package io.github.abdurazaaqmohammed.data.editor.hex;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.data.editor.hex.HexFileStoreAdapter;

public class HexFileStoreAdapterTest {

    private Path dir;

    @Before
    public void setUp() throws IOException {
        dir = Files.createTempDirectory("hex-store-test-");
    }

    @After
    public void tearDown() throws IOException {
        Thread.interrupted();
        try (java.util.stream.Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Best-effort test cleanup.
                }
            });
        }
    }

    @Test
    public void writeBytesUpdatesOffsetsAndKeepsOtherBytes() throws IOException {
        File file = writeFile("sparse.bin", sequence(16));
        HexFileStoreAdapter store = new HexFileStoreAdapter(() -> false, null);

        store.writeBytes(file, List.of(2L, 5L, 15L), new byte[]{(byte) 0xAA, (byte) 0xBB, (byte) 0xFF});

        byte[] expected = sequence(16);
        expected[2] = (byte) 0xAA;
        expected[5] = (byte) 0xBB;
        expected[15] = (byte) 0xFF;
        assertArrayEquals(expected, Files.readAllBytes(file.toPath()));
    }

    @Test
    public void rebuildFileReplacesContentAndLeavesNoTempFiles() throws IOException {
        File file = writeFile("rebuild.bin", sequence(10));
        HexFileStoreAdapter store = new HexFileStoreAdapter(() -> false, null);

        store.rebuildFile(file,
                List.of(2L, 0L, 7L),
                List.of(3L, 3L, 3L),
                Arrays.asList(null, new byte[]{9, 10, 11, 12, 9}, null),
                List.of(0, 1, 0));

        assertArrayEquals(new byte[]{2, 3, 4, 10, 11, 12, 7, 8, 9}, Files.readAllBytes(file.toPath()));
        assertOnlyTargetInDir(file);
    }

    @Test
    public void rebuildFileFailureKeepsOriginalBytesAndDeletesTemp() throws IOException {
        byte[] original = sequence(16);
        File file = writeFile("keep.bin", original);
        HexFileStoreAdapter store = new HexFileStoreAdapter(() -> false, null);

        try {
            store.rebuildFile(file,
                    List.of(0L, 100L),
                    List.of(2L, 10L),
                    Arrays.asList(new byte[]{1, 2, 3}, null),
                    List.of(0, 0));
            fail("Expected IOException for source range past EOF");
        } catch (IOException expected) {
            assertEquals("Unexpected end of source file", expected.getMessage());
        }

        assertArrayEquals(original, Files.readAllBytes(file.toPath()));
        assertOnlyTargetInDir(file);
    }

    @Test
    public void rebuildFileCancelledKeepsOriginalBytesAndDeletesTemp() throws IOException {
        byte[] original = sequence(32);
        File file = writeFile("cancel.bin", original);
        HexFileStoreAdapter store = new HexFileStoreAdapter(() -> false, null);

        try {
            Thread.currentThread().interrupt();
            store.rebuildFile(file,
                    List.of(0L),
                    List.of(32L),
                    Arrays.asList((byte[]) null),
                    List.of(0));
            fail("Expected cancellation");
        } catch (Throwable error) {
            assertTrue(TransferCancelledException.isCancellation(error));
        } finally {
            Thread.interrupted();
        }

        assertArrayEquals(original, Files.readAllBytes(file.toPath()));
        assertOnlyTargetInDir(file);
    }

    @Test
    public void backupForSaveCreatesBakOnceOnlyWhenEnabled() throws IOException {
        File file = writeFile("backed.bin", new byte[]{1, 2, 3});
        new HexFileStoreAdapter(() -> true, null).backupForSave(file, null);
        File bak = new File(file.getPath() + ".bak");
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(bak.toPath()));

        Files.write(file.toPath(), new byte[]{4, 5, 6});
        new HexFileStoreAdapter(() -> true, null).backupForSave(file, null);
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(bak.toPath()));

        File disabled = writeFile("disabled.bin", new byte[]{7, 8});
        new HexFileStoreAdapter(() -> false, null).backupForSave(disabled, null);
        assertFalse(new File(disabled.getPath() + ".bak").exists());
    }

    @Test
    public void rootOperationsUseBoundOps() throws Exception {
        File file = writeFile("local.bin", new byte[]{1});
        final int[] writes = {0};
        final boolean[] bakExists = {false};
        HexFileStoreAdapter.Ops ops = new HexFileStoreAdapter.Ops() {
            @Override
            public boolean fileOpsOn() {
                return true;
            }

            @Override
            public boolean exists(String path) {
                return !path.endsWith(".bak") || bakExists[0];
            }

            @Override
            public void copyFile(String src, String dest) {
                bakExists[0] = true;
                writes[0]++;
            }

            @Override
            public void preserveTime(String src, String dest) {
            }

            @Override
            public void writeBack(File staged, String originalAbsPath) {
                assertEquals(file, staged);
                writes[0]++;
            }
        };
        HexFileStoreAdapter store = new HexFileStoreAdapter(() -> true, ops);

        store.backupForSave(file, "/system/etc/hosts");
        assertEquals(1, writes[0]);
        store.backupForSave(file, "/system/etc/hosts");
        assertEquals(1, writes[0]);

        store.writeBack(file, "/system/etc/hosts");
        assertEquals(2, writes[0]);
        store.writeBack(file, null);
        assertEquals(2, writes[0]);

        try {
            new HexFileStoreAdapter(() -> false, null).writeBack(file, "/system/etc/hosts");
            fail("Expected IOException when ops is null");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("not available"));
        }
    }

    private File writeFile(String name, byte[] bytes) throws IOException {
        Path path = dir.resolve(name);
        Files.write(path, bytes);
        return path.toFile();
    }

    private static byte[] sequence(int size) {
        byte[] out = new byte[size];
        for (int i = 0; i < size; i++) out[i] = (byte) i;
        return out;
    }

    private void assertOnlyTargetInDir(File target) throws IOException {
        try (java.util.stream.Stream<Path> paths = Files.list(dir)) {
            List<String> names = paths.map(path -> path.getFileName().toString()).sorted()
                    .collect(java.util.stream.Collectors.toList());
            assertEquals(List.of(target.getName()), names);
        }
    }
}
