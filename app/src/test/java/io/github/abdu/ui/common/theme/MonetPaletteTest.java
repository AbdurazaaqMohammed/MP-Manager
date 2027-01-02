package io.github.abdu.ui.common.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Map;
import io.github.abdu.ui.common.theme.MonetPalette;

/** Unit tests for {@link MonetPalette} token generation. */
public class MonetPaletteTest {

    private static final String[] EXPECTED_TOKENS = {
            "colorPrimary", "colorOnPrimary", "colorPrimaryContainer", "colorOnPrimaryContainer",
            "colorSecondary", "colorOnSecondary", "colorSecondaryContainer", "colorOnSecondaryContainer",
            "colorTertiary", "colorOnTertiary", "colorTertiaryContainer", "colorOnTertiaryContainer",
            "colorError", "colorOnError", "colorErrorContainer", "colorOnErrorContainer",
            "colorSurfaceInverse", "colorOnSurfaceInverse", "colorPrimaryInverse",
            "colorSurfaceDim", "colorSurfaceBright", "colorSurface", "colorOnSurface",
            "colorSurfaceVariant", "colorOnSurfaceVariant",
            "colorSurfaceContainerLowest", "colorSurfaceContainerLow",
            "colorSurfaceContainer", "colorSurfaceContainerHigh", "colorSurfaceContainerHighest",
            "colorOutline", "colorOutlineVariant", "colorAccent"
    };

    @Test
    public void generatesAllThirtyThreeOpaqueTokensAcrossModes() {
        for (boolean dark : new boolean[]{false, true}) {
            Map<String, Integer> palette = MonetPalette.generate(0xFF00808B, dark);
            assertEquals(33, palette.size());
            for (String token : EXPECTED_TOKENS) {
                Integer argb = palette.get(token);
                assertNotNull("Missing token " + token, argb);
                assertEquals("Token not opaque: " + token, 0xFF, (argb >>> 24) & 0xFF);
            }
        }
    }

    @Test
    public void generatesAchromaticMonochromePalettesWithMatchedContainerPolarity() {
        for (boolean dark : new boolean[]{false, true}) {
            Map<String, Integer> mono = MonetPalette.generateMonochrome(dark);
            assertEquals(33, mono.size());
            for (String token : EXPECTED_TOKENS) {
                Integer argb = mono.get(token);
                assertNotNull("Missing token " + token, argb);
                assertEquals("Token not opaque: " + token, 0xFF, (argb >>> 24) & 0xFF);
                if (!token.contains("Error")) {
                    int r = (argb >>> 16) & 0xFF;
                    int g = (argb >>> 8) & 0xFF;
                    int b = argb & 0xFF;
                    assertEquals("Expected neutral R==G for " + token, r, g);
                    assertEquals("Expected neutral G==B for " + token, g, b);
                }
            }
        }
        Map<String, Integer> darkMono = MonetPalette.generateMonochrome(true);
        int darkSurface = darkMono.get("colorSurface");
        int darkContainer = darkMono.get("colorSurfaceContainer");
        int darkPrimaryContainer = darkMono.get("colorPrimaryContainer");
        assertNotEquals(0xFF000000, darkSurface);
        assertTrue((darkContainer & 0xFF) > (darkSurface & 0xFF));
        assertTrue("Dark primaryContainer must stay dark", (darkPrimaryContainer & 0xFF) < 80);
        assertEquals(Integer.valueOf(0xFFFFFFFF), darkMono.get("colorOnPrimaryContainer"));

        Map<String, Integer> lightMono = MonetPalette.generateMonochrome(false);
        int lightPrimaryContainer = lightMono.get("colorPrimaryContainer");
        assertTrue("Light primaryContainer must stay light", (lightPrimaryContainer & 0xFF) > 200);
        assertEquals(Integer.valueOf(0xFF1B1B1B), lightMono.get("colorOnPrimaryContainer"));
    }

    @Test
    public void generatesDistinctPalettesForSoftTonalAndVibrantStyles() {
        Map<String, Integer> soft = MonetPalette.generate(0xFF00808B, true, MonetPalette.STYLE_SOFT);
        Map<String, Integer> tonal = MonetPalette.generate(0xFF00808B, true, MonetPalette.STYLE_TONAL);
        Map<String, Integer> vibrant = MonetPalette.generate(0xFF00808B, true, MonetPalette.STYLE_VIBRANT);
        assertEquals(33, soft.size());
        assertEquals(33, tonal.size());
        assertEquals(33, vibrant.size());
        assertNotEquals(soft.get("colorPrimary"), vibrant.get("colorPrimary"));
        assertNotEquals(soft.get("colorSurfaceContainer"), vibrant.get("colorSurfaceContainer"));
        assertNotEquals(tonal.get("colorPrimary"), vibrant.get("colorPrimary"));
    }

    @Test
    public void canonicalSeedForHueProducesOpaqueChromaticSeedsAcrossFullRange() {
        for (int deg = 0; deg < 360; deg += 30) {
            int seed = MonetPalette.canonicalSeedForHue(deg, MonetPalette.STYLE_TONAL);
            assertEquals(0xFF, (seed >>> 24) & 0xFF);
            assertNotEquals(0xFF000000, seed);
            assertNotEquals(0xFFFFFFFF, seed);
        }
    }

    @Test
    public void producesDistinctPalettesForArbitraryCustomSeeds() {
        Map<String, Integer> emerald = MonetPalette.generate(0xFF10B981, true);
        Map<String, Integer> orange = MonetPalette.generate(0xFFF97316, true);
        assertNotEquals(emerald.get("colorPrimary"), orange.get("colorPrimary"));
        assertNotEquals(emerald.get("colorPrimaryContainer"), orange.get("colorPrimaryContainer"));
        assertNotEquals(emerald.get("colorSurfaceContainer"), orange.get("colorSurfaceContainer"));
    }
}
