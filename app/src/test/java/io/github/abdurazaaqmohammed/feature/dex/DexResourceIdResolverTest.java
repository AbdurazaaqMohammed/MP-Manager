package io.github.abdurazaaqmohammed.feature.dex;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class DexResourceIdResolverTest {

    @Test
    public void extractsAndAnnotatesHexResourceIdsIdempotently() {
        String smali = ".method public onCreate()V\n"
                + "    const v0, 0x7f0e0001\n"
                + "    const v1, 0x7f080042\n"
                + "    const v2, 0x0104000a\n"
                + ".end method";

        Set<Integer> ids = DexResourceIdResolver.extractUniqueResourceIds(smali);
        assertEquals(2, ids.size());
        assertTrue(ids.contains(0x7f0e0001));
        assertTrue(ids.contains(0x7f080042));

        Map<Integer, String> map = new LinkedHashMap<>();
        map.put(0x7f0e0001, "@string/app_name");
        map.put(0x7f080042, "@drawable/ic_launcher");

        String annotated = DexResourceIdResolver.annotateSmaliResourceIds(smali, map);
        assertTrue(annotated.contains("const v0, 0x7f0e0001 # @string/app_name"));
        assertTrue(annotated.contains("const v1, 0x7f080042 # @drawable/ic_launcher"));

        // Second pass must remain identical (idempotent)
        assertEquals(annotated, DexResourceIdResolver.annotateSmaliResourceIds(annotated, map));
    }
}
