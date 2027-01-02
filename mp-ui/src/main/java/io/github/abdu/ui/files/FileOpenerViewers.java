package io.github.abdu.ui.files;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.feature.files.FontMetricsHelper;
import io.github.abdu.feature.reader.OfficeDiagnosticLog;
import io.github.abdu.feature.rive.RiveSupport;
import io.github.abdu.ui.database.DatabaseOpen;
import io.github.abdu.ui.editor.html.HtmlViewerActivity;
import io.github.abdu.ui.editor.markdown.MarkdownOpeningDialog;
import io.github.abdu.ui.editor.markdown.MarkdownPreviewActivity;
import io.github.abdu.ui.viewer.rive.RiveViewerActivity;
import io.github.abdu.re.api.ReContract;
import io.github.abdu.re.api.ReGatewayHolder;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import java.io.File;
import java.io.FileInputStream;

/** Read-only viewer opens extracted from FileOpener: font, pdf, epub, office, html, rive, markdown, sqlite, class, compare. */
public final class FileOpenerViewers {
    private FileOpenerViewers() {}

    public static void openSqliteViewer(FileOpener opener, File file) {
        opener.withReadableCopy(file, readable -> {
            if (readable == null || !readable.isFile()) {
                opener.feedback(R.string.cannot_open_item);
                return;
            }
            DatabaseOpen.openFile(opener.host.hostContext(), readable, file);
        });
    }

    public static void openCompareDex(FileOpener opener, File file) {
        opener.withReadableCopy(file, readable -> {
            Intent compareIntent = ReGatewayHolder.gateway().compareDexIntent(opener.host.hostContext(), readable);
            if (compareIntent != null) opener.host.hostContext().startActivity(compareIntent);
            opener.notifyFileOpened(readable);
        });
    }

    public static void showFontPreview(FileOpener opener, File file, String fileName) {
        opener.withReadableCopy(file, readable -> {
            // Typeface parsing and SFNT table reads touch the whole font file; keep
            // both off the main thread and only build the dialog on the UI thread.
            AppExecutors.io().execute(() -> {
                Typeface tf;
                try {
                    tf = Typeface.createFromFile(readable);
                } catch (RuntimeException e) {
                    AppExecutors.runOnUiIfAlive(opener.host.hostContext(),
                            () -> opener.feedback(R.string.cannot_open_item));
                    return;
                }
                if (tf == null) {
                    AppExecutors.runOnUiIfAlive(opener.host.hostContext(),
                            () -> opener.feedback(R.string.cannot_open_item));
                    return;
                }
                FontMetricsHelper.SfntInfo sfnt = FontMetricsHelper.readSfntInfo(readable);
                AppExecutors.runOnUiIfAlive(opener.host.hostContext(),
                        () -> showFontPreviewDialog(opener, readable, fileName, tf, sfnt));
            });
        });
    }

    private static void showFontPreviewDialog(FileOpener opener, File readable, String fileName, Typeface tf,
                                              FontMetricsHelper.SfntInfo sfnt) {
        try {
            MaterialAlertDialogBuilder builder = opener.dialogUtil.getDialogBuilder();
            Context dialogContext = builder.getContext();
            int onSurface = ThemeRegistry.onSurfaceColor(dialogContext,
                    ThemeRegistry.elevatedSurfaceColor(dialogContext));
            LinearLayout root = new LinearLayout(dialogContext);
            root.setOrientation(LinearLayout.VERTICAL);
            int pad = (int) (16 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
            root.setPadding(pad, pad, pad, pad);

            TextInputLayout customField = MpFields.outlinedText(dialogContext,
                    dialogContext.getString(R.string.font_preview_custom_hint), null, true);
            TextInputEditText customInput =
                    (TextInputEditText) customField.getEditText();
            customInput.setMinLines(1);
            customInput.setTextSize(16);
            root.addView(customField);

            TextView sample = new TextView(dialogContext);
            sample.setText(R.string.font_preview_sample);
            sample.setTypeface(tf);
            sample.setTextColor(onSurface);
            sample.setTextSize(20);
            sample.setPadding(0, pad / 2, 0, pad / 2);
            root.addView(sample);

            customInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    sample.setText(s.length() > 0 ? s : dialogContext.getString(R.string.font_preview_sample));
                }
                @Override public void afterTextChanged(Editable s) {}
            });

