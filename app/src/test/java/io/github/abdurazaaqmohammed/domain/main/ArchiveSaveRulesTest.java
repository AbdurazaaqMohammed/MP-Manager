package io.github.abdurazaaqmohammed.domain.main;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.main.ArchiveSaveRules;

/**
 * Truth table tests for {@link ArchiveSaveRules}.
 *
 * <p>Covers all 2x2 combinations of the two boolean inputs.</p>
 */
public class ArchiveSaveRulesTest {

    @Test
    public void bothOff_skipPromptAndNoAttention() {
        Assert.assertTrue(ArchiveSaveRules.defaultInstance.shouldSkipPrompt(false, false));
        Assert.assertFalse(ArchiveSaveRules.defaultInstance.needsAttention(false, false));
    }

    @Test
    public void deferredOnly_noSkipPromptAndAttention() {
        Assert.assertFalse(ArchiveSaveRules.defaultInstance.shouldSkipPrompt(true, false));
        Assert.assertTrue(ArchiveSaveRules.defaultInstance.needsAttention(true, false));
    }

    @Test
    public void dirtyOnly_noSkipPromptAndAttention() {
        Assert.assertFalse(ArchiveSaveRules.defaultInstance.shouldSkipPrompt(false, true));
        Assert.assertTrue(ArchiveSaveRules.defaultInstance.needsAttention(false, true));
    }

    @Test
    public void bothOn_noSkipPromptAndAttention() {
        Assert.assertFalse(ArchiveSaveRules.defaultInstance.shouldSkipPrompt(true, true));
        Assert.assertTrue(ArchiveSaveRules.defaultInstance.needsAttention(true, true));
    }
}
