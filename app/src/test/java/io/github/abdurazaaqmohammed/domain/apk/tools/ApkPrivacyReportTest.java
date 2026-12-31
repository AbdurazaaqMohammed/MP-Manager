package io.github.abdurazaaqmohammed.domain.apk.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class ApkPrivacyReportTest {

    private static ApkPrivacyReport build(String risk, int overall, List<ApkPrivacyThreat> threats) {
        return new ApkPrivacyReport(risk, overall, 0, 0, 0, 0, 10, 2, null, true,
                null, null, 5, 3, 2, 4, 1, 6, 7, 8, threats);
    }

    @Test
    public void null_defaults() {
        ApkPrivacyReport bare = build(null, 0, null);
        assertEquals("", bare.riskLevel());
        assertEquals("", bare.overallSanitizationStatus());
        assertEquals("", bare.telemetryModuleStatus());
        assertEquals("", bare.aiModuleStatus());
        assertTrue(bare.threats().isEmpty());
        assertEquals(0, bare.overallScore());
        assertEquals(10, bare.totalClassesScanned());
        assertEquals(true, bare.sanitizationSuccessful());
    }

    @Test
    public void defense_and_roundtrip() {
        List<ApkPrivacyThreat> threats = new ArrayList<>();
        threats.add(new ApkPrivacyThreat("tracking", "Ad id", "reads AAID", "a.b.C", "m", "blank", false, 2));
        ApkPrivacyReport r = build("medium", 42, threats);
        threats.clear();
        assertEquals(1, r.threats().size());
        assertEquals("tracking", r.threats().get(0).category());
        assertEquals("Ad id", r.threats().get(0).title());
        assertEquals(2, r.threats().get(0).occurrences());
        try {
            r.threats().add(new ApkPrivacyThreat(null, null, null, null, null, null, false, 0));
            fail("threats must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
        assertEquals("medium", r.riskLevel());
        assertEquals(42, r.overallScore());
        assertEquals(5, r.totalMutations());
    }
}