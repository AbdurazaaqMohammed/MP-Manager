package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import io.github.abdu.domain.files.PathAccessRules;

/**
 * Tests for PathAccessRules.
 */
public class PathAccessRulesTest {

    @Test
    public void resolvesDataMediaPrefix() {
        assertEquals("/storage/emulated/0/a.txt",
                PathAccessRules.defaultInstance.resolveAccessiblePath("/data/media/0/a.txt"));
        assertEquals("/storage/emulated/10/b.txt",
                PathAccessRules.defaultInstance.resolveAccessiblePath("/data/media/10/b.txt"));
        assertEquals("/storage/emulated/7",
                PathAccessRules.defaultInstance.resolveAccessiblePath("/data/media/7"));
        assertEquals("/storage/emulated/0/",
                PathAccessRules.defaultInstance.resolveAccessiblePath("/data/media/0/"));
    }

    @Test
    public void handlesNullAndUnmappedPaths() {
        assertEquals(null,
                PathAccessRules.defaultInstance.resolveAccessiblePath(null));
        assertEquals("/sdcard/a",
                PathAccessRules.defaultInstance.resolveAccessiblePath("/sdcard/a"));
    }
}
