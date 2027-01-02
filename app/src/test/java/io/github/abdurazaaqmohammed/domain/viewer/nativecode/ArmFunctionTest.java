package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.viewer.nativecode.ArmFunction;

public class ArmFunctionTest {

    @Test
    public void instruction_count_format_and_display_name() {
        ArmFunction thumb = new ArmFunction("sym", null, 0x1000L, 0x400L, 21L,
                "GLOBAL", true, true, true, true, false);
        assertEquals(10, thumb.getInstructionCount());
        assertEquals("0x00001000", thumb.getFormattedAddress());
        assertEquals("0x00000400", thumb.getFormattedOffset());
        assertEquals("sym", thumb.getDisplayName());
        ArmFunction arm64 = new ArmFunction("sym", "pkg::fn", 0x20L, 0x20L, 8L,
                "LOCAL", false, false, false, true, false);
        assertEquals(2, arm64.getInstructionCount());
        assertEquals("pkg::fn", arm64.getDisplayName());
    }

    @Test
    public void subtitle_layout_and_synthetic_ctor_defaults() {
        ArmFunction thumb = new ArmFunction("sym", null, 0x1000L, 0x400L, 21L,
                "GLOBAL", true, true, true, true, false);
        assertTrue(thumb.getSubtitle().contains("0x00001000 · Off: 0x00000400 · 21 B · Thumb · GLOBAL"));
        ArmFunction demangled = new ArmFunction("sym", "pkg::fn", 0x20L, 0x20L, 8L,
                "LOCAL", false, false, false, true, false);
        assertTrue(demangled.getSubtitle().startsWith("sym\n"));
        ArmFunction synthetic = new ArmFunction(0x40L, 0x10L, 16L, "sub_40");
        assertEquals("LOCAL", synthetic.bindName);
        assertEquals(false, synthetic.isExported);
        assertEquals("sub_40", synthetic.getDisplayName());
        assertEquals(4, synthetic.getInstructionCount());
    }
}