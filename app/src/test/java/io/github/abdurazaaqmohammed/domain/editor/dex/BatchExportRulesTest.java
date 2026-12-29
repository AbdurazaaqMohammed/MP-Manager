package io.github.abdurazaaqmohammed.domain.editor.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.abdurazaaqmohammed.domain.editor.dex.BatchExportRules.ExportKind;

/**
 * Unit tests for BatchExportRules. Covers every format id and the
 * save result status combinations used by the export and commit flows.
 */
public class BatchExportRulesTest {

    private final BatchExportRules rules = BatchExportRules.defaultInstance;

    @Test
    public void formatDexMapsToDexKind() {
        assertEquals(ExportKind.DEX, rules.exportKindForFormat(BatchExportRules.FORMAT_DEX));
    }

    @Test
    public void formatJarMapsToJarKind() {
        assertEquals(ExportKind.JAR, rules.exportKindForFormat(BatchExportRules.FORMAT_JAR));
    }

    @Test
    public void formatSmaliMapsToSmaliKind() {
        assertEquals(ExportKind.SMALI, rules.exportKindForFormat(BatchExportRules.FORMAT_SMALI));
    }

    @Test
    public void unknownFormatFallsBackToSmali() {
        assertEquals(ExportKind.SMALI, rules.exportKindForFormat(99));
        assertEquals(ExportKind.SMALI, rules.exportKindForFormat(-1));
    }

    @Test
    public void cancelRequestedWhenBothFlagsFalse() {
        assertFalse(rules.isCancelRequested(false, false));
    }

    @Test
    public void cancelRequestedWhenProgressDialogFlagSet() {
        assertTrue(rules.isCancelRequested(true, false));
    }

    @Test
    public void cancelRequestedWhenThreadInterruptFlagSet() {
        assertTrue(rules.isCancelRequested(false, true));
        assertTrue(rules.isCancelRequested(true, true));
    }

    @Test
    public void cancelFailureWhenProgressDialogFlagSet() {
        assertTrue(rules.isCancelFailure(true, false));
    }

    @Test
    public void cancelFailureWhenCauseIsCancellation() {
        assertTrue(rules.isCancelFailure(false, true));
    }

    @Test
    public void cancelFailureWhenNeitherFlagSet() {
        assertFalse(rules.isCancelFailure(false, false));
    }

    @Test
    public void statusForFailureReturnsCancelled() {
        assertEquals(BatchExportRules.STATUS_CANCELLED, rules.statusForFailure(true));
    }

    @Test
    public void statusForFailureReturnsFailed() {
        assertEquals(BatchExportRules.STATUS_FAILED, rules.statusForFailure(false));
    }

    @Test
    public void imageCommitFailureWhenResultNull() {
        assertTrue(rules.isImageCommitFailure(false, BatchExportRules.STATUS_SAVED,
                BatchExportRules.STATUS_SAVED));
    }

    @Test
    public void imageCommitFailureWhenStatusNotSaved() {
        assertTrue(rules.isImageCommitFailure(true, BatchExportRules.STATUS_FAILED,
                BatchExportRules.STATUS_SAVED));
        assertTrue(rules.isImageCommitFailure(true, BatchExportRules.STATUS_CANCELLED,
                BatchExportRules.STATUS_SAVED));
        assertTrue(rules.isImageCommitFailure(true, BatchExportRules.STATUS_NOT_MODIFIED,
                BatchExportRules.STATUS_SAVED));
    }

    @Test
    public void imageCommitSuccessWhenStatusSaved() {
        assertFalse(rules.isImageCommitFailure(true, BatchExportRules.STATUS_SAVED,
                BatchExportRules.STATUS_SAVED));
    }

    @Test
    public void imageStepTextFormatsCount() {
        assertEquals("Compiling 1/3", rules.imageStepText(1, 3));
        assertEquals("Compiling 2/2", rules.imageStepText(2, 2));
    }
}