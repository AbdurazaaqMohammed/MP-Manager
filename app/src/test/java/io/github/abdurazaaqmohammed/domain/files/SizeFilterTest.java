package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.files.SizeFilter;

/**
 * Unit checks for {@link SizeFilter} expression parsing and boundary semantics.
 */
public class SizeFilterTest {

    @Test
    public void lessThanZeroNeverMatchesZeroOrPositiveLengths() {
        SizeFilter.Range range = SizeFilter.parse("<0");
        assertFalse(range.matches(0L));
        assertFalse(range.matches(1L));
        assertFalse(range.matches(1024L));
    }

    @Test
    public void lessThanOrEqualZeroMatchesZeroOnly() {
        SizeFilter.Range range = SizeFilter.parse("<=0");
        assertTrue(range.matches(0L));
        assertFalse(range.matches(1L));
    }

    @Test
    public void comparisonAndRangeBoundsMatchExpectedSizes() {
        SizeFilter.Range gt10k = SizeFilter.parse(">10K");
        assertEquals(10241L, gt10k.minBytes());
        assertFalse(gt10k.matches(10240L));
        assertTrue(gt10k.matches(10241L));

        SizeFilter.Range span = SizeFilter.parse("1K-2K");
        assertFalse(span.matches(1023L));
        assertTrue(span.matches(1024L));
        assertTrue(span.matches(2048L));
        assertFalse(span.matches(2049L));
    }
}
