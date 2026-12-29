package io.github.abdurazaaqmohammed.domain.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ElfStructureReaderDomainRulesTest {
    private final ElfStructureReaderDomainRules r = ElfStructureReaderDomainRules.defaultInstance;

    @Test
    public void cases0() {
        assertEquals("DT_NULL", r.dynamicTagName(0L));
        assertEquals("DT_NEEDED", r.dynamicTagName(1L));
        assertEquals("DT_0xffffffffffffffff", r.dynamicTagName(-1L));
        assertEquals("DT_0x64", r.dynamicTagName(100L));
        assertEquals("DT_0x400", r.dynamicTagName(1024L));
        assertEquals("NOTE_0", r.noteTypeName("", 0));
        assertEquals("NOTE_1", r.noteTypeName("", 1));
        assertEquals("NOTE_-1", r.noteTypeName("", -1));
        assertEquals("NOTE_10", r.noteTypeName("", 10));
        assertEquals("NOTE_255", r.noteTypeName("", 255));
        assertEquals("NOTE_-16", r.noteTypeName("", -16));
        assertEquals("NOTE_0 (a)", r.noteTypeName("a", 0));
        assertEquals("NOTE_1 (a)", r.noteTypeName("a", 1));
        assertEquals("NOTE_-1 (a)", r.noteTypeName("a", -1));
        assertEquals("NOTE_10 (a)", r.noteTypeName("a", 10));
        assertEquals("NOTE_255 (a)", r.noteTypeName("a", 255));
        assertEquals("NOTE_-16 (a)", r.noteTypeName("a", -16));
        assertEquals(8, r.encodedSize(0));
        assertEquals(-1, r.encodedSize(1));
        assertEquals(-1, r.encodedSize(-1));
        assertEquals(2, r.encodedSize(10));
        assertEquals(-1, r.encodedSize(255));
        assertEquals(8, r.encodedSize(-16));
        assertEquals("0x0", r.typeName(0));
    }

    @Test
    public void cases1() {
        assertEquals("REL", r.typeName(1));
        assertEquals("0xffffffff", r.typeName(-1));
        assertEquals("0xa", r.typeName(10));
        assertEquals("0xff", r.typeName(255));
        assertEquals("0xfffffff0", r.typeName(-16));
    }
}