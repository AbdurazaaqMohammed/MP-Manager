package io.github.abdurazaaqmohammed.domain.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.database.sqlite.SQLiteBlobTooBigException;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import io.github.abdu.domain.database.SqlitePageRules;

/**
 * Bake cases 1-4 and 7 for the SQLite page rules.
 * Shapes mirror SqliteLargeRowPreviewTest.java lines 27-79, de-typed.
 */
public class SqlitePageRulesTest {

    @Test
    public void overflowDetection() {
        // Bake case 1. Mirrors SqliteLargeRowPreviewTest.java lines 27-33.
        assertTrue(SqlitePageRules.isCursorWindowOverflow(
                new SQLiteBlobTooBigException("Row too big to fit into CursorWindow")));
        assertTrue(SqlitePageRules.isCursorWindowOverflow(
                new RuntimeException("wrap",
                        new IllegalStateException("Couldn't read row 0, col 1 from CursorWindow"))));
        assertFalse(SqlitePageRules.isCursorWindowOverflow(
                new IllegalArgumentException("syntax error")));
    }

    @Test
    public void truncatesLargeColumns() {
        // Bake case 2. Mirrors SqliteLargeRowPreviewTest.java lines 38-58, de-typed.
        String sql = SqlitePageRules.buildSafePageSql(
                "kv", Arrays.asList("key", "value"), "", null, true, 0, 100,
                "_mp_rid", "rowid", null, "_mp_trunc_");
        assertTrue(sql.contains("substr(\"value\", 1, 4096)"));
        assertTrue(sql.contains("zeroblob(0)"));
        assertTrue(sql.contains("\"_mp_trunc_1\""));
        assertTrue(sql.contains("FROM \"kv\" ORDER BY \"_mp_rid\" ASC LIMIT 100 OFFSET 0"));
    }

    @Test
    public void truncAliasCollision() {
        // Bake case 3. Mirrors SqliteLargeRowPreviewTest.java lines 62-79, de-typed.
        String sql = SqlitePageRules.buildSafePageSql(
                "t", Collections.singletonList("_mp_trunc_0"), "", null, true, 0, 100,
                "_mp_rid", "rowid", null, "_mp_trunc_");
        assertFalse(sql.contains("ELSE -1 END AS \"_mp_trunc_0\""));
        assertTrue(sql.contains("ELSE -1 END AS \"_mp_trunc__0\""));
    }

    @Test
    public void picksUnshadowedAlias() {
        // Bake case 4. Inputs follow the loadTable shape (SqliteEditor.java line 471).
        assertEquals("rowid", SqlitePageRules.chooseRowIdAlias(Arrays.asList("id", "note")));
        assertEquals("_rowid_", SqlitePageRules.chooseRowIdAlias(Collections.singletonList("rowid")));
        assertNull(SqlitePageRules.chooseRowIdAlias(Arrays.asList("rowid", "_rowid_", "oid")));
    }

    @Test
    public void identityClauseForms() {
        // Bake case 7. Shapes follow runUpdate and readBlob
        // (SqliteEditor.java lines 1111, 1112, 1209, 1212).
        StringBuilder rowIdWhere = new StringBuilder();
        SqlitePageRules.appendIdentityWhere(rowIdWhere, "_rowid_", null);
        assertEquals(" WHERE \"_rowid_\" = ?", rowIdWhere.toString());

        StringBuilder pkWhere = new StringBuilder();
        SqlitePageRules.appendIdentityWhere(pkWhere, null, Arrays.asList("a", "b"));
        assertEquals(" WHERE \"a\" IS ? AND \"b\" IS ?", pkWhere.toString());

        Object[] rowIdArgs = SqlitePageRules.identityArguments(7L, null);
        assertEquals(1, rowIdArgs.length);
        assertEquals(Long.valueOf(7L), rowIdArgs[0]);

        Object[] pkArgs = SqlitePageRules.identityArguments(0L, new Object[]{"va", "vb"});
        assertEquals(2, pkArgs.length);
        assertEquals("va", pkArgs[0]);
        assertEquals("vb", pkArgs[1]);
    }
}
