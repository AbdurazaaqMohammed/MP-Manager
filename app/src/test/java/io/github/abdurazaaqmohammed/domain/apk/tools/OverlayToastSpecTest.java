package io.github.abdurazaaqmohammed.domain.apk.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.apk.tools.OverlayToastSpec;
import io.github.abdu.domain.apk.tools.OverlayToastSpec;
import io.github.abdu.domain.apk.tools.OverlayToastSpec;
import io.github.abdu.domain.apk.tools.OverlayToastSpec;
import io.github.abdu.domain.apk.tools.OverlayToastSpec;
import io.github.abdu.domain.apk.tools.OverlayToastSpec;
import io.github.abdu.domain.apk.tools.OverlayToastSpec;
import io.github.abdu.domain.apk.tools.OverlayToastSpec;
import io.github.abdu.domain.apk.tools.OverlayToastSpec;
import io.github.abdu.domain.apk.tools.OverlayToastSpec;

public class OverlayToastSpecTest {

    @Test
    public void builder_defaults() {
        OverlayToastSpec s = OverlayToastSpec.builder().build();
        assertEquals("", s.message());
        assertTrue(s.longDuration());
        assertEquals(-1, s.gravity());
        assertEquals(0, s.xOffset());
        assertEquals(0, s.yOffset());
        assertFalse(s.html() || s.base64() || s.protectCode());
        assertEquals("onCreate", s.hookMethod());
    }

    @Test
    public void setters_and_toBuilder_roundtrip() {
        OverlayToastSpec s = OverlayToastSpec.builder().message("hi").longDuration(false)
                .gravity(49).xOffset(1).yOffset(2).html(true).base64(true)
                .hookMethod("onResume").protectCode(true).build();
        assertEquals("hi", s.message());
        assertFalse(s.longDuration());
        assertEquals(49, s.gravity());
        assertTrue(s.html() && s.base64() && s.protectCode());
        assertEquals("onResume", s.hookMethod());
        OverlayToastSpec copy = s.toBuilder().longDuration(true).build();
        assertTrue(copy.longDuration());
        assertEquals(49, copy.gravity());
        assertEquals("onResume", copy.hookMethod());
    }
}