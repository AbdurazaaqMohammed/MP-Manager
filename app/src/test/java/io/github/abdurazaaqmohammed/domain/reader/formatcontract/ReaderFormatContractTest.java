package io.github.abdurazaaqmohammed.domain.reader.formatcontract;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;

import org.junit.Test;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Pure JVM contract tests for {@link ReaderFormat} enum flags and string-based
 * extension/name routing. Every expectation is derived directly from
 * {@code ReaderFormat.java} (including {@link Locale#ROOT} lower-casing, dotfile
 * handling in {@code extensionOf}, and TXT exclusion in direct reader routing).
 */
public class ReaderFormatContractTest {

    private static final String[] ALL_TOKENS = {
            "pdf", "epub", "txt", "fb2", "docx", "xlsx", "pptx", "odt", "rtf",
            "mobi", "azw", "azw3", "azw4", "cbz", "cbr", "cb7", "djvu", "djv"
    };

    @Test
    public void enumDeclaresExactThirteenConstantsInSourceOrder() {
        ReaderFormat[] expected = {
                ReaderFormat.PDF, ReaderFormat.EPUB, ReaderFormat.TXT, ReaderFormat.FB2,
                ReaderFormat.DOCX, ReaderFormat.ODT, ReaderFormat.RTF, ReaderFormat.MOBI,
                ReaderFormat.CBZ, ReaderFormat.CBR, ReaderFormat.DJVU, ReaderFormat.XLSX,
                ReaderFormat.PPTX
        };
        assertEquals(13, ReaderFormat.values().length);
        assertEquals(13, new HashSet<>(java.util.Arrays.asList(ReaderFormat.values())).size());
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], ReaderFormat.values()[i]);
            assertEquals(expected[i].name(), expected[i].toString());
            assertEquals(expected[i], ReaderFormat.valueOf(expected[i].name()));
        }
    }

    @Test
    public void needsEnginePackIsTrueOnlyForDjvuAcrossAllThirteen() {
        assertTrue(ReaderFormat.DJVU.needsEnginePack);
        assertFalse(ReaderFormat.PDF.needsEnginePack);
        assertFalse(ReaderFormat.EPUB.needsEnginePack);
        assertFalse(ReaderFormat.TXT.needsEnginePack);
        assertFalse(ReaderFormat.FB2.needsEnginePack);
        assertFalse(ReaderFormat.DOCX.needsEnginePack);
        assertFalse(ReaderFormat.ODT.needsEnginePack);
        assertFalse(ReaderFormat.RTF.needsEnginePack);
        assertFalse(ReaderFormat.MOBI.needsEnginePack);
        assertFalse(ReaderFormat.CBZ.needsEnginePack);
        assertFalse(ReaderFormat.CBR.needsEnginePack);
        assertFalse(ReaderFormat.XLSX.needsEnginePack);
        assertFalse(ReaderFormat.PPTX.needsEnginePack);

        for (ReaderFormat format : ReaderFormat.values()) {
            assertEquals(format.name(), format == ReaderFormat.DJVU, format.needsEnginePack);
        }
    }

    @Test
    public void isFixedPageMatchesPdfCbzCbrDjvuAndFalseForOtherNine() {
        assertTrue(ReaderFormat.PDF.isFixedPage());
        assertTrue(ReaderFormat.CBZ.isFixedPage());
        assertTrue(ReaderFormat.CBR.isFixedPage());
        assertTrue(ReaderFormat.DJVU.isFixedPage());

        assertFalse(ReaderFormat.EPUB.isFixedPage());
        assertFalse(ReaderFormat.TXT.isFixedPage());
        assertFalse(ReaderFormat.FB2.isFixedPage());
        assertFalse(ReaderFormat.DOCX.isFixedPage());
        assertFalse(ReaderFormat.ODT.isFixedPage());
        assertFalse(ReaderFormat.RTF.isFixedPage());
        assertFalse(ReaderFormat.MOBI.isFixedPage());
        assertFalse(ReaderFormat.XLSX.isFixedPage());
        assertFalse(ReaderFormat.PPTX.isFixedPage());

        Set<ReaderFormat> fixed = new HashSet<>(java.util.Arrays.asList(
                ReaderFormat.PDF, ReaderFormat.CBZ, ReaderFormat.CBR, ReaderFormat.DJVU));
        int fixedCount = 0;
        for (ReaderFormat format : ReaderFormat.values()) {
            assertEquals(format.name(), fixed.contains(format), format.isFixedPage());
            if (format.isFixedPage()) fixedCount++;
        }
        assertEquals(4, fixedCount);
    }

    @Test
    public void isOfficeFormatMatchesDocxXlsxPptxOnly() {
        // ReaderFormat exposes isFixedPage() and isOfficeFormat() (no isReflowable()).
        assertTrue(ReaderFormat.DOCX.isOfficeFormat());
        assertTrue(ReaderFormat.XLSX.isOfficeFormat());
        assertTrue(ReaderFormat.PPTX.isOfficeFormat());

        assertFalse(ReaderFormat.PDF.isOfficeFormat());
        assertFalse(ReaderFormat.EPUB.isOfficeFormat());
        assertFalse(ReaderFormat.TXT.isOfficeFormat());
        assertFalse(ReaderFormat.FB2.isOfficeFormat());
        assertFalse(ReaderFormat.ODT.isOfficeFormat());
        assertFalse(ReaderFormat.RTF.isOfficeFormat());
        assertFalse(ReaderFormat.MOBI.isOfficeFormat());
        assertFalse(ReaderFormat.CBZ.isOfficeFormat());
        assertFalse(ReaderFormat.CBR.isOfficeFormat());
        assertFalse(ReaderFormat.DJVU.isOfficeFormat());

        Set<ReaderFormat> office = new HashSet<>(java.util.Arrays.asList(
                ReaderFormat.DOCX, ReaderFormat.XLSX, ReaderFormat.PPTX));
        for (ReaderFormat format : ReaderFormat.values()) {
            assertEquals(format.name(), office.contains(format), format.isOfficeFormat());
        }
    }

    @Test
    public void fromExtensionMapsAllEighteenTokensInAnyCase() {
        Object[][] cases = {
                {"pdf", ReaderFormat.PDF},
                {"epub", ReaderFormat.EPUB},
                {"txt", ReaderFormat.TXT},
                {"fb2", ReaderFormat.FB2},
                {"docx", ReaderFormat.DOCX},
                {"xlsx", ReaderFormat.XLSX},
                {"pptx", ReaderFormat.PPTX},
                {"odt", ReaderFormat.ODT},
                {"rtf", ReaderFormat.RTF},
                {"mobi", ReaderFormat.MOBI},
                {"azw", ReaderFormat.MOBI},
                {"azw3", ReaderFormat.MOBI},
                {"azw4", ReaderFormat.MOBI},
                {"cbz", ReaderFormat.CBZ},
                {"cbr", ReaderFormat.CBR},
                {"cb7", ReaderFormat.CBR},
                {"djvu", ReaderFormat.DJVU},
                {"djv", ReaderFormat.DJVU}
        };
        for (Object[] row : cases) {
            String token = (String) row[0];
            ReaderFormat expected = (ReaderFormat) row[1];
            assertEquals(token, expected, ReaderFormat.fromExtension(token));
            assertEquals(token.toUpperCase(Locale.ROOT), expected,
                    ReaderFormat.fromExtension(token.toUpperCase(Locale.ROOT)));
            StringBuilder mixed = new StringBuilder(token);
            for (int i = 0; i < mixed.length(); i += 2) {
                mixed.setCharAt(i, Character.toUpperCase(mixed.charAt(i)));
            }
            assertEquals(mixed.toString(), expected, ReaderFormat.fromExtension(mixed.toString()));
        }
    }

    @Test
    public void fromExtensionDoesNotStripLeadingDotOrTrimWhitespace() {
        assertNull(ReaderFormat.fromExtension(null));
        assertNull(ReaderFormat.fromExtension(""));
        assertNull(ReaderFormat.fromExtension("."));
        assertNull(ReaderFormat.fromExtension(".pdf"));
        assertNull(ReaderFormat.fromExtension(".epub"));
        assertNull(ReaderFormat.fromExtension(" pdf"));
        assertNull(ReaderFormat.fromExtension("pdf "));
        assertNull(ReaderFormat.fromExtension("pdf\n"));
        // "zip" is deliberately not a ReaderFormat token; zip is sniffed by content.
        assertNull(ReaderFormat.fromExtension("zip"));
        assertNull(ReaderFormat.fromExtension("ZIP"));
        assertNull(ReaderFormat.fromExtension("doc"));
        assertNull(ReaderFormat.fromExtension("xls"));
        assertNull(ReaderFormat.fromExtension("ppt"));
        assertNull(ReaderFormat.fromExtension("epub3"));
        assertNull(ReaderFormat.fromExtension("kfx"));
        assertNull(ReaderFormat.fromExtension("azw2"));
        assertNull(ReaderFormat.fromExtension("cbt"));
        assertNull(ReaderFormat.fromExtension("cbz.zip"));
    }

    @Test
    public void extensionOfHandlesPathsDotfilesAndMultipleDots() {
        assertEquals("", ReaderFormat.extensionOf(null));
        assertEquals("", ReaderFormat.extensionOf(""));
        assertEquals("", ReaderFormat.extensionOf("README"));
        assertEquals("", ReaderFormat.extensionOf(".gitignore"));
        assertEquals("", ReaderFormat.extensionOf("."));
        assertEquals("", ReaderFormat.extensionOf(".."));
        assertEquals("epub", ReaderFormat.extensionOf(".hidden.epub"));
        assertEquals("gz", ReaderFormat.extensionOf("archive.tar.gz"));
        assertEquals("", ReaderFormat.extensionOf("book."));
        assertEquals("pdf", ReaderFormat.extensionOf("Book.PDF"));
        assertEquals("epub", ReaderFormat.extensionOf("a/b/Book.EPUB"));
        assertEquals("djvu", ReaderFormat.extensionOf("a\\b\\Book.DjVu"));
        assertEquals("mobi", ReaderFormat.extensionOf("a/b\\c\\BOOK.MOBI"));
        // Dots in directory components never count as the basename extension.
        assertEquals("", ReaderFormat.extensionOf("dir.pdf/README"));
        assertEquals("", ReaderFormat.extensionOf("dir.pdf\\README"));
        assertEquals("", ReaderFormat.extensionOf("dir.with.dots/sub/file"));
        assertEquals("", ReaderFormat.extensionOf("dir.with.dots/"));
        assertEquals("fb2", ReaderFormat.extensionOf("dir.fb2/a.b/file.FB2"));
        assertEquals("zip", ReaderFormat.extensionOf("Story.FB2.ZIP"));
    }

    @Test
    public void isDirectReaderExtMatchesEveryMappedFormatExceptTxt() {
        for (String token : ALL_TOKENS) {
            ReaderFormat mapped = ReaderFormat.fromExtension(token);
            boolean expected = mapped != null && mapped != ReaderFormat.TXT;
            assertEquals(token, expected, ReaderFormat.isDirectReaderExt(token));
            assertEquals(token, expected, ReaderFormat.isDirectReaderExt(token.toUpperCase(Locale.ROOT)));
        }
        assertFalse(ReaderFormat.isDirectReaderExt("txt"));
        assertFalse(ReaderFormat.isDirectReaderExt("TXT"));
        assertFalse(ReaderFormat.isDirectReaderExt(null));
        assertFalse(ReaderFormat.isDirectReaderExt(""));
        assertFalse(ReaderFormat.isDirectReaderExt(".pdf"));
        assertFalse(ReaderFormat.isDirectReaderExt("zip"));
        assertFalse(ReaderFormat.isDirectReaderExt("unknown"));
    }

    @Test
    public void isDirectReaderNameCoversSupportedSuffixesAndRejectsTxtAndUnknown() {
        String[] directNames = {
                "book.pdf", "BOOK.PDF", "book.ePuB", "book.Fb2", "book.DOCX", "book.OdT",
                "book.RTF", "book.mobi", "book.AZW", "book.azw3", "book.AZW4", "book.cbz",
                "book.CBR", "book.Cb7", "book.DJVU", "book.djv", "book.xlsx", "BOOK.PPTX",
                "/storage/emulated/0/Books/Novel.PdF", "C:\\Books\\Novel.MOBI",
                "dir.txt/story.pdf"
        };
        for (String name : directNames) {
            assertTrue(name, ReaderFormat.isDirectReaderName(name));
        }

        String[] rejected = {
                "", "README", ".pdf", ".epub", "story.txt", "STORY.TXT", "story.TXT",
                "archive.zip", "book.fb2.zip.tmp", "book.pdf.bak", "book.doc", "book.xls",
                "book.ppt", "book.jpg", "book.fb2.rar", "dir.pdf/file", "dir.epub\\file",
                "trailing.", "story.mobi."
        };
        for (String name : rejected) {
            assertFalse(name, ReaderFormat.isDirectReaderName(name));
        }
        assertFalse(ReaderFormat.isDirectReaderName(null));
    }

    @Test
    public void isDirectReaderNameCompoundZipSuffixUsesRawEndsWith() {
        assertTrue(ReaderFormat.isDirectReaderName("tale.fb2.zip"));
        assertTrue(ReaderFormat.isDirectReaderName("TALE.FB2.ZIP"));
        assertTrue(ReaderFormat.isDirectReaderName("dir.fb2.zip"));
        // endsWith(".fb2.zip") matches even a bare dot-prefixed string.
        assertTrue(ReaderFormat.isDirectReaderName(".fb2.zip"));
        assertTrue(ReaderFormat.isDirectReaderName("report.xlsx.zip"));
        assertTrue(ReaderFormat.isDirectReaderName("REPORT.XLSX.ZIP"));
        assertTrue(ReaderFormat.isDirectReaderName(".xlsx.zip"));
        assertTrue(ReaderFormat.isDirectReaderName("slides.pptx.zip"));
        assertTrue(ReaderFormat.isDirectReaderName(".pptx.zip"));

        // Without a preceding dot before the stem, endsWith(".<stem>.zip") fails
        // and extensionOf yields "zip", which is not a direct reader extension.
        assertFalse(ReaderFormat.isDirectReaderName("fb2.zip"));
        assertFalse(ReaderFormat.isDirectReaderName("xlsx.zip"));
        assertFalse(ReaderFormat.isDirectReaderName("pptx.zip"));
        // Other compound zip names are not whitelisted.
        assertFalse(ReaderFormat.isDirectReaderName("doc.docx.zip"));
        assertFalse(ReaderFormat.isDirectReaderName("book.odt.zip"));
        assertFalse(ReaderFormat.isDirectReaderName("comic.cbz.zip"));
        assertFalse(ReaderFormat.isDirectReaderName("archive.fb2.zip.bak"));
    }

    @Test
    public void lowerCasingUsesRootLocaleEvenUnderTurkishDefaultLocale() {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            assertEquals(ReaderFormat.MOBI, ReaderFormat.fromExtension("MOBI"));
            assertEquals("mobi", ReaderFormat.extensionOf("KITAP.MOBI"));
            assertTrue(ReaderFormat.isDirectReaderName("KITAP.MOBI"));
            assertTrue(ReaderFormat.isDirectReaderName("KITAP.FB2.ZIP"));
            assertEquals(ReaderFormat.DJVU, ReaderFormat.fromExtension("DJVU"));
        } finally {
            Locale.setDefault(original);
        }
    }
}
