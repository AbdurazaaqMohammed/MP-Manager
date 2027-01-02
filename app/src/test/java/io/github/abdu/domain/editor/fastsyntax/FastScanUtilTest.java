package io.github.abdu.domain.editor.fastsyntax;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.editor.fastsyntax.FastScanUtil;

public class FastScanUtilTest {

    @Test
    public void whitespace_ident_and_backslash_helpers() {
        assertEquals(3, FastScanUtil.skipWs(" \t\rx", 4, 0));
        assertEquals(0, FastScanUtil.skipWs("abc", 3, 0));
        assertTrue(FastScanUtil.endsWithUnescapedBackslash("x\\", 2));
        assertFalse(FastScanUtil.endsWithUnescapedBackslash("x\\\\", 3));
        assertTrue(FastScanUtil.endsWithUnescapedBackslash("x\\\r", 3));
        assertEquals(6, FastScanUtil.scanIdentEnd("int$-x", 6, 0, true, true));
        assertEquals(3, FastScanUtil.scanIdentEnd("int$-x", 6, 0, false, false));
    }

    @Test
    public void number_and_quoted_string_scanning() {
        assertEquals(4, FastScanUtil.scanNumberEnd("0xFF", 4, 0, "L"));
        assertEquals(5, FastScanUtil.scanNumberEnd("12ull", 5, 0, "uUlL"));
        assertEquals(6, FastScanUtil.scanNumberEnd("1.5e2f", 6, 0, "f"));
        assertEquals(2, FastScanUtil.scanNumberEnd("-7", 2, 0, ""));
        assertEquals(5, FastScanUtil.scanNumberEnd("0b101", 5, 0, ""));
        assertEquals(6, FastScanUtil.scanQuotedEnd("\"a\\\"b\"", 6, 0));
        assertEquals(3, FastScanUtil.scanQuotedEnd("\"ab", 3, 0));
    }
}