package io.github.abdurazaaqmohammed.domain.main;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.domain.main.ElevatedListingPolicy;

public class ElevatedListingPolicyTest {
    private final ElevatedListingPolicy policy = ElevatedListingPolicy.defaultInstance;

    @Test public void nonEmptyListingProceedsRegardlessOfWriteAccess() {
        Assert.assertEquals(ElevatedListingPolicy.Decision.PROCEED, policy.decide(3, false, true));
        Assert.assertEquals(ElevatedListingPolicy.Decision.PROCEED, policy.decide(1, true, false));
        Assert.assertEquals(ElevatedListingPolicy.Decision.PROCEED, policy.decide(2, true, true));
    }

    @Test public void emptyListingOnUnwritableFolderRetriesWhenElevatedPathExists() {
        Assert.assertEquals(ElevatedListingPolicy.Decision.RETRY_ELEVATED, policy.decide(0, false, true));
    }

    @Test public void nullListingRetriesWhenElevatedPathExistsEvenIfWritable() {
        Assert.assertEquals(ElevatedListingPolicy.Decision.RETRY_ELEVATED, policy.decide(-1, false, true));
        Assert.assertEquals(ElevatedListingPolicy.Decision.RETRY_ELEVATED, policy.decide(-1, true, true));
    }

    @Test public void incompleteListingGivesUpWhenNoElevatedPathRemains() {
        Assert.assertEquals(ElevatedListingPolicy.Decision.GIVE_UP, policy.decide(0, false, false));
        Assert.assertEquals(ElevatedListingPolicy.Decision.GIVE_UP, policy.decide(-1, false, false));
        Assert.assertEquals(ElevatedListingPolicy.Decision.GIVE_UP, policy.decide(-1, true, false));
    }

    @Test public void emptyListingOnWritableFolderIsAuthoritative() {
        Assert.assertTrue(policy.isListingComplete(0, true));
        Assert.assertFalse(policy.isListingComplete(0, false));
    }

    @Test public void nonEmptyListingIsAlwaysComplete() {
        Assert.assertTrue(policy.isListingComplete(5, false));
        Assert.assertTrue(policy.isListingComplete(5, true));
    }

    @Test public void nullListingIsNeverComplete() {
        Assert.assertFalse(policy.isListingComplete(-1, false));
        Assert.assertFalse(policy.isListingComplete(-1, true));
    }

    /**
     * Parity gate: the decision must equal the legacy inline expression
     * {@code files == null || (files.length == 0 && !canWriteNormally)}
     * plus the elevated-availability branch, over the whole input grid.
     */
    @Test public void decideMatchesLegacyInlineExpression() {
        for (int count : new int[] {-1, 0, 1, 4}) {
            for (boolean canWrite : new boolean[] {false, true}) {
                for (boolean elevated : new boolean[] {false, true}) {
                    boolean legacyIncomplete = count < 0 || (count == 0 && !canWrite);
                    ElevatedListingPolicy.Decision expected = legacyIncomplete
                            ? (elevated ? ElevatedListingPolicy.Decision.RETRY_ELEVATED
                                    : ElevatedListingPolicy.Decision.GIVE_UP)
                            : ElevatedListingPolicy.Decision.PROCEED;
                    Assert.assertEquals("count=" + count + " canWrite=" + canWrite + " elevated=" + elevated,
                            expected, policy.decide(count, canWrite, elevated));
                }
            }
        }
    }
}