package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.apk.OverlayAnimColors;
import io.github.abdu.domain.apk.OverlayOptions;

/** Bake tests SE.md card 2 test cases 1,2,3,4. Mirrors OverlaySmaliAuditTest.java:345 and OverlayInjectorUtil.java:714-715,780,889,1737. */
public class OverlayAnimColorsTest {

    @Test
    public void rainbow_12_opaque() {
        int[] c = OverlayAnimColors.rainbowColors();
        assertEquals(12, c.length);
        for (int color : c) {
            assertEquals(0xFF, (color >> 24) & 0xFF);
        }
        assertArrayEquals(c, OverlayAnimColors.rainbowColors());
    }

    @Test
    public void dialoganim_rainbow_and_defaults() {
        OverlayOptions.DialogOptions rainbow = new OverlayOptions.DialogOptions();
        rainbow.rainbowAnim = true;
        assertArrayEquals(OverlayAnimColors.rainbowColors(), OverlayAnimColors.dialogAnimColors(rainbow));
        OverlayOptions.DialogOptions defaults = new OverlayOptions.DialogOptions();
        defaults.animColorA = -1;
        defaults.animColorB = -1;
        assertArrayEquals(new int[]{0xFFFFFFFF, 0xFF000000}, OverlayAnimColors.dialogAnimColors(defaults));
    }

    @Test
    public void fontwrap_hex() {
        assertEquals("<font color=\"#123456\">Hi</font>", OverlayAnimColors.fontWrap("Hi", 0xFF123456));
        assertEquals("<font color=\"#000000\"></font>", OverlayAnimColors.fontWrap(null, 0xFF000000));
    }

    @Test
    public void constint_widths() {
        assertConstKind(-8, "    const/4 v0, -0x8\n");
        assertConstKind(7, "    const/4 v0, 0x7\n");
        assertConstKind(-9, "    const/16 v0, 0xfff7\n");
        assertConstKind(8, "    const/16 v0, 0x8\n");
        assertConstKind(32767, "    const/16 v0, 0x7fff\n");
        assertConstKind(32768, "    const v0, 0x8000\n");
        assertConstKind(70000, "    const v0, 0x11170\n");
    }

    private static void assertConstKind(int value, String expected) {
        StringBuilder sb = new StringBuilder();
        OverlayAnimColors.appendConstInt(sb, 0, value);
        assertEquals(expected, sb.toString());
    }
}
