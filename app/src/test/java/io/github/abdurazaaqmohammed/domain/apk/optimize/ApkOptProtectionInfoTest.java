package io.github.abdurazaaqmohammed.domain.apk.optimize;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.apk.optimize.ApkOptProtectionInfo;

public class ApkOptProtectionInfoTest {

    @Test
    public void null_entries_filtered() {
        List<String> protections = new ArrayList<>();
        protections.add(null);
        protections.add("dpt");
        protections.add(null);
        protections.add("voucher");
        ApkOptProtectionInfo info = new ApkOptProtectionInfo(true, protections, null);
        assertEquals(2, info.getProtections().size());
        assertEquals("dpt", info.getProtections().get(0));
        assertEquals("voucher", info.getProtections().get(1));
        assertEquals("", info.getSummary());
        ApkOptProtectionInfo empty = new ApkOptProtectionInfo(false, null, "clean");
        assertTrue(empty.getProtections().isEmpty());
        assertEquals("clean", empty.getSummary());
    }

    @Test
    public void defense_and_getters() {
        List<String> protections = new ArrayList<>();
        protections.add("shell");
        ApkOptProtectionInfo info = new ApkOptProtectionInfo(true, protections, "packed");
        protections.add("leak");
        assertEquals(1, info.getProtections().size());
        try {
            info.getProtections().add("x");
            fail("protections must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
        assertEquals(true, info.isProtected());
        assertEquals("packed", info.getSummary());
    }
}