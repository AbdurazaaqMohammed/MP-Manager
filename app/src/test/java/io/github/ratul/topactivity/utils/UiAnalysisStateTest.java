package io.github.ratul.topactivity.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UiAnalysisStateTest {

    @Test
    public void autoDisableAppliesOnlyToOneClickStarts() {
        assertTrue(UiAnalysisState.shouldDisableOnStop(true, true));
        assertFalse(UiAnalysisState.shouldDisableOnStop(true, false));
        assertFalse(UiAnalysisState.shouldDisableOnStop(false, true));
        assertFalse(UiAnalysisState.shouldDisableOnStop(false, false));
    }

    @Test
    public void transparencyClampsToSupportedRange() {
        assertEquals(0, UiAnalysisState.clampTransparency(-10));
        assertEquals(50, UiAnalysisState.clampTransparency(50));
        assertEquals(100, UiAnalysisState.clampTransparency(150));
    }

    @Test
    public void transparencyMapsToInverseWindowAlpha() {
        assertEquals(1f, UiAnalysisState.alphaForTransparency(0), 0.0001f);
        assertEquals(0.75f, UiAnalysisState.alphaForTransparency(25), 0.0001f);
        assertEquals(0.5f, UiAnalysisState.alphaForTransparency(50), 0.0001f);
        assertEquals(0f, UiAnalysisState.alphaForTransparency(100), 0.0001f);
        assertEquals(1f, UiAnalysisState.alphaForTransparency(-5), 0.0001f);
        assertEquals(0f, UiAnalysisState.alphaForTransparency(120), 0.0001f);
    }

    @Test
    public void tabClampsToSupportedRange() {
        assertEquals(0, UiAnalysisState.clampTab(-1));
        assertEquals(2, UiAnalysisState.clampTab(2));
        assertEquals(3, UiAnalysisState.clampTab(9));
    }

    @Test
    public void favoritesRoundTripAndKeepOrder() {
        java.util.List<String> favorites = UiAnalysisState.parseFavorites("Class\nText\nClass\n\n");
        assertEquals(java.util.Arrays.asList("Class", "Text"), favorites);
        assertEquals("Class\nText", UiAnalysisState.formatFavorites(favorites));
        assertEquals("", UiAnalysisState.formatFavorites(null));
    }

    @Test
    public void favoriteToggleAddsFirstAndRemoves() {
        java.util.List<String> favorites = new java.util.ArrayList<>();
        assertTrue(UiAnalysisState.toggleFavorite(favorites, "Class"));
        assertTrue(UiAnalysisState.toggleFavorite(favorites, "Text"));
        assertEquals(java.util.Arrays.asList("Text", "Class"), favorites);
        assertFalse(UiAnalysisState.toggleFavorite(favorites, "Class"));
        assertEquals(java.util.Arrays.asList("Text"), favorites);
        assertFalse(UiAnalysisState.toggleFavorite(favorites, "  "));
    }
}
