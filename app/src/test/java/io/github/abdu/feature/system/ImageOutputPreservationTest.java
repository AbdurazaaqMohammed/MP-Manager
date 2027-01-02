package io.github.abdu.feature.system;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;

import io.github.abdu.feature.system.SuperImageEngine.Extent;
import io.github.abdu.feature.system.SuperImageEngine.LogicalPartition;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.io.TransferControl;

import static org.junit.Assert.*;
import io.github.abdu.feature.system.SparseEncoder;
import io.github.abdu.feature.system.SuperImageEngine;
import io.github.abdu.feature.system.SystemImageEngine;

public class ImageOutputPreservationTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private File source() throws IOException {
        byte[] data = new byte[8192];
        data[0] = 42;
        return Files.write(folder.newFile("super.img").toPath(), data).toFile();
    }

    private LogicalPartition partition(long size, long offset) {
        return new LogicalPartition("system", 0, 0, size, Arrays.asList(
                new Extent(1, SuperImageEngine.LP_TARGET_TYPE_LINEAR, 0, 0),
                new Extent(1, SuperImageEngine.LP_TARGET_TYPE_LINEAR, offset, 0)));
    }

    @Test public void existingFilesAndSourceRemainIntact() throws IOException {
        File src = source();
        File existing = folder.newFile("system.img");
        byte[] original = Files.readAllBytes(src.toPath());
        byte[] marker = {1, 2, 3};
        Files.write(existing.toPath(), marker);
        for (File out : new File[]{existing, src}) {
            assertThrows(IOException.class, () -> SuperImageEngine.extractPartition(
                    src, partition(1024, 1), out, null, null));
            assertThrows(IOException.class, () -> SparseEncoder.rawToSparse(src, out, 4096, null, null));
            assertThrows(IOException.class, () -> SystemImageEngine.unsparseToFile(src, out, null));
        }
        assertArrayEquals(original, Files.readAllBytes(src.toPath()));
        assertArrayEquals(marker, Files.readAllBytes(existing.toPath()));
    }

    @Test public void invalidExtentOrSizeLeavesNoPartialFile() throws IOException {
        File src = source();
        File out = new File(folder.getRoot(), "system.img");
        for (LogicalPartition p : new LogicalPartition[]{partition(1024, 16), partition(1536, 1),
                partition(1024, Long.MAX_VALUE), partition(512, 1)}) {
            assertThrows(IOException.class, () -> SuperImageEngine.extractPartition(src, p, out, null, null));
            assertArrayEquals(new String[]{src.getName()}, folder.getRoot().list());
        }
    }

    @Test public void cancellationAtFinalCallbackDiscardsOnlyStagingFiles() throws IOException {
        File src = source();
        File out = new File(folder.getRoot(), "system.img");
        TransferControl extract = new TransferControl();
        assertThrows(TransferCancelledException.class, () -> SuperImageEngine.extractPartition(
                src, partition(1024, 1), out, (done, total) -> extract.cancel(), extract));
        TransferControl encode = new TransferControl();
        assertThrows(TransferCancelledException.class, () -> SparseEncoder.rawToSparse(
                src, out, 4096, (done, total) -> encode.cancel(), encode));
        assertArrayEquals(new String[]{src.getName()}, folder.getRoot().list());
    }

    @Test public void destinationCreatedDuringExtractionWins() throws IOException {
        File src = source();
        File out = new File(folder.getRoot(), "system.img");
        byte[] marker = {7};
        assertThrows(IOException.class, () -> SuperImageEngine.extractPartition(
                src, partition(1024, 1), out, (done, total) -> {
                    assertFalse(out.exists());
                    try {
                        Files.write(out.toPath(), marker);
                    } catch (IOException e) {
                        throw new AssertionError(e);
                    }
                }, null));
        assertArrayEquals(marker, Files.readAllBytes(out.toPath()));
        assertEquals(2, folder.getRoot().list().length);
    }

    @Test public void emptyPackOutputCannotBecomeFinalImage() throws IOException {
        File target = new File(folder.getRoot(), "packed.img");
        File empty = folder.newFile("raw.img");
        assertThrows(IOException.class, () -> ImageOutput.publish(empty, target));
        assertFalse(target.exists());
    }

    @Test public void successfulExtractionAndSparseRoundTripPreserveBytes() throws IOException {
        File src = source();
        File out = new File(folder.getRoot(), "system.img");
        SuperImageEngine.extractPartition(src, partition(1024, 1), out, null, null);
        byte[] bytes = Files.readAllBytes(src.toPath());
        assertArrayEquals(Arrays.copyOf(bytes, 1024), Files.readAllBytes(out.toPath()));
        File sparse = new File(folder.getRoot(), "sparse.img");
        SparseEncoder.rawToSparse(src, sparse, 4096, null, null);
        ByteArrayOutputStream decoded = new ByteArrayOutputStream();
        SystemImageEngine.unsparseToStream(sparse, decoded, null);
        assertArrayEquals(bytes, decoded.toByteArray());
        assertEquals(3, folder.getRoot().list().length);
    }
}