            TextView meta = new TextView(dialogContext);
            meta.setText(buildFontMetaText(opener, fileName, readable, sfnt, 20f, sample.getPaint().getFontMetrics()));
            meta.setTextColor(MaterialColors.getColor(dialogContext,
                    com.google.android.material.R.attr.colorOnSurfaceVariant, onSurface));
            meta.setTextSize(13);
            AppFont.applyTo(meta);
            root.addView(meta);

            // Shared Material slider for preview size: 10sp..46sp, starting at 20sp.
            root.addView(MpFields.integerSlider(dialogContext, 10, 46, 20, value -> {
                float sp = value;
                sample.setTextSize(sp);
                meta.setText(buildFontMetaText(opener, fileName, readable, sfnt, sp,
                        sample.getPaint().getFontMetrics()));
            }));

            ScrollView scroll = new ScrollView(dialogContext);
            scroll.addView(root);

            opener.dialogUtil.styleAlertDialog(builder
                    .setTitle(opener.host.hostContext().getString(R.string.font_preview) + ": " + fileName)
                    .setView(scroll)
                    .setPositiveButton(android.R.string.ok, null)
                    .create());
        } catch (Exception e) {
            new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
        }
    }

    private static String buildFontMetaText(FileOpener opener, String fileName, File readable,
                                            FontMetricsHelper.SfntInfo sfnt, float sp,
                                            android.graphics.Paint.FontMetrics fm) {
        StringBuilder text = new StringBuilder(fileName)
                .append(" · ")
                .append(Formatter.formatFileSize(opener.host.hostContext(), readable.length()))
                .append('\n')
                .append(opener.host.hostContext().getString(R.string.font_metrics_paint,
                        sp, fm.top, fm.ascent, fm.descent, fm.bottom, fm.leading));
        if (sfnt != null) {
            text.append('\n').append(opener.host.hostContext().getString(R.string.font_metrics_sfnt,
                    sfnt.format, sfnt.tableCount, sfnt.unitsPerEm,
                    sfnt.hheaAscent, sfnt.hheaDescent, sfnt.hheaLineGap));
        }
        return text.toString();
    }

    public static void showRiveViewer(FileOpener opener, File file, String fileName) {
        opener.withReadableCopy(file, readable -> {
            if (!RiveSupport.isRiveFile(readable)) {
                opener.feedback(R.string.rive_not_rive);
                return;
            }
            // Load the staged copy, but let the viewer key its captured
            // thumbnail by the original (pre-staging) file.
            opener.host.hostContext().startActivity(RiveViewerActivity.intent(opener.host.hostContext(), readable, fileName, file));
        });
    }

    public static void showPdfViewer(FileOpener opener, File file, String fileName) {
        opener.withReadableCopy(file, readable -> {
            if (readable == null || readable.length() < 4) {
                opener.feedback(R.string.cannot_open_item);
                return;
            }
            try (FileInputStream fis = new FileInputStream(readable)) {
                byte[] header = new byte[4];
                if (fis.read(header) != 4 || header[0] != '%' || header[1] != 'P' || header[2] != 'D' || header[3] != 'F') {
                    opener.feedback(R.string.cannot_open_item);
                    return;
                }
            } catch (Exception e) {
                opener.feedback(R.string.cannot_open_item);
                return;
            }
            startUnifiedReader(opener, readable, fileName);
        });
    }

    public static void showEpubReader(FileOpener opener, File file, String fileName) {
        opener.withReadableCopy(file, readable -> {
            if (readable == null || readable.length() < 4) {
                opener.feedback(R.string.cannot_open_item);
                return;
            }
            try (FileInputStream fis = new FileInputStream(readable)) {
                byte[] header = new byte[2];
                if (fis.read(header) != 2 || header[0] != 'P' || header[1] != 'K') {
                    opener.feedback(R.string.cannot_open_item);
                    return;
                }
            } catch (Exception e) {
                opener.feedback(R.string.cannot_open_item);
                return;
            }
            startUnifiedReader(opener, readable, fileName);
        });
    }

    /** Opens the dedicated office preview, staging the file first when needed. */
    public static void showOfficeReader(FileOpener opener, File file, String fileName) {
        opener.withReadableCopy(file, readable -> {
            if (readable == null || !readable.isFile() || readable.length() == 0) {
                opener.feedback(R.string.cannot_open_item);
                return;
            }
            OfficeDiagnosticLog.log(opener.host.hostContext(), "route office name=%s staged=%s",
                    fileName, readable.getAbsolutePath());
            Intent intent = new Intent(opener.host.hostContext(),
                    io.github.abdu.ui.reader.office.OfficeReaderActivity.class)
                    .putExtra(io.github.abdu.ui.reader.office.OfficeReaderActivity.EXTRA_FILE_PATH,
                            readable.getAbsolutePath())
                    .putExtra(io.github.abdu.ui.reader.office.OfficeReaderActivity.EXTRA_FILE_NAME,
                            fileName);
            opener.host.hostContext().startActivity(intent);
        });
    }

    public static void showUnifiedReader(FileOpener opener, File file, String fileName) {
        opener.withReadableCopy(file, readable -> {
            if (readable == null || !readable.isFile() || readable.length() == 0) {
                opener.feedback(R.string.cannot_open_item);
                return;
            }
            startUnifiedReader(opener, readable, fileName);
        });
    }

    /** Starts the unified reader on a staged, readable copy. */
    private static void startUnifiedReader(FileOpener opener, File readable, String fileName) {
        Intent intent = new Intent(opener.host.hostContext(),
                io.github.abdu.ui.reader.book.UnifiedReaderActivity.class)
                .putExtra(io.github.abdu.ui.reader.book.UnifiedReaderActivity.EXTRA_FILE_PATH,
                        readable.getAbsolutePath())
                .putExtra(io.github.abdu.ui.reader.book.UnifiedReaderActivity.EXTRA_FILE_NAME,
                        fileName);
        opener.host.hostContext().startActivity(intent);
    }

    public static void showHtmlViewer(FileOpener opener, File readable, String fileName) {
        opener.host.hostContext().startActivity(new Intent(opener.host.hostContext(), HtmlViewerActivity.class)
                .putExtra(HtmlViewerActivity.EXTRA_PATH, readable.getAbsolutePath())
                .putExtra(HtmlViewerActivity.EXTRA_NAME, fileName));
    }

    public static void showMarkdownOpeningDialog(FileOpener opener, File file, String fileName) {
        MarkdownOpeningDialog.show(
                ((android.app.Activity) opener.host.hostContext()),
                file,
                fileName,
                () -> opener.withReadableCopy(file, readable -> {
                    Intent intent = new Intent(opener.host.hostContext(), MarkdownPreviewActivity.class)
                            .putExtra(MarkdownPreviewActivity.EXTRA_PATH, readable.getAbsolutePath())
                            .putExtra(MarkdownPreviewActivity.EXTRA_ORIGINAL_PATH, file.getAbsolutePath())
                            .putExtra(MarkdownPreviewActivity.EXTRA_NAME, fileName)
                            .putExtra(MarkdownPreviewActivity.EXTRA_FROM_EDITOR, false);
                    File parent = file.getParentFile();
                    if (parent != null) {
                        intent.putExtra(MarkdownPreviewActivity.EXTRA_BASE_DIR, parent.getAbsolutePath());
                    }
                    opener.host.hostContext().startActivity(intent);
                    opener.notifyFileOpened(readable);
                }),
                () -> opener.openTextEditorRootAware(file),
                () -> opener.showOpenWithDialog(file, fileName));
    }

    /**
     * Opens the read-only Jasm class summary. The parser validates the magic,
     * so a mislabeled file shows a parse error instead of garbage.
     */
    public static void openClassViewer(FileOpener opener, File file, String fileName) {
        openClassViewer(opener, file, fileName, null, null);
    }

    /**
     * Class-viewer open that keeps the archive a staged entry came from. The
     * viewer launches for result and, after a save, returns the staged file
     * so the host activity can offer to replace the entry; a plain file still opens
     * with a direct start.
     */
    static void openClassViewer(FileOpener opener, File file, String fileName, File zipFile, String zipEntryPath) {
        if (file == null) {
            opener.feedback(R.string.cannot_open_item);
            return;
        }
        opener.withReadableCopy(file, readable -> {
            Intent intent = io.github.abdu.ui.editor.bytecode.ClassFileViewerActivity
                    .intent(opener.host.hostContext(), readable, fileName, zipFile, zipEntryPath);
            if (zipFile != null && zipEntryPath != null && !zipEntryPath.isEmpty()) {
                ((android.app.Activity) opener.host.hostContext()).startActivityForResult(intent, ReContract.REQUEST_CODE_MODIFIED_FILE);
            } else {
                opener.host.hostContext().startActivity(intent);
            }
            opener.notifyFileOpened(readable);
        });
    }
}