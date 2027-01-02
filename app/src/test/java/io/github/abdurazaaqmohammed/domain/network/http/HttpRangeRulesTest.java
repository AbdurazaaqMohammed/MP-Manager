package io.github.abdurazaaqmohammed.domain.network.http;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import io.github.abdu.domain.network.http.HttpRangeRules;

public class HttpRangeRulesTest {

    @Test public void fullRange() {
        assertArrayEquals(new long[]{0, 99}, HttpRangeRules.parseRange("bytes=0-99", 1000));
    }

    @Test public void openEndRange() {
        assertArrayEquals(new long[]{500, 999}, HttpRangeRules.parseRange("bytes=500-", 1000));
    }

    @Test public void suffixRange() {
        assertArrayEquals(new long[]{800, 999}, HttpRangeRules.parseRange("bytes=-200", 1000));
    }

    @Test public void multiRangeRejected() {
        assertNull(HttpRangeRules.parseRange("bytes=0-1,3-4", 1000));
    }

    @Test public void invertedRangeRejected() {
        assertNull(HttpRangeRules.parseRange("bytes=9-5", 1000));
    }

    @Test public void startPastSizeRejected() {
        assertNull(HttpRangeRules.parseRange("bytes=1000-", 1000));
    }

    @Test public void emptyFileRejected() {
        assertNull(HttpRangeRules.parseRange("bytes=0-", 0));
    }

    @Test public void nonBytesUnitRejected() {
        assertNull(HttpRangeRules.parseRange("items=0-1", 10));
    }
}