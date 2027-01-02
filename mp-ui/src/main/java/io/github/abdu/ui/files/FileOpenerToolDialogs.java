package io.github.abdu.ui.files;
/** Special-format option dialogs extracted from FileOpener: kernel, XML, shell script, split APK, ARSC, signature. */
import io.github.abdu.domain.files.PreviewOptionsRules;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.re.api.ReContract;
import io.github.abdu.re.api.ReGateway;
import io.github.abdu.re.api.ReGatewayHolder;
import io.github.abdu.ui.apk.InstallUtil;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.editor.text.TextEditorActivity;
import io.github.abdu.ui.system.shell.CommandShellActivity;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.util.archive.ZipCompat;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdu.util.text.FileSize;
import io.github.abdurazaaqmohammed.utils.LegacyUtils;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsPrefs;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.exception.ZipException;
import net.lingala.zip4j.model.FileHeader;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;

public final class FileOpenerToolDialogs {
    private FileOpenerToolDialogs() {}

    public static boolean isKernelFile(File file, String fileName) {
        if (file == null || fileName == null) return false;
        String name = fileName.toLowerCase(Locale.ROOT);
        if (name.equals("kernel") || name.equals("zimage") || name.equals("image")
                || name.startsWith("kernel_") || name.startsWith("vmlinuz")
                || (name.startsWith("image.") && !name.endsWith(".png") && !name.endsWith(".jpg"))) {
            return true;
        }
        if (file.isFile() && file.length() >= 64) {
            try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
                if (raf.length() > 64) {
                    raf.seek(0x38);
                    byte[] m = new byte[4];
                    raf.readFully(m);
                    if (m[0] == 'A' && m[1] == 'R' && m[2] == 'M' && m[3] == 0x64) return true;
                }
                if (raf.length() > 40) {
                    raf.seek(0x24);
                    int zMagic = Integer.reverseBytes(raf.readInt());
                    if (zMagic == 0x016f2818) return true;
                }
            } catch (Exception ignored) {}
        }
        return false;
    }

    public static void showKernelOptionsDialog(FileOpener opener, File file, String fileName, File originalFile) {
        String[] options = {
                opener.host.hostContext().getString(R.string.hex_editor),
                "Kernel Info & Version",
                opener.host.hostContext().getString(R.string.text_editor),
                opener.host.hostContext().getString(R.string.open_with)
        };

        var dialog = opener.dialogUtil.getDialogBuilder()
                .setTitle(opener.host.hostContext().getString(R.string.kernel_file_title, fileName))
                .setItems(options, (d, which) -> {
                    switch (which) {
                        case 0 -> opener.openHexEditorWithOriginal(file, originalFile);
                        case 1 -> showKernelInfoDialog(opener, file, fileName);
                        case 2 -> opener.openTextEditorWithOriginal(file, originalFile);
                        case 3 -> opener.showOpenWithDialog(file, fileName, null, null, originalFile);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        opener.dialogUtil.styleAlertDialog(dialog);
    }

    private static void showKernelInfoDialog(FileOpener opener, File file, String fileName) {
        ProgressManager pm = new ProgressManager(((android.app.Activity) opener.host.hostContext()), false)
                .setOperation(R.string.loading)
                .setText(opener.host.hostContext().getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();

        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            StringBuilder sb = new StringBuilder();
            try {
                sb.append("File: ").append(fileName).append("\n");
                sb.append("Size: ").append(FileSize.getHumanReadableFileSize(file.length()))
                        .append(" (").append(file.length()).append(" bytes)\n\n");

                String arch = "Unknown / Compressed";
                String banner = null;

                try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
                    long len = raf.length();
                    if (len > 64) {
                        raf.seek(0x38);
                        byte[] m = new byte[4];
                        raf.readFully(m);
                        if (PreviewOptionsRules.defaultInstance.isArm64Magic(m[0], m[1], m[2], m[3])) {
                            arch = "ARM64 (AArch64 Linux Kernel Image)";
                        }
                    }
                    if (len > 40 && arch.startsWith("Unknown")) {
                        raf.seek(0x24);
                        int zMagic = Integer.reverseBytes(raf.readInt());
                        if (PreviewOptionsRules.defaultInstance.isZImageMagic(zMagic)) {
                            arch = "ARM 32-bit (zImage Linux Kernel)";
                        }
                    }

                    // Scan for "Linux version "
                    raf.seek(0);
                    byte[] buffer = new byte[65536];
                    byte[] pattern = "Linux version ".getBytes(StandardCharsets.US_ASCII);
                    long bytesScanned = 0;
                    long maxScan = Math.min(len, 32L * 1024 * 1024);

                    outer:
                    while (bytesScanned < maxScan) {
                        pm.control().checkpoint();
                        int read = raf.read(buffer);
                        if (read <= 0) break;
                        for (int i = 0; i < read - pattern.length; i++) {
                            boolean match = true;
                            for (int j = 0; j < pattern.length; j++) {
                                if (buffer[i + j] != pattern[j]) {
                                    match = false;
                                    break;
                                }
                            }
                            if (match) {
                                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                                int p = i;
                                while (p < read && buffer[p] != 0 && buffer[p] != '\n' && baos.size() < 1024) {
                                    baos.write(buffer[p]);
                                    p++;
                                }
                                banner = new String(baos.toByteArray(), StandardCharsets.UTF_8).trim();
                                break outer;
                            }
                        }
                        bytesScanned += read;
                        pm.setBytes(bytesScanned, maxScan);
                        if (read == buffer.length) {
                            raf.seek(Math.max(0, bytesScanned - pattern.length));
                        }
                    }
                } catch (TransferCancelledException e) {
                    throw e;
                } catch (Exception e) {
                    sb.append("Error inspecting: ").append(e.getMessage()).append("\n");
                }

                sb.append("Architecture: ").append(arch).append("\n\n");
                if (PreviewOptionsRules.defaultInstance.hasBanner(banner)) {
                    sb.append("Kernel Version Banner:\n").append(banner).append("\n");
                } else {
                    sb.append("Kernel Version Banner: (Embedded banner not found; kernel may be compressed or stripped)\n");
                }

                final String infoText = sb.toString();
                AppExecutors.runOnUiIfAlive(opener.host.hostContext(), () -> {
                    if (pm.isCancelling()) return;
                    MaterialAlertDialogBuilder builder = BaseDialog.builder(opener.host.hostContext());
                android.content.Context dialogContext = builder.getContext();
                TextView body = new TextView(dialogContext);
                AppFont.applyTo(body);
                body.setText(infoText);
                body.setTextIsSelectable(true);
                int pad = (int) (16 * dialogContext.getResources().getDisplayMetrics().density);
                body.setPadding(pad, pad / 2, pad, pad);
                ScrollView scroll = new ScrollView(dialogContext);
                scroll.addView(body);
                DialogUtil.showStyled(builder
                        .setTitle(opener.host.hostContext().getString(R.string.kernel_info_title, fileName))
                        .setView(scroll)
                        .setPositiveButton(android.R.string.ok, null)
                        .setNeutralButton("📋 Copy", (d, w) -> {
                            ClipboardManager cm = (ClipboardManager) opener.host.hostContext().getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) {
                                cm.setPrimaryClip(ClipData.newPlainText("Kernel Info", infoText));
                                opener.feedback(R.string.copied);
                            }
                        }));
                });
            } catch (TransferCancelledException ignored) {
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    public static void showXmlFunctions(FileOpener opener, File file, String fileName, File zipFile,
                                  String zipEntryPath, File originalFile) {
        boolean fromZip = zipFile != null && zipEntryPath != null && !zipEntryPath.isEmpty();
        File orig = originalFile != null ? originalFile : file;
        opener.withReadableCopy(file, readable -> {
            boolean binary = false;
            try (InputStream is = FileUtils.getInputStream(readable)) {
                binary = FileUtils.isAxml(is);
            } catch (Exception ignored) {
            }
            String[] items = binary
                    ? new String[]{opener.host.hostContext().getString(R.string.open_as_text), opener.host.hostContext().getString(R.string.decode_open)}
                    : new String[]{opener.host.hostContext().getString(R.string.open_as_text), opener.host.hostContext().getString(R.string.format_xml)};
            final boolean isBinary = binary;
            opener.dialogUtil.styleAlertDialog(opener.dialogUtil.getDialogBuilder()
                    .setTitle(opener.host.hostContext().getString(R.string.xml_functions) + ": " + fileName)
                    .setSingleChoiceItems(items, -1, (dialog, which) -> {
                        dialog.dismiss();
                        if (which == 0) {
                            if (fromZip) opener.openTextEditor(readable, zipFile, zipEntryPath);
                            else opener.host.hostContext().startActivity(opener.rootAwareEditorIntent(readable, orig).putExtra("path", readable.getPath()));
                        } else if (isBinary) {
                            // Decoded by the editor from the staged copy (see the
                            // note in handleFileClick): pre-decoded text can blow
                            // the binder transaction limit on large binary XML.
                            if (fromZip) {
                                ((android.app.Activity) opener.host.hostContext()).startActivityForResult(
                                        new Intent(opener.host.hostContext(), TextEditorActivity.class)
                                                .putExtra("zf", zipFile.getPath())
                                                .putExtra("zipEntryPath", zipEntryPath)
                                                .putExtra("axml", true)
                                                .putExtra("path", readable.getPath()),
                                        ReContract.REQUEST_CODE_MODIFIED_FILE);
                            } else {
                                opener.host.hostContext().startActivity(opener.rootAwareEditorIntent(readable, orig)
                                        .putExtra("axml", true)
                                        .putExtra("path", readable.getPath()));
                            }
                        } else {
                            formatXmlFile(opener, readable, orig, zipFile, zipEntryPath);
                        }
                    }).create());
        });
    }

    private static void formatXmlFile(FileOpener opener, File readable, File original, File zipFile, String zipEntryPath) {
        boolean fromZip = zipFile != null && zipEntryPath != null && !zipEntryPath.isEmpty();
        ProgressManager pm = new ProgressManager(((android.app.Activity) opener.host.hostContext()), false)
                .setOperation(R.string.format_xml)
                .setText(opener.host.hostContext().getString(R.string.format_xml))
                .setProgress(0, 3)
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            File out = new File(opener.host.hostContext().getCacheDir(), System.currentTimeMillis() + "_formatted.xml");
            boolean keepOut = false;
            try {
                pm.control().checkpoint();
                DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
                dbf.setNamespaceAware(true);
                Document doc;
                try (InputStream is = FileUtils.getInputStream(readable)) {
                    doc = dbf.newDocumentBuilder().parse(is);
                }
                pm.setProgress(1, 3);
                pm.control().checkpoint();
                Transformer transformer =
                        TransformerFactory.newInstance().newTransformer();
                transformer.setOutputProperty(OutputKeys.INDENT, "yes");
                transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    transformer.transform(new DOMSource(doc),
                            new StreamResult(fos));
                }
                pm.setProgress(2, 3);
                pm.control().checkpoint();
                if (fromZip) {
                    keepOut = true;
                    opener.host.mainHandler().post(() -> ((io.github.abdu.ui.main.MainActivity) opener.host.hostContext())
                            .handleModifiedFileResult(Uri.fromFile(out), zipEntryPath, zipFile.getAbsolutePath()));
                } else if (!readable.getAbsolutePath().equals(original.getAbsolutePath())) {
                    PrivilegeManager.Files.copyFile(opener.host.hostContext(), out.getAbsolutePath(), original.getAbsolutePath(), true);
                } else {
                    FileUtils.copyFile(out, readable);
                }
                pm.setProgress(3, 3);
                if (!fromZip) {
                    opener.host.mainHandler().post(() -> {
                        opener.feedback(R.string.xml_formatted);
                        opener.host.loadFolderInPane(original.getParentFile(), opener.pane1);
                    });
                }
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    opener.host.mainHandler().post(() -> opener.feedback(R.string.cancelled));
                    return;
                }
                AppExecutors.runOnUiIfAlive(opener.host.hostContext(), () ->
                        new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e));
            } finally {
                if (!keepOut) //noinspection ResultOfMethodCallIgnored
                    out.delete();
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    public static void showShellScriptDialog(FileOpener opener, File readable, File original, String fileName) {
        boolean rootCapable = false;
        try {
            // Only in Root mode (picked in Settings): opening a .sh must not
            // trigger a su prompt just to offer the run-as-root checkbox.
            rootCapable = PrivilegeManager.Root.isRootMode(opener.host.hostContext())
                    && PrivilegeManager.Root.isRootAvailable(opener.host.hostContext());
        } catch (Exception ignored) {
        }
        MaterialAlertDialogBuilder builder = opener.dialogUtil.getDialogBuilder();
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
        root.setPadding(pad, pad, pad, pad);

        TextView warning = new TextView(dialogContext);
        warning.setText(opener.host.hostContext().getString(R.string.sh_warning));
        warning.setTextColor(ThemeRegistry.onSurfaceColor(dialogContext,
                ThemeRegistry.elevatedSurfaceColor(dialogContext)));
        AppFont.applyTo(warning);
        root.addView(warning);

        MaterialCheckBox rootBox = null;
        if (rootCapable) {
            rootBox = MpFields.checkBox(dialogContext,
                    opener.host.hostContext().getString(R.string.sh_run_as_root), false, null);
            root.addView(rootBox);
        }
        final MaterialCheckBox runAsRootBox = rootBox;

        opener.dialogUtil.styleAlertDialog(builder
                .setTitle(opener.host.hostContext().getString(R.string.sh_select_action) + ": " + fileName)
                .setView(root)
                .setNegativeButton(R.string.edit, (dialog, which) ->
                        opener.openTextEditorWithOriginal(readable, original))
                .setPositiveButton(R.string.command_shell, (dialog, which) -> {
                    boolean runAsRoot = runAsRootBox != null && runAsRootBox.isChecked();
                    Intent intent = new Intent(opener.host.hostContext(), CommandShellActivity.class);
                    intent.putExtra("script_path", readable.getAbsolutePath());
                    intent.putExtra("run_as_root", runAsRoot);
                    opener.host.hostContext().startActivity(intent);
                })
                .create());
    }

    public static void importSignature(FileOpener opener, File file, String fileName) {
        File keysDir = FileOpener.uiPrefs().keysDir();
        AppExecutors.io().execute(() -> {
            try {
                if (!keysDir.isDirectory() && !keysDir.mkdirs() && !keysDir.isDirectory()) {
                    throw new IOException("Cannot create keys dir");
                }
                File dest = FileUtils.getUnusedFile(new File(keysDir, fileName));
                try (InputStream is = FileUtils.getInputStream(file);
                     FileOutputStream fos = new FileOutputStream(dest)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
                }
                UiStorePort.Store prefs = UiPortsPrefs.uiStore()
                        .open(opener.host.hostContext().getPackageName() + "_preferences");
                Set<String> paths = new HashSet<>(prefs.getStringSet("signature_key_paths", new HashSet<>()));
                paths.add(dest.getAbsolutePath());
                prefs.edit().putStringSet("signature_key_paths", paths).putString("keyPath", dest.getAbsolutePath()).apply();
                opener.host.mainHandler().post(() -> opener.feedback(R.string.signature_file_set));
            } catch (Exception e) {
                new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
            }
        });
    }

    public static void showSplitApkMenu(FileOpener opener, File readable, String displayName) {
        String[] items = new String[] {
                opener.host.rss().getString(R.string.install),
                opener.host.rss().getString(R.string.view),
                opener.host.rss().getString(R.string.apk_info),
                opener.host.rss().getString(R.string.antisplit_merge_to_apk)
        };
        opener.dialogUtil.styleAlertDialog(
                opener.dialogUtil.getDialogBuilder().setSingleChoiceItems(items, -1, (dialog, which) -> {
                    dialog.dismiss();
                    try {
                        switch (which) {
                            case 0:
                                if (LegacyUtils.aboveSdk20) {
                                    AppExecutors.io().execute(() -> {
                                        try (ZipFile zf = new ZipFile(readable)) {
                                            List<File> apkFiles = new ArrayList<>();
                                            File tmpDir = new File(opener.host.hostContext().getCacheDir(), "split_install_" + System.currentTimeMillis());
                                            //noinspection ResultOfMethodCallIgnored
                                            tmpDir.mkdirs();
                                            for (FileHeader fh : zf.getFileHeaders()) {
                                                if (fh.getFileName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                                                    File tmpApk = new File(tmpDir, new File(fh.getFileName()).getName());
                                                    try (InputStream is = zf.getInputStream(fh);
                                                         FileOutputStream fos = new FileOutputStream(tmpApk)) {
                                                        byte[] buf = new byte[65536];
                                                        int n;
                                                        while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
                                                    } catch (EOFException | ZipException cappedRead) {
                                                        ZipCompat.extractEntryTolerant(readable, fh.getFileName(), tmpApk);
                                                    }
                                                    apkFiles.add(tmpApk);
                                                }
                                            }
                                            if (!apkFiles.isEmpty()) {
                                                InstallUtil.installSplitApksWithDialog(((android.app.Activity) opener.host.hostContext()), apkFiles, displayName);
                                            } else {
                                                AppExecutors.runOnUiIfAlive(opener.host.hostContext(), () -> opener.feedback(R.string.no_apk_files_found));
                                            }
                                        } catch (OutOfMemoryError oom) {
                                            // Errors are not caught below; a huge
                                            // .apks should fail with a message,
                                            // not a crash.
                                            AppExecutors.runOnUiIfAlive(opener.host.hostContext(), () -> opener.feedback(R.string.out_of_memory_operation));
                                        } catch (Exception e) {
                                            AppExecutors.runOnUiIfAlive(((android.app.Activity) opener.host.hostContext()), () -> new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e));
                                        }
                                    });
                                } else {
                                    opener.feedback(opener.host.hostContext().getString(R.string.split_install_unsupported));
                                    opener.host.mainHandler().postDelayed(() -> opener.feedback(opener.host.hostContext().getString(R.string.split_install_hint)), 1500);
                                }
                                break;
                            case 1:
                                opener.host.loadZipFolderInPane(readable, "", opener.pane1, true);
                                break;
                            case 2:
                                // App/APK Info of the base APK inside the APKS
                                AppExecutors.io().execute(() -> {
                                    try (ZipFile zf = new ZipFile(readable)) {
                                        FileHeader baseHeader = null;
                                        for (FileHeader fh : zf.getFileHeaders()) {
                                            String fn = fh.getFileName().toLowerCase(Locale.ROOT);
                                            if (fn.endsWith("base.apk")) {
                                                baseHeader = fh;
                                                break;
                                            } else if (baseHeader == null && fn.endsWith(".apk")) {
                                                baseHeader = fh;
                                            }
                                        }
                                        if (baseHeader != null) {
                                            File tmpApk = new File(opener.host.hostContext().getCacheDir(), "split_base_" + System.currentTimeMillis() + ".apk");
                                            try (InputStream is = zf.getInputStream(baseHeader);
                                                 FileOutputStream fos = new FileOutputStream(tmpApk)) {
                                                byte[] buf = new byte[65536];
                                                int n;
                                                while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
                                            } catch (Exception e) {
                                                ZipCompat.extractEntryTolerant(readable, baseHeader.getFileName(), tmpApk);
                                            }
                                            File finalTmpApk = tmpApk;
                                            String baseName = new File(baseHeader.getFileName()).getName();
                                            AppExecutors.runOnUiIfAlive(opener.host.hostContext(), () -> {
                                                if (opener.apkTools != null) opener.apkTools.showApkInfoDialog(finalTmpApk, baseName, true);
                                            });
                                        } else {
                                            AppExecutors.runOnUiIfAlive(opener.host.hostContext(), () -> opener.feedback(R.string.no_apk_files_found));
                                        }
                                    } catch (Exception e) {
                                        AppExecutors.runOnUiIfAlive(((android.app.Activity) opener.host.hostContext()), () -> new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e));
                                    }
                                });
                                break;
                            case 3:
                                opener.host.showAntisplitDialog(readable);
                                break;
                        }
                    } catch (Exception e) {
                        new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
                    }
                }).create());
    }

    public static void showArscOpenWith(FileOpener opener, File arscFile, File apkFile, String entryPath, String sourceFilePath) {
        ReGateway re = ReGatewayHolder.gateway();
        String[] options = {opener.host.rss().getString(R.string.arsc_editor_plus), opener.host.rss().getString(R.string.arsc_editor), opener.host.rss().getString(R.string.translation_mode), opener.host.rss().getString(R.string.resource_querier)};
        String[] modes = {
                ReContract.ARSC_MODE_PLUS,
                ReContract.ARSC_MODE_EDITOR,
                ReContract.ARSC_MODE_TRANSLATE,
                ReContract.ARSC_MODE_QUERIER};
        opener.dialogUtil.styleAlertDialog(opener.dialogUtil.getDialogBuilder()
                .setTitle(R.string.open_with)
                .setSingleChoiceItems(options, -1, (dialog, which) -> {
                    dialog.dismiss();
                    Intent arscIntent = ReContract.ARSC_MODE_TRANSLATE.equals(modes[which])
                            ? re.arscTranslationIntent(opener.host.hostContext(), arscFile, apkFile, entryPath, sourceFilePath)
                            : re.arscEditorIntent(opener.host.hostContext(), modes[which], arscFile, apkFile, entryPath, sourceFilePath);
                    if (arscIntent == null) return;
                    // Outside an archive the editor edits a staged copy and writes
                    // it back over sourceFilePath when the user exits after saving.
                    if (apkFile == null && sourceFilePath != null) {
                        opener.host.hostContext().startActivity(arscIntent);
                        return;
                    }
                    if (apkFile != null) ((android.app.Activity) opener.host.hostContext()).startActivityForResult(arscIntent, ReContract.REQUEST_CODE_MODIFIED_FILE);
                    else opener.host.hostContext().startActivity(arscIntent);
                }).create());
    }
}