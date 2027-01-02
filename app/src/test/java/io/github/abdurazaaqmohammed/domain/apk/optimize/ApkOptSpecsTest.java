package io.github.abdurazaaqmohammed.domain.apk.optimize;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import io.github.abdu.domain.apk.optimize.ApkOptSpecs;

public class ApkOptSpecsTest {

    @Test
    public void immutable_copy_filters_nulls_and_reports_empty() {
        ApkOptSpecs spec = new ApkOptSpecs(Arrays.asList("hdpi", null, "xhdpi"),
                Arrays.asList("en"), null);
        assertEquals(2, spec.getDensities().size());
        assertEquals(1, spec.getLanguages().size());
        assertTrue(spec.getAbis().isEmpty());
        assertFalse(spec.isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> spec.getDensities().add("z"));
        ApkOptSpecs empty = new ApkOptSpecs(null, null, null);
        assertTrue(empty.isEmpty());
    }

    @Test
    public void case_insensitive_membership_and_missing() {
        ApkOptSpecs spec = new ApkOptSpecs(null, null,
                Arrays.asList("arm64-v8a", "armeabi-v7a"));
        assertTrue(spec.containsIgnoreCase(spec.getAbis(), "ARM64-V8A"));
        assertFalse(spec.containsIgnoreCase(null, "x"));
        assertFalse(spec.containsIgnoreCase(spec.getAbis(), null));
        List<String> missing = spec.missing(
                Arrays.asList("arm64-v8a", "x86", ""), spec.getAbis());
        assertEquals(Arrays.asList("x86"), missing);
        assertTrue(spec.missing(null, spec.getAbis()).isEmpty());
    }
}