package io.github.abdurazaaqmohammed.domain.database;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.database.SqlQueryRules;

public class SqlQueryRulesTest {
    private static final SqlQueryRules R = SqlQueryRules.defaultInstance;

    @Test(expected = IllegalArgumentException.class)
    public void quoteIdentifierRejectsNull() {
        R.quoteIdentifier(null);
    }

    @Test
    public void quoteIdentifierDoublesQuotes() {
        assertEquals("\"users\"", R.quoteIdentifier("users"));
        assertEquals("\"a\"\"b\"", R.quoteIdentifier("a\"b"));
    }

    @Test
    public void quoteStringLiteralNullAndEscapes() {
        assertEquals("NULL", R.quoteStringLiteral(null));
        assertEquals("'O''Brien'", R.quoteStringLiteral("O'Brien"));
    }

    @Test
    public void escapeLikeAndContains() {
        assertEquals("", R.escapeLike(null));
        assertEquals("100\\%\\_\\\\", R.escapeLike("100%_\\"));
        assertEquals("%a\\%b%", R.containsPattern("a%b"));
    }

    @Test
    public void buildFilterClauseVariants() {
        assertEquals("", R.buildFilterClause(new String[]{"a"}, ""));
        assertEquals("", R.buildFilterClause(new String[0], "x"));
        assertEquals("CAST(\"a\" AS TEXT) LIKE ? ESCAPE '\\' OR CAST(\"b\" AS TEXT) LIKE ? ESCAPE '\\'",
                R.buildFilterClause(new String[]{"a", "b"}, "q"));
    }

    @Test
    public void buildOrderByVariants() {
        assertEquals(" ORDER BY \"c\" DESC, \"id\" ASC",
                R.buildOrderBy("c", false, new String[]{"id"}));
        assertEquals(" ORDER BY \"id\" ASC", R.buildOrderBy(null, true, new String[]{"id"}));
        assertEquals("", R.buildOrderBy(null, true, null));
    }

    @Test
    public void buildSelectAndCount() {
        assertEquals("SELECT * FROM \"t\" WHERE x=1 ORDER BY \"a\" ASC LIMIT 10 OFFSET 5",
                R.buildSelectQuery("t", "x=1", " ORDER BY \"a\" ASC", 10, 5));
        assertEquals("SELECT * FROM \"t\" LIMIT 0 OFFSET 0",
                R.buildSelectQuery("t", null, null, 0, 0));
        assertEquals("SELECT count(*) FROM \"t\"", R.buildCountQuery("t", ""));
        assertEquals("SELECT count(*) FROM \"t\" WHERE a=2", R.buildCountQuery("t", "a=2"));
    }

    @Test
    public void insertRendering() {
        assertEquals("NULL", R.renderInsertValue(true, false, "ignored"));
        assertEquals("42", R.renderInsertValue(false, true, "42"));
        assertEquals("'hi'", R.renderInsertValue(false, false, "hi"));
        assertEquals("INSERT INTO \"t\" (\"a\", \"b\") VALUES (1, 'x');",
                R.buildRowInsert("t", new String[]{"a", "b"}, new String[]{"1", "'x'"}));
        assertEquals("INSERT INTO \"table\" (\"a\") VALUES (NULL);",
                R.buildRowInsert(null, new String[]{"a"}, new String[]{"NULL"}));
    }

    @Test
    public void safeFileNameReplacesBadChars() {
        assertEquals("a_b-c.d_", R.safeFileName("a/b-c.d "));
        assertEquals("_", R.safeFileName("#"));
    }
}
