package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import io.github.abdu.domain.files.AxmlValueParseRules;

/** SD.md cases 1-9 for AxmlValueParseRules (card AXML-1b-2). */
public class AxmlValueParseRulesTest {

    @Test
    public void parsesAtRefFromDialogResIdMode() {
        assertEquals(Long.valueOf(0x7f010001L),
                AxmlValueParseRules.parseResourceId("@0x7f010001"));
    }

    @Test
    public void parsesQuestionRef() {
        assertEquals(Long.valueOf(0x123L),
                AxmlValueParseRules.parseResourceId("?0x123"));
    }

    @Test
    public void rejectsGarbageShowsDialogError() {
        assertNull(AxmlValueParseRules.parseResourceId("zztop"));
    }

    @Test
    public void rejectsOverlongHex() {
        assertNull(AxmlValueParseRules.parseResourceId("0x123456789"));
    }

    @Test
    public void nullSafe() {
        assertNull(AxmlValueParseRules.parseResourceId(null));
    }

    @Test
    public void parsesSixDigitFromDialogColorMode() {
        assertEquals(Integer.valueOf(0xFF6750A4),
                AxmlValueParseRules.parseColor("#6750A4"));
    }

    @Test
    public void parsesEightDigit() {
        assertEquals(Integer.valueOf(0xFF6750A4),
                AxmlValueParseRules.parseColor("#FF6750A4"));
    }

    @Test
    public void parsesThreeDigit() {
        assertEquals(Integer.valueOf(0xFF667755),
                AxmlValueParseRules.parseColor("#675"));
    }

    @Test
    public void rejectsBadShowsDialogError() {
        assertNull(AxmlValueParseRules.parseColor("#12345"));
    }
}