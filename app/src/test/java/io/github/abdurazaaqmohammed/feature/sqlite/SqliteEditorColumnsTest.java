package io.github.abdurazaaqmohammed.feature.sqlite;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Covers the SQL fallback used when the runtime SQLite lacks table_xinfo
 * (Android 10 vendor builds with a pre-3.26 SQLite).
 */
public class SqliteEditorColumnsTest {

    @Test
    public void parsesQuotedNamesTypesDefaultsAndCompositeKeys() {
        String sql = "CREATE TABLE \"my table\" ("
                + "\"id\" INTEGER NOT NULL,"
                + "`amount` DECIMAL(10, 2) DEFAULT 0.00,"
                + "[note] TEXT DEFAULT 'a,b',"
                + "title TEXT,"
                + "PRIMARY KEY(\"id\", [note])"
                + ")";

        List<SqliteEditor.Column> columns = SqliteEditor.columnsFromCreateTable(sql);

        assertEquals(4, columns.size());
        assertEquals("id", columns.get(0).name);
        assertEquals("INTEGER", columns.get(0).declaredType);
        assertTrue(columns.get(0).notNull);
        assertEquals(1, columns.get(0).primaryKey);
        assertEquals("amount", columns.get(1).name);
        assertEquals("DECIMAL(10, 2)", columns.get(1).declaredType);
        assertEquals("0.00", columns.get(1).defaultValue);
        assertEquals("note", columns.get(2).name);
        assertEquals("'a,b'", columns.get(2).defaultValue);
        assertEquals(2, columns.get(2).primaryKey);
        assertEquals(0, columns.get(3).primaryKey);
    }

    @Test
    public void keepsInlinePrimaryKeyAndSkipsTableConstraints() {
        String sql = "CREATE TABLE t (id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + " name TEXT NOT NULL DEFAULT ('hello'),"
                + " FOREIGN KEY(name) REFERENCES other(name),"
                + " UNIQUE(name))";

        List<SqliteEditor.Column> columns = SqliteEditor.columnsFromCreateTable(sql);

        assertEquals(2, columns.size());
        assertEquals(1, columns.get(0).primaryKey);
        assertTrue(columns.get(1).notNull);
        assertEquals("('hello')", columns.get(1).defaultValue);
    }

    @Test
    public void ignoresViewsAndVirtualTables() {
        assertNull(SqliteEditor.columnsFromCreateTable(
                "CREATE VIRTUAL TABLE fts USING fts5(body)"));
        assertNull(SqliteEditor.columnsFromCreateTable("CREATE VIEW v AS SELECT 1"));
        assertNull(SqliteEditor.columnsFromCreateTable(null));
    }

    @Test
    public void handlesGeneratedColumnsAndEmptyTables() {
        String sql = "CREATE TABLE g (a INTEGER,"
                + " b INTEGER GENERATED ALWAYS AS (a * 2) VIRTUAL,"
                + " c TEXT)";
        List<SqliteEditor.Column> columns = SqliteEditor.columnsFromCreateTable(sql);
        assertEquals(3, columns.size());
        assertTrue(columns.get(1).generated);
        assertFalse(columns.get(0).generated);
        assertEquals("TEXT", columns.get(2).declaredType);
    }
}


