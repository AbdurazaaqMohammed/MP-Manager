package io.github.abdu.feature.sqlite;

import android.database.Cursor;

import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.sqlite.SqliteEditor;
import io.github.abdu.feature.sqlite.SqliteSession;

/** Exercises the actual fallback with host-only Cursor/SqliteSession interface fakes. */
public class SqliteColumnFallbackTest {

    private static final String TABLE = "we'ird \"table\"";
    private static final String XINFO = "PRAGMA table_xinfo('we''ird \"table\"')";
    private static final String INFO = "PRAGMA table_info('we''ird \"table\"')";
    private static final String[] INFO_COLUMNS = {
            "cid", "name", "type", "notnull", "dflt_value", "pk"
    };
    private static final String[] XINFO_COLUMNS = {
            "cid", "name", "type", "notnull", "dflt_value", "pk", "hidden"
    };

    @Test
    public void emptyColumnVendorCursorFallsBackAndClosesBeforeRetry() {
        CursorFixture xinfo = new CursorFixture(new String[0]);
        CursorFixture info = tableInfo();
        Queries queries = new Queries(xinfo, info);

        assertTableInfo(SqliteEditor.readColumns(queries.session, TABLE));

        assertEquals(Arrays.asList(XINFO, INFO), queries.statements);
        assertEquals(1, xinfo.closeCalls);
        assertEquals(1, info.closeCalls);
    }

    @Test
    public void missingRequiredMetadataFallsBack() {
        CursorFixture xinfo = new CursorFixture(new String[]{"name"}, new Object[]{"id"});
        Queries queries = new Queries(xinfo, tableInfo());

        assertTableInfo(SqliteEditor.readColumns(queries.session, TABLE));

        assertEquals(Arrays.asList(XINFO, INFO), queries.statements);
        assertEquals(1, xinfo.closeCalls);
    }

    @Test
    public void xinfoWithoutHiddenMetadataFallsBack() {
        CursorFixture xinfo = tableInfo();
        Queries queries = new Queries(xinfo, tableInfo());

        assertTableInfo(SqliteEditor.readColumns(queries.session, TABLE));

        assertEquals(Arrays.asList(XINFO, INFO), queries.statements);
        assertEquals(1, xinfo.closeCalls);
    }

    @Test
    public void xinfoWithMetadataButNoRowsFallsBack() {
        CursorFixture xinfo = new CursorFixture(XINFO_COLUMNS);
        Queries queries = new Queries(xinfo, tableInfo());

        assertTableInfo(SqliteEditor.readColumns(queries.session, TABLE));

        assertEquals(Arrays.asList(XINFO, INFO), queries.statements);
        assertEquals(1, xinfo.closeCalls);
    }

    @Test
    public void xinfoWithNoUsableNamesFallsBack() {
        CursorFixture xinfo = new CursorFixture(XINFO_COLUMNS,
                new Object[]{0, null, "INTEGER", 0, null, 0, 0});
        Queries queries = new Queries(xinfo, tableInfo());

        assertTableInfo(SqliteEditor.readColumns(queries.session, TABLE));

        assertEquals(Arrays.asList(XINFO, INFO), queries.statements);
        assertEquals(1, xinfo.closeCalls);
    }

    @Test
    public void rawQueryFailureFallsBack() {
        Queries queries = new Queries(new IllegalStateException("unsupported xinfo"), tableInfo());

        assertTableInfo(SqliteEditor.readColumns(queries.session, TABLE));

        assertEquals(Arrays.asList(XINFO, INFO), queries.statements);
    }

    @Test
    public void lazyReadFailureClosesCursorAndDiscardsPartialMetadata() {
        CursorFixture xinfo = new CursorFixture(XINFO_COLUMNS,
                new Object[]{0, "partial", "BLOB", 0, null, 0, 0});
        xinfo.failAfterRows = 1;
        xinfo.readFailure = new IllegalStateException("failed while stepping xinfo");
        Queries queries = new Queries(xinfo, tableInfo());

        assertTableInfo(SqliteEditor.readColumns(queries.session, TABLE));

        assertEquals(Arrays.asList(XINFO, INFO), queries.statements);
        assertEquals(1, xinfo.closeCalls);
    }

    @Test
    public void normalXinfoRetainsHiddenAndGeneratedFlagsWithoutFallback() {
        CursorFixture xinfo = new CursorFixture(XINFO_COLUMNS,
                new Object[]{0, "base", "INTEGER", 0, null, 1, 0},
                new Object[]{1, "secret", "TEXT", 0, null, 0, 1},
                new Object[]{2, "virtual_value", "INTEGER", 0, null, 0, 2},
                new Object[]{3, "stored_value", null, 1, null, 0, 3},
                new Object[]{4, "", "TEXT", 0, "''", 0, 0});
        Queries queries = new Queries(xinfo);

        List<SqliteEditor.Column> columns = SqliteEditor.readColumns(queries.session, TABLE);

        assertEquals(5, columns.size());
        assertFalse(columns.get(0).hidden);
        assertFalse(columns.get(0).generated);
        assertTrue(columns.get(1).hidden);
        assertFalse(columns.get(1).generated);
        assertTrue(columns.get(2).generated);
        assertFalse(columns.get(2).hidden);
        assertTrue(columns.get(3).generated);
        assertFalse(columns.get(3).hidden);
        assertEquals("", columns.get(3).declaredType);
        assertTrue(columns.get(3).notNull);
        assertEquals("", columns.get(4).name);
        assertEquals("''", columns.get(4).defaultValue);
        assertEquals(Arrays.asList(XINFO), queries.statements);
        assertEquals(1, xinfo.closeCalls);
    }

