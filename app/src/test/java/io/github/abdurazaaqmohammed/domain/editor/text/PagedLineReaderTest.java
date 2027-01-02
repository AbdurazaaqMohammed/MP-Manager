package io.github.abdurazaaqmohammed.domain.editor.text;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardOpenOption;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.domain.editor.text.ChannelPagedSource;
import io.github.abdu.domain.editor.text.PagedLineReader;

public class PagedLineReaderTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void readsLinesWithMixedTerminators() throws Exception {
        try (PagedLineReader reader = reader("alpha\nbeta\r\ngamma")) {
            PagedLineReader.Line first = reader.next();
            assertEquals(1, first.number);
            assertEquals(0, first.byteOffset);
            assertEquals(6, first.byteLength);
            assertEquals("alpha", first.text);

            PagedLineReader.Line second = reader.next();
            assertEquals(2, second.number);
            assertEquals(6, second.byteOffset);
            assertEquals(6, second.byteLength);
            assertEquals("beta", second.text);

            PagedLineReader.Line third = reader.next();
            assertEquals(3, third.number);
            assertEquals(12, third.byteOffset);
            assertEquals(5, third.byteLength);
            assertEquals("gamma", third.text);

            assertNull(reader.next());
        }
    }

    @Test
    public void emptySourceHasNoLines() throws Exception {
        try (PagedLineReader reader = reader("")) {
            assertNull(reader.next());
            assertEquals(0, reader.lineNumber());
        }
    }

    @Test
    public void trailingNewlineDoesNotAddLine() throws Exception {
        try (PagedLineReader reader = reader("a\n")) {
            assertEquals("a", reader.next().text);
            assertNull(reader.next());
        }
    }

    @Test
    public void blankLinesArePreserved() throws Exception {
        try (PagedLineReader reader = reader("\n\na\n\nb")) {
            assertEquals("", reader.next().text);
            assertEquals("", reader.next().text);
            assertEquals("a", reader.next().text);
            assertEquals("", reader.next().text);
            assertEquals("b", reader.next().text);
            assertNull(reader.next());
        }
    }

    @Test
    public void longLineCrossesBufferBoundary() throws Exception {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 200; i++) text.append('x');
        try (PagedLineReader reader = reader(text + "\n", 64, 1024)) {
            PagedLineReader.Line line = reader.next();
            assertEquals(text.toString(), line.text);
            assertEquals(201, line.byteLength);
            assertNull(reader.next());
        }
    }

    @Test
    public void utf8CharactersCrossBufferBoundary() throws Exception {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 63; i++) text.append('a');
        text.append("\u00e9\u20ac\ud83d\ude00");
        try (PagedLineReader reader = reader(text + "\n", 64, 1024)) {
            assertEquals(text.toString(), reader.next().text);
            assertNull(reader.next());
        }
    }

    @Test
    public void seekReturnsSameLineAndNumber() throws Exception {
        try (PagedLineReader reader = reader("one\ntwo\nthree\nfour\n")) {
            reader.skipLines(2);
            PagedLineReader.Line third = reader.next();
            assertEquals(3, third.number);
            assertEquals("three", third.text);

            reader.seek(third.byteOffset, third.number - 1);
            PagedLineReader.Line again = reader.next();
            assertEquals(third.number, again.number);
            assertEquals(third.text, again.text);
            assertEquals(third.byteOffset, again.byteOffset);
        }
    }

    @Test
    public void skipLinesReturnsCount() throws Exception {
        try (PagedLineReader reader = reader("a\nb\nc\n")) {
            assertEquals(2, reader.skipLines(2));
            assertEquals("c", reader.next().text);
            assertEquals(0, reader.skipLines(5));
            assertNull(reader.next());
        }
    }

    @Test
    public void maxLineBytesIsEnforced() throws Exception {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 100; i++) text.append('x');
        try (PagedLineReader reader = reader(text + "\n", 16, 32)) {
            reader.next();
            fail("long line should fail");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("exceeds"));
        }
    }

    @Test
    public void positionTracksConsumedBytes() throws Exception {
        try (PagedLineReader reader = reader("alpha\nbeta")) {
            reader.next();
            assertEquals(6, reader.position());
            reader.next();
            assertEquals(10, reader.position());
        }
    }

    @Test
    public void readsLargeFileInBoundedBuffers() throws Exception {
        int lines = 65_536;
        StringBuilder text = new StringBuilder(lines * 8);
        for (int i = 0; i < lines; i++) text.append("line").append(i % 1000).append('\n');
        try (PagedLineReader reader = reader(text.toString(), 4096, 1024)) {
            long count = 0;
            String first = null;
            String last = null;
            PagedLineReader.Line line;
            while ((line = reader.next()) != null) {
                if (count == 0) first = line.text;
                last = line.text;
                count++;
            }
            assertEquals(lines, count);
            assertEquals("line0", first);
            assertEquals("line535", last);
        }
    }

    @Test
    public void closeClosesSource() throws Exception {
        PagedLineReader reader = reader("a\n");
        reader.close();
        try {
            reader.next();
            fail("read after close should fail");
        } catch (IOException expected) {
            // expected
        }
    }

    private PagedLineReader reader(String text) throws IOException {
        return reader(text, PagedLineReader.DEFAULT_BUFFER_SIZE,
                PagedLineReader.DEFAULT_MAX_LINE_BYTES);
    }

    private PagedLineReader reader(String text, int bufferSize, int maxLineBytes)
            throws IOException {
        File file = folder.newFile();
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        FileChannel channel = FileChannel.open(file.toPath(), StandardOpenOption.READ);
        return new PagedLineReader(new ChannelPagedSource(channel, 256, 4),
                bufferSize, maxLineBytes);
    }
}
