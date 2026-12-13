package com.apk.axml.aXMLUtils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.apk.axml.serializableItems.ResEntry;

import org.junit.Test;

import java.util.Arrays;

public class AttributeIdIndexTest {

    @Test
    public void findsIdsForAttributeEntriesOnly() {
        AttributeIdIndex index = new AttributeIdIndex(Arrays.asList(
                new ResEntry(0x7F010001, "@attr/customAttr", ""),
                new ResEntry(0x7F020001, "@string/label", ""),
                new ResEntry(0x7F030001, "@style/Theme", "")));

        assertEquals(0x7F010001, index.find("customAttr"));
        assertEquals(-1, index.find("label"));
        assertEquals(-1, index.find("Theme"));
        assertEquals(-1, index.find("missing"));
        assertEquals(-1, index.find(null));
    }

    @Test
    public void ignoresZeroAndDuplicateIds() {
        AttributeIdIndex index = new AttributeIdIndex(Arrays.asList(
                new ResEntry(0, "@attr/zero", ""),
                new ResEntry(-4, "@attr/negative", ""),
                new ResEntry(0x7F010001, "@attr/dup", ""),
                new ResEntry(0x7F010009, "@attr/dup", "")));

        assertEquals(-1, index.find("zero"));
        assertEquals(-1, index.find("negative"));
        assertEquals(0x7F010001, index.find("dup"));
    }

    @Test
    public void nullTableFindsNothing() {
        AttributeIdIndex index = new AttributeIdIndex(null);
        assertTrue(index.isEmpty());
        assertFalse(index.find("anything") > 0);
    }
}
