package io.github.abdu.feature.sqlite;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteBlobTooBigException;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;

import io.github.abdu.ui.database.DatabaseOpen;
import io.github.abdu.feature.sqlite.SqliteEditor;

public class SqliteLargeRowPreviewTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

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

    @Test
    public void safePageSqlAvoidsTruncAliasCollisionWithRealColumn() {
        SqliteEditor.TableInfo table = new SqliteEditor.TableInfo(
                "t",
                "table",
                "CREATE TABLE t (_mp_trunc_0 TEXT)",
                false,
                false,
                false,
                Collections.singletonList(
                        new SqliteEditor.Column("_mp_trunc_0", "TEXT", false, 0, null, false, false)),
                Collections.emptyList(),
                "rowid",
                true);

        String sql = SqliteEditor.buildSafePageSql(
                table, new SqliteEditor.Filter("", null), null, true, 0, 100, "_mp_rid");
        assertFalse(sql.contains("ELSE -1 END AS \"_mp_trunc_0\""));
        assertTrue(sql.contains("ELSE -1 END AS \"_mp_trunc__0\""));
    }

    @Test
    public void resolvesMainDatabaseForWalAndShmSidecars() throws Exception {
        File dir = tmp.newFolder("sessions");
        File mainDb = new File(dir, "opencode-android-termux.db");
        assertTrue(mainDb.createNewFile());
        File wal = new File(dir, "opencode-android-termux.db-wal");
        File shm = new File(dir, "opencode-android-termux.db-shm");
        File orphanWal = new File(dir, "missing.db-wal");

        assertTrue(DatabaseOpen.isSqliteSidecarName(wal.getName()));
        assertTrue(DatabaseOpen.isSqliteSidecarName(shm.getName()));
        assertFalse(DatabaseOpen.isSqliteSidecarName(mainDb.getName()));

        assertEquals(mainDb, DatabaseOpen.resolveMainDatabaseForSidecar(wal));
        assertEquals(mainDb, DatabaseOpen.resolveMainDatabaseForSidecar(shm));
        assertNull(DatabaseOpen.resolveMainDatabaseForSidecar(orphanWal));
        assertNull(DatabaseOpen.resolveMainDatabaseForSidecar(mainDb));
    }
}
