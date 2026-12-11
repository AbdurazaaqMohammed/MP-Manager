package io.github.abdurazaaqmohammed.feature.sqlite;

import android.database.Cursor;
import android.database.MatrixCursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.filters.SdkSuppress;

import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Real SQLite metadata, with only the unsupported vendor PRAGMA response substituted. */
public class SqliteColumnFallbackInstrumentedTest {

    @Test
    public void emptyVendorXinfoFallsBackToRealTableInfo() {
        String name = "we'ird \"table\"";
        List<String> queries = new ArrayList<>();
        MatrixCursor emptyXinfo = new MatrixCursor(new String[0]);
        try (SQLiteDatabase database = SQLiteDatabase.create(null)) {
            database.execSQL("CREATE TABLE " + SqliteSqlUtils.quoteIdentifier(name)
                    + " (id INTEGER PRIMARY KEY, \"note's\" TEXT NOT NULL DEFAULT 'a,b',"
                    + " amount DECIMAL(10, 2), \"\" BLOB)");
            SqliteSession session = querySession((sql, args) -> {
                queries.add(sql);
                if (sql.startsWith("PRAGMA table_xinfo(")) return emptyXinfo;
                assertTrue("Unsupported cursor closed before fallback", emptyXinfo.isClosed());
                return database.rawQuery(sql, args);
            });

            List<SqliteEditor.Column> columns = SqliteEditor.readColumns(session, name);

            assertEquals(4, columns.size());
            assertEquals("id", columns.get(0).name);
            assertTrue(columns.get(0).isIntegerPrimaryKey());
            assertFalse(columns.get(0).notNull);
            assertNull(columns.get(0).defaultValue);
            assertEquals("note's", columns.get(1).name);
            assertEquals("TEXT", columns.get(1).declaredType);
            assertTrue(columns.get(1).notNull);
            assertEquals("'a,b'", columns.get(1).defaultValue);
            assertEquals("DECIMAL(10, 2)", columns.get(2).declaredType);
            assertEquals("", columns.get(3).name);
            assertEquals("BLOB", columns.get(3).declaredType);
            for (SqliteEditor.Column column : columns) {
                assertFalse(column.generated);
                assertFalse(column.hidden);
            }
            assertEquals(Arrays.asList(
                    "PRAGMA table_xinfo('we''ird \"table\"')",
                    "PRAGMA table_info('we''ird \"table\"')"), queries);
        } finally {
            emptyXinfo.close();
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 31)
    public void realXinfoRetainsVirtualAndStoredGeneratedColumns() {
        List<String> queries = new ArrayList<>();
        try (SQLiteDatabase database = SQLiteDatabase.create(null)) {
            database.execSQL("CREATE TABLE generated_values (base INTEGER,"
                    + " virtual_value INTEGER GENERATED ALWAYS AS (base * 2) VIRTUAL,"
                    + " stored_value TEXT GENERATED ALWAYS AS (base || '!') STORED)");
            SqliteSession session = querySession((sql, args) -> {
                queries.add(sql);
                return database.rawQuery(sql, args);
            });

            List<SqliteEditor.Column> columns = SqliteEditor.readColumns(session, "generated_values");

            assertEquals(3, columns.size());
            assertFalse(columns.get(0).generated);
            assertEquals("virtual_value", columns.get(1).name);
            assertTrue(columns.get(1).generated);
            assertFalse(columns.get(1).hidden);
            assertEquals("stored_value", columns.get(2).name);
            assertTrue(columns.get(2).generated);
            assertFalse(columns.get(2).hidden);
            assertEquals(Arrays.asList("PRAGMA table_xinfo('generated_values')"), queries);
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 30)
    public void realXinfoRetainsVirtualTableHiddenColumns() {
        List<String> queries = new ArrayList<>();
        try (SQLiteDatabase database = SQLiteDatabase.create(null)) {
            database.execSQL("CREATE VIRTUAL TABLE search_index USING fts4(body)");
            SqliteSession session = querySession((sql, args) -> {
                queries.add(sql);
                return database.rawQuery(sql, args);
            });

            List<SqliteEditor.Column> columns = SqliteEditor.readColumns(session, "search_index");

            assertEquals("body", columns.get(0).name);
            assertFalse(columns.get(0).hidden);
            int hidden = 0;
            for (SqliteEditor.Column column : columns) {
                if (column.hidden) hidden++;
                assertFalse(column.generated);
            }
            assertTrue("FTS4 hidden columns retained", hidden > 0);
            assertEquals(Arrays.asList("PRAGMA table_xinfo('search_index')"), queries);
        }
    }

    private interface Query {
        Cursor run(String sql, String[] args);
    }

    /** Borrows the in-memory database; its enclosing try-with-resources owns it. */
    private static SqliteSession querySession(Query query) {
        return (SqliteSession) Proxy.newProxyInstance(SqliteSession.class.getClassLoader(),
                new Class<?>[]{SqliteSession.class}, (proxy, method, args) -> {
                    if (!"rawQuery".equals(method.getName())) {
                        throw new AssertionError("Unexpected session call: " + method.getName());
                    }
                    return query.run((String) args[0], (String[]) args[1]);
                });
    }
}
