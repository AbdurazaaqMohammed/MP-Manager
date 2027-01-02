package io.github.abdurazaaqmohammed.domain.privacy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.privacy.ModuleAuditResult;

public class ModuleAuditResultTest {

    @Test
    public void defaults_null_normalization_and_success_flag() {
        ModuleAuditResult empty = new ModuleAuditResult();
        assertEquals(ModuleAuditResult.Status.NOT_DETECTED, empty.status);
        assertEquals(false, empty.isSuccess());
        assertEquals("", empty.moduleName);
        assertEquals("", empty.message);
        ModuleAuditResult full = new ModuleAuditResult(null, null, 3, 1, null);
        assertEquals("", full.moduleName);
        assertEquals(ModuleAuditResult.Status.NOT_DETECTED, full.status);
        assertEquals("", full.message);
        ModuleAuditResult ok = new ModuleAuditResult("m", ModuleAuditResult.Status.SUCCESS, 2);
        assertEquals(true, ok.isSuccess());
    }

    @Test
    public void equals_hashCode_and_toString_contract() {
        ModuleAuditResult a = new ModuleAuditResult("m", ModuleAuditResult.Status.SUCCESS, 2, 0, "x");
        ModuleAuditResult b = new ModuleAuditResult("m", ModuleAuditResult.Status.SUCCESS, 2, 0, "x");
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        ModuleAuditResult different = new ModuleAuditResult("m", ModuleAuditResult.Status.SUCCESS, 3, 0, "x");
        assertNotEquals(a, different);
        assertTrue(a.toString().contains("module='m'"));
    }
}