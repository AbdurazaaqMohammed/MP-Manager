package io.github.abdurazaaqmohammed.feature.database;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

import io.github.abdu.feature.sqlite.SqliteSqlUtils;
import io.github.abdu.feature.database.CsvCodec;

/** CSV parsing and BLOB hex helpers used by the SQLite table tools. */
public class CsvCodecTest {

    @Test
    public void parsesQuotedFieldsAndEscapedQuotes() {
        List<List<String>> rows = CsvCodec.parse(
                "id,name,note\r\n1,\"Ada, A.\",\"says \"\"hello\"\"\"\r\n2,grace,plain\r\n");
        assertEquals(3, rows.size());
        assertEquals("Ada, A.", rows.get(1).get(1));
        assertEquals("says \"hello\"", rows.get(1).get(2));
        assertEquals("plain", rows.get(2).get(2));
    }

    @Test
    public void keepsEmptyFieldsAndLastRowWithoutNewline() {
        List<List<String>> rows = CsvCodec.parse("a,b,c\n1,,3");
        assertEquals(2, rows.size());
        assertEquals(3, rows.get(1).size());
        assertEquals("", rows.get(1).get(1));
        assertEquals("3", rows.get(1).get(2));
    }

    @Test
    public void parsesQuotedNewlines() {
        List<List<String>> rows = CsvCodec.parse("id,text\n1,\"line one\nline two\"\n");
        assertEquals(2, rows.size());
        assertEquals("line one\nline two", rows.get(1).get(1));
    }

    @Test
    public void escapesOnlyWhenNeeded() {
        assertEquals("plain", CsvCodec.field("plain"));
        assertEquals("\"a,b\"", CsvCodec.field("a,b"));
        assertEquals("\"say \"\"hi\"\"\"", CsvCodec.field("say \"hi\""));
    }

    @Test
    public void hexRoundTripsAndRejectsBadInput() {
        byte[] bytes = {0x00, 0x0a, (byte) 0xff};
        assertEquals("000aff", SqliteSqlUtils.hex(bytes));
        assertArrayEquals(bytes, SqliteSqlUtils.parseHex("00 0a ff"));
        assertNull(SqliteSqlUtils.parseHex("abc"));
        assertNull(SqliteSqlUtils.parseHex("zz"));
        assertTrue(SqliteSqlUtils.parseHex("").length == 0);
    }
}
