package io.github.abdurazaaqmohammed.domain.reader.dtocontract;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.reader.library.BookInfo;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryEntry;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryGroupBy;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryRow;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryScanResult;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryShelfFilter;
import io.github.abdurazaaqmohammed.domain.reader.library.LibrarySort;
import io.github.abdurazaaqmohammed.domain.reader.library.ReaderLibraryRepository;

/** Pure-JVM contract tests for library entry/row/scan DTOs and library enums. */
public class LibraryDtosAndEnumsContractTest {

    @Test
    public void libraryEntryDefaultsAndBookIdHandling() throws Exception {
        LibraryEntry entry = new LibraryEntry("book-123");
        assertEquals("book-123", entry.bookId);
        assertEquals("", entry.contentId);
        assertNull(entry.info);
        assertFalse(entry.favorite);
        assertEquals(ReaderLibraryRepository.SHELF_NONE, entry.shelf);
        assertEquals(0, entry.shelf);
        assertFalse(entry.removed);
        assertFalse(entry.unmerged);
        assertEquals(Collections.<String>emptyList(), entry.duplicateBookIds);
        assertEquals(0L, entry.lastOpenedAt);
        assertEquals(0, entry.readUnit);
        assertEquals(0f, entry.readFraction, 0.0f);

        try {
            entry.duplicateBookIds.add("x");
            fail("default duplicateBookIds should be immutable Collections.emptyList()");
        } catch (UnsupportedOperationException expected) {
            // Expected: default is Collections.emptyList().
        }

        LibraryEntry nullId = new LibraryEntry(null);
        assertNull(nullId.bookId);

        Field bookIdField = LibraryEntry.class.getField("bookId");
        assertTrue(Modifier.isFinal(bookIdField.getModifiers()));
    }

    @Test
    public void libraryEntryMutableFieldsCanBeReassigned() {
        LibraryEntry entry = new LibraryEntry("b1");
        BookInfo info = new BookInfo("p", "t", "a", "s", 1f, "PDF", 10L, 20L, 3);
        List<String> duplicates = new ArrayList<>(Arrays.asList("b2", "b3"));

        entry.contentId = "content-1";
        entry.info = info;
        entry.favorite = true;
        entry.shelf = ReaderLibraryRepository.SHELF_TO_READ;
        entry.removed = true;
        entry.unmerged = true;
        entry.duplicateBookIds = duplicates;
        entry.lastOpenedAt = 555L;
        entry.readUnit = 7;
        entry.readFraction = 0.33f;

        assertEquals("content-1", entry.contentId);
        assertSame(info, entry.info);
        assertTrue(entry.favorite);
        assertEquals(1, entry.shelf);
        assertEquals(ReaderLibraryRepository.SHELF_TO_READ, entry.shelf);
        assertTrue(entry.removed);
        assertTrue(entry.unmerged);
        assertSame(duplicates, entry.duplicateBookIds);
        assertEquals(555L, entry.lastOpenedAt);
        assertEquals(7, entry.readUnit);
        assertEquals(0.33f, entry.readFraction, 0.0f);
        assertEquals(2, ReaderLibraryRepository.SHELF_READ);
    }

    @Test
    public void libraryRowIsHeaderDependsOnlyOnNullEntry() {
        LibraryEntry entry = new LibraryEntry("b1");

        LibraryRow header = new LibraryRow("Author A", null);
        assertTrue(header.isHeader());
        assertEquals("Author A", header.header);
        assertNull(header.entry);

        LibraryRow emptyHeader = new LibraryRow("", null);
        assertTrue(emptyHeader.isHeader());
        assertEquals("", emptyHeader.header);

        LibraryRow nullHeaderNullEntry = new LibraryRow(null, null);
        assertTrue(nullHeaderNullEntry.isHeader());
        assertNull(nullHeaderNullEntry.header);

        LibraryRow bookRow = new LibraryRow("Author A", entry);
        assertFalse(bookRow.isHeader());
        assertEquals("Author A", bookRow.header);
        assertSame(entry, bookRow.entry);

        LibraryRow nullHeaderWithEntry = new LibraryRow(null, entry);
        assertFalse(nullHeaderWithEntry.isHeader());
        assertNull(nullHeaderWithEntry.header);
        assertSame(entry, nullHeaderWithEntry.entry);
    }

    @Test
    public void libraryScanResultDefaultAndNullListProduceMutableEmptyCopy() {
        LibraryScanResult defaultResult = new LibraryScanResult();
        assertEquals(0, defaultResult.skippedFiles);
        assertTrue(defaultResult.entries.isEmpty());

        LibraryEntry e = new LibraryEntry("b");
        defaultResult.entries.add(e);
        assertEquals(1, defaultResult.entries.size());

        LibraryScanResult nullResult = new LibraryScanResult(null, 4);
        assertTrue(nullResult.entries.isEmpty());
        assertEquals(4, nullResult.skippedFiles);
        nullResult.entries.add(e);
        assertEquals(1, nullResult.entries.size());
    }

    @Test
    public void libraryScanResultDefensivelyCopiesSourceListButKeepsElements() {
        LibraryEntry e1 = new LibraryEntry("b1");
        LibraryEntry e2 = new LibraryEntry("b2");
        List<LibraryEntry> source = new ArrayList<>(Arrays.asList(e1, e2));

        LibraryScanResult result = new LibraryScanResult(source, 7);
        assertNotSame(source, result.entries);
        assertEquals(2, result.entries.size());
        assertSame(e1, result.entries.get(0));
        assertSame(e2, result.entries.get(1));
        assertEquals(7, result.skippedFiles);

        source.clear();
        source.add(new LibraryEntry("other"));
        assertEquals(2, result.entries.size());
        assertSame(e1, result.entries.get(0));

        result.entries.remove(0);
        assertEquals(1, source.size());
        assertEquals("other", source.get(0).bookId);
        assertEquals(1, result.entries.size());
        assertSame(e2, result.entries.get(0));
    }

    @Test
    public void libraryEnumsMatchDeclaredOrderAndCount() {
        assertEnumOrder(LibrarySort.values(), new String[]{
                "TITLE", "AUTHOR", "RECENT", "FORMAT", "SIZE"
        });
        assertEnumOrder(LibraryGroupBy.values(), new String[]{
                "NONE", "AUTHOR", "SERIES", "FORMAT"
        });
        assertEnumOrder(LibraryShelfFilter.values(), new String[]{
                "ALL", "FAVORITES", "TO_READ", "READ"
        });
    }

    @Test
    public void libraryEnumValueOfRoundTrips() {
        for (LibrarySort value : LibrarySort.values()) {
            assertSame(value, LibrarySort.valueOf(value.name()));
        }
        for (LibraryGroupBy value : LibraryGroupBy.values()) {
            assertSame(value, LibraryGroupBy.valueOf(value.name()));
        }
        for (LibraryShelfFilter value : LibraryShelfFilter.values()) {
            assertSame(value, LibraryShelfFilter.valueOf(value.name()));
        }
    }

    private static void assertEnumOrder(Enum<?>[] actual, String[] expectedNames) {
        assertEquals(expectedNames.length, actual.length);
        for (int i = 0; i < expectedNames.length; i++) {
            assertEquals(expectedNames[i], actual[i].name());
            assertEquals(i, actual[i].ordinal());
        }
    }
}
