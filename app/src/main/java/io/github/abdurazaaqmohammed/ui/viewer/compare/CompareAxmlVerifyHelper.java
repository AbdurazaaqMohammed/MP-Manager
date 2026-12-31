package io.github.abdurazaaqmohammed.ui.viewer.compare;

import android.content.Context;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlArchiveResult;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlComparePort;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlFileChange;
import io.github.abdurazaaqmohammed.domain.compare.axml.AxmlSourceSession;
import io.github.abdurazaaqmohammed.domain.compare.core.FilePair;

/**
 * Helper for background AXML verification, decoding, and summary updates.
 */
final class CompareAxmlVerifyHelper {

    private CompareAxmlVerifyHelper() {
    }

    static void updateSummaryDetail(Context context, TextView summaryDetailView,
                                    AxmlArchiveResult compared, boolean verifying,
                                    int identicalCount) {
        if (compared == null || summaryDetailView == null) return;
        summaryDetailView.setText(context.getString(R.string.axml_file_summary_detail,
                compared.added, compared.removed, compared.modified, compared.unchanged));
        if (compared.hasChanges()) {
            summaryDetailView.append("\n" + context.getString(R.string.axml_file_hint));
        }
        if (verifying) {
            summaryDetailView.append("\n" + context.getString(R.string.axml_verifying));
        } else if (identicalCount > 0) {
            summaryDetailView.append("\n" + context.getString(R.string.axml_verified, identicalCount));
        }
    }

    static void verify(AxmlComparePort axmlCompare,
                       AxmlSourceSession left,
                       AxmlSourceSession right,
                       List<AxmlFileChange> targets,
                       BooleanSupplier isDestroyed,
                       BooleanSupplier isAborted,
                       Runnable onAborted,
                       Consumer<Set<String>> onComplete,
                       IntConsumer progress) {
        if (left == null || right == null || isDestroyed.getAsBoolean() || isAborted.getAsBoolean()) {
            if (!isDestroyed.getAsBoolean()) onAborted.run();
            return;
        }
        Set<String> equal = axmlCompare.verifyModifiedEntries(
                left, right, targets, () -> isDestroyed.getAsBoolean() || isAborted.getAsBoolean(), progress);
        if (isDestroyed.getAsBoolean()) return;
        if (isAborted.getAsBoolean()) {
            // Stop without publishing a partial set so rows do not shift while opening a file.
            onAborted.run();
            return;
        }
        onComplete.accept(equal);
    }

    static FilePair decodePair(AxmlComparePort axmlCompare,
                               File cacheDir,
                               AxmlSourceSession left,
                               AxmlSourceSession right,
                               AxmlFileChange change,
                               String name1,
                               String name2) throws Exception {
        if (left == null || right == null) {
            throw new IOException("AXML source unavailable");
        }
        return axmlCompare.decodeEntryToTempFiles(cacheDir, left, right, change, name1, name2);
    }
}
