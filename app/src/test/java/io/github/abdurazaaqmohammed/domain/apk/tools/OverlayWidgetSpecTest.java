package io.github.abdurazaaqmohammed.domain.apk.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import io.github.abdu.domain.apk.tools.OverlayWidgetSpec;
import io.github.abdu.domain.apk.tools.OverlayWidgetSpec;
import io.github.abdu.domain.apk.tools.OverlayWidgetSpec;
import io.github.abdu.domain.apk.tools.OverlayWidgetSpec;
import io.github.abdu.domain.apk.tools.OverlayWidgetSpec;
import io.github.abdu.domain.apk.tools.OverlayWidgetSpec;
import io.github.abdu.domain.apk.tools.OverlayWidgetSpec;
import io.github.abdu.domain.apk.tools.OverlayWidgetSpec;

public class OverlayWidgetSpecTest {

    @Test
    public void builder_defaults_and_toBuilder_roundtrip() {
        OverlayWidgetSpec spec = OverlayWidgetSpec.builder().build();
        assertEquals("text", spec.kind());
        assertEquals("", spec.text());
        assertEquals(16f, spec.textSizeSp(), 0f);
        assertEquals("Dismiss", spec.btnAction());
        assertEquals("", spec.url());
        assertNull(spec.btnAnimColors());
        assertEquals(spec, spec.toBuilder().build());
    }

    @Test
    public void anim_colors_copied_and_unmodifiable() {
        List<Integer> colors = new ArrayList<>(Arrays.asList(1, 2, 3));
        OverlayWidgetSpec spec = OverlayWidgetSpec.builder().btnAnimColors(colors).build();
        assertEquals(Arrays.asList(1, 2, 3), spec.btnAnimColors());
        colors.add(9);
        assertEquals(3, spec.btnAnimColors().size());
        try {
            spec.btnAnimColors().add(4);
            fail("mutation allowed");
        } catch (UnsupportedOperationException expected) {
            // Expected: the record exposes an unmodifiable copy.
        }
    }
}