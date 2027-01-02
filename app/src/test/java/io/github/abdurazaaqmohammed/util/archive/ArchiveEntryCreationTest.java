package io.github.abdurazaaqmohammed.util.archive;

import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.io.TransferControl;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.EncryptionMethod;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import io.github.abdu.util.archive.ArchiveEntryCreation;

public class ArchiveEntryCreationTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void impliedDirectoriesAndExplicitEntriesGetUniqueNames() throws Exception {
        File archive = archive("names.zip", "docs/a.txt", "keep");
        try (ZipFile zip = new ZipFile(archive)) {
            List<String> names = names(zip);
            assertEquals("docs (1)", ArchiveEntryCreation.unusedName(names, "", "docs"));
            assertEquals("docs (2)", ArchiveEntryCreation.unusedName(List.of("docs/a", "docs (1)/b"), "", "docs"));
            assertEquals("a.txt (1)", ArchiveEntryCreation.unusedName(names, "docs/", "a.txt"));
            assertEquals("docs (1)", ArchiveEntryCreation.unusedName(List.of("parent\\docs\\a"), "parent", "docs"));
            assertEquals("docs (1)", ArchiveEntryCreation.unusedName(List.of("docs/"), "", "docs"));
            assertThrows(IOException.class, () -> ArchiveEntryCreation.requireAvailable(names, "docs"));
            assertThrows(IOException.class, () -> ArchiveEntryCreation.requireAvailable(names, "docs/a.txt/child"));
        }
    }

    @Test public void createsEmptyFileAndFolderAtCurrentPathWithoutReplacingEntries() throws Exception {
        File archive = archive("create.zip", "docs/a.txt", "keep");
        File empty = temp.newFile("empty.txt");
        File directory = temp.newFolder("new folder");
        ArchiveEntryCreation.commit(archive, false, null, this::backup, working -> {
            try (ZipFile zip = new ZipFile(working)) {
                ArchiveEntryCreation.addStagedEntry(zip, empty, "docs", new ZipParameters(), names(zip));
                ArchiveEntryCreation.addStagedEntry(zip, directory, "docs", new ZipParameters(), names(zip));
            }
        });
        try (ZipFile zip = new ZipFile(archive)) {
            assertArrayEquals("keep".getBytes(java.nio.charset.StandardCharsets.UTF_8), read(zip, "docs/a.txt"));
            assertEquals(0, read(zip, "docs/empty.txt").length);
            assertTrue(zip.getFileHeader("docs/new folder/").isDirectory());
        }
        assertNoWorkingCopies();
    }

    @Test public void rechecksCollisionsAtWriteTimeAndPreservesArchiveBytes() throws Exception {
        File archive = archive("collision.zip", "docs/a.txt", "keep");
        File colliding = temp.newFile("docs");
        byte[] before = Files.readAllBytes(archive.toPath());
        assertThrows(IOException.class, () -> ArchiveEntryCreation.commit(archive, true, null, this::backup, working -> {
            try (ZipFile zip = new ZipFile(working)) {
                ArchiveEntryCreation.addStagedEntry(zip, colliding, "", new ZipParameters(), names(zip));
            }
        }));
        assertArrayEquals(before, Files.readAllBytes(archive.toPath()));
        assertFalse(new File(archive.getPath() + ".bak").exists());
        assertNoWorkingCopies();
    }

    @Test public void retainsOriginalBackupAndDoesNotOverwriteExistingBackup() throws Exception {
        File archive = archive("backup.zip", "original", "keep");
        byte[] before = Files.readAllBytes(archive.toPath());
        File entry = temp.newFile("first");
        create(archive, entry, true, null);
        File bak = new File(archive.getPath() + ".bak");
        assertArrayEquals(before, Files.readAllBytes(bak.toPath()));
        create(archive, temp.newFile("second"), true, null);
        assertArrayEquals(before, Files.readAllBytes(bak.toPath()));
        try (ZipFile zip = new ZipFile(archive)) {
            assertNotNull(zip.getFileHeader("first"));
            assertNotNull(zip.getFileHeader("second"));
        }
        assertNoWorkingCopies();
    }

    @Test public void cancelBeforeOrDuringEditNeverCommitsOrCreatesBackup() throws Exception {
        File archive = archive("cancel.zip", "original", "keep");
        byte[] before = Files.readAllBytes(archive.toPath());
        TransferControl control = new TransferControl();
        control.cancel();
        AtomicBoolean edited = new AtomicBoolean();
        assertThrows(TransferCancelledException.class, () -> ArchiveEntryCreation.commit(archive, true, control,
                this::backup, working -> edited.set(true)));
        assertFalse(edited.get());
        TransferControl during = new TransferControl();
        assertThrows(TransferCancelledException.class, () -> ArchiveEntryCreation.commit(archive, true, during,
                this::backup, working -> {
                    Files.writeString(working.toPath(), "partially edited");
                    during.cancel();
                }));
        assertArrayEquals(before, Files.readAllBytes(archive.toPath()));
        assertFalse(new File(archive.getPath() + ".bak").exists());
        assertNoWorkingCopies();
    }

    @Test public void signingAndBackupFailuresLeaveOriginalIntact() throws Exception {
        File archive = archive("failed.apk", "original", "keep");
        byte[] before = Files.readAllBytes(archive.toPath());
        assertThrows(IOException.class, () -> ArchiveEntryCreation.commit(archive, true, null, this::backup, working -> {
            Files.writeString(working.toPath(), "edited before signing failure");
            Files.writeString(new File(working.getPath() + ".tmp").toPath(), "partial signature output");
            Files.writeString(new File(working.getPath().replaceFirst("\\.apk$", ".idsig")).toPath(), "partial sidecar");
            throw new IOException("signing failed");
        }));
        assertThrows(IOException.class, () -> ArchiveEntryCreation.commit(archive, true, null,
                (source, destination) -> {
                    Files.writeString(destination.toPath(), "incomplete backup");
                    throw new IOException("backup failed");
                }, working -> {}));
        assertArrayEquals(before, Files.readAllBytes(archive.toPath()));
        assertFalse(new File(archive.getPath() + ".bak").exists());
        assertNoWorkingCopies();
    }

    @Test public void concurrentArchiveChangesAreNotReplacedByStagedSnapshot() throws Exception {
        File archive = archive("concurrent.zip", "original", "keep");
        File entry = temp.newFile("other-writer");
        assertThrows(IOException.class, () -> ArchiveEntryCreation.commit(archive, true, null, this::backup, working -> {
            try (ZipFile zip = new ZipFile(archive)) { zip.addFile(entry); }
        }));
        try (ZipFile zip = new ZipFile(archive)) { assertNotNull(zip.getFileHeader("other-writer")); }
        assertFalse(new File(archive.getPath() + ".bak").exists());
        assertNoWorkingCopies();
    }

    @Test public void encryptedEntriesKeepEncryptionAndRemainReadable() throws Exception {
        for (EncryptionMethod encryption : List.of(EncryptionMethod.AES, EncryptionMethod.ZIP_STANDARD)) {
            File archive = new File(temp.getRoot(), encryption + ".zip");
            char[] password = "correct password".toCharArray();
            try (ZipFile zip = new ZipFile(archive, password)) {
                ZipParameters params = encrypted(encryption);
                params.setFileNameInZip("secret");
                zip.addStream(new ByteArrayInputStream(new byte[]{1, 2, 3}), params);
            }
            File empty = temp.newFile(encryption + "-empty");
            ArchiveEntryCreation.commit(archive, true, null, this::backup, working -> {
                try (ZipFile zip = new ZipFile(working, password)) {
                    // Same supplied encryption settings as performAddToZip.
                    ArchiveEntryCreation.addStagedEntry(zip, empty, "", encrypted(EncryptionMethod.AES), names(zip));
                }
            });
            try (ZipFile zip = new ZipFile(archive, password)) {
                assertTrue(zip.getFileHeader(empty.getName()).isEncrypted());
                assertEquals(0, read(zip, empty.getName()).length);
                assertArrayEquals(new byte[]{1, 2, 3}, read(zip, "secret"));
            }
            try (ZipFile zip = new ZipFile(archive, "wrong".toCharArray())) {
                assertThrows(IOException.class, () -> read(zip, empty.getName()));
            }
        }
        assertNoWorkingCopies();
    }

    @Test public void nestedZipCreationCanBeWrittenBackAndReopenedFromOuter() throws Exception {
        File inner = archive("inner.zip", "keep", "inner payload");
        File outer = archive("outer.zip", "untouched", "outer payload");
        try (ZipFile zip = new ZipFile(outer)) {
            ZipParameters params = new ZipParameters();
            params.setFileNameInZip("nested/inner.zip");
            zip.addFile(inner, params);
        }
        create(inner, temp.newFile("created"), true, null);
        // The UI delegates this step to offerOuterUpdate; this fixture verifies
        // the committed inner payload survives replacing its outer entry.
        try (ZipFile zip = new ZipFile(outer)) {
            ZipParameters params = new ZipParameters();
            params.setFileNameInZip("nested/inner.zip");
            zip.addFile(inner, params);
        }
        File reopened = new File(temp.getRoot(), "reopened.zip");
        try (ZipFile zip = new ZipFile(outer)) {
            Files.write(reopened.toPath(), read(zip, "nested/inner.zip"));
            assertEquals("outer payload", new String(read(zip, "untouched"), java.nio.charset.StandardCharsets.UTF_8));
        }
        try (ZipFile zip = new ZipFile(reopened)) {
            assertEquals(0, read(zip, "created").length);
            assertEquals("inner payload", new String(read(zip, "keep"), java.nio.charset.StandardCharsets.UTF_8));
        }
        assertNoWorkingCopies();
    }

    @Test public void apkEditRunsSignStepOnWorkingCopyBeforeCommit() throws Exception {
        File archive = archive("app.apk", "assets/keep", "keep");
        byte[] before = Files.readAllBytes(archive.toPath());
        File entry = temp.newFile("created-asset");
        AtomicBoolean signed = new AtomicBoolean();
        ArchiveEntryCreation.commit(archive, true, null, this::backup, working -> {
            assertTrue(working.getName().endsWith(".apk"));
            assertNotEquals(archive, working);
            try (ZipFile zip = new ZipFile(working)) {
                ArchiveEntryCreation.addStagedEntry(zip, entry, "assets", new ZipParameters(), names(zip));
                assertNotNull(zip.getFileHeader("assets/created-asset"));
            }
            assertArrayEquals(before, Files.readAllBytes(archive.toPath()));
            // Real SignWrapper/apksig and authentication are runtime-owned by
            // the parent; this fixture checks ordering and transactional scope.
            signed.set(true);
            Files.writeString(new File(working.getPath().replaceFirst("\\.apk$", ".idsig")).toPath(), "v4 signature");
        });
        assertTrue(signed.get());
        assertEquals("v4 signature", Files.readString(new File(temp.getRoot(), "app.idsig").toPath()));
        try (ZipFile zip = new ZipFile(archive)) { assertNotNull(zip.getFileHeader("assets/created-asset")); }
        assertNoWorkingCopies();
    }

    private void create(File archive, File entry, boolean backup, TransferControl control) throws IOException {
        ArchiveEntryCreation.commit(archive, backup, control, this::backup, working -> {
            try (ZipFile zip = new ZipFile(working)) {
                ArchiveEntryCreation.addStagedEntry(zip, entry, "", new ZipParameters(), names(zip));
            }
        });
    }

    private File archive(String name, String path, String payload) throws IOException {
        File file = new File(temp.getRoot(), name);
        try (ZipFile zip = new ZipFile(file)) {
            ZipParameters params = new ZipParameters();
            params.setFileNameInZip(path);
            zip.addStream(new ByteArrayInputStream(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8)), params);
        }
        return file;
    }

    private static ZipParameters encrypted(EncryptionMethod method) {
        ZipParameters params = new ZipParameters();
        params.setEncryptFiles(true);
        params.setEncryptionMethod(method);
        return params;
    }

    private static List<String> names(ZipFile zip) throws IOException {
        return zip.getFileHeaders().stream().map(FileHeader::getFileName).toList();
    }

    private static byte[] read(ZipFile zip, String name) throws IOException {
        try (java.io.InputStream input = zip.getInputStream(zip.getFileHeader(name))) { return input.readAllBytes(); }
    }

    private void backup(File source, File destination) throws IOException {
        Files.copy(source.toPath(), destination.toPath());
    }

    private void assertNoWorkingCopies() {
        File[] files = temp.getRoot().listFiles(f -> f.getName().startsWith("archive-create-"));
        assertNotNull(files);
        assertEquals(0, files.length);
    }
}
