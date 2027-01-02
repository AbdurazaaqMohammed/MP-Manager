package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import io.github.abdu.domain.viewer.nativecode.DartMetadata;

public class DartMetadataTest {

    @Test
    public void null_maps_become_empty_and_unmodifiable() {
        DartMetadata d = new DartMetadata(false, null, null);
        assertFalse(d.supported);
        assertTrue(d.poolAnnotations.isEmpty());
        assertTrue(d.functionNames.isEmpty());
        assertThrows(UnsupportedOperationException.class,
                () -> d.poolAnnotations.put(1L, "x"));
        assertThrows(UnsupportedOperationException.class,
                () -> d.functionNames.put(1L, "y"));
    }

    @Test
    public void constructor_copies_maps() {
        Map<Long, String> pool = new HashMap<>();
        Map<Long, String> fns = new HashMap<>();
        pool.put(16L, "num:one");
        fns.put(32L, "main");
        DartMetadata d = new DartMetadata(true, pool, fns);
        pool.put(48L, "late");
        fns.put(64L, "late");
        assertEquals(1, d.poolAnnotations.size());
        assertEquals(1, d.functionNames.size());
        assertEquals("num:one", d.poolAnnotations.get(16L));
        assertEquals("main", d.functionNames.get(32L));
        assertThrows(UnsupportedOperationException.class,
                () -> d.poolAnnotations.put(64L, "z"));
    }
}