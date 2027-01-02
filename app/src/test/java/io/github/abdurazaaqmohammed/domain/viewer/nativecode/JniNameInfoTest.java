package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import io.github.abdu.domain.viewer.nativecode.JniNameInfo;

public class JniNameInfoTest {

    @Test
    public void null_list_becomes_empty_and_null_texts_become_blank() {
        JniNameInfo info = new JniNameInfo("Lpkg/A;->f(I)V", "pkg.A", "f", "(I)V",
                null, "void", false, null, null);
        assertEquals(0, info.parameterTypes.size());
        assertEquals("", info.display());
        assertEquals("", info.shortClassName());
        assertFalse(info.special);
        try {
            info.parameterTypes.add("int");
            fail("mutation allowed");
        } catch (UnsupportedOperationException expected) {
            // Expected: the parameter list is unmodifiable.
        }
    }

    @Test
    public void list_is_copied_at_construction_time() {
        List<String> params = new ArrayList<>(Arrays.asList("int", "long"));
        JniNameInfo info = new JniNameInfo("raw", "cls", "m", "(int,long)", params,
                "void", false, "cls.m(int,long)", "cls");
        params.add("evil");
        assertEquals(2, info.parameterTypes.size());
        assertEquals(Arrays.asList("int", "long"), info.parameterTypes);
        assertEquals("cls.m(int,long)", info.display());
        assertEquals("cls", info.shortClassName());
    }
}
