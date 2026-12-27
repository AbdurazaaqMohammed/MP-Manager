package io.github.abdurazaaqmohammed.domain.reader.formatcontract;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Pure JVM content-sniffing contract tests for {@link ReaderFormat#detect(File)}.
 * Uses real temporary files and real {@link java.util.zip.ZipFile}-readable
 * archives so ZIP inner-entry sniffing and signature fallback execute for real.
 */
public class ReaderFormatDetectSniffTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void detectNullReturnsNull() {
        assertNull(ReaderFormat.detect(null));
    }

    @Test
    public void detectHonoursMixedCaseExtensionsForNonZipFiles() throws Exception {
        String[] names = {
                "Book.PDF", "novel.ePuB", "notes.TxT", "story.Fb2", "report.DoCx",
                "table.XlSx", "deck.PpTx", "text.OdT", "memo.RtF", "book.MoBi",
                "book.AzW", "book.AzW3", "book.AZW4", "comic.CbZ", "comic.CbR",
                "comic.CB7", "scan.DjVu", "scan.DjV"
        };
        ReaderFormat[] expected = {
                ReaderFormat.PDF, ReaderFormat.EPUB, ReaderFormat.TXT, ReaderFormat.FB2,
                ReaderFormat.DOCX, ReaderFormat.XLSX, ReaderFormat.PPTX, ReaderFormat.ODT,
                ReaderFormat.RTF, ReaderFormat.MOBI, ReaderFormat.MOBI, ReaderFormat.MOBI,
                ReaderFormat.MOBI, ReaderFormat.CBZ, ReaderFormat.CBR, ReaderFormat.CBR,
                ReaderFormat.DJVU, ReaderFormat.DJVU
        };
        for (int i = 0; i < names.length; i++) {
            File file = writeAscii(names[i], "plain non-container payload");
            assertEquals(names[i], expected[i], ReaderFormat.detect(file));
        }
    }

    @Test
    public void detectMissingFilesResolveByClaimedExtensionOrNull() {
        // Non-zip files whose claimed byExt is non-null return byExt from the
        // early-return branch because sniffZipIfContainer returns null when the
        // file cannot be opened. Missing .fb2 also returns FB2 at the FB2 fallback.
        assertEquals(ReaderFormat.PDF,
                ReaderFormat.detect(new File(folder.getRoot(), "ghost.PDF")));
        assertEquals(ReaderFormat.EPUB,
                ReaderFormat.detect(new File(folder.getRoot(), "ghost.ePuB")));
        assertEquals(ReaderFormat.TXT,
                ReaderFormat.detect(new File(folder.getRoot(), "ghost.txt")));
        assertEquals(ReaderFormat.DOCX,
                ReaderFormat.detect(new File(folder.getRoot(), "ghost.docx")));
        assertEquals(ReaderFormat.XLSX,
                ReaderFormat.detect(new File(folder.getRoot(), "ghost.xlsx")));
        assertEquals(ReaderFormat.PPTX,
                ReaderFormat.detect(new File(folder.getRoot(), "ghost.pptx")));
        assertEquals(ReaderFormat.MOBI,
                ReaderFormat.detect(new File(folder.getRoot(), "ghost.azw4")));
        assertEquals(ReaderFormat.DJVU,
                ReaderFormat.detect(new File(folder.getRoot(), "ghost.DJV")));
        assertEquals(ReaderFormat.FB2,
                ReaderFormat.detect(new File(folder.getRoot(), "ghost.FB2")));

        // Unknown or absent extension reaches byte sniffing, which fails to open
        // and therefore returns byExt (null).
        assertNull(ReaderFormat.detect(new File(folder.getRoot(), "ghost.unknown")));
        assertNull(ReaderFormat.detect(new File(folder.getRoot(), "ghost")));
        assertNull(ReaderFormat.detect(new File(folder.getRoot(), "ghost.zip")));
    }

    @Test
    public void detectNonZipContentKeepsNonOfficeClaimedExtensionOverMagicBytes() throws Exception {
        // When byExt is non-null, non-FB2 and ext != zip, detect returns at the
        // container branch and never reaches the %PDF / AT&T fallback.
        assertEquals(ReaderFormat.EPUB, ReaderFormat.detect(writeAscii("lying.epub", "%PDF-1.7\nbody")));
        assertEquals(ReaderFormat.TXT, ReaderFormat.detect(writeAscii("lying.txt", "%PDF-1.7\nbody")));
        assertEquals(ReaderFormat.MOBI, ReaderFormat.detect(writeAscii("lying.azw", "%PDF-1.4")));
        assertEquals(ReaderFormat.CBZ, ReaderFormat.detect(writeAscii("lying.cbz", "AT&T" + "djvu-data")));
        assertEquals(ReaderFormat.CBR, ReaderFormat.detect(writeAscii("lying.cbr", "%PDF-1.5")));
        assertEquals(ReaderFormat.ODT, ReaderFormat.detect(writeAscii("lying.odt", "AT&T" + "1234")));
        // Plain non-zip .docx also keeps its claimed extension.
        assertEquals(ReaderFormat.DOCX, ReaderFormat.detect(writeAscii("plain.docx", "not a zip at all")));
    }

    @Test
    public void detectZipContainersOnlyReSniffOfficeClaimsForZipLikeFiles() throws Exception {
        // sniffZipIfContainer returns null for non-office claims even when the
        // file really is a ZIP, so EPUB/CBZ/CBR claims win over inner office parts.
        assertEquals(ReaderFormat.CBZ, ReaderFormat.detect(writeZip("comic.cbz",
                "word/document.xml", "<w:document/>")));
        assertEquals(ReaderFormat.EPUB, ReaderFormat.detect(writeZip("novel.epub",
                "xl/workbook.xml", "<workbook/>")));
        assertEquals(ReaderFormat.CBR, ReaderFormat.detect(writeZip("comic.cbr",
                "ppt/presentation.xml", "<p:presentation/>")));

        // Office claims do re-scan real ZIPs and content wins over the claim.
        assertEquals(ReaderFormat.XLSX, ReaderFormat.detect(writeZip("deck.pptx",
                "xl/workbook.xml", "<workbook/>")));
        assertEquals(ReaderFormat.PPTX, ReaderFormat.detect(writeZip("doc.docx",
                "ppt/presentation.xml", "<p:presentation/>")));
        assertEquals(ReaderFormat.DOCX, ReaderFormat.detect(writeZip("table.xlsx",
                "word/document.xml", "<w:document/>")));
        assertEquals(ReaderFormat.EPUB, ReaderFormat.detect(writeZip("table2.xlsx",
                "mimetype", "application/epub+zip")));
        assertEquals(ReaderFormat.FB2, ReaderFormat.detect(writeZip("table3.xlsx",
                "story.fb2", "<FictionBook/>")));
        assertEquals(ReaderFormat.CBZ, ReaderFormat.detect(writeZip("deck2.pptx",
                "img/cover.png", "fake-image-bytes")));
    }

    @Test
    public void detectOfficeClaimFallsBackToClaimWhenZipHasNoMarkersOrIsBroken() throws Exception {
        // Valid empty ZIP starts with PK\x05\x06 (head[2] == 5 passes zipLike),
        // sniffZip finds no markers and returns null, so claimed XLSX is kept.
        assertEquals(ReaderFormat.XLSX, ReaderFormat.detect(writeZip("empty.xlsx")));
        // Non-office zip content also falls back to claimed XLSX (txt is not an image).
        assertEquals(ReaderFormat.XLSX, ReaderFormat.detect(writeZip("notes.xlsx",
                "readme.txt", "hello")));
        // zipLike only checks PK and third byte in {3,5,7}; corrupt bodies fail
        // ZipFile opening inside sniffZip, returning null -> claimed format.
        assertEquals(ReaderFormat.DOCX, ReaderFormat.detect(writeBytes("broken.docx",
                new byte[] {'P', 'K', 3, 4, 9, 9, 9, 9})));
        assertEquals(ReaderFormat.PPTX, ReaderFormat.detect(writeBytes("broken.pptx",
                new byte[] {'P', 'K', 7, 8, 9, 9, 9, 9})));
        // head[2] == 4 is not zipLike; still falls back to claimed DOCX.
        assertEquals(ReaderFormat.DOCX, ReaderFormat.detect(writeBytes("notzipheader.docx",
                new byte[] {'P', 'K', 4, 3, 9, 9, 9, 9})));
    }

    @Test
    public void detectFb2AndZipExtensionsFollowDedicatedBranches() throws Exception {
        // Plain non-zip .fb2 returns FB2 at the byExt == FB2 fallback.
        assertEquals(ReaderFormat.FB2, ReaderFormat.detect(writeAscii("plain.fb2",
                "<?xml version=\"1.0\"?><FictionBook/>")));
        // .fb2 never reaches signature fallback even if bytes start with %PDF.
        assertEquals(ReaderFormat.FB2, ReaderFormat.detect(writeAscii("magic.fb2", "%PDF-1.4\n")));
        // .fb2 that actually is a ZIP returns non-null sniffZip result first.
        assertEquals(ReaderFormat.DOCX, ReaderFormat.detect(writeZip("wrapped.fb2",
                "word/document.xml", "<w:document/>")));

        // Compound .fb2.zip has extensionOf == "zip", so byExt is null: an archive
        // with no recognizable inner markers returns null, NOT FB2.
        assertNull(ReaderFormat.detect(writeZip("empty.fb2.zip", "readme.txt", "nothing")));
        assertEquals(ReaderFormat.FB2, ReaderFormat.detect(writeZip("real.fb2.zip",
                "OEBPS/Story.FB2", "<FictionBook/>")));

        // Plain .zip with non-ZIP body falls through to signature fallback, then null.
        assertNull(ReaderFormat.detect(writeAscii("random.zip", "not a zip and not a pdf")));
        assertEquals(ReaderFormat.PDF, ReaderFormat.detect(writeAscii("pdf-in-zip-name.zip", "%PDF-1.5\n")));
        assertEquals(ReaderFormat.DJVU, ReaderFormat.detect(writeAscii("djvu-in-zip-name.zip", "AT&T12345678")));

        // ZIP holding only images resolves to CBZ even under .zip or .fb2.zip names.
        assertEquals(ReaderFormat.CBZ, ReaderFormat.detect(writeZip("photos.zip",
                "a.jpeg", "x", "b.webp", "y")));
        assertEquals(ReaderFormat.CBZ, ReaderFormat.detect(writeZip("photos.fb2.zip",
                "cover.bmp", "z")));

        // Directory entries are skipped before the .fb2 suffix check in pass one.
        assertNull(ReaderFormat.detect(writeDirOnlyZip("dir-only.zip", "folder.fb2/")));
    }

    @Test
    public void detectUnknownAndMissingExtensionsSniffZipThenSignatureBytes() throws Exception {
        assertEquals(ReaderFormat.DOCX, ReaderFormat.detect(writeZip("no_extension_docx",
                "word/document.xml", "<w:document/>")));
        assertEquals(ReaderFormat.PPTX, ReaderFormat.detect(writeZip("renamed.bin",
                "ppt/presentation.xml", "<p/>")));
        assertEquals(ReaderFormat.EPUB, ReaderFormat.detect(writeZip("archive.unknownext",
                "mimetype", "application/epub+zip")));

        // Dotfiles like ".pdf" have dot == 0 in extensionOf -> ext "" -> byExt null.
        assertEquals(ReaderFormat.PDF, ReaderFormat.detect(writeAscii(".pdf", "%PDF-1.6\n")));
        assertNull(ReaderFormat.detect(writeAscii("dotfile-dir/.pdf", "plain text")));

        // Minimum %PDF length is 4 bytes (n >= 4), anchored at offset 0.
        assertEquals(ReaderFormat.PDF, ReaderFormat.detect(writeAscii("exact-four.dat", "%PDF")));
        assertEquals(ReaderFormat.PDF, ReaderFormat.detect(writeAscii("dotted-dir/sub/Book", "%PDF-1.7")));
        assertNull(ReaderFormat.detect(writeAscii("three-bytes.dat", "%PD")));
        assertNull(ReaderFormat.detect(writeAscii("leading-space.dat", " %PDF-1.7")));

        // DJVU signature checks head[0..3] == AT&T but requires n >= 8 bytes read.
        assertEquals(ReaderFormat.DJVU, ReaderFormat.detect(writeAscii("exact-eight.dat", "AT&T1234")));
        assertNull(ReaderFormat.detect(writeAscii("seven-bytes.dat", "AT&T123")));
        assertEquals(ReaderFormat.DJVU, ReaderFormat.detect(writeAscii("long-head.dat",
                "AT&T" + "01234567890123456789")));
        assertNull(ReaderFormat.detect(writeAscii("wrong-offset.dat", " AT&T123456")));
        assertNull(ReaderFormat.detect(writeAscii("random.dat", "GIF89a-not-reader-format")));

        // PK\x03\x04 garbage that is neither ZIP nor %PDF/AT&T returns null.
        assertNull(ReaderFormat.detect(writeBytes("pk-garbage.bin",
                new byte[] {'P', 'K', 3, 4, 0, 0, 0, 0})));
        // Directories cannot be opened as ZipFile or FileInputStream -> null.
        assertNull(ReaderFormat.detect(folder.newFolder("folder.dat")));
    }

    @Test
    public void sniffZipEntryNameAndMimetypeRulesFollowSource() throws Exception {
        // mimetype entry content is trimmed before startsWith("application/epub+zip").
        assertEquals(ReaderFormat.EPUB, ReaderFormat.detect(writeZip("ws.zip",
                "mimetype", "\n  application/epub+zip \r\n")));
        // Entry match is name.endsWith("mimetype"), not exact root equality.
        assertEquals(ReaderFormat.EPUB, ReaderFormat.detect(writeZip("nested-mime.zip",
                "META-INF/mimetype", "application/epub+zip")));

        // readUpTo(in, 64) caps mimetype payload at 64 bytes before trim:
        // 44 leading spaces + 20-char MIME = 64 bytes (fits); 45 spaces truncates.
        StringBuilder fortyFour = new StringBuilder();
        for (int i = 0; i < 44; i++) fortyFour.append(' ');
        fortyFour.append("application/epub+zip");
        assertEquals(ReaderFormat.EPUB, ReaderFormat.detect(writeZip("mime-64.zip",
                "mimetype", fortyFour.toString())));

        StringBuilder fortyFive = new StringBuilder();
        for (int i = 0; i < 45; i++) fortyFive.append(' ');
        fortyFive.append("application/epub+zip");
        assertNull(ReaderFormat.detect(writeZip("mime-65.zip",
                "mimetype", fortyFive.toString())));

        // Entry names are lower-cased with ROOT before equals checks.
        assertEquals(ReaderFormat.DOCX, ReaderFormat.detect(writeZip("upper-docx.zip",
                "WORD/DOCUMENT.XML", "x")));
        assertEquals(ReaderFormat.XLSX, ReaderFormat.detect(writeZip("upper-xlsx.zip",
                "XL/WORKBOOK.XML", "x")));
        assertEquals(ReaderFormat.PPTX, ReaderFormat.detect(writeZip("upper-pptx.zip",
                "PPT/PRESENTATION.XML", "x")));
        assertEquals(ReaderFormat.ODT, ReaderFormat.detect(writeZip("upper-odt.zip",
                "Content.XML", "x", "META-INF/MANIFEST.XML", "y")));

        // Exact root names required: sub/word/document.xml and sub/content.xml do not match.
        assertNull(ReaderFormat.detect(writeZip("nested-only.zip",
                "sub/word/document.xml", "x", "sub/content.xml", "y", "META-INF/manifest.xml", "z")));

        // Non-EPUB mimetype (ODF) does not block ODT detection via content + manifest.
        assertEquals(ReaderFormat.ODT, ReaderFormat.detect(writeZip("real-odt.zip",
                "mimetype", "application/vnd.oasis.opendocument.text",
                "content.xml", "<office/>",
                "META-INF/manifest.xml", "<manifest/>")));
    }

    @Test
    public void sniffZipPostLoopPriorityIsOdtThenFb2ThenCbz() throws Exception {
        // ODT check runs after pass one and beats fb2Entry and hasImage.
        assertEquals(ReaderFormat.ODT, ReaderFormat.detect(writeZip("odt-priority.zip",
                "novel.fb2", "<FictionBook/>",
                "cover.png", "img",
                "content.xml", "<office/>",
                "META-INF/manifest.xml", "<manifest/>")));

        // fb2Entry (remembered, case-insensitive .fb2 suffix) beats hasImage.
        assertEquals(ReaderFormat.FB2, ReaderFormat.detect(writeZip("fb2-over-cbz.zip",
                "cover.jpg", "img",
                "book.FB2", "<FictionBook/>")));

        // Immediate-return markers in pass one are order-dependent on central directory.
        assertEquals(ReaderFormat.DOCX, ReaderFormat.detect(writeZip("docx-first.zip",
                "word/document.xml", "d", "xl/workbook.xml", "x")));
        assertEquals(ReaderFormat.XLSX, ReaderFormat.detect(writeZip("xlsx-first.zip",
                "xl/workbook.xml", "x", "word/document.xml", "d")));
        assertEquals(ReaderFormat.DOCX, ReaderFormat.detect(writeZip("docx-before-mime.zip",
                "word/document.xml", "d", "mimetype", "application/epub+zip")));
        assertEquals(ReaderFormat.EPUB, ReaderFormat.detect(writeZip("mime-before-docx.zip",
                "mimetype", "application/epub+zip", "word/document.xml", "d")));
    }

    @Test
    public void sniffZipRecognizesOnlyTheSixImageSuffixesForCbz() throws Exception {
        String[] imageExts = {".jpg", ".jpeg", ".png", ".gif", ".webp", ".bmp"};
        for (String ext : imageExts) {
            assertEquals(ext, ReaderFormat.CBZ, ReaderFormat.detect(writeZip("single-image.zip",
                    "pages/001" + ext.toUpperCase(java.util.Locale.ROOT), "bytes")));
        }
        assertNull(ReaderFormat.detect(writeZip("vector-only.zip",
                "pic.svg", "<svg/>", "scan.tiff", "t", "scan.tif", "t")));
    }

    @Test
    public void sniffZipPassOneStopsAfter512EntriesWhilePassTwoDoesNot() throws Exception {
        // count++ < 512 processes entries 1..512 in pass one only.
        assertEquals(ReaderFormat.DOCX, ReaderFormat.detect(zipWithPaddingBeforeEntry(
                "at-cap.bin", 511, "word/document.xml", "<w:document/>")));

        // Marker entry #513 is beyond pass one's 512-entry scan and is not an ODT/FB2
        // or image name in pass two, so sniffZip returns null and detect returns null.
        assertNull(ReaderFormat.detect(zipWithPaddingBeforeEntry(
                "past-cap-docx.bin", 512, "word/document.xml", "<w:document/>")));

        // Pass two (content.xml/manifest/image) has NO 512 cap: an image at #513 is
        // still found as CBZ, and content.xml at #513 still pairs with manifest.
        assertEquals(ReaderFormat.CBZ, ReaderFormat.detect(zipWithPaddingBeforeEntry(
                "past-cap-image.bin", 512, "late.PNG", "img")));

        File odtPastCap = zipWithPaddingBeforeEntries("past-cap-odt.zip", 512,
                "content.xml", "META-INF/manifest.xml");
        assertEquals(ReaderFormat.ODT, ReaderFormat.detect(odtPastCap));
    }

    private File zipWithPaddingBeforeEntry(String fileName, int paddingCount,
                                           String lastEntryName, String lastEntryContent) throws IOException {
        File file = new File(folder.getRoot(), fileName);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            writePaddingEntries(zip, paddingCount);
            zip.putNextEntry(new ZipEntry(lastEntryName));
            zip.write(lastEntryContent.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return file;
    }

    private File zipWithPaddingBeforeEntries(String fileName, int paddingCount,
                                             String... lastEntryNames) throws IOException {
        File file = new File(folder.getRoot(), fileName);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            writePaddingEntries(zip, paddingCount);
            for (String entryName : lastEntryNames) {
                zip.putNextEntry(new ZipEntry(entryName));
                zip.write("<x/>".getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return file;
    }

    private static void writePaddingEntries(ZipOutputStream zip, int count) throws IOException {
        for (int i = 0; i < count; i++) {
            zip.putNextEntry(new ZipEntry(String.format(java.util.Locale.ROOT, "pad/%04d.txt", i)));
            zip.write(1);
            zip.closeEntry();
        }
    }

    private File writeAscii(String name, String text) throws IOException {
        return writeBytes(name, text.getBytes(StandardCharsets.UTF_8));
    }

    private File writeBytes(String name, byte[] bytes) throws IOException {
        File file = new File(folder.getRoot(), name);
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
        }
        return file;
    }

    private File writeZip(String name, String... nameContentPairs) throws IOException {
        if (nameContentPairs.length % 2 != 0) {
            throw new IllegalArgumentException("Expected alternating entry names and contents");
        }
        File file = new File(folder.getRoot(), name);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            for (int i = 0; i < nameContentPairs.length; i += 2) {
                zip.putNextEntry(new ZipEntry(nameContentPairs[i]));
                zip.write(nameContentPairs[i + 1].getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return file;
    }

    private File writeDirOnlyZip(String name, String dirEntryName) throws IOException {
        File file = new File(folder.getRoot(), name);
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(file))) {
            zip.putNextEntry(new ZipEntry(dirEntryName));
            zip.closeEntry();
        }
        return file;
    }
}
