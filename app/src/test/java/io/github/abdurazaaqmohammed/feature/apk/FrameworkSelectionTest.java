package io.github.abdurazaaqmohammed.feature.apk;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.feature.apk.FrameworkVersions;

/**
 * Pure-Java unit tests for FrameworkVersions index resolution (#26).
 */
public class FrameworkSelectionTest {

    private static final int[] VERSIONS = {
            22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36
    };

    @Test
    public void resolvesMatchingApiLevelInsteadOfUsingApiValueAsIndex() {
        assertEquals(0, FrameworkVersions.resolveFrameworkIndex(VERSIONS, 22));
        assertEquals(1, FrameworkVersions.resolveFrameworkIndex(VERSIONS, 23));
        assertEquals(13, FrameworkVersions.resolveFrameworkIndex(VERSIONS, 35));
        assertEquals(14, FrameworkVersions.resolveFrameworkIndex(VERSIONS, 36));
    }

    @Test
    public void unknownSavedVersionFallsBackToApi35OrLastEntry() {
        assertEquals(13, FrameworkVersions.resolveFrameworkIndex(VERSIONS, 99));
        assertEquals(1, FrameworkVersions.resolveFrameworkIndex(new int[]{29, 30}, 99));
    }
}
