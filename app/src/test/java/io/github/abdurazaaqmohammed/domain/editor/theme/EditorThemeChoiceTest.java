package io.github.abdurazaaqmohammed.domain.editor.theme;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.editor.theme.EditorThemeChoice;

public class EditorThemeChoiceTest {

    @Test
    public void storedKeyWins() {
        assertEquals("ecl", EditorThemeChoice.resolve("ecl", true));
        assertEquals(EditorThemeChoice.GRAY_KEY, EditorThemeChoice.resolve("drac", true));
    }

    @Test
    public void missingKeyUsesBlackForPureBlackAppTheme() {
        assertEquals(EditorThemeChoice.BLACK_KEY, EditorThemeChoice.resolve(null, true));
        assertEquals(EditorThemeChoice.BLACK_KEY, EditorThemeChoice.resolve("", true));
    }

    @Test
    public void missingKeyUsesGrayForOtherAppThemes() {
        assertEquals(EditorThemeChoice.GRAY_KEY, EditorThemeChoice.resolve(null, false));
        assertEquals(EditorThemeChoice.GRAY_KEY, EditorThemeChoice.resolve("", false));
    }
}
