package io.github.abdurazaaqmohammed.domain.editor.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.math.BigDecimal;
import java.sql.Timestamp;

public class CellValueRulesTest {

    @Test
    public void integerModeAcceptsBoundsAndTrimsWhitespace() {
        assertEquals(Long.MAX_VALUE,
                CellValueRules.parseSqliteCell("INTEGER", "9223372036854775807",
                        CellValueRules.MODE_INTEGER));
        assertEquals(Long.MIN_VALUE,
                CellValueRules.parseSqliteCell("INTEGER", "-9223372036854775808",
                        CellValueRules.MODE_INTEGER));
        assertEquals(42L,
                CellValueRules.parseSqliteCell("INTEGER", "  42\n",
                        CellValueRules.MODE_INTEGER));
        assertEquals(0L,
                CellValueRules.parseSqliteCell("INTEGER", "0",
                        CellValueRules.MODE_INTEGER));
    }

    @Test
    public void integerModeRejectsOverflowAndMalformedText() {
        assertThrows(IllegalArgumentException.class, () ->
                CellValueRules.parseSqliteCell("INTEGER", "9223372036854775808",
                        CellValueRules.MODE_INTEGER));
        assertThrows(IllegalArgumentException.class, () ->
                CellValueRules.parseSqliteCell("INTEGER", "-9223372036854775809",
                        CellValueRules.MODE_INTEGER));
        assertThrows(IllegalArgumentException.class, () ->
                CellValueRules.parseSqliteCell("INTEGER", "12.5",
                        CellValueRules.MODE_INTEGER));
        assertThrows(IllegalArgumentException.class, () ->
                CellValueRules.parseSqliteCell("INTEGER", "",
                        CellValueRules.MODE_INTEGER));
        assertThrows(IllegalArgumentException.class, () ->
                CellValueRules.parseSqliteCell("INTEGER", "abc",
                        CellValueRules.MODE_INTEGER));
        assertThrows(IllegalArgumentException.class, () ->
                CellValueRules.parseSqliteCell("INTEGER", null,
                        CellValueRules.MODE_INTEGER));
    }

    @Test
    public void realModeParsesDecimalsAndRejectsInvalidNumbers() {
        assertEquals(3.25d,
                (Double) CellValueRules.parseSqliteCell("REAL", "3.25",
                        CellValueRules.MODE_REAL), 0.0d);
        assertEquals(-1500.0d,
                (Double) CellValueRules.parseSqliteCell("DOUBLE", " -1.5e3 ",
                        CellValueRules.MODE_REAL), 0.0d);
        assertThrows(IllegalArgumentException.class, () ->
                CellValueRules.parseSqliteCell("REAL", "1.2.3",
                        CellValueRules.MODE_REAL));
        assertThrows(IllegalArgumentException.class, () ->
                CellValueRules.parseSqliteCell("REAL", "",
                        CellValueRules.MODE_REAL));
        assertThrows(IllegalArgumentException.class, () ->
                CellValueRules.parseSqliteCell("REAL", "not-a-number",
                        CellValueRules.MODE_REAL));
    }

    @Test
    public void nullAndTextModesPreserveExactSemantics() {
        assertNull(CellValueRules.parseSqliteCell("TEXT", "anything",
                CellValueRules.MODE_NULL));
        assertNull(CellValueRules.parseSqliteCell("TEXT", "",
                CellValueRules.MODE_NULL));
        assertEquals("", CellValueRules.parseSqliteCell("TEXT", "",
                CellValueRules.MODE_TEXT));
        assertEquals("  padded  ", CellValueRules.parseSqliteCell("TEXT", "  padded  ",
                CellValueRules.MODE_TEXT));
    }

    @Test
    public void autoModeFollowsColumnAffinityWithTextFallback() {
        assertEquals(7L, CellValueRules.parseSqliteCell("INT", "7", CellValueRules.MODE_AUTO));
        assertEquals("7.5", CellValueRules.autoValue("INTEGER", "7.5"));
        assertEquals("", CellValueRules.autoValue("INT", ""));
        assertEquals(2.5d, (Double) CellValueRules.autoValue("REAL", "2.5"), 0.0d);
        assertEquals("oops", CellValueRules.autoValue("DOUBLE", "oops"));
        assertEquals(12L, CellValueRules.autoValue("NUMERIC(8)", "12"));
        assertEquals(12.75d, (Double) CellValueRules.autoValue("DECIMAL(8,2)", "12.75"), 0.0d);
        assertEquals("0012", CellValueRules.autoValue("TEXT", "0012"));
        assertEquals("xyz", CellValueRules.autoValue("ANY", "xyz"));
    }

    @Test
    public void textLiteralAndIdentifierQuotingEscapesProperly() {
        assertEquals("'hello'", CellValueRules.quoteStringLiteral("hello"));
        assertEquals("'O''Reilly'", CellValueRules.quoteStringLiteral("O'Reilly"));
        assertEquals("''''", CellValueRules.quoteStringLiteral("'"));
        assertEquals("NULL", CellValueRules.quoteStringLiteral(null));
        assertEquals("\"col\"", CellValueRules.quoteIdentifier("col"));
        assertEquals("\"a\"\"b\"", CellValueRules.quoteIdentifier("a\"b"));
        assertThrows(IllegalArgumentException.class,
                () -> CellValueRules.quoteIdentifier(null));
    }

    @Test
    public void h2TypedConversionMatchesEngineFallbackRules() {
        assertEquals(99L, CellValueRules.parseH2Value("BIGINT", " 99 "));
        assertEquals(new BigDecimal("10.50"), CellValueRules.parseH2Value("DECIMAL(6,2)", "10.50"));
        assertEquals(1.5d, (Double) CellValueRules.parseH2Value("DOUBLE PRECISION", "1.5"), 0.0d);
        assertEquals(Boolean.TRUE, CellValueRules.parseH2Value("BOOLEAN", "true"));
        assertEquals(Boolean.FALSE, CellValueRules.parseH2Value("BOOL", "notbool"));
        assertEquals(Timestamp.valueOf("2026-01-02 03:04:05"),
                CellValueRules.parseH2Value("TIMESTAMP", "2026-01-02 03:04:05"));
    }

    @Test
    public void h2InvalidInputFallsBackToRawText() {
        assertEquals("bad-int", CellValueRules.parseH2Value("INT", "bad-int"));
        assertEquals("1.2.3", CellValueRules.parseH2Value("NUMERIC", "1.2.3"));
        assertEquals("2026-99-99", CellValueRules.parseH2Value("DATE", "2026-99-99"));
        assertEquals("plain", CellValueRules.parseH2Value("VARCHAR", "plain"));
    }
}
