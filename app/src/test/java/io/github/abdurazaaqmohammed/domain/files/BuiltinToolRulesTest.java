package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.abdurazaaqmohammed.domain.files.BuiltinToolRules.Action;

public class BuiltinToolRulesTest {

    private static final BuiltinToolRules RULES = BuiltinToolRules.defaultInstance;

    @Test
    public void hasOriginalAlias_differentPaths_true() {
        assertTrue(RULES.hasOriginalAlias("/a/b.txt", "/a/c.txt"));
    }

    @Test
    public void hasOriginalAlias_samePath_false() {
        assertFalse(RULES.hasOriginalAlias("/a/b.txt", "/a/b.txt"));
    }

    @Test
    public void hasOriginalAlias_nullPath_false() {
        assertFalse(RULES.hasOriginalAlias(null, "/a/b.txt"));
    }

    @Test
    public void hasOriginalAlias_nullOriginal_false() {
        assertFalse(RULES.hasOriginalAlias("/a/b.txt", null));
    }

    @Test
    public void isKnownTool_null_false() {
        assertFalse(RULES.isKnownTool(null));
    }

    @Test
    public void isKnownTool_knownIds_true() {
        assertTrue(RULES.isKnownTool("text"));
        assertTrue(RULES.isKnownTool("native_re"));
        assertTrue(RULES.isKnownTool("dex_compare"));
    }

    @Test
    public void isKnownTool_unknown_false() {
        assertFalse(RULES.isKnownTool("nope"));
    }

    @Test
    public void nullId_returnsUnknown() {
        assertEquals(Action.UNKNOWN,
                RULES.actionFor(null, false, true, false, true));
    }

    @Test
    public void unknownId_returnsUnknown() {
        assertEquals(Action.UNKNOWN,
                RULES.actionFor("nope", true, true, true, true));
    }

    @Test
    public void text_withOriginal_usesAliasEditor() {
        assertEquals(Action.EDIT_WITH_ALIAS,
                RULES.actionFor("text", true, true, false, false));
    }

    @Test
    public void text_notReady_cannotOpen() {
        assertEquals(Action.CANNOT_OPEN,
                RULES.actionFor("text", false, false, false, false));
    }

    @Test
    public void text_ready_opensEditor() {
        assertEquals(Action.OPEN_EDITOR,
                RULES.actionFor("text", false, true, false, false));
    }

    @Test
    public void hex_withOriginal_usesAliasEditor() {
        assertEquals(Action.EDIT_WITH_ALIAS,
                RULES.actionFor("hex", true, true, false, false));
    }

    @Test
    public void hex_notReady_cannotOpen() {
        assertEquals(Action.CANNOT_OPEN,
                RULES.actionFor("hex", false, false, false, false));
    }

    @Test
    public void pagedText_notReady_cannotOpen() {
        assertEquals(Action.CANNOT_OPEN,
                RULES.actionFor("paged_text", false, false, false, false));
    }

    @Test
    public void pagedText_fromArchive_opensEditor() {
        assertEquals(Action.OPEN_EDITOR,
                RULES.actionFor("paged_text", false, true, true, false));
    }

    @Test
    public void pagedText_staged_opensPagedEditor() {
        assertEquals(Action.OPEN_PAGED_EDITOR,
                RULES.actionFor("paged_text", false, true, false, false));
    }

    @Test
    public void archive_ready_opensArchive() {
        assertEquals(Action.OPEN_ARCHIVE,
                RULES.actionFor("archive", false, true, false, false));
    }

    @Test
    public void archive_notReady_cannotOpen() {
        assertEquals(Action.CANNOT_OPEN,
                RULES.actionFor("archive", false, false, false, false));
    }

    @Test
    public void image_ready_opensViewer() {
        assertEquals(Action.OPEN_IMAGE_VIEWER,
                RULES.actionFor("image", false, true, false, false));
    }

    @Test
    public void image_notReady_noop() {
        assertEquals(Action.NOOP,
                RULES.actionFor("image", false, false, false, false));
    }

    @Test
    public void imageEditor_ready_opensEditor() {
        assertEquals(Action.OPEN_IMAGE_EDITOR,
                RULES.actionFor("image_editor", false, true, false, false));
    }

    @Test
    public void media_ready_opensPlayer() {
        assertEquals(Action.OPEN_MEDIA,
                RULES.actionFor("media", false, true, false, false));
    }

    @Test
    public void apk_notReady_noop() {
        assertEquals(Action.NOOP,
                RULES.actionFor("apk", false, false, false, true));
    }

    @Test
    public void apk_valid_showsInfo() {
        assertEquals(Action.SHOW_APK_INFO,
                RULES.actionFor("apk", false, true, false, true));
    }

    @Test
    public void apk_invalid_cannotOpen() {
        assertEquals(Action.CANNOT_OPEN,
                RULES.actionFor("apk", false, true, false, false));
    }

