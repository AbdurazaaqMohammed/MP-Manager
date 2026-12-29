package io.github.abdurazaaqmohammed.domain.editor.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.abdurazaaqmohammed.domain.editor.dex.BatchExportRules.ExportKind;

/**
 * Behavior tests for BatchExportRules.
 * Each test names one user-facing rule about cancellation, failure classification,
 * or step-text / status boundaries. No Android or UI types.
 */
public class BatchExportRulesBehaviorTest {

    private final BatchExportRules rules = BatchExportRules.defaultInstance;

    /**
     * The export must stop when the user presses cancel or the thread is interrupted.
     * Both flags are independent triggers — either one is enough to cancel.
     */
    @Test
    public void exportStopsOnUserCancelOrThreadInterrupt() {
        // Neither flag set → continue
        assertFalse(rules.isCancelRequested(false, false));

        // User cancels via progress dialog
        assertTrue(rules.isCancelRequested(true, false));

        // Worker thread interrupted
        assertTrue(rules.isCancelRequested(false, true));

        // Both set — still stop
        assertTrue(rules.isCancelRequested(true, true));
    }

    /**
     * A failure that originates from a cancel event is classified as cancellation,
     * not as a generic error. This matters because the UI shows different feedback
     * for cancelled batches versus failed batches.
     */
    @Test
    public void cancelExceptionIsNotAGenericError() {
        // Neither cancel flag → genuine error
        assertFalse(rules.isCancelFailure(false, false));

        // Progress dialog flagged cancel
        assertTrue(rules.isCancelFailure(true, false));

        // Exception is a TransferCancelledException
        assertTrue(rules.isCancelFailure(false, true));

        // Both set — still a cancellation, not an error
        assertTrue(rules.isCancelFailure(true, true));
    }

    /**
     * When the system reports a failure status, the exact code returned depends on
     * whether the root cause was a user cancel. Cancelled items get STATUS_CANCELLED
     * so the UI can skip the error dialog and show a quiet summary instead.
     */
    @Test
    public void failureStatusReflectsRootCauseCancel() {
        assertEquals(BatchExportRules.STATUS_CANCELLED,
                rules.statusForFailure(true));
        assertEquals(BatchExportRules.STATUS_FAILED,
                rules.statusForFailure(false));
    }

    /**
     * An image commit fails when the repository returns null or returns a
     * status other than STATUS_SAVED. All non-saved statuses (NOT_MODIFIED,
     * FAILED, CANCELLED) count as failures for the commit loop.
     */
    @Test
    public void imageCommitFailsOnNullResultOrNonSavedStatus() {
        // Null result → failure even if status would have been saved
        assertTrue(rules.isImageCommitFailure(
                false, BatchExportRules.STATUS_SAVED,
                BatchExportRules.STATUS_SAVED));

        // null result with any status → failure
        assertTrue(rules.isImageCommitFailure(
                false, BatchExportRules.STATUS_FAILED,
                BatchExportRules.STATUS_SAVED));

        // Non-null, non-saved statuses are failures
        assertTrue(rules.isImageCommitFailure(
                true, BatchExportRules.STATUS_FAILED,
                BatchExportRules.STATUS_SAVED));
        assertTrue(rules.isImageCommitFailure(
                true, BatchExportRules.STATUS_CANCELLED,
                BatchExportRules.STATUS_SAVED));
        assertTrue(rules.isImageCommitFailure(
                true, BatchExportRules.STATUS_NOT_MODIFIED,
                BatchExportRules.STATUS_SAVED));

        // Saved status with present result → no failure
        assertFalse(rules.isImageCommitFailure(
                true, BatchExportRules.STATUS_SAVED,
                BatchExportRules.STATUS_SAVED));
    }

    /**
     * The per-item progress text must show the correct 1-based step and total
     * count. Boundary values (first item, last item, single-item batch) must
     * all produce valid "Compiling X/Y" strings.
     */
    @Test
    public void stepTextShowsCorrectBoundaryValues() {
        // First item of a multi-item batch
        assertEquals("Compiling 1/3", rules.imageStepText(1, 3));

        // Middle item
        assertEquals("Compiling 2/3", rules.imageStepText(2, 3));

        // Last item of a multi-item batch
        assertEquals("Compiling 3/3", rules.imageStepText(3, 3));

        // Single-item batch — both step and total are 1
        assertEquals("Compiling 1/1", rules.imageStepText(1, 1));

        // Second-to-last item
        assertEquals("Compiling 4/5", rules.imageStepText(4, 5));
    }
}
