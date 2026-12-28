package io.github.abdurazaaqmohammed.domain.reader.prefscontract;

import static org.junit.Assert.assertEquals;

import io.github.abdurazaaqmohammed.domain.reader.settings.PaletteColors;

import org.junit.Test;

/** Pure JVM contract tests for the {@link PaletteColors} value object. */
public class PaletteColorsContractTest {

    @Test
    public void constructorAssignsAllFiveFieldsInParameterOrder() {
        int background = 0xFFFAF7F2;
        int foreground = 0xFF1F1B16;
        int muted = 0xFF6F6459;
        int link = 0xFF1565C0;
        int selection = 0xFFFFE0B2;

        PaletteColors colors = new PaletteColors(background, foreground, muted, link, selection);

        assertEquals(background, colors.background);
        assertEquals(foreground, colors.foreground);
        assertEquals(muted, colors.muted);
        assertEquals(link, colors.link);
        assertEquals(selection, colors.selection);
    }

    @Test
    public void constructorStoresRawIntValuesWithoutTransformation() {
        PaletteColors colors = new PaletteColors(0, -1, Integer.MIN_VALUE, Integer.MAX_VALUE, 0x12345678);

        assertEquals(0, colors.background);
        assertEquals(-1, colors.foreground);
        assertEquals(Integer.MIN_VALUE, colors.muted);
        assertEquals(Integer.MAX_VALUE, colors.link);
        assertEquals(0x12345678, colors.selection);
    }
}
