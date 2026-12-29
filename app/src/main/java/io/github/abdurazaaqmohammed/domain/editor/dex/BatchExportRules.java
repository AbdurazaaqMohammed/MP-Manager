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
     * Map an export format id to the export kind.
     * Mirrors DexEditorActivity.runBatchExport lines 4236-4250:
     * FORMAT_DEX -> exportDex, FORMAT_JAR -> exportJar, else -> exportSmali.
     * Unknown ids fall back to SMALI, same as the else branch.
     */
    public ExportKind exportKindForFormat(int format) {
        if (format == FORMAT_DEX) return ExportKind.DEX;
        if (format == FORMAT_JAR) return ExportKind.JAR;
        return ExportKind.SMALI;
    }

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
     * Pick the status code for a failed export or image commit.
     * Mirrors runBatchExport lines 4257-4261 (cancelled feedback vs error dialog)
     * and commitImages lines 4070-4072 (CANCELLED vs FAILED).
     *
     * @param cancelled true when the cancel flag is set
     * @return STATUS_CANCELLED or STATUS_FAILED
     */
    public int statusForFailure(boolean cancelled) {
        return cancelled ? STATUS_CANCELLED : STATUS_FAILED;
    }

    /**
     * True when one image commit result counts as a failure.
     * Mirrors commitImages lines 4050-4055:
     * result == null || result.status() != SaveResult.Status.SAVED.
     *
     * @param resultPresent false when the repository returned null
     * @param status        the returned status code
     * @param savedStatus   the code that means success
     */
    public boolean isImageCommitFailure(boolean resultPresent, int status, int savedStatus) {
        return !resultPresent || status != savedStatus;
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