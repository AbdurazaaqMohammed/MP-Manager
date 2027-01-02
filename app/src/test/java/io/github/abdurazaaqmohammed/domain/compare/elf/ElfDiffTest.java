package io.github.abdurazaaqmohammed.domain.compare.elf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.compare.elf.ElfChange;
import io.github.abdu.domain.compare.elf.ElfDiff;
import io.github.abdu.domain.compare.elf.ElfFieldChange;
import io.github.abdu.domain.compare.elf.ElfSnapshot;

public class ElfDiffTest {

    @Test
    public void kind_counts_with_null_tolerance() {
        ElfDiff d = new ElfDiff(null, null, "handle");
        d.sections.add(new ElfChange(ElfChange.Kind.ADDED, ".text", null, null, null));
        d.sections.add(null);
        d.symbols.add(new ElfChange(ElfChange.Kind.REMOVED, "foo", "x", "y", "gone"));
        d.functions.add(new ElfChange(ElfChange.Kind.CHANGED, "main", "a", "b", "moved"));
        d.summary.add(new ElfFieldChange("entry", "0x1000", "0x2000"));
        assertEquals(1, d.addedCount(d.sections));
        assertEquals(1, d.removedCount(d.symbols));
        assertEquals(1, d.changedCount(d.functions));
        assertEquals(0, d.removedCount(d.sections));
        assertEquals(0, d.addedCount(null));
        assertEquals("handle", d.sourceHandle());
        assertTrue(d.a != d.b && d.a.label.isEmpty());
        assertTrue(d.summary.get(0).changed());
    }

    @Test
    public void report_layout_and_cap_line() {
        ElfDiff d = new ElfDiff(new ElfSnapshot(), new ElfSnapshot());
        d.a.label = "libA";
        d.a.path = "/a.so";
        d.b.label = "libB";
        d.b.path = "/b.so";
        d.summary.add(new ElfFieldChange("entry", "0x1", "0x2"));
        d.sections.add(new ElfChange(ElfChange.Kind.ADDED, ".text", "", "", ""));
        d.symbols.add(new ElfChange(ElfChange.Kind.REMOVED, "foo", "", "", "gone"));
        d.functions.add(new ElfChange(ElfChange.Kind.CHANGED, "main", "", "", "moved"));
        String r = d.report();
        assertTrue(r.contains("A: libA (/a.so)"));
        assertTrue(r.contains("B: libB (/b.so)"));
        assertTrue(r.contains("entry: 0x1  ->  0x2  [changed]"));
        assertTrue(r.contains("Sections: 1 added, 0 removed, 0 changed"));
        assertTrue(r.contains("  + .text"));
        assertTrue(r.contains("  - foo (gone)"));
        assertTrue(r.contains("  ~ main: moved"));
        assertTrue(!r.contains("capped at"));
        d.truncated = true;
        assertTrue(d.report().contains("capped at 2000 entries"));
        assertTrue(d.report().endsWith("Static comparison only. Neither file was executed.\n"));
    }
}