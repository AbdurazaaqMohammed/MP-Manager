// ArscEditorPlusActivity strings import/export IO and strings list refresh. Bodies move verbatim from ArscEditorPlusActivity.
package io.github.abdu.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdu.ui.common.util.InvalidRegexDialog;
import io.github.abdu.ui.editor.core.FilePickerDialog;
import io.github.abdu.ui.apk.translation.TranslationExportDialog;

import com.reandroid.arsc.model.ResourceEntry;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public final class ArscPlusStringIoOps {

    private ArscPlusStringIoOps() {
    }

    public static void pickZipForImport(ArscEditorPlusActivity host, String pkgName, String type) {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.FILE_SELECT;
        props.extensions = new String[]{".zip", ".apk", ".apks", ".xapk"};
        props.preferenceKey = "arsc_import_zip";
        FilePickerDialog picker = new FilePickerDialog(host, props);
        picker.setTitle(host.getString(R.string.select_zip));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            importZip(host, new File(files[0]), pkgName, type);
        });
        picker.show();
    }

    public static void importZip(ArscEditorPlusActivity host, File zip, String pkgName, String type) {
        ArscPlusFeedbackOps.feedback(host, R.string.importing);
        AppExecutors.io().execute(() -> {
            try {
                File tmp = new File(host.getCacheDir(), "arsc_import_" + System.currentTimeMillis() + ".arsc");
                boolean found = false;
                try (ZipFile zf = new ZipFile(zip)) {
                    for (FileHeader fh : zf.getFileHeaders()) {
                        if (!fh.isDirectory() && fh.getFileName().endsWith("resources.arsc")) {
                            zf.extractFile(fh, host.getCacheDir().getAbsolutePath(), tmp.getName());
                            found = true;
                            break;
                        }
                    }
                }
                if (!found) {
                    AppExecutors.runOnUiIfAlive(host, () -> ArscPlusFeedbackOps.feedback(host, R.string.no_resources_arsc_in_zip));
                    return;
                }
                int count = host.data.importFromArsc(tmp, pkgName, type);
                try {
                    tmp.delete();
                } catch (Exception ignored) {
                }
                AppExecutors.runOnUiIfAlive(host, () -> {
                    if (count > 0) {
                        ArscPlusDocLifecycleOps.markDirty(host);
                        ArscPlusDocLifecycleOps.rebuildTree(host);
                        refreshStrings(host);
                        host.historyAdapter.refresh();
                    }
                    ArscPlusFeedbackOps.feedback(host, host.getString(R.string.imported_x_entries, count));
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(host, () -> new ErrorUtil(host).showError(e));
            }
        });
    }

    public static void batchImport(ArscEditorPlusActivity host, String pkgName, String type) {
        pickZipForImport(host, pkgName, type);
    }

    public static void exportStrings(ArscEditorPlusActivity host) {
        if (host.data == null) return;
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.preferenceKey = "arsc_export_strings";
        FilePickerDialog picker = new FilePickerDialog(host, props);
        picker.setTitle(host.getString(R.string.select_directory));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            File dir = new File(files[0]);
            ArscPlusFeedbackOps.feedback(host, R.string.exporting);
            AppExecutors.io().execute(() -> {
                try {
                    File out = host.data.exportStringsXml(dir);
                    AppExecutors.runOnUiIfAlive(host, () -> ArscPlusFeedbackOps.feedback(host, host.getString(R.string.exported_x, out.getName())));
                } catch (Exception e) {
                    AppExecutors.runOnUiIfAlive(host, () -> new ErrorUtil(host).showError(e));
                }
            });
        });
        picker.show();
    }

    /**
     * Exports the APK's strings for translators. A bare {@code resources.arsc} has no APK to
     * read from, so the in-place string export above is the right tool there.
     */
    public static void exportForTranslation(ArscEditorPlusActivity host) {
        if (host.data == null) return;
        if (host.data.apkFile() == null) {
            ArscPlusFeedbackOps.feedback(host, R.string.no_apk_for_translation);
            return;
        }
        if (host.translationExportDialog == null) host.translationExportDialog = new TranslationExportDialog(host);
        host.translationExportDialog.showPreviewDialog(host.data.apkFile());
    }

    public static void importStrings(ArscEditorPlusActivity host) {
        if (host.data == null) return;
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.FILE_SELECT;
        props.extensions = new String[]{".xml"};
        props.preferenceKey = "arsc_import_strings";
        FilePickerDialog picker = new FilePickerDialog(host, props);
        picker.setTitle(host.getString(R.string.select_strings_file));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            File xml = new File(files[0]);
            ArscPlusFeedbackOps.feedback(host, R.string.importing);
            AppExecutors.io().execute(() -> {
                try {
                    int n = host.data.importStringsXml(xml);
                    AppExecutors.runOnUiIfAlive(host, () -> {
                        if (n > 0) {
                            ArscPlusDocLifecycleOps.markDirty(host);
                            ArscPlusDocLifecycleOps.rebuildTree(host);
                            refreshStrings(host);
                            host.historyAdapter.refresh();
                        }
                        ArscPlusFeedbackOps.feedback(host, host.getString(R.string.imported_x_values, n));
                    });
                } catch (Exception e) {
                    AppExecutors.runOnUiIfAlive(host, () -> new ErrorUtil(host).showError(e));
                }
            });
        });
        picker.show();
    }

    public static void refreshStrings(ArscEditorPlusActivity host) {
        if (host.data == null || host.stringsAdapter == null) return;
        final String q = host.stringsFilterQuery == null ? "" : host.stringsFilterQuery;
        final boolean mc = host.stringsMatchCase;
        final boolean rx = host.stringsRegex;
        final boolean ex = host.stringsExact;
        AppExecutors.io().execute(() -> {
            // Compile the filter pattern once for all entries.
            Pattern filterPattern = null;
            if (rx && !q.isEmpty()) {
                try {
                    filterPattern = mc
                            ? Pattern.compile(q)
                            : Pattern.compile(q, Pattern.CASE_INSENSITIVE);
                } catch (PatternSyntaxException e) {
                    AppExecutors.runOnUiIfAlive(host,
                            () -> InvalidRegexDialog.show(host, e));
                    return;
                }
            }
            List<ResourceEntry> list = host.data.stringEntries("");
            Map<ResourceEntry, String> values = new LinkedHashMap<>();
            for (ResourceEntry re : list) {
                if (re == null) continue;
                String name;
                try {
                    name = re.getName();
                } catch (Exception e) {
                    continue;
                }
                String v = host.data.entryDisplay(re);
                if (q.isEmpty() || ArscPlusStringsPageOps.matchOne(name, q, mc, rx, ex, filterPattern) || ArscPlusStringsPageOps.matchOne(v, q, mc, rx, ex, filterPattern)) {
                    values.put(re, v == null ? "" : v);
                }
            }
            List<ResourceEntry> out = new ArrayList<>(values.keySet());
            Map<ResourceEntry, String[]> keys = new HashMap<>();
            for (ResourceEntry re : out) {
                String v = values.get(re);
                String n = ""; try { n = re.getName(); } catch (Exception ignored) { }
                keys.put(re, new String[]{v == null ? "" : v.toLowerCase(Locale.US),
                        n == null ? "" : n.toLowerCase(Locale.US)});
            }
            out.sort((a, b) -> { String[] ka = keys.get(a), kb = keys.get(b); int c = ka[0].compareTo(kb[0]); return c != 0 ? c : ka[1].compareTo(kb[1]); });
            AppExecutors.runOnUiIfAlive(host, () -> host.stringsAdapter.setItems(out));
        });
    }
}
