package io.github.abdurazaaqmohammed.domain.apk.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import io.github.abdu.domain.apk.tools.OverlayDialogSpec;
import io.github.abdu.domain.apk.tools.OverlayDialogSpec;
import io.github.abdu.domain.apk.tools.OverlayDialogSpec;
import io.github.abdu.domain.apk.tools.OverlayDialogSpec;
import io.github.abdu.domain.apk.tools.OverlayDialogSpec;
import io.github.abdu.domain.apk.tools.OverlayDialogSpec;
import io.github.abdu.domain.apk.tools.OverlayDialogSpec;
import io.github.abdu.domain.apk.tools.OverlayDialogSpec;
import io.github.abdu.domain.apk.tools.OverlayDialogSpec;
import io.github.abdu.domain.apk.tools.OverlayDialogSpec;

public class OverlayDialogSpecTest {

    @Test
    public void builder_defaults_match_frozen_contract() {
        OverlayDialogSpec spec = OverlayDialogSpec.builder().build();
        assertEquals("", spec.title());
        assertEquals("", spec.message());
        assertEquals("OK", spec.positive());
        assertEquals("", spec.negative());
        assertTrue(spec.cancelable());
        assertTrue(!spec.html() && !spec.base64());
        assertEquals(2500, spec.animSpeedMs());
        assertEquals(-1, spec.bgColor1());
        assertEquals(0, spec.bgColor2());
        assertEquals(-1, spec.borderColor());
        assertNull(spec.widgets());
        assertNull(spec.animExtraColors());
    }

    @Test
    public void toBuilder_roundtrip_and_defensive_lists() {
        List<Integer> src = new ArrayList<>(Arrays.asList(1, 2));
        OverlayDialogSpec spec = OverlayDialogSpec.builder()
                .title("T").positive("GO").animExtraColors(src).build();
        assertThrows(UnsupportedOperationException.class,
                () -> spec.animExtraColors().add(3));
        src.add(3);
        assertEquals(2, spec.animExtraColors().size());
        OverlayDialogSpec copy = spec.toBuilder().title("U").build();
        assertEquals("U", copy.title());
        assertEquals("GO", copy.positive());
        assertEquals(2, copy.animExtraColors().size());
    }
}