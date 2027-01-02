package io.github.abdurazaaqmohammed.domain.editor.text;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.editor.text.PagedTextFile;

/** Page splitting, editing and save round-trips for {@link PagedTextFile}. */
public class PagedTextFileTest {

    private static final int PAGE = PagedTextFile.MIN_PAGE_CHARS;

    private File root;

    @Before
    public void setUp() throws IOException {
        root = File.createTempFile("paged-test", ".dir");
        //noinspection ResultOfMethodCallIgnored
        root.delete();
        assertTrue(root.mkdirs());
    }

    @After
    public void tearDown() {
        PagedTextFile.deleteRecursively(root);
    }

    @Test
    public void splitsAtLineBoundariesAndRoundTripsBytes() throws IOException {
        StringBuilder content = new StringBuilder();
        for (int line = 0; line < 400; line++) {
            content.append("line ").append(line).append(" — payload ")
                    .append("*".repeat(60)).append("\r\n");
        }
        File source = write("source.txt", content.toString());
        byte[] expected = bytes(source);

        PagedTextFile paged = PagedTextFile.create(source, sessionDir("a"), PAGE);
        assertTrue("expected several pages", paged.pageCount() > 1);
        StringBuilder rebuilt = new StringBuilder();
        for (int i = 0; i < paged.pageCount(); i++) {
            String page = paged.readPage(i);
            assertTrue("page " + i + " should end on a newline",
                    page.isEmpty() || page.endsWith("\n"));
            rebuilt.append(page);
        }
        assertEquals(content.toString(), rebuilt.toString());

        File target = new File(root, "saved.txt");
        paged.saveTo(target);
        assertEquals(content.toString(), new String(bytes(target), StandardCharsets.UTF_8));
        assertTrue(java.util.Arrays.equals(expected, bytes(target)));
    }

    @Test
    public void splitsOverlongLineWithoutBreakingSurrogatePairs() throws IOException {
        String emoji = "\uD83D\uDE00"; // 😀, one code point, two chars
        StringBuilder content = new StringBuilder();
        for (int i = 0; i < 4000; i++) content.append("x").append(emoji);

        File source = write("long-line.txt", content.toString());
        PagedTextFile paged = PagedTextFile.create(source, sessionDir("b"), PAGE);
        assertTrue(paged.pageCount() > 1);

        StringBuilder rebuilt = new StringBuilder();
        for (int i = 0; i < paged.pageCount(); i++) {
            String page = paged.readPage(i);
            assertFalse("page starts with a low surrogate", !page.isEmpty()
                    && Character.isLowSurrogate(page.charAt(0)));
            assertFalse("page ends with a high surrogate", !page.isEmpty()
                    && Character.isHighSurrogate(page.charAt(page.length() - 1)));
            rebuilt.append(page);
        }
        assertEquals(content.toString(), rebuilt.toString());
    }

    @Test
    public void lineOffsetsAccountForEarlierPages() throws IOException {
        StringBuilder content = new StringBuilder();
        for (int i = 0; i < 600; i++) content.append("row-").append(i).append('\n');
        File source = write("lines.txt", content.toString());

        PagedTextFile paged = PagedTextFile.create(source, sessionDir("c"), PAGE);
        assertTrue(paged.pageCount() > 1);
        long expectedFirstLine = 1;
        for (int i = 0; i < paged.pageCount(); i++) {
            assertEquals(expectedFirstLine, paged.firstLineOfPage(i));
            expectedFirstLine += paged.lineCountOfPage(i);
        }
    }

    @Test
    public void editedPageIsSavedAndSurvivesReopen() throws IOException {
        File source = write("edit.txt", "alpha\nbeta\ngamma\n");
        PagedTextFile paged = PagedTextFile.create(source, sessionDir("d"), PAGE);
        assertEquals(1, paged.pageCount());
        assertEquals("alpha\nbeta\ngamma\n", paged.readPage(0));

        paged.writePage(0, "alpha\nBETA\nomega\n");
        assertEquals(3, paged.lineCountOfPage(0));
        assertEquals("alpha\nBETA\nomega\n", paged.readPage(0));

        PagedTextFile reopened = PagedTextFile.openExisting(paged.sessionDir());
        assertEquals(3, reopened.lineCountOfPage(0));

        File target = new File(root, "edited-saved.txt");
        reopened.saveTo(target);
        assertEquals("alpha\nBETA\nomega\n",
                new String(bytes(target), StandardCharsets.UTF_8));
    }

