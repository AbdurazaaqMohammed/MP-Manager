package com.apk.axml.aXMLUtils;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ResourceIdMapLayoutTest {

    @Test
    public void allUnresolvedGivesEmptyMap() {
        assertEquals(0, ResourceIdMapLayout.build(new int[]{-1, -1, -1}).length);
        assertEquals(0, ResourceIdMapLayout.build(new int[0]).length);
        assertEquals(0, ResourceIdMapLayout.build(null).length);
    }

    @Test
    public void keepsAlignmentAcrossGaps() {
        assertArrayEquals(new int[]{0x7F010001, 0, 0x7F010002},
                ResourceIdMapLayout.build(new int[]{0x7F010001, -1, 0x7F010002}));
    }

    @Test
    public void idAfterUnresolvedStringIsNotDropped() {
        // The old writer stopped at the first string without an id, which
        // silently removed this one.
        assertArrayEquals(new int[]{0, 0, 0x7F010003},
                ResourceIdMapLayout.build(new int[]{-1, -1, 0x7F010003}));
    }

    @Test
    public void trailingUnresolvedStringsAreTrimmed() {
        assertArrayEquals(new int[]{0x7F010001},
                ResourceIdMapLayout.build(new int[]{0x7F010001, -1, -1}));
    }

    @Test
    public void zeroIdsAreTreatedAsGaps() {
        assertArrayEquals(new int[]{0, 0x7F010002},
                ResourceIdMapLayout.build(new int[]{0, 0x7F010002}));
    }
}
