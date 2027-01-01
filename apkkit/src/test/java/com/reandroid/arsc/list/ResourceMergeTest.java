package com.reandroid.arsc.list;

import com.reandroid.arsc.array.TypeBlockArray;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.header.TypeHeader;
import com.reandroid.arsc.value.Entry;

import org.junit.Test;

import static org.junit.Assert.*;

public class ResourceMergeTest {
    private static TypeBlockArray types() {
        return new PackageBlock().getOrCreateSpecTypePair(1, "bool").getTypeBlockArray();
    }

    private static EntryItemList sparse() {
        EntryItemList entries = types().createNext().getEntryArray();
        entries.setOffsetType(TypeHeader.OFFSET_SPARSE);
        return entries;
    }

    @Test public void mergeUsesLastDuplicateAndReusesNewConfiguration() {
        TypeBlockArray destination = types();
        TypeBlock first = destination.createNext();
        TypeBlock last = destination.createNext();
        TypeBlockArray source = types();
        source.createNext().getOrCreateEntry(1).setValueAsBoolean(true);
        for (int i = 2; i <= 3; i++) {
            TypeBlock block = source.createNext();
            block.getResConfig().setLanguage("fr");
            block.getOrCreateEntry(i).setValueAsBoolean(true);
        }
        destination.merge(source);
        assertEquals(3, destination.size());
        assertTrue(first.isEmpty());
        assertEquals(Boolean.TRUE, last.getEntry(1).getValueAsBoolean());
        assertEquals(2, destination.get(2).getEntryArray().countNonNull());
        assertSame(destination.get(2), destination.getTypeBlock(source.get(1).getResConfig()));
    }

    @Test public void sparseMergePreservesObjectsAndSourceOwnership() {
        EntryItemList destination = sparse();
        Entry original = destination.getOrCreate(5);
        original.setValueAsBoolean(true);
        Entry placeholder = destination.getOrCreate(8);
        EntryItemList source = sparse();
        for (int id : new int[]{0, 5, 7, 8, 65535}) {
            source.getOrCreate(id).setValueAsBoolean(true);
        }
        destination.merge(source);
        assertEquals(5, destination.size());
        assertSame(original, destination.get(1));
        assertSame(placeholder, destination.get(3));
        for (int i = 0; i < source.size(); i++) {
            Entry entry = source.get(i);
            assertSame(source, entry.getParent());
            assertNotSame(entry, destination.get(i));
            assertSame(destination.get(i), destination.getEntry(entry.getId()));
            assertEquals(Boolean.TRUE, destination.get(i).getValueAsBoolean());
        }
        assertNull(destination.getEntry(6));
    }

    @Test public void denseGapsStayLazyAcrossSparseMergeAndConversion() {
        EntryItemList source = types().createNext().getEntryArray();
        source.getOrCreate(4096).setValueAsBoolean(true);
        EntryItemList destination = sparse();
        destination.merge(source);
        assertNull(source.getStored(100));
        assertEquals(1, destination.size());
        Entry entry = destination.getEntry(4096);
        destination.setOffsetType(TypeHeader.OFFSET_32);
        assertSame(entry, destination.getStored(4096));
        assertNull(destination.getStored(100));
        assertEquals(Boolean.TRUE, entry.getValueAsBoolean());
    }

    @Test public void duplicateSparseIdsUseFirstMatchAndUpperInsertionBound() {
        EntryItemList entries = sparse();
        entries.getOrCreate(3);
        entries.getOrCreate(4);
        entries.getOrCreate(7);
        EntryItemOffsetList offsets = entries.getOffsetReferenceList();
        offsets.get(1).setIdx(3);
        assertEquals(0, offsets.indexOfIdx(3));
        assertEquals(2, offsets.findSortPoint(3));
        EntryItemList source = sparse();
        source.getOrCreate(3).setValueAsBoolean(true);
        entries.merge(source);
        assertEquals(Boolean.TRUE, entries.get(0).getValueAsBoolean());
        assertTrue(entries.get(1).isNull());
    }
}
