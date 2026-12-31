package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.content.Context;
import android.net.Uri;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.editor.text.TranslationEntriesCodec;
import io.github.abdurazaaqmohammed.domain.editor.text.TranslationEntriesMatcher;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.domain.translation.SavedDictionaryHelper;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Background snapshot, encode, file/SAF export, and import I/O helpers for
 * {@link TranslationEntriesUiHelper}.
 */
final class TranslationEntriesIoHelper {

    private TranslationEntriesIoHelper() {
    }

    static List<TranslationEntriesCodec.Entry> snapshotAllEntries(
            List<String> originals,
            Map<String, String> baseline,
            Map<String, String> modified) {
        return snapshotAllEntries(originals, baseline, modified, true);
    }

    static List<TranslationEntriesCodec.Entry> snapshotAllEntries(
            List<String> originals, Map<String, String> baseline,
            Map<String, String> modified, boolean countEmptyAsTranslated) {
        List<TranslationEntriesCodec.Entry> list = new ArrayList<>(originals.size());
        for (int i = 0; i < originals.size(); i++) {
            String src = originals.get(i);
            if (src == null) continue;
            String tr;
            String status;
            if (modified.containsKey(src)) {
                String val = modified.get(src);
                tr = val == null ? "" : val;
                status = tr.isEmpty() && !countEmptyAsTranslated
                        ? TranslationEntriesCodec.STATUS_UNTRANSLATED : TranslationEntriesCodec.STATUS_MODIFIED;
            } else {
                String base = baseline.get(src);
                if (base != null && !base.isEmpty()) {
                    tr = base;
                    status = TranslationEntriesCodec.STATUS_TRANSLATED;
                } else {
                    tr = "";
                    status = TranslationEntriesCodec.STATUS_UNTRANSLATED;
                }
            }
            list.add(new TranslationEntriesCodec.Entry(String.valueOf(i + 1), src, tr, status));
        }
        return list;
    }

    static String formatDisplayName(TranslationEntriesCodec.Format format) {
        return format.name() + " (" + format.extension + ")";
    }

    static String encodeEntriesPayload(
            List<TranslationEntriesCodec.Entry> snapshot,
            TranslationEntriesCodec.Format format) throws IOException {
        if (format == TranslationEntriesCodec.Format.MTD) {
            StringBuilder sb = new StringBuilder();
            for (TranslationEntriesCodec.Entry entry : snapshot) {
                SavedDictionaryHelper.appendMtdBlock(sb, entry.source, entry.translation);
            }
            return sb.toString();
        }
        if (format == TranslationEntriesCodec.Format.CSV) {
            return TranslationEntriesCodec.encodeCsv(snapshot);
        }
        if (format == TranslationEntriesCodec.Format.TXT) {
            return TranslationEntriesCodec.encodeTxt(snapshot);
        }
        return TranslationEntriesCodec.encodeJson(snapshot);
    }

