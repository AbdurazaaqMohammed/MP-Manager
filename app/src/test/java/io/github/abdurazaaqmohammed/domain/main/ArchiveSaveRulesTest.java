package io.github.abdurazaaqmohammed.domain.main;

import org.junit.Assert;
import org.junit.Test;

/**
 * Truth table tests for {@link ArchiveSaveRules}.
 *
 * <p>Covers all 2x2 combinations of the two boolean inputs.</p>
 */
public class ArchiveSaveRulesTest {

    @Test
    public void bothOff_skipPromptAndNoAttention() {
        Assert.assertTrue(ArchiveSaveRules.shouldSkipPrompt(false, false));
        Assert.assertFalse(ArchiveSaveRules.needsAttention(false, false));
    }

    @Test
    public void deferredOnly_noSkipPromptAndAttention() {
        Assert.assertFalse(ArchiveSaveRules.shouldSkipPrompt(true, false));
        Assert.assertTrue(ArchiveSaveRules.needsAttention(true, false));
    }

    @Test
    public void dirtyOnly_noSkipPromptAndAttention() {
        Assert.assertFalse(ArchiveSaveRules.shouldSkipPrompt(false, true));
        Assert.assertTrue(ArchiveSaveRules.needsAttention(false, true));
    }

    @Test
    public void bothOn_noSkipPromptAndAttention() {
        Assert.assertFalse(ArchiveSaveRules.shouldSkipPrompt(true, true));
        Assert.assertTrue(ArchiveSaveRules.needsAttention(true, true));
    }
}
