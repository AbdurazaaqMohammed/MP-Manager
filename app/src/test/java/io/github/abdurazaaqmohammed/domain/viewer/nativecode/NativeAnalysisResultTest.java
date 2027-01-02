package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;
import io.github.abdu.domain.viewer.nativecode.NativeAnalysisResult;
import io.github.abdu.domain.viewer.nativecode.NativeFunctionInfo;

public class NativeAnalysisResultTest {

    @Test
    public void null_defaults() {
        NativeAnalysisResult bare = new NativeAnalysisResult(null, null, null, 0, 0, false, null, false);
        assertTrue(bare.functions.isEmpty());
        assertTrue(bare.xrefs.isEmpty());
        assertTrue(bare.byAddress.isEmpty());
        assertTrue(bare.limitations.isEmpty());
        assertEquals(false, bare.truncated);
        assertEquals(false, bare.armModeUncertain);
        try {
            bare.functions.add(new NativeFunctionInfo(1L, 1L, "r", "d", false, false, 0, 0));
            fail("functions must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
    }

    @Test
    public void defense_and_counters() {
        List<NativeFunctionInfo> fns = new ArrayList<>();
        fns.add(new NativeFunctionInfo(4096L, 64L, "Java_a_b", "a_b", true, true, 3, 12));
        Map<Long, NativeFunctionInfo> byAddress = new LinkedHashMap<>();
        byAddress.put(4096L, fns.get(0));
        List<String> limits = new ArrayList<>();
        limits.add("thumb");
        NativeAnalysisResult r = new NativeAnalysisResult(fns, new ArrayList<>(), byAddress,
                12, 64, true, limits, true);
        fns.clear();
        byAddress.clear();
        limits.clear();
        assertEquals(1, r.functions.size());
        assertEquals(1, r.byAddress.size());
        assertEquals("a_b", r.byAddress.get(4096L).displayName);
        assertEquals(true, r.byAddress.get(4096L).jni);
        assertEquals(1, r.limitations.size());
        assertEquals(12, r.instructionCount);
        assertEquals(64, r.executableBytes);
        assertEquals(true, r.truncated);
        assertEquals(true, r.armModeUncertain);
    }
}
