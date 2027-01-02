package io.github.abdurazaaqmohammed.domain.compare.hex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import io.github.abdu.domain.compare.hex.HexDiffResult;
import io.github.abdu.domain.compare.hex.HexRun;

public class HexDiffResultTest {

    @Test
    public void statistics_across_run_types() {
        HexDiffResult r = new HexDiffResult(20, 17, Arrays.asList(
                new HexRun(HexRun.TYPE_EQUAL, 0, 0, 8, 8),
                new HexRun(HexRun.TYPE_MODIFIED, 8, 8, 4, 6),
                new HexRun(HexRun.TYPE_INSERT, 12, 12, 0, 3),
                new HexRun(HexRun.TYPE_DELETE, 12, 15, 5, 0),
                null));
        assertEquals(3, r.changedRegions);
        assertEquals(14, r.changedBytes);
        assertEquals(3, r.insertedBytes);
        assertEquals(5, r.removedBytes);
        assertFalse(r.identical());
        assertEquals(20, r.leftSize());
        assertEquals(17, r.rightSize());
    }

    @Test
    public void identical_result_and_row_count() {
        HexDiffResult same = new HexDiffResult(8, 8, Arrays.asList(
                new HexRun(HexRun.TYPE_EQUAL, 0, 0, 8, 8)));
        assertTrue(same.identical());
        assertEquals(1, same.rowCount());
        HexDiffResult rows = new HexDiffResult(0, 0, Arrays.asList(
                new HexRun(HexRun.TYPE_EQUAL, 0, 0, 8, 8),
                new HexRun(HexRun.TYPE_MODIFIED, 8, 8, 9, 1),
                null));
        assertEquals(3, rows.rowCount());
        assertEquals(9, rows.changedBytes);
        assertTrue(new HexDiffResult(0, 0, null).identical());
        assertEquals(0, new HexDiffResult(0, 0, null).rowCount());
    }
}