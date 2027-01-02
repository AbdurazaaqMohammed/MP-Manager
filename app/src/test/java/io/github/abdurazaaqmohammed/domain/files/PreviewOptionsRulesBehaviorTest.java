package io.github.abdurazaaqmohammed.domain.files;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.files.PreviewOptionsRules;

/**
 * Behavior tests for the pure rules in PreviewOptionsRules.
 * These tests use only the JVM. They need no Android types and no
 * business classes. They prove the domain rules are testable alone.
 */
public class PreviewOptionsRulesBehaviorTest {

    private static final int ARM64_B0 = 'A';
    private static final int ARM64_B1 = 'R';
    private static final int ARM64_B2 = 'M';
    private static final int ARM64_B3 = 0x64;
    private static final int ZIMAGE_MAGIC = 0x016f2818;

    @Test
    public void arm64MagicAcceptsExactFourByteSignature() {
        assertTrue(PreviewOptionsRules.defaultInstance.isArm64Magic(
                ARM64_B0, ARM64_B1, ARM64_B2, ARM64_B3));
    }

    @Test
    public void arm64MagicRejectsWrongLastByte() {
        assertFalse(PreviewOptionsRules.defaultInstance.isArm64Magic(
                ARM64_B0, ARM64_B1, ARM64_B2, 0x65));
    }

    @Test
    public void zImageMagicAcceptsExactValueAndRejectsNearValues() {
        assertTrue(PreviewOptionsRules.defaultInstance.isZImageMagic(ZIMAGE_MAGIC));
        assertFalse(PreviewOptionsRules.defaultInstance.isZImageMagic(ZIMAGE_MAGIC + 1));
        assertFalse(PreviewOptionsRules.defaultInstance.isZImageMagic(ZIMAGE_MAGIC - 1));
    }

    @Test
    public void isValidOptionIndexAcceptsFirstAndLastOptionOnly() {
        assertTrue(PreviewOptionsRules.defaultInstance.isValidOptionIndex(0, 3));
        assertTrue(PreviewOptionsRules.defaultInstance.isValidOptionIndex(2, 3));
        assertFalse(PreviewOptionsRules.defaultInstance.isValidOptionIndex(3, 3));
        assertFalse(PreviewOptionsRules.defaultInstance.isValidOptionIndex(-1, 3));
    }

    @Test
    public void fallbackTitleAndBannerUseEmptyInputRules() {
        assertTrue(PreviewOptionsRules.defaultInstance.usesFallbackTitle(null));
        assertTrue(PreviewOptionsRules.defaultInstance.usesFallbackTitle(""));
        assertFalse(PreviewOptionsRules.defaultInstance.usesFallbackTitle("kernel image"));
        assertTrue(PreviewOptionsRules.defaultInstance.hasBanner("banner text"));
        assertFalse(PreviewOptionsRules.defaultInstance.hasBanner(null));
        assertFalse(PreviewOptionsRules.defaultInstance.hasBanner(""));
    }
}
