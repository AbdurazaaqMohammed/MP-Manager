package io.github.abdurazaaqmohammed.domain.settings;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.settings.BackupIntervalRules;

/**
 * Tests for BackupIntervalRules.
 * Each method has at least four cases. The cases cover 0, a negative value, and a maximum boundary.
 * All assertions were checked by hand.
 */
public class BackupIntervalRulesTest {

    // clampFreedBytes, source line 4339

    @Test
    public void clampFreedBytesNormalCase() {
        // before = 100, after = 40. Result: 100 - 40 = 60.
        Assert.assertEquals(60L, BackupIntervalRules.defaultInstance.clampFreedBytes(100L, 40L));
    }

    @Test
    public void clampFreedBytesZeroCase() {
        // before = 100, after = 100. Result: 100 - 100 = 0.
        Assert.assertEquals(0L, BackupIntervalRules.defaultInstance.clampFreedBytes(100L, 100L));
    }

    @Test
    public void clampFreedBytesNegativeResult() {
        // before = 40, after = 100. Result: max(0, -60) = 0.
        Assert.assertEquals(0L, BackupIntervalRules.defaultInstance.clampFreedBytes(40L, 100L));
    }

    @Test
    public void clampFreedBytesNegativeInput() {
        // before = -50, after = 20. Result: max(0, -70) = 0.
        Assert.assertEquals(0L, BackupIntervalRules.defaultInstance.clampFreedBytes(-50L, 20L));
    }

    @Test
    public void clampFreedBytesMaxBoundary() {
        // before = Long.MAX_VALUE, after = 1. Result: Long.MAX_VALUE - 1 = 9223372036854775806.
        Assert.assertEquals(9223372036854775806L,
                BackupIntervalRules.defaultInstance.clampFreedBytes(Long.MAX_VALUE, 1L));
    }

    // positiveGuard, source lines 1421, 2234, 2245

    @Test
    public void positiveGuardNormalCase() {
        // value = 5. Result: max(1, 5) = 5.
        Assert.assertEquals(5, BackupIntervalRules.defaultInstance.positiveGuard(5));
    }

    @Test
    public void positiveGuardZeroCase() {
        // value = 0. Result: max(1, 0) = 1.
        Assert.assertEquals(1, BackupIntervalRules.defaultInstance.positiveGuard(0));
    }

    @Test
    public void positiveGuardNegativeCase() {
        // value = -3. Result: max(1, -3) = 1.
        Assert.assertEquals(1, BackupIntervalRules.defaultInstance.positiveGuard(-3));
    }

    @Test
    public void positiveGuardMaxBoundary() {
        // value = Integer.MAX_VALUE. Result: max(1, Integer.MAX_VALUE) = Integer.MAX_VALUE.
        Assert.assertEquals(Integer.MAX_VALUE, BackupIntervalRules.defaultInstance.positiveGuard(Integer.MAX_VALUE));
    }

    // clampInRange, source lines 2287-2289

    @Test
    public void clampInRangeNormalCase() {
        // value = 5, lo = 1, hi = 10. Result: max(1, min(5, 10)) = 5.
        Assert.assertEquals(5, BackupIntervalRules.defaultInstance.clampInRange(5, 1, 10));
    }

    @Test
    public void clampInRangeBelowLowBound() {
        // value = -2, lo = 1, hi = 10. Result: max(1, min(-2, 10)) = max(1, -2) = 1.
        Assert.assertEquals(1, BackupIntervalRules.defaultInstance.clampInRange(-2, 1, 10));
    }

    @Test
    public void clampInRangeAboveHighBound() {
        // value = 20, lo = 1, hi = 10. Result: max(1, min(20, 10)) = max(1, 10) = 10.
        Assert.assertEquals(10, BackupIntervalRules.defaultInstance.clampInRange(20, 1, 10));
    }

    @Test
    public void clampInRangeZeroCase() {
        // value = 0, lo = 1, hi = 10. Result: max(1, min(0, 10)) = max(1, 0) = 1.
        Assert.assertEquals(1, BackupIntervalRules.defaultInstance.clampInRange(0, 1, 10));
    }

    @Test
    public void clampInRangeMaxBoundary() {
        // value = Integer.MAX_VALUE, lo = 1, hi = Integer.MAX_VALUE. Result: max(1, min(MAX, MAX)) = Integer.MAX_VALUE.
        Assert.assertEquals(Integer.MAX_VALUE,
                BackupIntervalRules.defaultInstance.clampInRange(Integer.MAX_VALUE, 1, Integer.MAX_VALUE));
    }
}
