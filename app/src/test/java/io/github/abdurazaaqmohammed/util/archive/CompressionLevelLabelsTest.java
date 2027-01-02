package io.github.abdurazaaqmohammed.util.archive;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import net.lingala.zip4j.model.enums.CompressionLevel;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

/**
 * Guards the compression-level label mapping used by the zip dropdowns.
 *
 * The stored preference keeps the enum token; only display text is
 * localized. These tests pin the contract: every zip4j enum value has a
 * label resource (no bare names after a zip4j upgrade), the token set
 * matches the enum exactly, and unknown tokens fall back without crashing.
 */
public class CompressionLevelLabelsTest {
    @Test public void choicesPreserveSupportedTokensAndNormalizeLegacyValues() {
        assertEquals(java.util.List.of("NO_COMPRESSION", "FASTEST", "NORMAL", "ULTRA"), CompressionLevelLabels.apkLevels());
        assertEquals(CompressionLevelLabels.apkLevels(), CompressionLevelLabels.zipLevels());
        for (CompressionLevel level : CompressionLevel.values()) {
            String expected = CompressionLevelLabels.apkLevels().contains(level.name()) ? level.name() : "NO_COMPRESSION";
            assertEquals(expected, CompressionLevelLabels.normalizeApkLevel(level.name()));
            assertEquals(expected, CompressionLevelLabels.normalizeZipLevel(level.name()));
        }
        assertEquals("NO_COMPRESSION", CompressionLevelLabels.normalizeApkLevel(null));
        assertEquals("NO_COMPRESSION", CompressionLevelLabels.normalizeZipLevel("unknown"));
    }

    @Test public void everyEnumValueHasALabel() {
        for (CompressionLevel level : CompressionLevel.values()) {
            assertTrue("missing label for " + level.name(),
                    CompressionLevelLabels.hasLabel(level.name()));
        }
    }

    @Test public void labeledNamesMatchEnumExactly() {
        Set<String> expected = new HashSet<>();
        for (CompressionLevel level : CompressionLevel.values()) {
            expected.add(level.name());
        }
        assertEquals(expected, CompressionLevelLabels.labeledNames());
    }

    @Test public void unknownTokenFallsBackToRawName() {
        assertFalse(CompressionLevelLabels.hasLabel("TOTALLY_NEW"));
        assertEquals("TOTALLY_NEW", CompressionLevelLabels.label(null, "TOTALLY_NEW"));
    }

    @Test public void nullSafeTokenFallsBack() {
        assertEquals("", CompressionLevelLabels.label(null, ""));
    }

    @Test public void exposedTokensMapToTunedZip4jLevels() {
        assertEquals(0, CompressionLevelLabels.toZip4jLevel(CompressionLevel.NO_COMPRESSION).getLevel());
        assertEquals(2, CompressionLevelLabels.toZip4jLevel(CompressionLevel.FASTEST).getLevel());
        assertEquals(5, CompressionLevelLabels.toZip4jLevel(CompressionLevel.NORMAL).getLevel());
        assertEquals(7, CompressionLevelLabels.toZip4jLevel(CompressionLevel.ULTRA).getLevel());
        assertEquals(0, CompressionLevelLabels.toZip4jLevel(CompressionLevel.MAXIMUM).getLevel());
        assertEquals(0, CompressionLevelLabels.toZip4jLevel(null).getLevel());
    }
}
