package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.diff.DiffMinimapMath;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.ui.editor.diff.DiffMinimapMath.MarkerKind;

/** Unit tests for unified diff minimap bucket quantization and fast-scroll slider math. */
public class DiffMinimapMathTest {

    @Test
    public void populateBucketsMapsTagsAndPrioritizesInsertDeleteOverChange() {
        int ins = 0xFF3FB950;
        int del = 0xFFE5534B;
        int chg = 0xFF4C8ED9;
        int[] buckets = new int[4];

        List<MarkerKind> kinds = new ArrayList<>();
        kinds.add(MarkerKind.NONE);   // bucket 0
        kinds.add(MarkerKind.NONE);   // bucket 0
        kinds.add(MarkerKind.CHANGE); // bucket 1
        kinds.add(MarkerKind.INSERT); // bucket 1 -> overrides CHANGE
        kinds.add(MarkerKind.NONE);   // bucket 2
        kinds.add(MarkerKind.DELETE); // bucket 2
        kinds.add(MarkerKind.NONE);   // bucket 3
        kinds.add(MarkerKind.NONE);   // bucket 3

        DiffMinimapMath.populateBuckets(kinds, buckets, ins, del, chg);
        assertEquals(0, buckets[0]);
        assertEquals(ins, buckets[1]);
        assertEquals(del, buckets[2]);
        assertEquals(0, buckets[3]);
    }

    @Test
    public void thumbHeightRespectsMinimumFloorAndTrackBounds() {
        float h = DiffMinimapMath.computeThumbHeight(1000f, 100, 10000, 56f);
        assertEquals(56f, h, 0.001f);

        float proportional = DiffMinimapMath.computeThumbHeight(1000f, 500, 1000, 56f);
        assertEquals(500f, proportional, 0.001f);

        float clampedTrack = DiffMinimapMath.computeThumbHeight(40f, 10, 1000, 56f);
        assertEquals(40f, clampedTrack, 0.001f);
    }

    @Test
    public void targetAdapterPositionClampsAcrossRange() {
        assertEquals(0, DiffMinimapMath.targetAdapterPosition(-0.5f, 100));
        assertEquals(99, DiffMinimapMath.targetAdapterPosition(1.5f, 100));
        assertEquals(50, DiffMinimapMath.targetAdapterPosition(0.5f, 101));
        assertEquals(0, DiffMinimapMath.targetAdapterPosition(0.75f, 0));
        assertTrue(DiffMinimapMath.targetAdapterPosition(0.25f, 100) > 0);
    }
}
