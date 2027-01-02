package io.github.abdurazaaqmohammed.domain.compare.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import io.github.abdu.domain.compare.arsc.ArscCompareOptions;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.compare.dex.DexCompareOptions;
import io.github.abdu.domain.compare.dex.MtcrExportRequest;
import io.github.abdu.domain.compare.dex.ComparedClass;
import io.github.abdu.domain.compare.dex.ComparedClass;
import io.github.abdu.domain.compare.dex.ComparedClass;
import io.github.abdu.domain.compare.dex.ComparedClass;
import io.github.abdu.domain.compare.dex.ComparedClass;
import io.github.abdu.domain.compare.dex.ComparedClass;

public class MtcrExportRequestTest {

    @Test
    public void null_defaults_and_option_defaults() {
        MtcrExportRequest r = new MtcrExportRequest(new File("/t/a.mtcr"), false, null, null, null, null, null, null, null);
        assertTrue(r.entries.isEmpty());
        assertEquals(false, r.dexOptions.any());
        assertEquals(true, r.arscOptions.ignoreResourceIds);
        assertEquals(true, r.arscOptions.includeTypeInfo);
        assertEquals(false, r.arscOptions.includeStringPool);
        assertEquals("", r.name1);
        assertEquals("", r.name2);
        assertNull(r.paths1);
        assertNull(r.paths2);
    }

    @Test
    public void defensive_copies_and_paths() {
        List<ComparedClass> entries = new ArrayList<>();
        entries.add(new ComparedClass("La/b;", ComparedClass.Status.ADDED));
        List<String> paths = new ArrayList<>();
        paths.add("one");
        MtcrExportRequest r = new MtcrExportRequest(new File("/t/a.mtcr"), true, entries,
                new DexCompareOptions(true, false, false, true), new ArscCompareOptions(), paths, null, "n1", "n2");
        entries.clear();
        assertEquals(1, r.entries.size());
        assertEquals("a/b", r.entries.get(0).displayName());
        try {
            r.entries.add(new ComparedClass("x", ComparedClass.Status.REMOVED));
            fail("entries must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
        paths.add("two");
        assertEquals(1, r.paths1.size());
        assertEquals("n1", r.name1);
        assertEquals("n2", r.name2);
    }
}