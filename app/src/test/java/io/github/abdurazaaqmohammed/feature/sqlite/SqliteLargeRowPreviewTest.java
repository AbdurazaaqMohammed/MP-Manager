package io.github.abdurazaaqmohammed.feature.sqlite;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteBlobTooBigException;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class SqliteLargeRowPreviewTest {

    @Test
    public void detectsCursorWindowOverflowExceptions() {
        assertTrue(SqliteEditor.isCursorWindowOverflow(
                new SQLiteBlobTooBigException("Row too big to fit into CursorWindow")));
        assertTrue(SqliteEditor.isCursorWindowOverflow(
                new RuntimeException("wrap",
                        new IllegalStateException("Couldn't read row 0, col 1 from CursorWindow"))));
        assertFalse(SqliteEditor.isCursorWindowOverflow(
                new IllegalArgumentException("syntax error")));
    }

    @Test
    public void safePageSqlTruncatesLargeTextAndBlobColumns() {
        SqliteEditor.TableInfo table = new SqliteEditor.TableInfo(
                "kv",
                "table",
                "CREATE TABLE kv (key TEXT PRIMARY KEY, value TEXT)",
                false,
                false,
                false,
                Arrays.asList(
                        new SqliteEditor.Column("key", "TEXT", false, 1, null, false, false),
                        new SqliteEditor.Column("value", "TEXT", false, 0, null, false, false)),
                Collections.singletonList(
                        new SqliteEditor.Column("key", "TEXT", false, 1, null, false, false)),
                "rowid",
                true);

        String sql = SqliteEditor.buildSafePageSql(
                table, new SqliteEditor.Filter("", null), null, true, 0, 100, "_mp_rid");
        assertTrue(sql.contains("substr(\"value\", 1, 4096)"));
        assertTrue(sql.contains("zeroblob(0)"));
        assertTrue(sql.contains("\"_mp_trunc_1\""));
        assertTrue(sql.contains("FROM \"kv\" ORDER BY \"_mp_rid\" ASC LIMIT 100 OFFSET 0"));
    }
}
