package io.github.abdurazaaqmohammed.domain.tools.shell;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.tools.shell.ShellAuditCategory;
import io.github.abdu.domain.tools.shell.ShellAuditFinding;
import io.github.abdu.domain.tools.shell.ShellAuditResult;

public class ShellAuditResultTest {

    @Test
    public void null_defaults_and_flags() {
        ShellAuditResult bare = new ShellAuditResult(null, true, false, null, null);
        assertTrue(bare.findings.isEmpty());
        assertTrue(bare.descriptions.isEmpty());
        assertTrue(bare.snippets.isEmpty());
        assertEquals(true, bare.hasHighRiskFindings);
        assertEquals(false, bare.hasDfrootCritical);
        try {
            bare.descriptions.add("d");
            fail("descriptions must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
    }

    @Test
    public void defensive_findings() {
        List<ShellAuditFinding> findings = new ArrayList<>();
        findings.add(new ShellAuditFinding(ShellAuditCategory.MOUNT_SYSTEM, 7, true, "mount", "mount -o"));
        List<String> descriptions = new ArrayList<>();
        descriptions.add("desc1");
        ShellAuditResult r = new ShellAuditResult(findings, false, true,
                descriptions, null);
        findings.clear();
        descriptions.clear();
        assertEquals(1, r.findings.size());
        assertEquals(ShellAuditCategory.MOUNT_SYSTEM, r.findings.get(0).category);
        assertEquals(7, r.findings.get(0).line);
        assertEquals(true, r.findings.get(0).dfrootCritical);
        assertEquals("mount -o", r.findings.get(0).snippet);
        assertEquals(1, r.descriptions.size());
        assertTrue(r.snippets.isEmpty());
        assertEquals(true, r.hasDfrootCritical);
    }
}
