package io.github.abdurazaaqmohammed.domain.editor.text;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Bake case 9 from SC.md test case list.
 */
public class CustomSyntaxMatchersTest {

    @Test
    public void cases9() {
        List<CustomSyntaxInfo> infos = Collections.singletonList(new CustomSyntaxInfo(
                "Dex", "source.custom.dex", Arrays.asList("smali", "sc"), null));
        assertEquals("source.custom.dex", CustomSyntaxMatchers.findScopeForFileName(infos, "main.SMALI"));
        assertNull(CustomSyntaxMatchers.findScopeForFileName(infos, "noext"));
    }
}