    @Test
    public void bothQueryFailuresRemainAvailable() {
        IllegalStateException xinfoFailure = new IllegalStateException("xinfo unavailable");
        IllegalStateException infoFailure = new IllegalStateException("database disk image is malformed");
        Queries queries = new Queries(xinfoFailure, infoFailure);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> SqliteEditor.readColumns(queries.session, TABLE));

        assertSame(infoFailure, failure.getCause());
        assertEquals(1, failure.getSuppressed().length);
        assertSame(xinfoFailure, failure.getSuppressed()[0]);
        assertTrue(failure.getMessage().contains(TABLE));
        assertTrue(failure.getMessage().contains(infoFailure.getMessage()));
        assertEquals(Arrays.asList(XINFO, INFO), queries.statements);
    }

    @Test
    public void bothEmptyCursorsFailInsteadOfReturningGuessedMetadata() {
        CursorFixture xinfo = new CursorFixture(new String[0]);
        CursorFixture info = new CursorFixture(INFO_COLUMNS);
        Queries queries = new Queries(xinfo, info);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> SqliteEditor.readColumns(queries.session, TABLE));

        assertTrue(failure.getCause().getMessage().contains("no usable columns"));
        assertTrue(failure.getSuppressed()[0] instanceof IllegalArgumentException);
        assertEquals(Arrays.asList(XINFO, INFO), queries.statements);
        assertEquals(1, xinfo.closeCalls);
        assertEquals(1, info.closeCalls);
    }

    @Test
    public void fallbackReadFailureClosesCursorAndRetainsBothErrors() {
        IllegalStateException xinfoFailure = new IllegalStateException("unsupported xinfo");
        CursorFixture info = tableInfo();
        info.failAfterRows = 1;
        info.readFailure = new IllegalStateException("failed while stepping table_info");
        Queries queries = new Queries(xinfoFailure, info);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> SqliteEditor.readColumns(queries.session, TABLE));

        assertSame(info.readFailure, failure.getCause());
        assertSame(xinfoFailure, failure.getSuppressed()[0]);
        assertEquals(1, info.closeCalls);
    }

    private static CursorFixture tableInfo() {
        return new CursorFixture(INFO_COLUMNS,
                new Object[]{0, "id", "INTEGER", 1, null, 1},
                new Object[]{1, "note", "TEXT", 0, "'hello'", 0});
    }

    private static void assertTableInfo(List<SqliteEditor.Column> columns) {
        assertEquals(2, columns.size());
        SqliteEditor.Column id = columns.get(0);
        assertEquals("id", id.name);
        assertEquals("INTEGER", id.declaredType);
        assertTrue(id.notNull);
        assertEquals(1, id.primaryKey);
        assertNull(id.defaultValue);
        assertFalse(id.generated);
        assertFalse(id.hidden);
        SqliteEditor.Column note = columns.get(1);
        assertEquals("note", note.name);
        assertEquals("TEXT", note.declaredType);
        assertFalse(note.notNull);
        assertEquals(0, note.primaryKey);
        assertEquals("'hello'", note.defaultValue);
        assertFalse(note.generated);
        assertFalse(note.hidden);
    }

    /** Only rawQuery is allowed; every retry must close the preceding cursor first. */
    private static final class Queries {
        final List<String> statements = new ArrayList<>();
        final SqliteSession session;

        Queries(Object... responses) {
            session = (SqliteSession) Proxy.newProxyInstance(SqliteSession.class.getClassLoader(),
                    new Class<?>[]{SqliteSession.class}, (proxy, method, args) -> {
                        if (!"rawQuery".equals(method.getName())) {
                            throw new AssertionError("Unexpected session call: " + method.getName());
                        }
                        int index = statements.size();
                        assertTrue("Unexpected extra query", index < responses.length);
                        if (index > 0 && responses[index - 1] instanceof CursorFixture) {
                            assertEquals("Previous cursor closed before retry", 1,
                                    ((CursorFixture) responses[index - 1]).closeCalls);
                        }
                        statements.add((String) args[0]);
                        assertNull(args[1]);
                        Object response = responses[index];
                        if (response instanceof RuntimeException) throw (RuntimeException) response;
                        return ((CursorFixture) response).cursor;
                    });
        }
    }

    /** No Android stub implementations or mocking library are needed on the host JVM. */
    private static final class CursorFixture {
        final Cursor cursor;
        int position = -1;
        int closeCalls;
        int failAfterRows = -1;
        RuntimeException readFailure;

        CursorFixture(String[] names, Object[]... rows) {
            cursor = (Cursor) Proxy.newProxyInstance(Cursor.class.getClassLoader(),
                    new Class<?>[]{Cursor.class}, (proxy, method, args) -> {
                        String operation = method.getName();
                        if ("close".equals(operation)) {
                            closeCalls++;
                            return null;
                        }
                        assertEquals("Cursor accessed after close", 0, closeCalls);
                        if ("getColumnIndexOrThrow".equals(operation)) {
                            int index = Arrays.asList(names).indexOf((String) args[0]);
                            if (index < 0) {
                                throw new IllegalArgumentException("column '" + args[0]
                                        + "' does not exist. Available columns: " + Arrays.toString(names));
                            }
                            return index;
                        }
                        if ("moveToNext".equals(operation)) {
                            if (failAfterRows >= 0 && position + 1 >= failAfterRows) throw readFailure;
                            return ++position < rows.length;
                        }
                        if ("getString".equals(operation) || "getInt".equals(operation)
                                || "isNull".equals(operation)) {
                            Object value = rows[position][(Integer) args[0]];
                            if ("isNull".equals(operation)) return value == null;
                            if ("getString".equals(operation)) return value == null ? null : value.toString();
                            return value == null ? 0 : ((Number) value).intValue();
                        }
                        throw new AssertionError("Unexpected cursor call: " + operation);
                    });
        }
    }
}