    @Test
    public void emptyFileStillHasOneEditablePage() throws IOException {
        File source = write("empty.txt", "");
        PagedTextFile paged = PagedTextFile.create(source, sessionDir("e"), PAGE);
        assertEquals(1, paged.pageCount());
        assertEquals("", paged.readPage(0));
        assertEquals(1, paged.firstLineOfPage(0));

        paged.writePage(0, "now filled\n");
        File target = new File(root, "filled.txt");
        paged.saveTo(target);
        assertEquals("now filled\n", new String(bytes(target), StandardCharsets.UTF_8));
    }

    @Test
    public void invalidUtf8IsRejectedInsteadOfCorrupted() throws IOException {
        File source = new File(root, "latin1.txt");
        try (FileOutputStream out = new FileOutputStream(source)) {
            // "café" in Latin-1: the é is a lone 0xE9 byte, invalid UTF-8.
            out.write(new byte[]{'c', 'a', 'f', (byte) 0xE9, '\n'});
        }
        boolean failed = false;
        try {
            PagedTextFile.create(source, sessionDir("g"), PAGE);
        } catch (IOException expected) {
            failed = true;
        }
        assertTrue("non-UTF-8 input must be rejected", failed);
    }

    @Test
    public void nonAsciiSourcePathSurvivesSessionReopen() throws IOException {
        // Regression: session.properties is stored with a UTF-8 Writer but was
        // loaded as ISO-8859-1, mojibaking non-ASCII paths so openIfFresh
        // rejected the session and committed page edits were discarded.
        File dir = new File(root, "caf\u00e9-\u65e5\u672c\u8a9e");
        assertTrue(dir.mkdirs());
        File source = new File(dir, "fichier-\u00e9.txt");
        try (FileOutputStream out = new FileOutputStream(source)) {
            out.write("bonjour\n".getBytes(StandardCharsets.UTF_8));
        }
        File session = sessionDir("h");
        PagedTextFile.create(source, session, PAGE);

        PagedTextFile reopened = PagedTextFile.openIfFresh(source, session);
        assertTrue("session with non-ASCII source path must reopen as fresh",
                reopened != null);
        assertEquals("bonjour\n", reopened.readPage(0));
    }

    @Test
    public void invalidUtf8AfterFirstPageLeavesNoOrphanSession() throws IOException {
        File source = new File(root, "partial.txt");
        try (FileOutputStream out = new FileOutputStream(source)) {
            byte[] valid = new byte[20000];
            java.util.Arrays.fill(valid, (byte) 'a');
            out.write(valid);
            out.write(0xFF);
            out.write(valid, 0, 100);
        }
        File session = sessionDir("i");
        boolean failed = false;
        try {
            PagedTextFile.create(source, session, PAGE);
        } catch (IOException expected) {
            failed = true;
        }
        assertTrue(failed);
        assertFalse("partial session (a copy of the text) must be cleaned up",
                session.exists());
    }

    @Test
    public void bomIsRemovedFromPagesAndRestoredOnSave() throws IOException {
        File source = write("bom.txt",
                new String(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF},
                        StandardCharsets.UTF_8) + "hello\nworld\n");
        PagedTextFile paged = PagedTextFile.create(source, sessionDir("f"), PAGE);
        assertTrue(paged.hadBom());
        assertEquals("hello\nworld\n", paged.readPage(0));

