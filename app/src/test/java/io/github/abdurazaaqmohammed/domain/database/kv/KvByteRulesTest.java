package io.github.abdurazaaqmohammed.domain.database.kv;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.abdu.feature.database.kv.KeyValueEditor;
import io.github.abdu.domain.database.kv.KvByteRules;

/** Bake cases 26, 27, 28 from A2.md test case list. */
public class KvByteRulesTest {

    @Test
    public void isPrintableCases() {
        assertTrue(KvByteRules.isPrintable("hi\n\r\t".getBytes()));
        assertFalse(KvByteRules.isPrintable(new byte[] {0, 1, 2}));
        assertTrue(KvByteRules.isPrintable(new byte[0]));
    }

    @Test
    public void hexLowercaseAndLimit() {
        assertEquals("0a0b", KvByteRules.hex(new byte[] {0x0a, 0x0b}, 64));
        assertEquals("0001\u2026", KvByteRules.hex(new byte[] {0, 1, 2, 3}, 2));
    }

    /** Row 27: parseHex reuses feature/sqlite/SqliteSqlUtils.parseHex via the origin delegator. */
    @Test
    public void parseHexWhitespaceAndInvalid() {
        assertArrayEquals(new byte[] {0x0a, 0x0b}, KeyValueEditor.parseHex("0a 0b"));
        assertNull(KeyValueEditor.parseHex("zz"));
        assertEquals(0, KeyValueEditor.parseHex("").length);
        assertNull(KeyValueEditor.parseHex("abc"));
    }
}