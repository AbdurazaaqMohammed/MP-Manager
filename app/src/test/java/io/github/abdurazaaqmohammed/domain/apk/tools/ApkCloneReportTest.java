package io.github.abdurazaaqmohammed.domain.apk.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.apk.tools.ApkCloneReport;
import io.github.abdu.domain.apk.tools.ApkCloneReport;
import io.github.abdu.domain.apk.tools.ApkCloneReport;
import io.github.abdu.domain.apk.tools.ApkCloneReport;
import io.github.abdu.domain.apk.tools.ApkCloneReport;
import io.github.abdu.domain.apk.tools.ApkCloneReport;
import io.github.abdu.domain.apk.tools.ApkCloneReport;
import io.github.abdu.domain.apk.tools.ApkCloneReport;

public class ApkCloneReportTest {

    @Test
    public void null_defaults() {
        ApkCloneReport bare = new ApkCloneReport(null, null, 0, 0, 0, false, null);
        assertEquals("", bare.originalPackage());
        assertEquals("", bare.clonedPackage());
        assertTrue(bare.validationWarnings().isEmpty());
        assertEquals(false, bare.validStructure());
    }

    @Test
    public void defense_and_roundtrip() {
        List<String> warnings = new ArrayList<>();
        warnings.add("provider renamed");
        ApkCloneReport r = new ApkCloneReport("com.a", "com.a.clone1", 2, 3, 4, true, warnings);
        warnings.add("leak");
        assertEquals(1, r.validationWarnings().size());
        assertEquals("provider renamed", r.validationWarnings().get(0));
        try {
            r.validationWarnings().add("x");
            fail("validationWarnings must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
        assertEquals("com.a", r.originalPackage());
        assertEquals("com.a.clone1", r.clonedPackage());
        assertEquals(2, r.updatedAuthorities());
        assertEquals(3, r.updatedPermissions());
        assertEquals(4, r.expandedComponents());
        assertEquals(true, r.validStructure());
    }
}
