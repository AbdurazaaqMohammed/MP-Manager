package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.files.ArchivePasswordRetryPolicy;

/** Truth-table tests for the archive-extract password retry gates. */
public class ArchivePasswordRetryPolicyTest {

    @Test
    public void passwordErrorPromptsAndOtherErrorsPropagate() {
        assertEquals(ArchivePasswordRetryPolicy.FailureDecision.RE_PROMPT,
                ArchivePasswordRetryPolicy.decideFailure(true));
        assertEquals(ArchivePasswordRetryPolicy.FailureDecision.PROPAGATE,
                ArchivePasswordRetryPolicy.decideFailure(false));
    }

    @Test
    public void nullPromptAnswerAbortsAndEnteredRetries() {
        assertEquals(ArchivePasswordRetryPolicy.PromptDecision.ABORT,
                ArchivePasswordRetryPolicy.decidePrompt(null));
        assertEquals(ArchivePasswordRetryPolicy.PromptDecision.RETRY,
                ArchivePasswordRetryPolicy.decidePrompt(new char[]{'a'}));
        // An empty entry is still an entry: the user chose to retry.
        assertEquals(ArchivePasswordRetryPolicy.PromptDecision.RETRY,
                ArchivePasswordRetryPolicy.decidePrompt(new char[0]));
    }

    @Test
    public void cacheOnlyStoresPresentNonEmptyPasswords() {
        assertFalse(ArchivePasswordRetryPolicy.cacheOnSuccess(null));
        assertFalse(ArchivePasswordRetryPolicy.cacheOnSuccess(new char[0]));
        assertTrue(ArchivePasswordRetryPolicy.cacheOnSuccess(new char[]{'x'}));
    }

    @Test
    public void initialPromptNeedsEncryptionAndNoUsableCache() {
        assertTrue(ArchivePasswordRetryPolicy.needsInitialPrompt(true, null));
        assertTrue(ArchivePasswordRetryPolicy.needsInitialPrompt(true, new char[0]));
        assertFalse(ArchivePasswordRetryPolicy.needsInitialPrompt(true, new char[]{'c'}));
        assertFalse(ArchivePasswordRetryPolicy.needsInitialPrompt(false, null));
        assertFalse(ArchivePasswordRetryPolicy.needsInitialPrompt(false, new char[]{'c'}));
    }

    @Test
    public void wrongPasswordFlagTracksPreviousAttemptPresence() {
        assertTrue(ArchivePasswordRetryPolicy.wrongPasswordRetry(new char[]{'p'}));
        assertFalse(ArchivePasswordRetryPolicy.wrongPasswordRetry(null));
        // Empty array still counts as "a password was tried".
        assertTrue(ArchivePasswordRetryPolicy.wrongPasswordRetry(new char[0]));
    }
}
