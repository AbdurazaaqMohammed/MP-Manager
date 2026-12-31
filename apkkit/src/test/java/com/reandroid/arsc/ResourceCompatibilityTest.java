package com.reandroid.arsc;

import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.coder.EncodeResult;
import com.reandroid.arsc.coder.ReferenceString;
import com.reandroid.arsc.coder.ValueCoder;
import com.reandroid.arsc.io.BlockReader;
import com.reandroid.arsc.value.ValueType;
import com.reandroid.utils.collection.ArrayCollection;
import java.io.EOFException;
import org.junit.Test;
import static org.junit.Assert.*;

public class ResourceCompatibilityTest {
    @Test public void dynamicReferencesRetainBothTypeAndData() {
        for (ValueType type : new ValueType[]{ValueType.DYNAMIC_REFERENCE, ValueType.DYNAMIC_ATTRIBUTE}) {
            String prefix = type == ValueType.DYNAMIC_REFERENCE ? "@@" : "??";
            assertEquals(type, ReferenceString.parseReference(prefix + "string/title").getValueType());
            for (int id : new int[]{0, 0x7f010203, 0x81010203}) {
                String text = id == 0 ? ValueCoder.decode(type, 0) : ValueCoder.decodeUnknownResourceId(type, id);
                assertTrue(text, text.startsWith(prefix));
                EncodeResult result = ValueCoder.encodeUnknownResourceId(text);
                assertNotNull(text, result);
                assertEquals(text, type, result.valueType);
                assertEquals(text, id, result.value);
            }
        }
    }

    @Test public void multiPackageNamespacesAreDistinct() {
        TableBlock table = TableBlock.createEmpty();
        PackageBlock first = table.getOrCreatePackage(0x7f, "example.first");
        assertTrue(first.getUri().endsWith("res-auto"));
        PackageBlock second = table.getOrCreatePackage(0x80, "example.second");
        assertNotEquals(first.getUri(), second.getUri());
        assertTrue(first.packageNameMatches(first.getUri()));
        assertFalse(first.packageNameMatches(second.getUri()));
    }

    @Test public void failedReadsDoNotAdvanceTheCursor() throws Exception {
        try (BlockReader reader = new BlockReader(new byte[]{1, 2, 3}, 1, 2)) {
            byte[] buffer = new byte[3];
            assertThrows(IndexOutOfBoundsException.class, () -> reader.readFully(buffer, 4, 0));
            assertThrows(EOFException.class, () -> reader.readFully(buffer));
            assertEquals(0, reader.getPosition());
            reader.readFully(buffer, 1, 2);
            assertArrayEquals(new byte[]{0, 2, 3}, buffer);
        }
    }

    @Test public void insertionAndGrowthPreserveSpareCapacity() {
        ArrayCollection<Integer> list = new ArrayCollection<>();
        for (int i = 0; i < 500; i++) list.add(0, i);
        list.setSize(750);
        for (int i = 0; i < 500; i++) assertEquals(Integer.valueOf(499 - i), list.get(i));
        list.ensureCapacity(10);
        int required = list.availableCapacity() + 5;
        list.ensureCapacity(required);
        assertTrue(list.availableCapacity() >= required);
    }
}
