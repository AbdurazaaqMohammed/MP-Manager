package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import io.github.abdu.domain.apk.InstallQueuePolicy.Bucket;
import io.github.abdu.domain.apk.InstallQueuePolicy.Decision;
import io.github.abdu.domain.apk.InstallQueuePolicy.Outcome;
import io.github.abdu.domain.apk.InstallQueuePolicy;

/**
 * Unit tests for the sequential install queue decision policy.
 * Every case mirrors a branch of the broadcast receiver and catch block
 * in ApkInstallDialogHelper.installStandardOne.
 */
public class InstallQueuePolicyTest {

    private static final int SESSION = 7;
    private static final String FALLBACK = "Installation failed";

    private static Decision matched(boolean cancelRequested, boolean success,
                                    int status, String message) {
        return InstallQueuePolicy.onSessionResult(
                SESSION, SESSION, false, cancelRequested, success, status, message, FALLBACK);
    }

    @Test
    public void matchedSessionSuccessAdvances() {
        Decision d = matched(false, true, 1, null);
        assertEquals(Outcome.ADVANCE, d.outcome);
        assertEquals(Bucket.SUCCEEDED, d.bucket);
        assertNull(d.failureReason);
    }

    @Test
    public void foreignSessionIgnored() {
        Decision d = InstallQueuePolicy.onSessionResult(
                SESSION, 99, false, false, true, 1, null, FALLBACK);
        assertEquals(Outcome.IGNORE, d.outcome);
        assertNull(d.bucket);
        assertNull(d.failureReason);
    }

    @Test
    public void missingExpectedSessionIgnored() {
        Decision d = InstallQueuePolicy.onSessionResult(
                InstallQueuePolicy.NO_SESSION_ID, SESSION, false, false, true, 1, null, FALLBACK);
        assertEquals(Outcome.IGNORE, d.outcome);
    }

    @Test
    public void broadcastWithoutSessionIdMatchesAnyExpectedSession() {
        Decision d = InstallQueuePolicy.onSessionResult(
                SESSION, InstallQueuePolicy.NO_SESSION_ID, false, false, true, 1, null, FALLBACK);
        assertEquals(Outcome.ADVANCE, d.outcome);
        assertEquals(Bucket.SUCCEEDED, d.bucket);
    }

    @Test
    public void cancelRequestOutranksSuccess() {
        Decision d = matched(true, true, 1, null);
        assertEquals(Outcome.ADVANCE, d.outcome);
        assertEquals(Bucket.CANCELLED, d.bucket);
    }

    @Test
    public void abortedStatusClassifiesAsCancelled() {
        Decision d = matched(false, false, InstallQueuePolicy.STATUS_FAILURE_ABORTED, "gone");
        assertEquals(Outcome.ADVANCE, d.outcome);
        assertEquals(Bucket.CANCELLED, d.bucket);
        assertNull(d.failureReason);
    }

    @Test
    public void nonAbortedFailureKeepsMessage() {
        Decision d = matched(false, false, -1, "签名冲突");
        assertEquals(Outcome.ADVANCE, d.outcome);
        assertEquals(Bucket.FAILED, d.bucket);
        assertEquals("签名冲突", d.failureReason);
    }

    @Test
    public void emptyMessageFallsBackToGenericLabel() {
        Decision empty = matched(false, false, -1, "");
        Decision missing = matched(false, false, -1, null);
        assertEquals(FALLBACK, empty.failureReason);
        assertEquals(FALLBACK, missing.failureReason);
        assertEquals(Bucket.FAILED, empty.bucket);
        assertEquals(Bucket.FAILED, missing.bucket);
    }

    @Test
    public void latchRejectsSecondCompletion() {
        Decision d = InstallQueuePolicy.onSessionResult(
                SESSION, SESSION, true, false, true, 1, null, FALLBACK);
        assertEquals(Outcome.IGNORE, d.outcome);
        assertNull(d.bucket);
    }

    @Test
    public void everyAdvanceCarriesResubmissionSignal() {
        // ADVANCE is the resubmission decision: the caller runs processIndex(index + 1).
        Decision success = matched(false, true, 1, null);
        Decision cancelled = matched(true, false, -1, null);
        Decision failed = matched(false, false, -1, null);
        assertEquals(Outcome.ADVANCE, success.outcome);
        assertEquals(Outcome.ADVANCE, cancelled.outcome);
        assertEquals(Outcome.ADVANCE, failed.outcome);
        assertNotNull(success.bucket);
        assertNotNull(cancelled.bucket);
        assertNotNull(failed.bucket);
    }

    @Test
    public void failureCancelClassification() {
        Decision cancelled = InstallQueuePolicy.onFailure(true, "boom", FALLBACK);
        assertEquals(Outcome.ADVANCE, cancelled.outcome);
        assertEquals(Bucket.CANCELLED, cancelled.bucket);
        assertNull(cancelled.failureReason);
    }

    @Test
    public void failureWithMessageUsesMessage() {
        Decision d = InstallQueuePolicy.onFailure(false, "copy failed", FALLBACK);
        assertEquals(Bucket.FAILED, d.bucket);
        assertEquals("copy failed", d.failureReason);
    }

    @Test
    public void failureWithoutMessageUsesFallback() {
        assertEquals(FALLBACK, InstallQueuePolicy.onFailure(false, null, FALLBACK).failureReason);
        assertEquals(FALLBACK, InstallQueuePolicy.onFailure(false, "", FALLBACK).failureReason);
    }
}