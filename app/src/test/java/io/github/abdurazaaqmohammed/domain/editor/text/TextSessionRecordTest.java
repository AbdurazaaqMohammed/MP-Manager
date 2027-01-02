package io.github.abdurazaaqmohammed.domain.editor.text;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import io.github.abdu.domain.editor.text.TextSessionRecord;

public class TextSessionRecordTest {

    private static TextSessionRecord.Tab fullTab() {
        return new TextSessionRecord.Tab(
                "note.txt", "/sdcard/note.txt", "file:///sdcard/note.txt", "/root/note.txt",
                "/sdcard/a.zip", "dir/note.txt", true,
                "UTF-8", false, "GBK", true,
                true, false, true, "UTF-8", true, "draft text");
    }

    @Test
    public void mapsEveryPersistedField() {
        TextSessionRecord.Tab tab = fullTab();
        assertEquals("note.txt", tab.title);
        assertEquals("/sdcard/note.txt", tab.path);
        assertEquals("file:///sdcard/note.txt", tab.uri);
        assertEquals("/root/note.txt", tab.rootOriginal);
        assertEquals("/sdcard/a.zip", tab.zipFile);
        assertEquals("dir/note.txt", tab.zipEntry);
        assertTrue(tab.modified);
        assertEquals("UTF-8", tab.textCharset);
        assertFalse(tab.textBom);
        assertEquals("GBK", tab.readCharset);
        assertTrue(tab.readBom);
        assertTrue(tab.readOnly);
        assertFalse(tab.lightweight);
        assertTrue(tab.hasLongLine);
        assertEquals("UTF-8", tab.charset);
        assertTrue(tab.pendingArchive);
        assertEquals("draft text", tab.content);

        TextSessionRecord.Tab untitled = new TextSessionRecord.Tab(
                "Untitled", null, null, null, null, null,
                false, "UTF-8", false, null, false,
                false, true, false, null, false, "hello");
        TextSessionRecord record = new TextSessionRecord(Arrays.asList(tab, untitled), 1);
        assertEquals(2, record.tabs.size());
        assertEquals(untitled, record.tabs.get(1));
        assertEquals(1, record.currentIndex);
    }

    @Test
    public void keepsTabListImmutableAgainstCallerMutation() {
        List<TextSessionRecord.Tab> source = new ArrayList<>();
        source.add(fullTab());
        TextSessionRecord record = new TextSessionRecord(source, 0);

        source.clear();
        assertEquals(1, record.tabs.size());

        try {
            record.tabs.add(fullTab());
            fail("Expected unmodifiable tab list");
        } catch (UnsupportedOperationException expected) {
            assertEquals(1, record.tabs.size());
        }
    }

    @Test
    public void comparesRecordsAndTabsByValue() {
        TextSessionRecord.Tab first = fullTab();
        TextSessionRecord.Tab same = fullTab();
        TextSessionRecord.Tab changed = new TextSessionRecord.Tab(
                first.title, first.path, first.uri, first.rootOriginal,
                first.zipFile, first.zipEntry, false,
                first.textCharset, first.textBom, first.readCharset, first.readBom,
                first.readOnly, first.lightweight, first.hasLongLine,
                first.charset, first.pendingArchive, first.content);

        assertEquals(first, same);
        assertEquals(first.hashCode(), same.hashCode());
        assertNotEquals(first, changed);

        TextSessionRecord a = new TextSessionRecord(Arrays.asList(first, changed), 0);
        TextSessionRecord b = new TextSessionRecord(Arrays.asList(same, changed), 0);
        TextSessionRecord otherIndex = new TextSessionRecord(Arrays.asList(first, changed), 1);

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, otherIndex);
    }
}
