package io.github.abdurazaaqmohammed.domain.compare.axml;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.compare.axml.AxmlArchiveResult;
import io.github.abdu.domain.compare.axml.AxmlFileChange;

public class AxmlArchiveResultTest {

    @Test
    public void null_defaults_and_has_changes() {
        AxmlArchiveResult bare = new AxmlArchiveResult(null, 0, 0, 0, 0);
        assertTrue(bare.files.isEmpty());
        assertNull(bare.sourceHandle());
        assertEquals(false, bare.hasChanges());
        assertEquals(true, new AxmlArchiveResult(null, 0, 0, 1, 0).hasChanges());
        try {
            bare.files.add(new AxmlFileChange("a.xml", AxmlFileChange.Kind.ADDED, 0L, 2L));
            fail("files must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
    }

    @Test
    public void counts_source_handle_and_delta() {
        List<AxmlFileChange> files = new ArrayList<>();
        files.add(new AxmlFileChange("r/vals.xml", null, 100L, 140L));
        Object handle = new Object();
        AxmlArchiveResult r = new AxmlArchiveResult(files, 1, 2, 3, 0, handle);
        files.clear();
        assertEquals(1, r.files.size());
        assertEquals(AxmlFileChange.Kind.MODIFIED, r.files.get(0).kind);
        assertEquals(40L, r.files.get(0).sizeDelta());
        assertEquals(true, r.hasChanges());
        assertEquals(1, r.added);
        assertEquals(2, r.removed);
        assertEquals(3, r.modified);
        assertEquals(0, r.unchanged);
        assertEquals(handle, r.sourceHandle());
    }
}
