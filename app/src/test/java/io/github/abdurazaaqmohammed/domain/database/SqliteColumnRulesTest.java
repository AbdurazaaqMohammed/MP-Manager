package io.github.abdurazaaqmohammed.domain.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.database.SqliteColumnRules;

/**
 * Bake case 12 for the SQLite column label rules.
 * Inputs follow the loadTable shape in SqliteEditor.java.
 */
public class SqliteColumnRulesTest {

    @Test
    public void columnLabelRules() {
        // Bake case 12. Outputs follow SqliteEditor.java lines 329-369.
        assertEquals("ANY", SqliteColumnRules.typeLabel(""));
        assertEquals("INTEGER", SqliteColumnRules.typeLabel("integer"));

        assertTrue(SqliteColumnRules.isIntegerPrimaryKey("integer", 1));
        assertFalse(SqliteColumnRules.isIntegerPrimaryKey("integer", 2));
        assertFalse(SqliteColumnRules.isIntegerPrimaryKey("TEXT", 1));

        assertTrue(SqliteColumnRules.isBlobType("BLOB"));
        assertFalse(SqliteColumnRules.isBlobType("text"));

        assertEquals("INTEGER · PRIMARY KEY · NOT NULL",
                SqliteColumnRules.describe("integer", 1, true, false, null));
        assertEquals("ANY", SqliteColumnRules.describe("", 0, false, false, null));
        assertEquals("TEXT · DEFAULT 'x'",
                SqliteColumnRules.describe("text", 0, false, false, "'x'"));

        assertEquals("PRIMARY KEY · NOT NULL · GENERATED · DEFAULT 5",
                SqliteColumnRules.constraints(1, true, true, "5"));
        assertEquals("\u2014", SqliteColumnRules.constraints(0, false, false, null));
    }
}
