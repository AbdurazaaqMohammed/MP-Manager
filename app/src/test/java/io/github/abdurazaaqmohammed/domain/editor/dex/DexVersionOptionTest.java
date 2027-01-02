package io.github.abdurazaaqmohammed.domain.editor.dex;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.editor.dex.DexVersionOption;

public class DexVersionOptionTest {

    @Test
    public void pref_values_and_rewrite_flags() {
        assertEquals("Keep the same", DexVersionOption.KEEP.prefValue());
        assertEquals("35", DexVersionOption.V35.prefValue());
        assertEquals("39", DexVersionOption.V39.prefValue());
        assertEquals(0, DexVersionOption.KEEP.dexVersion());
        assertEquals(35, DexVersionOption.V35.dexVersion());
        assertEquals(false, DexVersionOption.KEEP.rewritesVersion());
        assertEquals(true, DexVersionOption.V37.rewritesVersion());
    }

    @Test
    public void fromPrefValue_roundtrip_and_unknown_falls_back_to_keep() {
        for (DexVersionOption option : DexVersionOption.values()) {
            assertEquals(option, DexVersionOption.fromPrefValue(option.prefValue()));
        }
        assertEquals(DexVersionOption.KEEP, DexVersionOption.fromPrefValue("42"));
        assertEquals(DexVersionOption.KEEP, DexVersionOption.fromPrefValue(null));
    }
}
