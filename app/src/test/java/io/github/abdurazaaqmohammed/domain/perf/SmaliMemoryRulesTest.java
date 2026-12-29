package io.github.abdurazaaqmohammed.domain.perf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SmaliMemoryRulesTest {

    private final SmaliMemoryRules rules = SmaliMemoryRules.defaultInstance;

    @Test
    public void budgetHonorsFloorAndCap() {
        // 24MB input: 24MB/3 = 8MB, floor keeps 8MB, cap keeps 8MB, half is 4MB.
        assertEquals(4L * 1024 * 1024, rules.smaliCacheBudget(3 * 8 * 1024 * 1024));
        // Zero input: 0/3 = 0, floor lifts to 8MB, half is 4MB.
        assertEquals(4L * 1024 * 1024, rules.smaliCacheBudget(0));
        // 3GB input: 3GB/3 = 1GB, cap cuts to 256MB, half is 128MB.
        assertEquals(128L * 1024 * 1024, rules.smaliCacheBudget(3L * 1024 * 1024 * 1024));
        assertSame(SmaliMemoryRules.defaultInstance, rules);
    }

    @Test
    public void budgetIsCappedAndMonotonic() {
        // 768MB input: 768MB/3 = 256MB, cap holds 256MB, half is 128MB.
        assertEquals(128L * 1024 * 1024, rules.smaliCacheBudget(768L * 1024 * 1024));
        // Inputs above the cap point all clamp to the same 128MB result.
        assertEquals(128L * 1024 * 1024, rules.smaliCacheBudget(12L * 1024 * 1024 * 1024));
        // Negative input falls to the floor like zero does.
        assertEquals(4L * 1024 * 1024, rules.smaliCacheBudget(-1));
        // Budget never exceeds half of the cap.
        assertTrue(rules.smaliCacheBudget(Long.MAX_VALUE) <= 128L * 1024 * 1024);
    }
}
