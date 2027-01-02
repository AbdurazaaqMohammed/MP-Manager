package io.github.abdu.util.archive;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.archivers.tar.TarConstants;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import io.github.abdu.util.archive.TarLinkExtractor;

public class TarLinkExtractorTest {

    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    private byte[] buildTar(EntryWriter writer) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (TarArchiveOutputStream tar = new TarArchiveOutputStream(bytes)) {
            tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX);
            writer.write(tar);
        }
        return bytes.toByteArray();
    }

    private interface EntryWriter {
        void write(TarArchiveOutputStream tar) throws IOException;
    }

    private static void addFile(TarArchiveOutputStream tar, String name, String content)
            throws IOException {
        byte[] data = content.getBytes(StandardCharsets.UTF_8);
        TarArchiveEntry entry = new TarArchiveEntry(name);
        entry.setSize(data.length);
        entry.setMode(0644);
        tar.putArchiveEntry(entry);
        tar.write(data);
        tar.closeArchiveEntry();
    }

    private static void addLink(TarArchiveOutputStream tar, String name, String target,
                                byte type) throws IOException {
        TarArchiveEntry entry = new TarArchiveEntry(name, type);
        entry.setLinkName(target);
        entry.setMode(0777);
        tar.putArchiveEntry(entry);
        tar.closeArchiveEntry();
    }

    private void extract(byte[] tarBytes, File dest) throws IOException {
        File archive = temp.newFile("test.tar");
        try (FileOutputStream out = new FileOutputStream(archive)) {
            out.write(tarBytes);
        }
        try (FileInputStream in = new FileInputStream(archive)) {
            TarLinkExtractor.extract(in, archive, dest, true, null);
        }
    }

    @Test
    public void extractsForwardHardLinkAndSymlinkSafely() throws Exception {
        byte[] tar = buildTar(t -> {
            addLink(t, "forward.bin", "target/file.txt", TarConstants.LF_LINK);
            addFile(t, "target/file.txt", "hardlink content");
            addLink(t, "nested/link.txt", "../target/file.txt", TarConstants.LF_SYMLINK);
            addLink(t, "abs-link", "/target/file.txt", TarConstants.LF_SYMLINK);
            addLink(t, "dangling", "later/missing.txt", TarConstants.LF_SYMLINK);
            addFile(t, "later/missing.txt", "later");
        });
        File dest = temp.newFolder("out");
        extract(tar, dest);

        File target = new File(dest, "target/file.txt");
        File forward = new File(dest, "forward.bin");
        assertEquals("hardlink content",
                new String(Files.readAllBytes(forward.toPath()), StandardCharsets.UTF_8));
        assertTrue(target.isFile());

        Path nested = new File(dest, "nested/link.txt").toPath();
        if (Files.isSymbolicLink(nested)) {
            assertEquals("../target/file.txt",
                    Files.readSymbolicLink(nested).toString().replace('\\', '/'));
        } else {
            assertEquals("hardlink content",
                    new String(Files.readAllBytes(nested), StandardCharsets.UTF_8));
        }
        Path abs = new File(dest, "abs-link").toPath();
        if (Files.isSymbolicLink(abs)) {
            Path resolved = Files.readSymbolicLink(abs);
            assertTrue(!resolved.isAbsolute());
        } else {
            assertEquals("hardlink content",
                    new String(Files.readAllBytes(abs), StandardCharsets.UTF_8));
        }
        File dangling = new File(dest, "dangling");
        assertTrue(dangling.exists() || Files.isSymbolicLink(dangling.toPath()));
    }

    @Test
    public void rejectsEscapingSymlink() throws Exception {
        byte[] tar = buildTar(t -> addLink(t, "escape", "../../outside", TarConstants.LF_SYMLINK));
        File dest = temp.newFolder("out_sym");
        try {
            extract(tar, dest);
            fail("expected IOException");
        } catch (IOException expected) {
            // Expected.
        }
    }

    @Test
    public void rejectsEscapingHardLink() throws Exception {
        byte[] tar = buildTar(t -> addLink(t, "escape-hard", "../outside", TarConstants.LF_LINK));
        File dest = temp.newFolder("out_hard");
        try {
            extract(tar, dest);
            fail("expected IOException");
        } catch (IOException expected) {
            // Expected.
        }
    }

    @Test
    public void rejectsMissingHardLinkTarget() throws Exception {
        byte[] tar = buildTar(t -> addLink(t, "bad", "missing.txt", TarConstants.LF_LINK));
        File dest = temp.newFolder("out_missing");
        try {
            extract(tar, dest);
            fail("expected IOException");
        } catch (IOException expected) {
            // Expected.
        }
    }

    @Test
    public void resolvesLinkTargetsRelativeToEntryDirectory() {
        assertEquals("dir/a/b.txt", TarLinkExtractor.resolveLinkTarget(
                "dir/link", "a/b.txt", true));
        assertEquals("target/file.txt", TarLinkExtractor.resolveLinkTarget(
                "nested/link", "../target/file.txt", true));
        assertEquals("target/file.txt", TarLinkExtractor.resolveLinkTarget(
                "link", "/target/file.txt", true));
        assertEquals(null, TarLinkExtractor.resolveLinkTarget(
                "link", "../../outside", true));
    }
}