    static void exportToFile(AppCompatActivity activity,
                             File outFile,
                             TranslationEntriesCodec.Format format,
                             List<TranslationEntriesCodec.Entry> snapshot,
                             Consumer<File> rememberDir,
                             Runnable onFallbackPicker) {
        AppExecutors.io().execute(() -> {
            try {
                File parent = outFile.getParentFile();
                String payload = encodeEntriesPayload(snapshot, format);
                ServiceLocator.get().translationEntriesStore().writeFile(outFile.getAbsolutePath(), payload);
                rememberDir.accept(parent);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    AlertDialog summary = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                            .setTitle(R.string.translation_export_complete_title)
                            .setMessage(activity.getString(R.string.translation_export_complete_msg,
                                    formatDisplayName(format), snapshot.size(), outFile.getAbsolutePath()))
                            .setPositiveButton(android.R.string.ok, null));
                    DialogUtil.applyAppFont(summary);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    AlertDialog fallback = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                            .setTitle(R.string.translation_export_entries)
                            .setMessage(String.valueOf(e.getMessage()))
                            .setPositiveButton(R.string.translation_export_fallback_picker,
                                    (d, w) -> onFallbackPicker.run())
                            .setNegativeButton(android.R.string.cancel, null));
                    DialogUtil.applyAppFont(fallback);
                });
            }
        });
    }

    static void exportToUri(AppCompatActivity activity,
                            Uri uri,
                            String defaultFileName,
                            TranslationEntriesCodec.Format format,
                            List<TranslationEntriesCodec.Entry> snapshot,
                            Consumer<String> showError) {
        AppExecutors.io().execute(() -> {
            try {
                String displayName = queryDisplayName(activity, uri);
                String payload = encodeEntriesPayload(snapshot, format);
                ServiceLocator.get().translationEntriesStore().writeUri(uri.toString(), payload);
                String fileLabel = displayName != null && !displayName.isEmpty() ? displayName : defaultFileName;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    AlertDialog summary = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                            .setTitle(R.string.translation_export_complete_title)
                            .setMessage(activity.getString(R.string.translation_export_complete_msg,
                                    formatDisplayName(format), snapshot.size(), fileLabel))
                            .setPositiveButton(android.R.string.ok, null));
                    DialogUtil.applyAppFont(summary);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () -> showError.accept(String.valueOf(e.getMessage())));
            }
        });
    }

    static void importFromUri(AppCompatActivity activity,
                              Uri uri,
                              String chosenName,
                              Supplier<List<String>> originalsSupplier,
                              Supplier<List<TranslationEntriesCodec.Entry>> currentSupplier,
                              TranslationEntriesMatcher.ImportOptions options,
                              Consumer<Map<String, String>> onApplyUpdates,
                              Consumer<String> showError) {
        AppExecutors.io().execute(() -> {
            try {
                String displayName = chosenName != null ? chosenName : queryDisplayName(activity, uri);
                String content = ServiceLocator.get().translationEntriesStore().readUri(uri.toString());
                TranslationEntriesCodec.Format format =
                        TranslationEntriesCodec.detectFormat(displayName, content);
                List<TranslationEntriesCodec.Entry> parsed;
                if (format == TranslationEntriesCodec.Format.MTD) {
                    Map<String, String> dict = SavedDictionaryHelper.parseMtd(content);
                    parsed = new ArrayList<>(dict.size());
                    for (Map.Entry<String, String> e : dict.entrySet()) {
                        parsed.add(new TranslationEntriesCodec.Entry(
                                "", e.getKey(), e.getValue(), TranslationEntriesCodec.STATUS_TRANSLATED));
                    }
                } else if (format == TranslationEntriesCodec.Format.CSV) {
                    parsed = TranslationEntriesCodec.decodeCsv(content);
                } else if (format == TranslationEntriesCodec.Format.TXT) {
                    parsed = TranslationEntriesCodec.decodeTxt(content);
                } else {
                    parsed = TranslationEntriesCodec.decodeJson(content);
                }
                if (parsed.isEmpty()) {
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            showError.accept(activity.getString(R.string.translation_import_invalid_file)));
                    return;
                }
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    Map<String, String> existingValues = new LinkedHashMap<>();
                    for (TranslationEntriesCodec.Entry entry : currentSupplier.get()) {
                        existingValues.put(entry.source, entry.translation);
                    }
                    TranslationEntriesMatcher.ImportResult result =
                            TranslationEntriesMatcher.matchEntriesWithStats(
                                    originalsSupplier.get(), existingValues, parsed, options);
                    if (!result.updates.isEmpty()) {
                        onApplyUpdates.accept(result.updates);
                    }
                    AlertDialog summary = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                            .setTitle(R.string.translation_import_complete_title)
                            .setMessage(activity.getString(R.string.translation_import_complete_msg,
                                    formatDisplayName(format),
                                    result.matchedCount, result.updatedCount, result.skippedCount))
                            .setPositiveButton(android.R.string.ok, null));
                    DialogUtil.applyAppFont(summary);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () -> showError.accept(String.valueOf(e.getMessage())));
            }
        });
    }

    static String queryDisplayName(Context context, Uri uri) {
        return ServiceLocator.get().translationEntriesStore().displayName(uri.toString());
    }
}
