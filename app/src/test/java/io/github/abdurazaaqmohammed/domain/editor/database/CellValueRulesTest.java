package io.github.abdurazaaqmohammed.domain.editor.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.math.BigDecimal;
import java.sql.Timestamp;
import io.github.abdu.domain.editor.database.CellValueRules;
import io.github.abdu.domain.editor.database.CellValueRulesImpl;

public class CellValueRulesTest {
    private static final io.github.abdu.domain.editor.database.CellValueRules svc_cellValueRules = new io.github.abdu.domain.editor.database.CellValueRulesImpl();


    @Test
    public void integerModeAcceptsBoundsAndTrimsWhitespace() {
        assertEquals(Long.MAX_VALUE,
                svc_cellValueRules.parseSqliteCell("INTEGER", "9223372036854775807",
                        CellValueRules.MODE_INTEGER));
        assertEquals(Long.MIN_VALUE,
                svc_cellValueRules.parseSqliteCell("INTEGER", "-9223372036854775808",
                        CellValueRules.MODE_INTEGER));
        assertEquals(42L,
                svc_cellValueRules.parseSqliteCell("INTEGER", "  42\n",
                        CellValueRules.MODE_INTEGER));
        assertEquals(0L,
                svc_cellValueRules.parseSqliteCell("INTEGER", "0",
                        CellValueRules.MODE_INTEGER));
    }

    @Test
    public void integerModeRejectsOverflowAndMalformedText() {
        assertThrows(IllegalArgumentException.class, () ->
                svc_cellValueRules.parseSqliteCell("INTEGER", "9223372036854775808",
                        CellValueRules.MODE_INTEGER));
        assertThrows(IllegalArgumentException.class, () ->
                svc_cellValueRules.parseSqliteCell("INTEGER", "-9223372036854775809",
                        CellValueRules.MODE_INTEGER));
        assertThrows(IllegalArgumentException.class, () ->
                svc_cellValueRules.parseSqliteCell("INTEGER", "12.5",
                        CellValueRules.MODE_INTEGER));
        assertThrows(IllegalArgumentException.class, () ->
                svc_cellValueRules.parseSqliteCell("INTEGER", "",
                        CellValueRules.MODE_INTEGER));
        assertThrows(IllegalArgumentException.class, () ->
                svc_cellValueRules.parseSqliteCell("INTEGER", "abc",
                        CellValueRules.MODE_INTEGER));
        assertThrows(IllegalArgumentException.class, () ->
                svc_cellValueRules.parseSqliteCell("INTEGER", null,
                        CellValueRules.MODE_INTEGER));
    }

    @Test
    public void realModeParsesDecimalsAndRejectsInvalidNumbers() {
        assertEquals(3.25d,
                (Double) svc_cellValueRules.parseSqliteCell("REAL", "3.25",
                        CellValueRules.MODE_REAL), 0.0d);
        assertEquals(-1500.0d,
                (Double) svc_cellValueRules.parseSqliteCell("DOUBLE", " -1.5e3 ",
                        CellValueRules.MODE_REAL), 0.0d);
        assertThrows(IllegalArgumentException.class, () ->
                svc_cellValueRules.parseSqliteCell("REAL", "1.2.3",
                        CellValueRules.MODE_REAL));
        assertThrows(IllegalArgumentException.class, () ->
                svc_cellValueRules.parseSqliteCell("REAL", "",
                        CellValueRules.MODE_REAL));
        assertThrows(IllegalArgumentException.class, () ->
                svc_cellValueRules.parseSqliteCell("REAL", "not-a-number",
                        CellValueRules.MODE_REAL));
    }

    @Test
    public void nullAndTextModesPreserveExactSemantics() {
        assertNull(svc_cellValueRules.parseSqliteCell("TEXT", "anything",
                CellValueRules.MODE_NULL));
        assertNull(svc_cellValueRules.parseSqliteCell("TEXT", "",
                CellValueRules.MODE_NULL));
        assertEquals("", svc_cellValueRules.parseSqliteCell("TEXT", "",
                CellValueRules.MODE_TEXT));
        assertEquals("  padded  ", svc_cellValueRules.parseSqliteCell("TEXT", "  padded  ",
                CellValueRules.MODE_TEXT));
    }

    @Test
    public void autoModeFollowsColumnAffinityWithTextFallback() {
        assertEquals(7L, svc_cellValueRules.parseSqliteCell("INT", "7", CellValueRules.MODE_AUTO));
        assertEquals("7.5", svc_cellValueRules.autoValue("INTEGER", "7.5"));
        assertEquals("", svc_cellValueRules.autoValue("INT", ""));
        assertEquals(2.5d, (Double) svc_cellValueRules.autoValue("REAL", "2.5"), 0.0d);
        assertEquals("oops", svc_cellValueRules.autoValue("DOUBLE", "oops"));
        assertEquals(12L, svc_cellValueRules.autoValue("NUMERIC(8)", "12"));
        assertEquals(12.75d, (Double) svc_cellValueRules.autoValue("DECIMAL(8,2)", "12.75"), 0.0d);
        assertEquals("0012", svc_cellValueRules.autoValue("TEXT", "0012"));
        assertEquals("xyz", svc_cellValueRules.autoValue("ANY", "xyz"));
    }

    @Test
    public void textLiteralAndIdentifierQuotingEscapesProperly() {
        assertEquals("'hello'", svc_cellValueRules.quoteStringLiteral("hello"));
        assertEquals("'O''Reilly'", svc_cellValueRules.quoteStringLiteral("O'Reilly"));
        assertEquals("''''", svc_cellValueRules.quoteStringLiteral("'"));
        assertEquals("NULL", svc_cellValueRules.quoteStringLiteral(null));
        assertEquals("\"col\"", svc_cellValueRules.quoteIdentifier("col"));
        assertEquals("\"a\"\"b\"", svc_cellValueRules.quoteIdentifier("a\"b"));
        assertThrows(IllegalArgumentException.class,
                () -> svc_cellValueRules.quoteIdentifier(null));
    }

    @Test
    public void h2TypedConversionMatchesEngineFallbackRules() {
        assertEquals(99L, svc_cellValueRules.parseH2Value("BIGINT", " 99 "));
        assertEquals(new BigDecimal("10.50"), svc_cellValueRules.parseH2Value("DECIMAL(6,2)", "10.50"));
        assertEquals(1.5d, (Double) svc_cellValueRules.parseH2Value("DOUBLE PRECISION", "1.5"), 0.0d);
        assertEquals(Boolean.TRUE, svc_cellValueRules.parseH2Value("BOOLEAN", "true"));
        assertEquals(Boolean.FALSE, svc_cellValueRules.parseH2Value("BOOL", "notbool"));
        assertEquals(Timestamp.valueOf("2026-01-02 03:04:05"),
                svc_cellValueRules.parseH2Value("TIMESTAMP", "2026-01-02 03:04:05"));
    }

    @Test
    public void h2InvalidInputFallsBackToRawText() {
        assertEquals("bad-int", svc_cellValueRules.parseH2Value("INT", "bad-int"));
        assertEquals("1.2.3", svc_cellValueRules.parseH2Value("NUMERIC", "1.2.3"));
        assertEquals("2026-99-99", svc_cellValueRules.parseH2Value("DATE", "2026-99-99"));
        assertEquals("plain", svc_cellValueRules.parseH2Value("VARCHAR", "plain"));
    }
}
