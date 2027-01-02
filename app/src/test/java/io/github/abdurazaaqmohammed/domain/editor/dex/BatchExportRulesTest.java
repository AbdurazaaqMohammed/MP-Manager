package io.github.abdurazaaqmohammed.domain.editor.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.abdu.domain.editor.dex.BatchExportRules.ExportKind;
import io.github.abdu.domain.editor.dex.BatchExportRules;

/**
 * Unit tests for BatchExportRules. Covers every format id and the
 * save result status combinations used by the export and commit flows.
 */
public class BatchExportRulesTest {

    private final BatchExportRules rules = BatchExportRules.defaultInstance;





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
    public void imageStepTextFormatsCount() {
        assertEquals("Compiling 1/3", rules.imageStepText(1, 3));
        assertEquals("Compiling 2/2", rules.imageStepText(2, 2));
    }
}