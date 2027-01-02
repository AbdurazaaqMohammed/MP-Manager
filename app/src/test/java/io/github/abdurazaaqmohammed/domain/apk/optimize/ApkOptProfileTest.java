package io.github.abdurazaaqmohammed.domain.apk.optimize;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.apk.optimize.ApkOptProfile;

public class ApkOptProfileTest {

    @Test
    public void null_fields_become_empty_and_withName_keeps_values() {
        ApkOptProfile p = new ApkOptProfile("base", null, "", null, "21", null, true);
        assertEquals("", p.getDensities());
        assertEquals("", p.getConfigurations());
        assertEquals("", p.getAbis());
        assertEquals("21", p.getMinSdk());
        assertEquals(true, p.isDeviceDefault());
        ApkOptProfile renamed = p.withName("copy");
        assertEquals("copy", renamed.getName());
        assertEquals(true, p.sameValues(renamed));
        assertEquals(true, renamed.sameValues(p));
    }

    @Test
    public void sameValues_compares_filters_and_ignores_name_flag() {
        ApkOptProfile a = new ApkOptProfile("n1", "hdpi", "en", "arm64-v8a", "21", "30", false);
        assertEquals(false, a.sameValues(null));
        ApkOptProfile sameFiltersDiffName = new ApkOptProfile(
                "n2", "hdpi", "en", "arm64-v8a", "21", "30", true);
        assertEquals(true, a.sameValues(sameFiltersDiffName));
        ApkOptProfile diffDensities = new ApkOptProfile(
                "n1", "xhdpi", "en", "arm64-v8a", "21", "30", false);
        assertEquals(false, a.sameValues(diffDensities));
        ApkOptProfile diffTarget = new ApkOptProfile(
                "n1", "hdpi", "en", "arm64-v8a", "21", "31", false);
        assertEquals(false, a.sameValues(diffTarget));
    }
}