package io.github.abdurazaaqmohammed.data.editor.text;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.SaveResult;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;
import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

/**
 * Plain JUnit4 tests for {@link TextFileDocumentRepository}.
 * Each test uses its own java.nio temp directory and deletes it in finally.
 */
public class TextFileDocumentRepositoryTest {

    @Test
    public void tempStageRenameSucceedsWritesTargetAndDeletesStage() throws Exception {
        Path dir = Files.createTempDirectory("text-b1-stage");
        try {
            Path target = dir.resolve("note.txt");
            Files.writeString(target, "old text", StandardCharsets.UTF_8);
            AtomicReference<Path> stagedSeen = new AtomicReference<>();
            TextFileDocumentRepository repo = new TextFileDocumentRepository(
                    target, TextFileEncoding.UTF8, () -> false) {
                @Override
                boolean rename(Path stage, Path dest) {
                    stagedSeen.set(stage);
                    return super.rename(stage, dest);
                }
            };

            SaveResult result = repo.save(snapshot(4L, "new text")).get();

            assertEquals(SaveResult.Status.SAVED, result.status());
            assertNull(result.failure());
            assertEquals(4L, result.submittedRevision());
            assertEquals(4L, result.persistedRevision());
            assertEquals("new text", Files.readString(target, StandardCharsets.UTF_8));
            Path stage = stagedSeen.get();
            assertNotNull(stage);
            assertEquals(dir, stage.getParent());
            assertFalse(Files.exists(stage));
            try (Stream<Path> entries = Files.list(dir)) {
                assertEquals(1L, entries.count());
            }
        } finally {
            deleteRecursively(dir);
        }
    }

    @Test
    public void renameFailureFallsBackToStreamCopy() throws Exception {
        Path dir = Files.createTempDirectory("text-b1-copy");
        try {
            Path target = dir.resolve("note.txt");
            Files.writeString(target, "old text", StandardCharsets.UTF_8);
            AtomicInteger renameCalls = new AtomicInteger();
            TextFileDocumentRepository repo = new TextFileDocumentRepository(
                    target, TextFileEncoding.UTF8, () -> false) {
                @Override
                boolean rename(Path stage, Path dest) {
                    renameCalls.incrementAndGet();
                    return false;
                }
            };
            String text = "0123456789abcdef中文".repeat(4000);
            byte[] expected = text.getBytes(StandardCharsets.UTF_8);

            SaveResult result = repo.save(snapshot(2L, text)).get();

            assertEquals(SaveResult.Status.SAVED, result.status());
            assertEquals(1, renameCalls.get());
            assertArrayEquals(expected, Files.readAllBytes(target));
            try (Stream<Path> entries = Files.list(dir)) {
                assertEquals(1L, entries.count());
            }
        } finally {
            deleteRecursively(dir);
        }
    }

    @Test
    public void encodeFailureFailsBeforeTruncate() throws Exception {
        Path dir = Files.createTempDirectory("text-b1-encode");
        try {
            Path target = dir.resolve("note.txt");
            byte[] original = "original-ascii-content".getBytes(StandardCharsets.UTF_8);
            Files.write(target, original);
            FileTime mtime = FileTime.fromMillis(1700000000000L);
            Files.setLastModifiedTime(target, mtime);
            TextFileEncoding ascii = new TextFileEncoding("US-ASCII", false);
            TextFileDocumentRepository repo = new TextFileDocumentRepository(
                    target, ascii, () -> true);

            SaveResult result = repo.save(snapshot(9L, "cannot encode 中文")).get();

            assertEquals(SaveResult.Status.FAILED, result.status());
            assertNotNull(result.failure());
            assertEquals(9L, result.submittedRevision());
            assertEquals(-1L, result.persistedRevision());
            assertArrayEquals(original, Files.readAllBytes(target));
            assertEquals(mtime, Files.getLastModifiedTime(target));
            assertFalse(Files.exists(target.resolveSibling(target.getFileName() + ".bak")));
            try (Stream<Path> entries = Files.list(dir)) {
                assertEquals(1L, entries.count());
            }
        } finally {
            deleteRecursively(dir);
        }
    }

    @Test
    public void saveCopyNeverMutatesTarget() throws Exception {
        Path dir = Files.createTempDirectory("text-b1-savecopy");
        try {
            Path source = dir.resolve("source.txt");
            byte[] original = "source original".getBytes(StandardCharsets.UTF_8);
            Files.write(source, original);
            FileTime mtime = FileTime.fromMillis(1700000000000L);
            Files.setLastModifiedTime(source, mtime);
            Path copyTarget = dir.resolve("copy.txt");
            Files.writeString(copyTarget, "stale copy", StandardCharsets.UTF_8);
            TextFileDocumentRepository repo = new TextFileDocumentRepository(
                    source, TextFileEncoding.UTF8, () -> true);

            SaveResult result = repo.saveCopy(snapshot(7L, "exported copy text"), copyTarget).get();

            assertEquals(SaveResult.Status.SAVED, result.status());
            assertEquals(7L, result.submittedRevision());
            assertEquals(-1L, result.persistedRevision());
            assertArrayEquals(original, Files.readAllBytes(source));
            assertEquals(mtime, Files.getLastModifiedTime(source));
            assertEquals("exported copy text", Files.readString(copyTarget, StandardCharsets.UTF_8));
            assertFalse(Files.exists(source.resolveSibling(source.getFileName() + ".bak")));
            assertFalse(Files.exists(copyTarget.resolveSibling(copyTarget.getFileName() + ".bak")));
            try (Stream<Path> entries = Files.list(dir)) {
                assertEquals(2L, entries.count());
            }
        } finally {
            deleteRecursively(dir);
        }
    }

    @Test
    public void cancellationReturnsCancelledNotFailed() throws Exception {
        Path dir = Files.createTempDirectory("text-b1-cancel");
        try {
            Path target = dir.resolve("note.txt");
            byte[] original = "untouched original".getBytes(StandardCharsets.UTF_8);
            Files.write(target, original);
            TransferControl control = new TransferControl();
            control.cancel();
            TextFileDocumentRepository repo = new TextFileDocumentRepository(
                    target, () -> TextFileEncoding.UTF8, () -> true, control, null);

            SaveResult result = repo.save(snapshot(12L, "should not persist")).get();

            assertEquals(SaveResult.Status.CANCELLED, result.status());
            assertNull(result.failure());
            assertEquals(12L, result.submittedRevision());
            assertEquals(-1L, result.persistedRevision());
            assertArrayEquals(original, Files.readAllBytes(target));
            assertFalse(Files.exists(target.resolveSibling(target.getFileName() + ".bak")));
            try (Stream<Path> entries = Files.list(dir)) {
                assertEquals(1L, entries.count());
            }
        } finally {
            deleteRecursively(dir);
        }
    }

    private static DocumentSnapshot snapshot(long revision, String text) {
        return new DocumentSnapshot() {
            @Override
            public long revision() {
                return revision;
            }

            @Override
            public long length() {
                return text.length();
            }

            @Override
            public CharSequence region(long start, long end) {
                return text.subSequence((int) start, (int) end);
            }
        };
    }

    private static void deleteRecursively(Path root) throws IOException {
        if (!Files.exists(root)) return;
        try (Stream<Path> stream = Files.walk(root)) {
            for (Path p : stream.sorted(Comparator.comparing(
                    (Path path) -> path.getNameCount()).reversed()).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }
}
