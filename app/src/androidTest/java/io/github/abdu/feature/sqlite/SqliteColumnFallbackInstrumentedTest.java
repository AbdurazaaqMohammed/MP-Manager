package io.github.abdu.feature.sqlite;

import android.database.Cursor;
import android.database.MatrixCursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.sqlite.SqliteSession;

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
    public void emptyVendorXinfoPreservesNamedCompositeKeyAndPersistsCellUpdate() throws Exception {
        File fixture = File.createTempFile("sqlite-composite-fallback-", ".db",
                InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir());
        try {
            try (SQLiteDatabase database = SQLiteDatabase.openOrCreateDatabase(fixture, null)) {
                // Declaration order differs from PK order; each key component is shared by a neighbor.
                database.execSQL("CREATE TABLE \"composite rows\" (part_no INTEGER, tenant TEXT,"
                        + " payload TEXT NOT NULL, CONSTRAINT \"pk tenant part\""
                        + " PRIMARY KEY (tenant, part_no)) WITHOUT ROWID");
                database.execSQL("INSERT INTO \"composite rows\" VALUES"
                        + " (7, 'beta', 'other tenant'),"
                        + " (8, 'alpha', 'other part'),"
                        + " (7, 'alpha', 'before')");
            }
            try (SqliteEditor editor = new SqliteEditor(fixture);
                 MatrixCursor emptyXinfo = new MatrixCursor(new String[0])) {
                editor.open();
                Field sessionField = SqliteEditor.class.getDeclaredField("db");
                sessionField.setAccessible(true);
                SqliteSession realSession = (SqliteSession) sessionField.get(editor);
                List<String> pragmas = new ArrayList<>();
                SqliteSession vendorSession = (SqliteSession) Proxy.newProxyInstance(
                        SqliteSession.class.getClassLoader(), new Class<?>[]{SqliteSession.class},
                        (proxy, method, args) -> {
                            if ("rawQuery".equals(method.getName())) {
                                String sql = (String) args[0];
                                if (sql.startsWith("PRAGMA table_xinfo(")) {
                                    pragmas.add(sql);
                                    return emptyXinfo;
                                }
                                if (sql.startsWith("PRAGMA table_info(")) {
                                    pragmas.add(sql);
                                    assertTrue("Empty xinfo closed before fallback", emptyXinfo.isClosed());
                                }
                            }
                            try {
                                return method.invoke(realSession, args);
                            } catch (InvocationTargetException failure) {
                                throw failure.getCause();
                            }
                        });
                sessionField.set(editor, vendorSession);

                SqliteEditor.TableInfo table = editor.loadTable("composite rows");

                assertTrue(table.withoutRowId);
                assertTrue(table.editable);
                assertNull(table.rowIdAlias);
                assertEquals(2, table.primaryKeyColumns.size());
                assertEquals("tenant", table.primaryKeyColumns.get(0).name);
                assertEquals(1, table.primaryKeyColumns.get(0).primaryKey);
                assertEquals("part_no", table.primaryKeyColumns.get(1).name);
                assertEquals(2, table.primaryKeyColumns.get(1).primaryKey);
                assertEquals(Arrays.asList("PRAGMA table_xinfo('composite rows')",
                        "PRAGMA table_info('composite rows')"), pragmas);

                SqliteEditor.Page page = editor.loadPage(table, "", null, true, 0, 1);
                assertEquals(3, page.totalRows);
                assertEquals(3, page.pageCount);
                assertEquals(1, page.rows.size());
                assertEquals(Arrays.asList("part_no", "tenant", "payload"), page.columnNames);
                assertFalse(page.keys.get(0).usesRowId());
                assertArrayEquals(new Object[]{"alpha", 7L}, page.keys.get(0).primaryKeyValues);
                assertEquals("before", page.rows.get(0)[2].text);
                SqliteEditor.Page next = editor.loadPage(table, "", null, true, 1, 1);
                assertArrayEquals(new Object[]{"alpha", 8L}, next.keys.get(0).primaryKeyValues);

                editor.updateCell(table, page.keys.get(0), "payload", "after");
                SqliteEditor.Page updated = editor.loadPage(table, "", null, true, 0, 1);
                assertEquals("after", updated.rows.get(0)[2].text);
            }
            // Reopen after the real session closes: only the full composite key's row changed.
            try (SQLiteDatabase database = SQLiteDatabase.openDatabase(
                    fixture.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY);
                 Cursor rows = database.rawQuery("SELECT tenant, part_no, payload"
                         + " FROM \"composite rows\" ORDER BY tenant, part_no", null)) {
                assertTrue(rows.moveToNext());
                assertEquals("alpha", rows.getString(0));
                assertEquals(7L, rows.getLong(1));
                assertEquals("after", rows.getString(2));
                assertTrue(rows.moveToNext());
                assertEquals("alpha", rows.getString(0));
                assertEquals(8L, rows.getLong(1));
                assertEquals("other part", rows.getString(2));
                assertTrue(rows.moveToNext());
                assertEquals("beta", rows.getString(0));
                assertEquals(7L, rows.getLong(1));
                assertEquals("other tenant", rows.getString(2));
                assertFalse(rows.moveToNext());
            }
        } finally {
            SQLiteDatabase.deleteDatabase(fixture);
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