        File target = new File(root, "bom-saved.txt");
        paged.saveTo(target);
        byte[] saved = bytes(target);
        assertEquals((byte) 0xEF, saved[0]);
        assertEquals((byte) 0xBB, saved[1]);
        assertEquals((byte) 0xBF, saved[2]);
        assertEquals("hello\nworld\n",
                new String(saved, 3, saved.length - 3, StandardCharsets.UTF_8));
    }

    @Test
    public void sessionKeyIsStableForUnchangedSnapshotAndChangesWithIt() throws IOException {
        File source = write("keyed.txt", "payload\n");
        String first = PagedTextFile.sessionKey(source);
        assertEquals(first, PagedTextFile.sessionKey(source));

        // Appending changes size (and usually mtime) -> different key.
        try (FileOutputStream out = new FileOutputStream(source, true)) {
            out.write("more\n".getBytes(StandardCharsets.UTF_8));
        }
        assertNotEquals(first, PagedTextFile.sessionKey(source));
    }

    @Test
    public void freshSessionDirsArePerInstanceButShareKeyPrefix() throws IOException {
        File source = write("shared-source.txt", "payload\n");
        File cacheRoot = new File(root, "paged_editor");
        File first = PagedTextFile.newSessionDir(cacheRoot, source);
        File second = PagedTextFile.newSessionDir(cacheRoot, source);

        // Simultaneous instances must not share page files (§8.119).
        assertNotEquals(first, second);
        assertEquals(cacheRoot, first.getParentFile());
        assertEquals(cacheRoot, second.getParentFile());
        String key = PagedTextFile.sessionKey(source);
        assertTrue(first.getName().startsWith(key + "-"));
        assertTrue(second.getName().startsWith(key + "-"));

        // Each per-instance dir is independently usable end to end.
        PagedTextFile a = PagedTextFile.create(source, first, PAGE);
        PagedTextFile b = PagedTextFile.create(source, second, PAGE);
        a.writePage(0, "edited by first\n");
        assertEquals("edited by first\n", a.readPage(0));
        assertEquals("payload\n", b.readPage(0));
    }

    @Test
    public void savePreservesPosixModeOfReplacedFile() throws IOException {
        File source = write("mode-src.txt", "new content\n");
        File target = write("mode-target.txt", "old\n");
        java.util.Set<java.nio.file.attribute.PosixFilePermission> mode =
                java.nio.file.attribute.PosixFilePermissions.fromString("rw-------");
        try {
            java.nio.file.Files.setPosixFilePermissions(target.toPath(), mode);
        } catch (Exception e) {
            // Non-POSIX host filesystem (e.g. Windows): identity copy is
            // best-effort there; the device suite pins the behavior (§8.120).
            return;
        }
        PagedTextFile paged = PagedTextFile.create(source, sessionDir("m"), PAGE);
        paged.saveTo(target);
        assertEquals("new content\n", new String(bytes(target), StandardCharsets.UTF_8));
        assertEquals(mode,
                java.nio.file.Files.getPosixFilePermissions(target.toPath()));
    }

    @Test
    public void saveThroughSymlinkPreservesLinkAndDestination() throws IOException {
        File real = write("real-target.txt", "old real\n");
        File link = new File(root, "link-target.txt");
        try {
            java.nio.file.Files.createSymbolicLink(link.toPath(), real.toPath());
        } catch (Exception e) {
            // Symlink creation unavailable/unprivileged on this host.
            return;
        }
        File source = write("link-src.txt", "new real\n");
        PagedTextFile paged = PagedTextFile.create(source, sessionDir("l"), PAGE);
        paged.saveTo(link);
        assertTrue("link preserved", java.nio.file.Files.isSymbolicLink(link.toPath()));
        assertEquals("new real\n", new String(bytes(real), StandardCharsets.UTF_8));
    }

    @Test
    public void usableSpaceGuardRejectsImpossibleRequirements() throws IOException {
        // Zero/negative needs always pass.
        PagedTextFile.requireUsableSpace(root, 0);
        PagedTextFile.requireUsableSpace(root, -1);
        // Nonexistent nested dirs probe their nearest existing ancestor.
        PagedTextFile.requireUsableSpace(new File(root, "no/such/dir"), 1);

        try {
            PagedTextFile.requireUsableSpace(root, Long.MAX_VALUE);
            org.junit.Assert.fail("expected IOException for impossible space need");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("free storage"));
            assertTrue(expected.getMessage().contains(String.valueOf(Long.MAX_VALUE)));
        }
    }

    @Test
    public void createStillWorksWithAmpleSpace() throws IOException {
        File source = write("ample.txt", "hello\nworld\n");
        PagedTextFile paged = PagedTextFile.create(source, sessionDir("ample"), PAGE);
        assertEquals("hello\nworld\n", paged.readPage(0));
    }

    private File write(String name, String content) throws IOException {
        File file = new File(root, name);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        }
        return file;
    }

    private File sessionDir(String name) {
        return new File(root, "session-" + name);
    }

    private static byte[] bytes(File file) throws IOException {
        try (InputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toByteArray();
        }
    }
}
