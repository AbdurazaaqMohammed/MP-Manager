package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import io.github.abdu.domain.viewer.nativecode.DecompileRequest;
import io.github.abdu.domain.viewer.nativecode.DisasmLine;

public class DecompileRequestTest {

    @Test
    public void null_arguments_normalize_to_defaults() {
        DecompileRequest r = new DecompileRequest(null, null, null, 0x10L, 0x20L, null, true,
                null, null, null);
        assertEquals("", r.functionName);
        assertEquals("", r.rawName);
        assertEquals("", r.libraryUri);
        assertEquals("AArch64", r.arch);
        assertEquals(0, r.instructions.size());
        assertEquals(0, r.symbolNames.size());
        assertEquals(0, r.poolAnnotations.size());
    }

    @Test
    public void collections_copied_and_unmodifiable() {
        List<DisasmLine> lines = new ArrayList<>();
        Map<Long, String> symbols = new HashMap<>();
        symbols.put(1L, "main");
        DecompileRequest r = new DecompileRequest("f", "f", "lib.so", 1L, 2L, "AArch64", false,
                lines, symbols, null);
        symbols.put(2L, "evil");
        assertEquals(1, r.symbolNames.size());
        try {
            r.symbolNames.put(3L, "x");
            fail("map mutation allowed");
        } catch (UnsupportedOperationException expected) {
            // Expected: the request exposes unmodifiable views.
        }
        try {
            r.instructions.add(null);
            fail("list mutation allowed");
        } catch (UnsupportedOperationException expected) {
            // Expected: the request exposes unmodifiable views.
        }
        assertEquals(0, r.poolAnnotations.size());
    }
}