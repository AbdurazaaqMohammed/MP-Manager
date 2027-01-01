package io.github.abdurazaaqmohammed.ui.viewer.compare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.abdurazaaqmohammed.re.impl.compare.ElfComparer;

public class ElfComparerTest {

    private static ElfComparer.Snapshot base() {
        ElfComparer.Snapshot snap = new ElfComparer.Snapshot();
        snap.label = "base";
        snap.arch = "AArch64";
        snap.abi = "arm64-v8a";
        snap.is64 = true;
        snap.entry = 0x1000;
        snap.fileSize = 4096;
        snap.sha256 = "aaa";
        snap.buildId = "build-a";
        snap.functionCount = 1;
        snap.instructionCount = 10;
        snap.sections.add(new ElfComparer.SectionInfo(
                ".text", 1, 1, "AX", 0x1000, 100));
        snap.sections.add(new ElfComparer.SectionInfo(
                ".bss", 2, 8, "WA", 0x3000, 64));
        snap.symbols.add(new ElfComparer.SymbolInfo(
                "Java_com_example_Foo_bar", ElfComparer.SymbolInfo.EXPORT,
                "FUNC", "GLOBAL", 0x1000, 32));
        snap.symbols.add(new ElfComparer.SymbolInfo(
                "malloc", ElfComparer.SymbolInfo.IMPORT, "FUNC", "GLOBAL", 0, 0));
        snap.functions.add(new ElfComparer.FunctionInfo(
                "Java_com_example_Foo_bar", "Java_com_example_Foo_bar",
                0x1000, 32, 2, 8, true));
        return snap;
    }

    @Test
    public void detectsHeaderAndCountChanges() {
        ElfComparer.Snapshot left = base();
        ElfComparer.Snapshot right = base();
        right.entry = 0x2000;
        right.fileSize = 8192;
        right.buildId = "build-b";
        right.functionCount = 3;
        ElfComparer.Diff diff = ElfComparer.compare(left, right);
        int changed = 0;
        for (ElfComparer.FieldChange field : diff.summary) {
            if (field.changed()) changed++;
        }
        assertTrue(changed >= 4);
    }

    @Test
    public void detectsSectionAddRemoveAndChange() {
        ElfComparer.Snapshot left = base();
        ElfComparer.Snapshot right = base();
        right.sections.clear();
        right.sections.add(new ElfComparer.SectionInfo(
                ".text", 1, 1, "AX", 0x1000, 128));
        right.sections.add(new ElfComparer.SectionInfo(
                ".rodata", 2, 1, "A", 0x2000, 48));
        ElfComparer.Diff diff = ElfComparer.compare(left, right);
        assertEquals(1, diff.addedCount(diff.sections));
        assertEquals(1, diff.removedCount(diff.sections));
        assertEquals(1, diff.changedCount(diff.sections));
        boolean added = false;
        boolean removed = false;
        boolean changed = false;
        for (ElfComparer.Change change : diff.sections) {
            if (change.kind == ElfComparer.Kind.ADDED && ".rodata".equals(change.key)) {
                added = true;
            } else if (change.kind == ElfComparer.Kind.REMOVED && ".bss".equals(change.key)) {
                removed = true;
            } else if (change.kind == ElfComparer.Kind.CHANGED && ".text".equals(change.key)) {
                changed = true;
                assertTrue(change.detail.contains("128"));
            }
        }
        assertTrue(added);
        assertTrue(removed);
        assertTrue(changed);
    }

    @Test
    public void detectsSymbolAndFunctionChanges() {
        ElfComparer.Snapshot left = base();
        ElfComparer.Snapshot right = base();
        right.symbols.clear();
        right.symbols.add(new ElfComparer.SymbolInfo(
                "Java_com_example_Foo_bar__I", ElfComparer.SymbolInfo.EXPORT,
                "FUNC", "GLOBAL", 0x1000, 48));
        right.symbols.add(new ElfComparer.SymbolInfo(
                "free", ElfComparer.SymbolInfo.IMPORT, "FUNC", "GLOBAL", 0, 0));
        right.functions.clear();
        right.functions.add(new ElfComparer.FunctionInfo(
                "Java_com_example_Foo_bar__I", "Java_com_example_Foo_bar(int)",
                0x1000, 48, 3, 12, true));
        ElfComparer.Diff diff = ElfComparer.compare(left, right);
        assertEquals(2, diff.addedCount(diff.symbols));
        assertEquals(2, diff.removedCount(diff.symbols));
        assertEquals(1, diff.addedCount(diff.functions));
        assertEquals(1, diff.removedCount(diff.functions));
    }

    @Test
    public void reportListsEverySection() {
        ElfComparer.Snapshot left = base();
        ElfComparer.Snapshot right = base();
        right.sections.set(0, new ElfComparer.SectionInfo(
                ".text", 1, 1, "AX", 0x1000, 128));
        ElfComparer.Diff diff = ElfComparer.compare(left, right);
        String report = diff.report();
        assertTrue(report.contains("ELF comparison report"));
        assertTrue(report.contains("Sections:"));
        assertTrue(report.contains("Symbols:"));
        assertTrue(report.contains("Functions:"));
        assertTrue(report.contains("~ .text"));
        assertTrue(report.contains("size 100 -> 128"));
        assertTrue(report.contains("Static comparison only"));
    }

    @Test
    public void identicalSnapshotsHaveNoChanges() {
        ElfComparer.Diff diff = ElfComparer.compare(base(), base());
        assertEquals(0, diff.addedCount(diff.sections));
        assertEquals(0, diff.removedCount(diff.sections));
        assertEquals(0, diff.changedCount(diff.sections));
        assertEquals(0, diff.addedCount(diff.symbols));
        assertEquals(0, diff.changedCount(diff.symbols));
        assertFalse(diff.truncated);
        for (ElfComparer.FieldChange field : diff.summary) {
            assertFalse(field.changed());
        }
    }
}
