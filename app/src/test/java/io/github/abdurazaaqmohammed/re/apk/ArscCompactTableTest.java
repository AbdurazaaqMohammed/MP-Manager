package io.github.abdurazaaqmohammed.re.apk;

import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.header.TypeHeader;
import com.reandroid.arsc.io.BlockReader;
import com.reandroid.arsc.item.OffsetItem;
import com.reandroid.arsc.list.EntryItemList;
import com.reandroid.arsc.list.EntryItemOffsetList;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ValueType;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import static org.junit.Assert.*;

public class ArscCompactTableTest {
    private static final int LARGE = 200_000;

    @Test public void exactReadAcceptsChunksAndLeavesTrailingBytes() throws IOException {
        ByteArrayInputStream stream = chunks(new byte[]{1, 2, 3, 4, 5});
        assertArrayEquals(new byte[]{1, 2, 3, 4}, new BlockReader(stream, 4).getBytes());
        assertEquals(5, stream.read());
        assertThrows(IOException.class, () -> new BlockReader(chunks(new byte[3]), 4));
    }

    @Test public void offsetsRejectTruncationForBothReaders() {
        EntryItemOffsetList offsets = new TypeBlock().getEntryArray().getOffsetReferenceList();
        for (int size : new int[]{2, LARGE}) {
            offsets.getCountReference().set(size);
            byte[] truncated = new byte[size * 4 - 1];
            assertThrows(IOException.class, () -> offsets.readBytes(new BlockReader(truncated)));
            assertThrows(IOException.class, () -> offsets.readBytes(new ByteArrayInputStream(truncated)));
        }
    }

    @Test public void compactTransitionPreservesOffsetsAndEncoding() throws IOException {
        EntryItemOffsetList offsets = new TypeBlock().getEntryArray().getOffsetReferenceList();
        offsets.getCountReference().set(2);
        assertEquals(8, offsets.readBytes(chunks(new byte[]{12, 0, 0, 0, -1, -1, -1, -1})));
        offsets.setSize(LARGE);
        assertEquals(12, offsets.get(0).getOffset());
        assertTrue(offsets.get(1).isNoEntry());
        assertTrue(offsets.get(LARGE - 1).isNoEntry());
        offsets.get(LARGE - 1).setOffset(48);
        offsets.setSize(LARGE + 1);
        assertTrue(offsets.get(LARGE).isNoEntry());
        offsets.setSize(LARGE);
        offsets.setCreator(OffsetItem.CREATOR_OFFSET16);
        assertEquals(LARGE * 2, offsets.countBytes());
        assertEquals(48, offsets.get(LARGE - 1).getOffset());
        assertTrue(offsets.get(1).isNoEntry());
        offsets.setCreator(OffsetItem.CREATOR_OFFSET32);
        assertEquals(12, offsets.get(0).getOffset());
        assertEquals(48, offsets.get(LARGE - 1).getOffset());
    }

    @Test public void compactReadSkipsInvalidOffsetsAndKeepsFurthestPosition() throws IOException {
        EntryItemList entries = new TypeBlock().getEntryArray();
        EntryItemOffsetList offsets = entries.getOffsetReferenceList();
        offsets.setSize(LARGE);
        offsets.get(0).setOffset(16);
        offsets.get(1).setOffset(0);
        offsets.get(2).setOffset(Integer.MAX_VALUE);
        offsets.get(3).setOffset(-2);
        TypeBlock source = new TypeBlock();
        source.getOrCreateEntry(0).setValueAsRaw(ValueType.DEC, 11);
        source.getOrCreateEntry(1).setValueAsRaw(ValueType.DEC, 22);
        BlockReader reader = new BlockReader(source.getEntryArray().getBytes());
        entries.readChildes(reader);
        assertEquals(32, reader.getPosition());
        assertEquals(22, entries.get(0).getResValue().getData());
        assertEquals(11, entries.get(1).getResValue().getData());
        assertTrue(offsets.get(2).isNoEntry());
        assertTrue(offsets.get(3).isNoEntry());
        assertEquals(2, entries.countNonNull());
    }

    @Test public void frameworkSizedConfigurationsPreserveEditedHoles() throws IOException {
        for (int size : new int[]{127, 128, 2322}) {
            TypeBlock type = new TypeBlock();
            type.setId(1);
            type.getOrCreateEntry(size - 1).setValueAsRaw(ValueType.DEC, 42);
            type = reload(type);
            assertEquals(size, type.size());
            assertEquals(1, type.realSize());
            type.getOrCreateEntry(7).setValueAsRaw(ValueType.DEC, 12);
            type = reload(type);
            assertEquals(2, type.realSize());
            assertEquals(12, type.getEntry(7).getResValue().getData());
            assertEquals(42, type.getEntry(size - 1).getResValue().getData());
        }
    }

    @Test public void holesAreIndependentAndEditsSurviveReload() throws IOException {
        TypeBlock type = new TypeBlock();
        type.setId(1);
        type.getOrCreateEntry(7).setValueAsRaw(ValueType.DEC, 70);
        type = reload(type);
        Entry first = type.iterator().next();
        Entry second = type.getEntry(1);
        assertNotSame(first, second);
        assertSame(second, type.getOrCreateEntry(1));
        assertEquals(1, second.getId());
        second.setValueAsRaw(ValueType.DEC, 10);
        assertTrue(first.isNull());
        assertTrue(type.getEntry(2).isNull());
        type = reload(type);
        assertEquals(10, type.getEntry(1).getResValue().getData());
        assertEquals(70, type.getEntry(7).getResValue().getData());
        assertEquals(2, type.realSize());
    }

    @Test public void sparseCreationAndConversionPreserveIds() throws IOException {
        TypeBlock type = new TypeBlock();
        type.setId(1);
        type.getEntryArray().setOffsetType(TypeHeader.OFFSET_SPARSE);
        Entry entry = type.getOrCreateEntry(9);
        assertSame(entry, type.getOrCreateEntry(9));
        assertEquals(1, type.size());
        entry.setValueAsRaw(ValueType.DEC, 90);
        type.getOrCreateEntry(3).setValueAsRaw(ValueType.DEC, 30);
        type = reload(type);
        assertEquals(90, type.getEntry(9).getResValue().getData());
        type.getEntryArray().setOffsetType(TypeHeader.OFFSET_16);
        type = reload(type);
        assertTrue(type.getEntry(0).isNull());
        assertEquals(30, type.getEntry(3).getResValue().getData());
        type.getEntryArray().setOffsetType(TypeHeader.OFFSET_SPARSE);
        type = reload(type);
        assertEquals(2, type.size());
        assertEquals(90, type.getEntry(9).getResValue().getData());
    }

    private static TypeBlock reload(TypeBlock type) throws IOException {
        type.refresh();
        TypeBlock result = new TypeBlock();
        result.readBytes(new BlockReader(type.getBytes()));
        return result;
    }

    private static ByteArrayInputStream chunks(byte[] bytes) {
        return new ByteArrayInputStream(bytes) {
            @Override public int read(byte[] buffer, int offset, int length) {
                return super.read(buffer, offset, Math.min(2, length));
            }
        };
    }
}
