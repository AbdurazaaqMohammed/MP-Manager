package io.github.abdurazaaqmohammed.feature.sqlite;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import io.github.abdu.feature.sqlite.SqliteSqlUtils;

public class SqliteSqlUtilsTest {

    @Test
    public void quoteIdentifierEscapesDoubleQuotes() {
        assertEquals("\"plain\"", SqliteSqlUtils.quoteIdentifier("plain"));
        assertEquals("\"we\"\"ird\"", SqliteSqlUtils.quoteIdentifier("we\"ird"));
    }

    @Test
    public void quoteStringLiteralHandlesNullAndQuotes() {
        assertEquals("NULL", SqliteSqlUtils.quoteStringLiteral(null));
        assertEquals("'it''s'", SqliteSqlUtils.quoteStringLiteral("it's"));
    }

    @Test
    public void containsPatternEscapesWildcards() {
        assertEquals("%100\\%\\_done%", SqliteSqlUtils.containsPattern("100%_done"));
        assertEquals("%a\\\\b%", SqliteSqlUtils.containsPattern("a\\b"));
    }

    @Test
    public void firstKeywordSkipsComments() {
        assertEquals("SELECT", SqliteSqlUtils.firstKeyword("  -- note\n /* block */ select 1"));
        assertEquals("INSERT", SqliteSqlUtils.firstKeyword("INSERT INTO t VALUES (1)"));
        assertEquals("", SqliteSqlUtils.firstKeyword("   "));
    }

    @Test
    public void resultStatementsAreDetected() {
        assertTrue(SqliteSqlUtils.isResultStatement("SELECT"));
        assertTrue(SqliteSqlUtils.isResultStatement("PRAGMA"));
        assertTrue(SqliteSqlUtils.isResultStatement("EXPLAIN"));
        assertTrue(SqliteSqlUtils.isResultStatement("VALUES"));
        assertFalse(SqliteSqlUtils.isResultStatement("UPDATE"));
    }

    @Test
    public void splitStatementsRespectsStringsAndComments() {
        List<String> statements = SqliteSqlUtils.splitStatements(
                "SELECT ';' AS semi; -- trailing ; comment\nUPDATE t SET a = 'x;y';");
        assertEquals(2, statements.size());
        assertEquals("SELECT ';' AS semi", statements.get(0));
        assertEquals("-- trailing ; comment\nUPDATE t SET a = 'x;y'", statements.get(1));
    }

    @Test
    public void splitStatementsKeepsTriggerBodyWhole() {
        String sql = "CREATE TRIGGER tr AFTER INSERT ON t BEGIN UPDATE t SET a = 1; END;";
        List<String> statements = SqliteSqlUtils.splitStatements(sql);
        assertEquals(1, statements.size());
        assertEquals(sql.trim(), statements.get(0));
    }

    @Test
    public void splitStatementsHandlesBracketsAndBackticks() {
        List<String> statements = SqliteSqlUtils.splitStatements(
                "SELECT [a;b] FROM `t;t`; SELECT 2;");
        assertEquals(2, statements.size());
        assertEquals("SELECT [a;b] FROM `t;t`", statements.get(0));
        assertEquals("SELECT 2", statements.get(1));
    }

    @Test
    public void abbreviateKeepsSurrogatePairs() {
        String text = "abc" + new String(Character.toChars(0x1F600)) + "def";
        String shortened = SqliteSqlUtils.abbreviate(text, 4);
        assertEquals("abc\u2026", shortened);
    }

    @Test
    public void singleLineCollapsesWhitespace() {
        assertEquals("a b c", SqliteSqlUtils.singleLine("a\tb\r\nc"));
    }

    @Test
    public void formatBytesUsesReadableUnits() {
        assertEquals("512 B", SqliteSqlUtils.formatBytes(512));
        assertEquals("1.0 KB", SqliteSqlUtils.formatBytes(1024));
        assertEquals("1.5 MB", SqliteSqlUtils.formatBytes(1024L * 1024L + 512L * 1024L));
    }
}
