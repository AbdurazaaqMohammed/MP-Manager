package io.github.abdurazaaqmohammed.domain.editor.dex;

/**
 * Pure rules for the dex batch export flow and the image commit loop.
 * Extracted from DexEditorActivity.runBatchExport and commitImages.
 * No android or ui types. Parameters and returns are int, boolean, or String.
 */
public class BatchExportRules {

    public static final BatchExportRules defaultInstance = new BatchExportRules();

    /** Format ids, same values as DexBatchExporter.FORMAT_* constants. */
    public static final int FORMAT_SMALI = 0;
    public static final int FORMAT_DEX = 1;
    public static final int FORMAT_JAR = 2;

    /** Save status codes, same order as SaveResult.Status. */
    public static final int STATUS_SAVED = 0;
    public static final int STATUS_NOT_MODIFIED = 1;
    public static final int STATUS_FAILED = 2;
    public static final int STATUS_CANCELLED = 3;

    /** Export target kind. */
    public enum ExportKind { SMALI, DEX, JAR }


    /**
     * True when the image loop must stop before the next item.
     * Mirrors commitImages line 4028:
     * pd.isCancelling() || Thread.currentThread().isInterrupted().
     *
     * @param progressCancelling the progress dialog cancel flag
     * @param threadInterrupted  the worker thread interrupt flag
     */
    public boolean isCancelRequested(boolean progressCancelling, boolean threadInterrupted) {
        return progressCancelling || threadInterrupted;
    }

    /**
     * True when a thrown failure counts as a cancellation, not an error.
     * Mirrors runBatchExport line 4255 and commitImages lines 4068-4069:
     * pm.isCancelling() || TransferCancelledException.isCancellation(e).
     *
     * @param progressCancelling   the progress dialog cancel flag
     * @param causeIsCancellation  the cause is a cancellation exception
     */
    public boolean isCancelFailure(boolean progressCancelling, boolean causeIsCancellation) {
        return progressCancelling || causeIsCancellation;
    }



    /**
     * Build the per-item progress text for the image loop.
     * Mirrors commitImages line 4033: "Compiling " + step + "/" + total.
     *
     * @param step  the current 1-based item index
     * @param total the item count
     */
    public String imageStepText(int step, int total) {
        return "Compiling " + step + "/" + total;
    }
}