    @Test
    public void dex_valid_opensInZip() {
        assertEquals(Action.OPEN_DEX_IN_ZIP,
                RULES.actionFor("dex", false, true, false, true));
    }

    @Test
    public void dex_invalid_opensFiles() {
        assertEquals(Action.OPEN_DEX_FILES,
                RULES.actionFor("dex", false, true, false, false));
    }

    @Test
    public void font_pdf_reader_office_html_openViewers() {
        assertEquals(Action.SHOW_FONT_PREVIEW,
                RULES.actionFor("font", false, true, false, false));
        assertEquals(Action.SHOW_PDF_PREVIEW,
                RULES.actionFor("pdf", false, true, false, false));
        assertEquals(Action.SHOW_UNIFIED_VIEWER,
                RULES.actionFor("reader", false, true, false, false));
        assertEquals(Action.SHOW_OFFICE_PREVIEW,
                RULES.actionFor("office_preview", false, true, false, false));
        assertEquals(Action.SHOW_HTML,
                RULES.actionFor("html", false, true, false, false));
    }

    @Test
    public void arsc_xml_sig_openViewers() {
        assertEquals(Action.SHOW_ARSC_OPEN_WITH,
                RULES.actionFor("arsc", false, true, false, false));
        assertEquals(Action.SHOW_XML_FUNCTIONS,
                RULES.actionFor("xml", false, true, false, false));
        assertEquals(Action.IMPORT_SIGNATURE,
                RULES.actionFor("sig", false, true, false, false));
    }

    @Test
    public void drawable_fromArchive_usesArchivePreview() {
        assertEquals(Action.SHOW_DRAWABLE_ARCHIVE_PREVIEW,
                RULES.actionFor("drawable_preview", false, true, true, false));
    }

    @Test
    public void drawable_plainFile_usesFilePreview() {
        assertEquals(Action.SHOW_DRAWABLE_FILE_PREVIEW,
                RULES.actionFor("drawable_preview", false, true, false, false));
    }

    @Test
    public void sqlite_ready_opensViewer() {
        assertEquals(Action.OPEN_SQLITE,
                RULES.actionFor("sqlite", false, true, false, false));
    }

    @Test
    public void nativeRe_valid_opens() {
        assertEquals(Action.OPEN_NATIVE,
                RULES.actionFor("native_re", false, true, false, true));
    }

    @Test
    public void nativeRe_invalid_cannotOpen() {
        assertEquals(Action.CANNOT_OPEN,
                RULES.actionFor("native_re", false, true, false, false));
    }

    @Test
    public void soEditor_valid_opens() {
        assertEquals(Action.OPEN_SO_EDITOR,
                RULES.actionFor("so_editor", false, true, false, true));
    }

    @Test
    public void boot_valid_opens() {
        assertEquals(Action.OPEN_BOOT,
                RULES.actionFor("boot", false, true, false, true));
    }

    @Test
    public void boot_invalid_cannotOpen() {
        assertEquals(Action.CANNOT_OPEN,
                RULES.actionFor("boot", false, true, false, false));
    }

    @Test
    public void classAndDexCompare_ready() {
        assertEquals(Action.OPEN_CLASS,
                RULES.actionFor("class_info", false, true, false, false));
        assertEquals(Action.COMPARE_DEX,
                RULES.actionFor("dex_compare", false, true, false, false));
    }

    @Test
    public void contentActionFor_nullAndUnknown() {
        assertEquals(Action.UNKNOWN, RULES.contentActionFor(null, true));
        assertEquals(Action.UNKNOWN, RULES.contentActionFor("text", true));
    }

    @Test
    public void contentActionFor_gatedTools() {
        assertEquals(Action.OPEN_NATIVE, RULES.contentActionFor("native_re", true));
        assertEquals(Action.OPEN_SO_EDITOR, RULES.contentActionFor("so_editor", true));
        assertEquals(Action.OPEN_BOOT, RULES.contentActionFor("boot", true));
        assertEquals(Action.SHOW_APK_INFO, RULES.contentActionFor("apk", true));
        assertEquals(Action.OPEN_DEX_IN_ZIP, RULES.contentActionFor("dex", true));
    }

    @Test
    public void contentActionFor_invalidContent() {
        assertEquals(Action.CANNOT_OPEN, RULES.contentActionFor("native_re", false));
        assertEquals(Action.CANNOT_OPEN, RULES.contentActionFor("so_editor", false));
        assertEquals(Action.CANNOT_OPEN, RULES.contentActionFor("boot", false));
        assertEquals(Action.CANNOT_OPEN, RULES.contentActionFor("apk", false));
        assertEquals(Action.OPEN_DEX_FILES, RULES.contentActionFor("dex", false));
    }

}