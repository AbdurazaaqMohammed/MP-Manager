package io.github.abdurazaaqmohammed.domain.reader.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.reader.settings.PaletteColors;
import io.github.abdu.domain.reader.settings.ReaderDisplayRules;
import io.github.abdu.domain.reader.settings.ReaderPrefs;

public class ReaderDisplayRulesImplTest {

    private final ReaderDisplayRules rules = ReaderDisplayRules.defaultInstance();

    @Test
    public void enumsMatchLegacyNamesAndOrder() {
        assertEquals("SYSTEM,DAY,NIGHT,SEPIA,CONSOLE",
                joinNames(ReaderPrefs.ThemeMode.values()));
        assertEquals("SERIF,SANS,MONOSPACE,SYSTEM",
                joinNames(ReaderPrefs.FontFamily.values()));
        assertEquals("START,JUSTIFY,CENTER",
                joinNames(ReaderPrefs.Alignment.values()));
        assertEquals("SCROLL,PAGED",
                joinNames(ReaderPrefs.PageMode.values()));
        assertEquals("WIDTH,PAGE",
                joinNames(ReaderPrefs.FitMode.values()));
        assertEquals("AUTO,PORTRAIT,LANDSCAPE",
                joinNames(ReaderPrefs.Orientation.values()));
    }

    private static String joinNames(Enum<?>[] values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(values[i].name());
            assertEquals(i, values[i].ordinal());
        }
        return sb.toString();
    }

    @Test
    public void clampBoundaries() {
        assertEquals(5, rules.clamp(1, 5, 10));
        assertEquals(10, rules.clamp(99, 5, 10));
        assertEquals(5, rules.clamp(5, 5, 10));
        assertEquals(10, rules.clamp(10, 5, 10));
        assertEquals(7, rules.clamp(7, 5, 10));
        assertEquals(3, rules.clamp(3, 3, 3));
        assertEquals(-10, rules.clamp(-50, -10, -2));
        assertEquals(-2, rules.clamp(0, -10, -2));
        assertEquals(Integer.MIN_VALUE, rules.clamp(Integer.MIN_VALUE, Integer.MIN_VALUE, 0));
        assertEquals(-10, rules.clamp(Integer.MIN_VALUE, -10, 10));
        assertEquals(Integer.MAX_VALUE, rules.clamp(Integer.MAX_VALUE, 0, Integer.MAX_VALUE));
    }

    @Test
    public void paletteColorsMatchThemeTableForAllModes() {
        for (boolean night : new boolean[]{false, true}) {
            assertPalette(rules.palette(new ReaderPrefs().withThemeMode(ReaderPrefs.ThemeMode.DAY), night),
                    0xFFFAF7F2, 0xFF1F1B16, 0xFF6F6459, 0xFF1565C0, 0xFFFFE0B2);
            assertPalette(rules.palette(new ReaderPrefs().withThemeMode(ReaderPrefs.ThemeMode.NIGHT), night),
                    0xFF000000, 0xFFE6E1E5, 0xFF9E9A9F, 0xFF8AB4F8, 0xFF4A4458);
            assertPalette(rules.palette(new ReaderPrefs().withThemeMode(ReaderPrefs.ThemeMode.SEPIA), night),
                    0xFFF3E9D2, 0xFF433422, 0xFF8A7557, 0xFF8D5A2B, 0xFFE8CF9F);
            assertPalette(rules.palette(new ReaderPrefs().withThemeMode(ReaderPrefs.ThemeMode.CONSOLE), night),
                    0xFF0B1710, 0xFFB9E7C4, 0xFF6FA37F, 0xFF7DE3A7, 0xFF1E4630);
            if (night) {
                assertPalette(rules.palette(new ReaderPrefs().withThemeMode(ReaderPrefs.ThemeMode.SYSTEM), true),
                        0xFF121212, 0xFFE6E1E5, 0xFF9E9A9F, 0xFF8AB4F8, 0xFF4A4458);
            } else {
                assertPalette(rules.palette(new ReaderPrefs().withThemeMode(ReaderPrefs.ThemeMode.SYSTEM), false),
                        0xFFFAF7F2, 0xFF1F1B16, 0xFF6F6459, 0xFF1565C0, 0xFFFFE0B2);
            }
        }
    }

    private static void assertPalette(PaletteColors p, int bg, int fg, int muted, int link, int sel) {
        assertEquals(bg, p.background);
        assertEquals(fg, p.foreground);
        assertEquals(muted, p.muted);
        assertEquals(link, p.link);
        assertEquals(sel, p.selection);
    }

    @Test
    public void cssFamilyAndHexMatchExpected() {
        assertEquals("Georgia,'Noto Serif',serif", rules.cssFamily(ReaderPrefs.FontFamily.SERIF));
        assertEquals("'Noto Sans',sans-serif", rules.cssFamily(ReaderPrefs.FontFamily.SANS));
        assertEquals("'Noto Sans Mono',monospace", rules.cssFamily(ReaderPrefs.FontFamily.MONOSPACE));
        assertEquals("system-ui,sans-serif", rules.cssFamily(ReaderPrefs.FontFamily.SYSTEM));
        assertEquals("FAF7F2", rules.hex(0xFFFAF7F2));
        assertEquals("000000", rules.hex(0x00000000));
        assertEquals("00ABCD", rules.hex(0xFF00ABCD));
    }

    @Test
    public void readingStyleMatchesExactStylesheetTemplate() {
        ReaderPrefs prefs = new ReaderPrefs()
                .withThemeMode(ReaderPrefs.ThemeMode.DAY)
                .withFontFamily(ReaderPrefs.FontFamily.SANS)
                .withFontSize(24)
                .withLineSpacingX10(17)
                .withMarginDp(30)
                .withAlignment(ReaderPrefs.Alignment.JUSTIFY)
                .withBoldText(true);
        PaletteColors palette = rules.palette(prefs, false);
        String expected = "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<style>"
                + "html,body{margin:0;padding:30px 32px 64px;background:#FAF7F2;color:#1F1B16;"
                + "font-family:'Noto Sans',sans-serif;font-size:24px;line-height:1.7;"
                + "overflow-wrap:break-word;text-align:justify;font-weight:600;max-width:100%;overflow-x:hidden;}"
                + "img,svg,video{max-width:100%!important;height:auto!important;}"
                + "div,figure,table,p{max-width:100%!important;box-sizing:border-box;}"
                + "h1,h2,h3,h4{line-height:1.3;}"
                + "a{color:#1565C0;}"
                + "blockquote{margin:1em 0;padding:0 1em;border-left:3px solid #6F6459;color:#6F6459;}"
                + "hr{border:0;border-top:1px solid #6F6459;opacity:.4;}"
                + "::selection{background:#FFE0B2;}"
                + "mark{background:#FFE0B2;color:inherit;}"
                + "</style>";
        assertEquals(expected, rules.readingStyle(prefs, palette));

        String centerNoBold = rules.readingStyle(
                prefs.withAlignment(ReaderPrefs.Alignment.CENTER).withBoldText(false), null);
        assertTrue(centerNoBold.contains("text-align:center;"));
        assertTrue(!centerNoBold.contains("font-weight:600;"));
        ReaderPrefs unchanged = prefs.withFontSize(28);
        assertNotSame(prefs, unchanged);
        assertEquals(28, unchanged.fontSize);
        assertEquals(24, prefs.fontSize);
    }
}
