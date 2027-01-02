package io.github.abdurazaaqmohammed.domain.apk.optimize;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.apk.optimize.ApkOptAapt2Filter;

public class ApkOptAapt2FilterTest {

    @Test
    public void null_inputs_normalize_to_empty_strings() {
        ApkOptAapt2Filter f = new ApkOptAapt2Filter(null, null, null, null, null);
        assertEquals("", f.getDensities());
        assertEquals("", f.getConfigurations());
        assertEquals("", f.getAbis());
        assertEquals("", f.getMinSdk());
        assertEquals("", f.getTargetSdk());
    }

    @Test
    public void provided_inputs_pass_through() {
        ApkOptAapt2Filter f = new ApkOptAapt2Filter("mdpi,hdpi", "en", "arm64-v8a", "21", "34");
        assertEquals("mdpi,hdpi", f.getDensities());
        assertEquals("en", f.getConfigurations());
        assertEquals("arm64-v8a", f.getAbis());
        assertEquals("21", f.getMinSdk());
        assertEquals("34", f.getTargetSdk());
    }
}