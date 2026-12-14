package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveIntegrityChecker;
import io.github.abdurazaaqmohammed.util.archive.ArchiveIntegrityReport;
import io.github.abdurazaaqmohammed.util.archive.ArchiveUtil;
import io.github.abdurazaaqmohammed.util.io.CopyUtil;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.text.FileSize;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.io.IOException;

/**
 * Runs {@link ArchiveIntegrityChecker} for one archive behind a cancellable
 * progress dialog, then shows per-entry results.
 *
 * <p>Failures are listed by path with the reason; a healthy archive shows a
 * single summary line. The full report can be copied as text for a bug report.
 */
public class ArchiveIntegrityDialog {

    /** Failed rows rendered on the UI thread; the rest collapse to one line. */
    private static final int MAX_FAILED_ROWS_SHOWN = 100;

    private final MainActivity context;
    private final DialogUtil dialogUtil;

    public ArchiveIntegrityDialog(MainActivity context, DialogUtil dialogUtil) {
        this.context = context;
        this.dialogUtil = dialogUtil;
    }

    private void feedback(CharSequence message) {
        if (context == null || context.isFinishing() || context.isDestroyed()) return;
        MpFeedback.show(context, message, context.findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(context.getString(resId));
    }

    /** Entry point from the file menu. {@code archive} must be a readable file. */
    public void show(File archive) {
        if (archive == null || !archive.isFile()) return;
        final ProgressManager pm = new ProgressManager(context, true)
                .setControllable(true)
                .setConfirmCancel(false)
                .show();
        pm.setOperation(R.string.archive_integrity_title);
        pm.setText(context.getString(R.string.archive_integrity_testing, archive.getName()));
        AppExecutors.io().execute(() -> {
            ArchiveIntegrityReport report = null;
            boolean passwordAborted = false;
            try {
                char[] password = ArchiveBrowseUtil.getCachedPassword(archive);
                try {
                    if (password == null && ArchiveUtil.needsPassword(archive)) {
                        boolean unlocked = ArchivePasswordPrompt.promptAndCache(context, archive);
                        if (!unlocked) {
                            passwordAborted = true;
                        } else {
                            password = ArchiveBrowseUtil.getCachedPassword(archive);
                        }
                    }
                } catch (IOException e) {
                    // Not determinable as password-protected; the check itself will
                    // surface the reason per entry or as a container error.
                }
                if (!passwordAborted) {
                    report = ArchiveIntegrityChecker.test(archive, password,
                            new ArchiveIntegrityChecker.Listener() {
                                @Override
                                public boolean isCancelled() {
                                    return pm.isCancelling();
                                }

                                @Override
                                public void onProgress(int done, int total, String path) {
                                    pm.setText(context.getString(R.string.archive_integrity_checking_entry, path));
                                    if (total > 0) pm.setProgress(done, total);
                                }

                                @Override
                                public boolean checkpoint() {
                                    // Real pause/cancel: parks the worker while
                                    // paused and refuses the entry once cancelled.
                                    try {
                                        pm.control().checkpoint();
                                        return true;
                                    } catch (TransferCancelledException e) {
                                        return false;
                                    }
                                }
                            });
                }
            } catch (Throwable e) {
                // Includes Error (e.g. OOM) escaping the checker; the finally
                // below still dismisses the progress dialog instead of leaking it.
                report = null;
            } finally {
                final ArchiveIntegrityReport result = passwordAborted ? null : report;
                final boolean aborted = passwordAborted;
                try {
                    // runOnUiIfAlive (not a raw handler post): after host
                    // recreation the report must not be shown from the dead
                    // activity; the ProgressManager destroy-watcher already
                    // released a paused worker and dismisses itself (§8.110).
                    AppExecutors.runOnUiIfAlive(context, () -> {
                        pm.dismiss();
                        if (aborted) return;
                        if (result == null) {
                            feedback(R.string.archive_integrity_failed_generic);
                            return;
                        }
                        showReport(result);
                    });
                } catch (Throwable ignored) {
                    try {
                        pm.dismiss();
                    } catch (Throwable ignoredAgain) {
                        // Nothing more can be done to release the dialog.
                    }
                }
            }
        });
    }

    private void showReport(ArchiveIntegrityReport report) {
        MaterialAlertDialogBuilder builder = dialogUtil.getDialogBuilder();
        LinearLayout body = new LinearLayout(builder.getContext());
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        body.setPadding(pad, dp(8), pad, 0);

        TextView summary = new TextView(builder.getContext());
        summary.setText(summaryText(report));
        summary.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
        AppFont.applyTo(summary);
        summary.setTextColor(MaterialColors.getColor(builder.getContext(),
                com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
        body.addView(summary, matchWrap());

        int failed = report.failedCount();
        if (report.fatalError != null) {
            body.addView(errorRow(builder.getContext(), report.fatalError));
        } else if (report.cancelled) {
            // Partial run: the summary already says so; list what was checked.
        }
        if (failed > 0) {
            ScrollView scroll = new ScrollView(builder.getContext());
            LinearLayout list = new LinearLayout(builder.getContext());
            list.setOrientation(LinearLayout.VERTICAL);
            int shown = 0;
            for (ArchiveIntegrityReport.Entry entry : report.entries) {
                if (entry.ok || shown >= MAX_FAILED_ROWS_SHOWN) continue;
                list.addView(entryRow(builder.getContext(), entry));
                shown++;
            }
            if (failed > shown) {
                TextView more = new TextView(builder.getContext());
                int moreFailed = failed - shown;
                more.setText(context.getResources().getQuantityString(
                        R.plurals.archive_integrity_more_failed, moreFailed, moreFailed));
                more.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
                AppFont.applyTo(more);
                more.setTextColor(MaterialColors.getColor(builder.getContext(),
                        com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
                more.setPadding(0, dp(8), 0, 0);
                list.addView(more);
            }
            scroll.addView(list, matchWrap());
            LinearLayout.LayoutParams params = matchWrap();
            params.topMargin = dp(8);
            body.addView(scroll, params);
        }

        String copyText = reportText(report);
        builder.setTitle(R.string.archive_integrity_title)
                .setView(body)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.archive_integrity_copy_report,
                        (d, w) -> CopyUtil.copyToClipboard(context, copyText));
        dialogUtil.styleAlertDialog(builder.create());
    }

    private TextView errorRow(android.content.Context ctx, String message) {
        TextView view = new TextView(ctx);
        view.setText(message);
        view.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        AppFont.applyTo(view);
        view.setTextColor(MaterialColors.getColor(ctx,
                com.google.android.material.R.attr.colorError, Color.RED));
        view.setPadding(0, dp(8), 0, 0);
        return view;
    }

    private TextView entryRow(android.content.Context ctx, ArchiveIntegrityReport.Entry entry) {
        TextView view = new TextView(ctx);
        String detail = entry.error == null || entry.error.isEmpty() ? "" : "\n" + entry.error;
        view.setText(entry.path + detail);
        view.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        AppFont.applyTo(view);
        view.setTypeface(Typeface.MONOSPACE);
        view.setTextColor(MaterialColors.getColor(ctx,
                com.google.android.material.R.attr.colorOnSurface, Color.WHITE));
        view.setPadding(0, dp(8), 0, 0);
        view.setTextIsSelectable(true);
        return view;
    }

    private String summaryText(ArchiveIntegrityReport report) {
        int total = report.totalChecked;
        int failed = report.failedCount();
        String duration = context.getString(R.string.archive_integrity_duration,
                report.durationMs / 1000.0);
        String size = FileSize.getHumanReadableFileSize(report.bytesChecked);
        if (report.fatalError != null) {
            return context.getString(R.string.archive_integrity_summary_fatal, report.format);
        }
        if (report.cancelled) {
            return context.getResources().getQuantityString(
                    R.plurals.archive_integrity_summary_cancelled, total, total);
        }
        if (failed == 0) {
            return context.getResources().getQuantityString(
                    R.plurals.archive_integrity_summary_ok, total, total, size, duration);
        }
        return context.getResources().getQuantityString(
                R.plurals.archive_integrity_summary_bad, total, failed, total, size, duration);
    }

    private String reportText(ArchiveIntegrityReport report) {
        StringBuilder sb = new StringBuilder();
        sb.append(report.archiveName).append(" (").append(report.format).append(")\n");
        sb.append(summaryText(report)).append('\n');
        if (report.fatalError != null) {
            sb.append(report.fatalError).append('\n');
        }
        for (ArchiveIntegrityReport.Entry entry : report.entries) {
            sb.append(entry.ok
                            ? context.getString(R.string.archive_integrity_report_ok)
                            : context.getString(R.string.archive_integrity_report_failed))
                    .append(entry.path);
            if (!entry.ok && entry.error != null) sb.append(" — ").append(entry.error);
            sb.append('\n');
        }
        if (report.entriesTruncated) {
            sb.append(context.getResources().getQuantityString(
                    R.plurals.archive_integrity_report_truncated, report.totalChecked,
                    report.entries.size(), report.totalChecked, report.failedCount()));
        }
        return sb.toString();
    }

    private static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
