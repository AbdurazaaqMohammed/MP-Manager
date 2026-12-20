package io.github.abdurazaaqmohammed.ui.common.theme;

import org.junit.Test;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

import io.github.abdurazaaqmohammed.plugins.themes.ThemePackContracts;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePackParser;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * The built-in theme editor must be able to set every color token the theme
 * contract accepts: an imported pack cannot offer more slots than the editor.
 */
public class ThemeEditorColorTokensTest {

    /**
     * M3 semantic roles are chosen through the static overlay in
     * {@code ColorSchemeDialog}, not through theme-editor chips (see the
     * note on {@code ThemeEditorDialog.CHIP_TOKENS}). The editor still has
     * to expose every app chrome and editor surface token.
     */
    private static final Set<String> STATIC_SCHEME_TOKENS = Set.of(
            "colorPrimary", "colorOnPrimary",
            "colorPrimaryContainer", "colorOnPrimaryContainer",
            "colorSecondary", "colorOnSecondary",
            "colorSecondaryContainer", "colorOnSecondaryContainer",
            "colorTertiary", "colorOnTertiary",
            "colorTertiaryContainer", "colorOnTertiaryContainer",
            "colorError", "colorOnError",
            "colorErrorContainer", "colorOnErrorContainer",
            "colorSurfaceInverse", "colorOnSurfaceInverse", "colorPrimaryInverse",
            "colorSurfaceDim", "colorSurfaceBright",
            "colorOutline", "colorOutlineVariant",
            "colorSurface", "colorOnSurface",
            "colorSurfaceVariant", "colorOnSurfaceVariant",
            "colorSurfaceContainerLowest", "colorSurfaceContainerLow",
            "colorSurfaceContainer", "colorSurfaceContainerHigh",
            "colorSurfaceContainerHighest");

    @Test
    public void everyContractColorTokenHasAnEditorChip() throws Exception {
        Set<String> chips = new LinkedHashSet<>(Arrays.asList(stringArray("CHIP_TOKENS")));
        Set<String> contract = new LinkedHashSet<>(
                Arrays.asList(ThemePackContracts.COLOR_TOKENS));

        Set<String> staticScheme = new LinkedHashSet<>(contract);
        staticScheme.retainAll(STATIC_SCHEME_TOKENS);
        assertEquals("static scheme token list references unknown contract tokens",
                STATIC_SCHEME_TOKENS, staticScheme);

        Set<String> expectedChips = new LinkedHashSet<>(contract);
        expectedChips.removeAll(STATIC_SCHEME_TOKENS);
        assertEquals("editor chips must cover every editable contract token",
                expectedChips, chips);
        assertEquals("chips must be unique", chips.size(), stringArray("CHIP_TOKENS").length);
    }

    @Test
    public void everyChipTokenIsCanonicalForTheStore() throws Exception {
        for (String token : stringArray("CHIP_TOKENS")) {
            assertNotNull("not a canonical color token: " + token,
                    ThemePackParser.canonicalColorToken(token));
        }
    }

    @Test
    public void everySyntaxCategoryHasAnEditorChip() throws Exception {
        Set<String> chips = new LinkedHashSet<>(Arrays.asList(stringArray("SYNTAX_TOKENS")));
        Set<String> categories = new LinkedHashSet<>(
                Arrays.asList(ThemePackContracts.EDITOR_SYNTAX_CATEGORIES));

        Set<String> missing = new LinkedHashSet<>(categories);
        missing.removeAll(chips);
        assertTrue("syntax categories without an editor chip: " + missing, missing.isEmpty());
        for (String token : chips) {
            assertEquals(token, ThemePackParser.canonicalSyntaxKey(token));
        }
    }

    private static String[] stringArray(String field) throws Exception {
        Field declared = ThemeEditorDialog.class.getDeclaredField(field);
        declared.setAccessible(true);
        return (String[]) declared.get(null);
    }
}
