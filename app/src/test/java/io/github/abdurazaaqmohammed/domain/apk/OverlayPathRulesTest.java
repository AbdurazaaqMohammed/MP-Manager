package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.apk.OverlayPathRules;

public class OverlayPathRulesTest {

    // --- baseName (original: ApkOverlayTools#baseName, line 1620) ---

    @Test
    public void baseNameNullReturnsEmpty() {
        assertEquals("", OverlayPathRules.defaultInstance.baseName(null));
    }

    @Test
    public void baseNameEmptyReturnsEmpty() {
        assertEquals("", OverlayPathRules.defaultInstance.baseName(""));
    }

    @Test
    public void baseNameNoSlashReturnsWholePath() {
        assertEquals("notes.txt", OverlayPathRules.defaultInstance.baseName("notes.txt"));
    }

    @Test
    public void baseNameRootSlashReturnsTail() {
        assertEquals("a.txt", OverlayPathRules.defaultInstance.baseName("/a.txt"));
    }

    @Test
    public void baseNameNestedPathReturnsLastSegment() {
        assertEquals("c.txt", OverlayPathRules.defaultInstance.baseName("/a/b/c.txt"));
    }

    @Test
    public void baseNameTrailingSlashReturnsEmpty() {
        assertEquals("", OverlayPathRules.defaultInstance.baseName("/a/b/"));
    }

    @Test
    public void baseNameSegmentOf24CharsStaysFull() {
        // 24 chars: a..x. Not greater than 24, so no trim.
        assertEquals("abcdefghijklmnopqrstuvwx",
                OverlayPathRules.defaultInstance.baseName("/dir/abcdefghijklmnopqrstuvwx"));
    }

    @Test
    public void baseNameSegmentOf25CharsTrimsToLast23() {
        // 25 chars: a..y. Trim keeps the last 23 chars (c..y) behind an ellipsis.
        assertEquals("\u2026" + "cdefghijklmnopqrstuvwxy",
                OverlayPathRules.defaultInstance.baseName("/dir/abcdefghijklmnopqrstuvwxy"));
    }

    // --- fontLabel (original: ApkOverlayTools#fontLabel, line 1476) ---

    @Test
    public void fontLabelNullReturnsDefault() {
        assertEquals("Font: Default", OverlayPathRules.defaultInstance.fontLabel(null));
    }

    @Test
    public void fontLabelEmptyReturnsDefault() {
        assertEquals("Font: Default", OverlayPathRules.defaultInstance.fontLabel(""));
    }

    @Test
    public void fontLabelSerif() {
        assertEquals("Font: Serif", OverlayPathRules.defaultInstance.fontLabel("serif"));
    }

    @Test
    public void fontLabelMonospace() {
        assertEquals("Font: Mono", OverlayPathRules.defaultInstance.fontLabel("monospace"));
    }

    @Test
    public void fontLabelSansSerif() {
        assertEquals("Font: Sans", OverlayPathRules.defaultInstance.fontLabel("sans-serif"));
    }

    @Test
    public void fontLabelSansSerifLight() {
        assertEquals("Font: Light", OverlayPathRules.defaultInstance.fontLabel("sans-serif-light"));
    }

    @Test
    public void fontLabelSansSerifMedium() {
        assertEquals("Font: Medium", OverlayPathRules.defaultInstance.fontLabel("sans-serif-medium"));
    }

    @Test
    public void fontLabelSansSerifBlack() {
        assertEquals("Font: Black", OverlayPathRules.defaultInstance.fontLabel("sans-serif-black"));
    }

    @Test
    public void fontLabelSansSerifCondensed() {
        assertEquals("Font: Condensed",
                OverlayPathRules.defaultInstance.fontLabel("sans-serif-condensed"));
    }

    @Test
    public void fontLabelUnknownFamilyReturnsDefault() {
        assertEquals("Font: Default", OverlayPathRules.defaultInstance.fontLabel("comic-sans"));
    }

    @Test
    public void fontLabelMatchIsCaseSensitive() {
        assertEquals("Font: Default", OverlayPathRules.defaultInstance.fontLabel("SERIF"));
    }

    // --- shortHex (original: ApkOverlayTools#shortHex, line 1285) ---

    @Test
    public void shortHexZero() {
        assertEquals("#000000", OverlayPathRules.defaultInstance.shortHex(0));
    }

    @Test
    public void shortHexRed() {
        assertEquals("#FF0000", OverlayPathRules.defaultInstance.shortHex(0x00FF0000));
    }

    @Test
    public void shortHexGreen() {
        assertEquals("#00FF00", OverlayPathRules.defaultInstance.shortHex(0x00FF00));
    }

    @Test
    public void shortHexNegativeOneMasksToWhite() {
        // -1 & 0xFFFFFF = 0xFFFFFF.
        assertEquals("#FFFFFF", OverlayPathRules.defaultInstance.shortHex(-1));
    }

    @Test
    public void shortHexDropsAlphaByte() {
        // 0x01234567 & 0xFFFFFF = 0x234567.
        assertEquals("#234567", OverlayPathRules.defaultInstance.shortHex(0x01234567));
    }

    @Test
    public void shortHexPadsToSixDigits() {
        assertEquals("#000001", OverlayPathRules.defaultInstance.shortHex(1));
    }
}
