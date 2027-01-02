package io.github.abdurazaaqmohammed.domain.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import io.github.abdu.domain.database.SqliteFormatRules;

/**
 * Bake cases 8-11 for the SQLite format rules.
 * Inputs follow the export and readBlob shapes in SqliteEditor.java.
 */
public class SqliteFormatRulesTest {

    @Test
    public void jsonEscapes() {
        // Bake case 8. Shape follows exportJson (SqliteEditor.java line 1274).
        assertEquals("\"a\\\"b\\n\"", SqliteFormatRules.jsonString("a\"b\n"));
        assertEquals("null", SqliteFormatRules.jsonString(null));
    }

    @Test
    public void csvQuotesWhenNeeded() {
        // Bake case 9. Shape follows exportCsv (SqliteEditor.java lines 1405, 1426).
        assertEquals("\"x,y\"", SqliteFormatRules.csvField("x,y", ','));
        assertEquals("\"a\"\"b\"", SqliteFormatRules.csvField("a\"b", ','));
        assertEquals("", SqliteFormatRules.csvField(null, ','));
        assertEquals("\"x,y\"", SqliteFormatRules.csvField("x,y"));
    }

    @Test
    public void stringifyOrphanNull() {
        // Bake case 10. Shape follows readBlob (SqliteEditor.java line 1212).
        String[] out = SqliteFormatRules.stringArguments(new Object[]{5L, null});
        assertEquals(2, out.length);
        assertEquals("5", out[0]);
        assertNull(out[1]);
    }

    @Test
    public void affectedRowMessages() {
        // Bake case 11. Shape follows executeSql (SqliteEditor.java line 1591).
        assertEquals("1 row affected", SqliteFormatRules.describeMutation("INSERT", 1));
        assertEquals("2 rows affected", SqliteFormatRules.describeMutation("UPDATE", 2));
        assertEquals("Statement executed", SqliteFormatRules.describeMutation("CREATE", 0));
    }
}
