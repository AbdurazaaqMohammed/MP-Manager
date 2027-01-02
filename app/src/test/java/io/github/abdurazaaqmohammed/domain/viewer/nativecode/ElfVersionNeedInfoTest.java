package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.viewer.nativecode.ElfVersionNeedInfo;

public class ElfVersionNeedInfoTest {

    @Test
    public void null_defaults_and_to_string() {
        ElfVersionNeedInfo bare = new ElfVersionNeedInfo(null, null, null);
        assertTrue(bare.versionNames.isEmpty());
        assertEquals("", bare.toString());
        try {
            bare.versionNames.add("V1.0");
            fail("versionNames must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
    }

    @Test
    public void roundtrip_accessors() {
        List<String> names = new ArrayList<>();
        names.add("LIBC");
        names.add("LIBM");
        ElfVersionNeedInfo info = new ElfVersionNeedInfo("libandroid.so", names, "needs GLIBC 2.4");
        names.clear();
        assertEquals("libandroid.so", info.library);
        assertEquals(2, info.versionNames.size());
        assertEquals("LIBC", info.versionNames.get(0));
        assertEquals("needs GLIBC 2.4", info.toString());
    }
}
