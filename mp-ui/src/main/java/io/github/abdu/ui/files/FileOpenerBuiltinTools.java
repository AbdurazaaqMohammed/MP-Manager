package io.github.abdu.ui.files;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.files.OpenTargetNameRules;
import io.github.abdu.feature.apk.ApkIconHelper;
import io.github.abdu.feature.boot.BootImageEngine;
import io.github.abdu.re.api.ReGatewayHolder;
import io.github.abdu.re.api.ReHost;
import io.github.abdu.ui.boot.BootInspectManager;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.viewer.image.DrawablePreviewDialog;
import io.github.abdu.ui.viewer.image.StickerPreviewDialog;
import io.github.abdu.util.archive.ArchiveBrowseUtil;
import io.github.abdu.util.archive.payload.PayloadParser;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.misc.StickerUtil;
import android.content.Intent;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import org.apache.commons.io.FilenameUtils;
import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

/** Built-in open dispatch extracted from FileOpener: openWithForFile entry points and runBuiltinTool routing. */
public final class FileOpenerBuiltinTools {
    private FileOpenerBuiltinTools() {}

    private static final String BUILTIN_TEXT = OpenWithOrder.BUILTIN_TEXT;
    private static final String BUILTIN_PAGED_TEXT = OpenWithOrder.BUILTIN_PAGED_TEXT;
    private static final String BUILTIN_ARCHIVE = OpenWithOrder.BUILTIN_ARCHIVE;
    private static final String BUILTIN_IMAGE = OpenWithOrder.BUILTIN_IMAGE;
    private static final String BUILTIN_IMAGE_EDITOR = OpenWithOrder.BUILTIN_IMAGE_EDITOR;
    private static final String BUILTIN_HEX = OpenWithOrder.BUILTIN_HEX;
    private static final String BUILTIN_MEDIA = OpenWithOrder.BUILTIN_MEDIA;
    private static final String BUILTIN_APK = OpenWithOrder.BUILTIN_APK;
    private static final String BUILTIN_DEX = OpenWithOrder.BUILTIN_DEX;
    private static final String BUILTIN_FONT = OpenWithOrder.BUILTIN_FONT;
    private static final String BUILTIN_PDF = OpenWithOrder.BUILTIN_PDF;
    private static final String BUILTIN_READER = OpenWithOrder.BUILTIN_READER;
    private static final String BUILTIN_OFFICE = OpenWithOrder.BUILTIN_OFFICE;
    private static final String BUILTIN_HTML = OpenWithOrder.BUILTIN_HTML;
    private static final String BUILTIN_ARSC = OpenWithOrder.BUILTIN_ARSC;
    private static final String BUILTIN_XML = OpenWithOrder.BUILTIN_XML;
    private static final String BUILTIN_SIG = OpenWithOrder.BUILTIN_SIG;
    private static final String BUILTIN_DRAWABLE = OpenWithOrder.BUILTIN_DRAWABLE;
    private static final String BUILTIN_SQLITE = OpenWithOrder.BUILTIN_SQLITE;
    private static final String BUILTIN_NATIVE_RE = OpenWithOrder.BUILTIN_NATIVE_RE;
    private static final String BUILTIN_SO_EDITOR = OpenWithOrder.BUILTIN_SO_EDITOR;
    private static final String BUILTIN_BOOT = OpenWithOrder.BUILTIN_BOOT;
    private static final String BUILTIN_CLASS = OpenWithOrder.BUILTIN_CLASS;
    private static final String BUILTIN_DEX_COMPARE = OpenWithOrder.BUILTIN_DEX_COMPARE;

    public static void openWithForFile(FileOpener opener, File file, String fileName) {
        if (file != null && !file.isDirectory() && !ArchiveBrowseUtil.isBrowsable(file)) {
            opener.host.recordOpenedFileHistory(opener.pane1, file);
        }
        if (fileName != null && FileUtils.matchExt("." + FilenameUtils.getExtension(fileName).toLowerCase(Locale.ROOT), FileUtils.IMAGE_EXTS)) {
            opener.withReadableCopy(file, readable -> {
                if (StickerUtil.isLottieSticker(readable)) {
                    StickerPreviewDialog.show(((android.app.Activity) opener.host.hostContext()), readable);
                } else {
                    opener.host.openImageViewer(readable.getPath());
                }
            });
            return;
        }
        if (fileName != null && ApkIconHelper.isApkArchiveName(fileName)) {
            if (opener.apkTools != null) {
                opener.apkTools.showApkInfoDialog(file, fileName);
                return;
            }
        }
        if (FileUtils.isElf(fileName) || FileUtils.isElfFile(file)) {
            opener.withReadableCopy(file, readable -> opener.openElfFileDefault(readable, fileName, file));
            return;
        }
        if (FileOpener.isClassFileName(fileName)) {
            opener.openClassViewer(file, fileName);
            return;
        }
        opener.showOpenWithDialog(file, fileName);
    }

    public static void openWithForFile(FileOpener opener, File file, String fileName, File zipFile, String zipEntryPath) {
        if (fileName != null && FileUtils.matchExt("." + FilenameUtils.getExtension(fileName).toLowerCase(Locale.ROOT), FileUtils.IMAGE_EXTS)) {
            opener.withReadableCopy(file, readable -> {
                if (StickerUtil.isLottieSticker(readable)) {
                    StickerPreviewDialog.show(((android.app.Activity) opener.host.hostContext()), readable);
                } else if (zipFile != null && zipEntryPath != null) {
                    opener.host.openImageViewer(readable.getPath(), zipFile, zipEntryPath);
                } else {
                    opener.host.openImageViewer(readable.getPath());
                }
            });
            return;
        }
        if (fileName != null && ApkIconHelper.isApkArchiveName(fileName)) {
            if (opener.apkTools != null) {
                if (zipFile != null && zipEntryPath != null) {
                    opener.host.noteArchiveParent(file, zipFile, zipEntryPath);
                }
                opener.apkTools.showApkInfoDialog(file, fileName);
                return;
            }
        }
        if (FileUtils.isElf(fileName) || FileUtils.isElfFile(file)) {
            opener.withReadableCopy(file, readable ->
                    opener.showElfOptionsDialog(readable, fileName, file, zipFile, zipEntryPath));
            return;
        }
        String lowerCheck = fileName != null ? fileName.toLowerCase(Locale.ROOT) : "";
        if (OpenTargetNameRules.defaultInstance.isPayloadName(lowerCheck) && PayloadParser.isPayload(file)) {
            io.github.abdu.ui.payload.PayloadDialog.showForPayload(((io.github.abdu.ui.main.MainActivity) opener.host.hostContext()), file, opener.pane1);
            return;
        }
        if (FileOpener.isClassFileName(fileName)) {
            opener.openClassViewer(file, fileName, zipFile, zipEntryPath);
            return;
        }
        String ext = fileName == null ? "" : "." + FilenameUtils.getExtension(fileName).toLowerCase(Locale.ROOT);
        ArchiveBrowseUtil.ArchiveType archiveType = file != null ? ArchiveBrowseUtil.detectArchiveType(file) : ArchiveBrowseUtil.ArchiveType.NONE;
        boolean isTrueArchiveContainer = archiveType == ArchiveBrowseUtil.ArchiveType.ZIP
                || archiveType == ArchiveBrowseUtil.ArchiveType.SEVEN_Z
                || archiveType == ArchiveBrowseUtil.ArchiveType.RAR
                || archiveType == ArchiveBrowseUtil.ArchiveType.TAR
                || archiveType == ArchiveBrowseUtil.ArchiveType.CPIO
                || archiveType == ArchiveBrowseUtil.ArchiveType.AR;
        if (zipFile != null && file != null && file.isFile()
                && isTrueArchiveContainer
                && !".epub".equals(ext)
                && !".tgs".equals(ext)
                && !FileOpener.isOfficeDocumentExt(ext)) {
            if (zipEntryPath != null) {
                opener.host.noteArchiveParent(file, zipFile, zipEntryPath);
            }
            opener.host.loadZipFolderInPane(file, "", opener.pane1, true);
            opener.notifyFileOpened(file);
            return;
        }
        opener.showOpenWithDialog(file, fileName, zipFile, zipEntryPath);
    }

    public static void runBuiltinTool(FileOpener opener, String id, File file, String fileName, File zipFile, String zipEntryPath) {
        runBuiltinTool(opener, id, file, fileName, zipFile, zipEntryPath, null);
    }

    /**
     * Saved-default path only. When the remembered tool does not claim the
     * file extension natively, ask before running: confirm opens, cancel
     * aborts. Manual picks from the dialog never ask.
     */
    private static void confirmThenRun(FileOpener opener, String id, File file, String fileName,
                                File zipFile, String zipEntryPath) {
        OpenWithOrder.Option option = OpenWithOrder.optionById(id);
        String ext = fileName == null ? ""
                : FilenameUtils.getExtension(fileName).toLowerCase(Locale.ROOT);
        if (option == null || option.supports(ext)) {
            runBuiltinTool(opener, id, file, fileName, zipFile, zipEntryPath);
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(opener.host.hostContext());
        builder.setTitle(opener.host.rss().getString(R.string.office_may_fail))
                .setMessage(opener.host.rss().getString(R.string.office_may_fail)
                        + "\n" + fileName)
                .setPositiveButton(opener.host.rss().getString(R.string.office_may_fail_proceed),
                        (dialog, which) -> runBuiltinTool(opener, id, file, fileName, zipFile, zipEntryPath))
                .setNegativeButton(android.R.string.cancel, null);
        DialogUtil.showStyled(builder);
    }

    public static void runBuiltinTool(FileOpener opener, String id, File file, String fileName, File zipFile,
                                String zipEntryPath, File originalFile) {
        boolean hasOriginalAlias = zipFile == null && originalFile != null && file != null
                && !originalFile.getAbsolutePath().equals(file.getAbsolutePath());
        switch (id) {
            case BUILTIN_TEXT:
                if (hasOriginalAlias) {
                    opener.openTextEditorWithOriginal(file, originalFile);
                    return;
                }
                if (file == null || !file.isFile()) {
                    opener.feedback(R.string.cannot_open_item);
                    return;
                }
                opener.openTextEditor(file, zipFile, zipEntryPath);
                return;
            case BUILTIN_PAGED_TEXT:
                if (file == null || !file.isFile()) {
                    opener.feedback(R.string.cannot_open_item);
                    return;
                }
                if (zipFile != null && zipEntryPath != null) {
                    // Archive entries have no writable path to stream back to;
                    // the tabbed editor handles its own staged write-back.
                    opener.openTextEditor(file, zipFile, zipEntryPath);
                    return;
                }
                opener.withReadableCopy(file, readable -> {
                    File original = hasOriginalAlias ? originalFile : file;
                    opener.openPagedTextEditor(readable, original);
                    opener.notifyFileOpened(readable);
                });
                return;
            case BUILTIN_ARCHIVE:
                if (file == null || !file.isFile()) return;
                opener.withReadableCopy(file, readable -> {
                    if (zipFile != null && zipEntryPath != null)
                        opener.host.noteArchiveParent(readable, zipFile, zipEntryPath);
                    opener.host.loadZipFolderInPane(readable, "", opener.pane1, true);
                    opener.notifyFileOpened(readable);
                });
                return;
            case BUILTIN_IMAGE:
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    if (zipFile != null && zipEntryPath != null) {
                        opener.host.openImageViewer(readable.getAbsolutePath(), zipFile, zipEntryPath);
                    } else {
                        opener.host.openImageViewer(readable.getAbsolutePath());
                    }
                    opener.notifyFileOpened(readable);
                });
                return;
            case BUILTIN_IMAGE_EDITOR:
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    io.github.abdu.ui.viewer.ImageEditActivity.sessionPath = readable.getAbsolutePath();
                    opener.host.hostContext().startActivity(new Intent(opener.host.hostContext(),
                            io.github.abdu.ui.viewer.ImageEditActivity.class));
                    opener.notifyFileOpened(readable);
                });
                return;
            case BUILTIN_HEX:
                if (hasOriginalAlias) {
                    opener.openHexEditorWithOriginal(file, originalFile);
                    return;
                }
                if (file == null || !file.isFile()) {
                    opener.feedback(R.string.cannot_open_item);
                    return;
                }
                opener.openHexEditorRootAware(file, zipFile, zipEntryPath);
                return;
            case BUILTIN_MEDIA:
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    opener.host.playMediaFile(readable.getAbsolutePath());
                    opener.notifyFileOpened(readable);
                });
                return;
            case BUILTIN_APK: {
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    if (!ArchiveBrowseUtil.isBrowsable(readable)) {
                        opener.feedback(R.string.not_an_apk);
                        return;
                    }
                    if (zipFile != null && zipEntryPath != null) {
                        opener.host.noteArchiveParent(readable, zipFile, zipEntryPath);
                    }
                    if (opener.apkTools != null) opener.apkTools.showApkInfoDialog(readable, fileName);
                    else opener.openWithDefaultOrDialog(readable, fileName);
                    opener.notifyFileOpened(readable);
                });
                return;
            }
            case BUILTIN_DEX:
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    io.github.abdu.re.api.DexToolsFacade dt = ReGatewayHolder.gateway()
                            .newDexTools(opener.host.hostContext(), (ReHost) opener.host.hostContext(), opener.pane1, opener::openWithForFile);
                    if (ArchiveBrowseUtil.isBrowsable(readable)) {
                        if (zipFile != null && zipEntryPath != null) {
                            opener.host.noteArchiveParent(readable, zipFile, zipEntryPath);
                        }
                        dt.openDexPlusInZip(readable, null);
                    } else {
                        ArrayList<String> single = new ArrayList<>();
                        single.add(readable.getAbsolutePath());
                        dt.openDexPlusFiles(single, null, zipFile, zipEntryPath, false);
                    }
                    opener.notifyFileOpened(readable);
                });
                return;
            case BUILTIN_FONT:
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    opener.showFontPreview(readable, fileName);
                    opener.notifyFileOpened(readable);
                });
                return;
            case BUILTIN_PDF:
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    opener.showPdfViewer(readable, fileName);
                    opener.notifyFileOpened(readable);
                });
                return;
            case BUILTIN_READER:
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    opener.showUnifiedReader(readable, fileName);
                    opener.notifyFileOpened(readable);
                });
                return;
            case BUILTIN_OFFICE:
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    opener.showOfficeReader(readable, fileName);
                    opener.notifyFileOpened(readable);
                });
                return;
            case BUILTIN_HTML:
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    opener.showHtmlViewer(readable, fileName);
                    opener.notifyFileOpened(readable);
                });
                return;
            case BUILTIN_ARSC:
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    boolean fromZip = zipFile != null && zipEntryPath != null && !zipEntryPath.isEmpty();
                    String entry = fromZip ? zipEntryPath : "resources.arsc";
                    String src = fromZip ? null : (originalFile != null ? originalFile : file).getAbsolutePath();
                    opener.showArscOpenWith(readable, fromZip ? zipFile : null, entry, src);
                    opener.notifyFileOpened(readable);
                });
                return;
            case BUILTIN_XML:
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    opener.showXmlFunctions(readable, fileName, zipFile, zipEntryPath, originalFile);
                    opener.notifyFileOpened(readable);
                });
                return;
            case BUILTIN_SIG:
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    opener.importSignature(readable, fileName);
                    opener.notifyFileOpened(readable);
                });
                return;
            case BUILTIN_DRAWABLE:
                if (file == null) return;
                if (zipFile != null && zipEntryPath != null) {
                    DrawablePreviewDialog.show(((android.app.Activity) opener.host.hostContext()), zipFile, zipEntryPath);
                } else {
                    opener.withReadableCopy(file, readable -> DrawablePreviewDialog.showFile(((android.app.Activity) opener.host.hostContext()), readable));
                }
                opener.notifyFileOpened(file);
                return;
            case BUILTIN_SQLITE:
                if (file == null) return;
                opener.openSqliteViewer(file);
                opener.notifyFileOpened(file);
                return;
            case BUILTIN_NATIVE_RE:
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    if (opener.isValidElfFile(readable)) {
                        opener.openNativeRe(readable, originalFile != null ? originalFile : file,
                                zipFile, zipEntryPath);
                    } else {
                        opener.feedback(R.string.cannot_open_item);
                    }
                });
                return;
            case BUILTIN_SO_EDITOR:
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    if (opener.isValidElfFile(readable)) {
                        opener.openSoEditor(readable, originalFile != null ? originalFile : file,
                                zipFile, zipEntryPath);
                    } else {
                        opener.feedback(R.string.cannot_open_item);
                    }
                });
                return;
            case BUILTIN_BOOT:
                if (file == null) return;
                opener.withReadableCopy(file, readable -> {
                    if (BootImageEngine.isBootImage(readable)) {
                        BootInspectManager.showBootOptionsDialog(((io.github.abdu.ui.main.MainActivity) opener.host.hostContext()), opener, readable, fileName, opener.pane1, zipFile, zipEntryPath, originalFile);
                        opener.notifyFileOpened(readable);
                    } else opener.feedback(R.string.cannot_open_item);
                });
                return;
            case BUILTIN_CLASS:
                if (file == null) return;
                opener.openClassViewer(file, fileName, zipFile, zipEntryPath);
                return;
            case BUILTIN_DEX_COMPARE:
                if (file == null) return;
                opener.openCompareDex(file);
                return;
            default:
                return;
        }
    }

    public static boolean tryRunBuiltinDefault(FileOpener opener, File file, String fileName) {
        return tryRunBuiltinDefault(opener, file, fileName, null, null);
    }

    /** Built-in extension overrides keep the archive context for editor write-back. */
    public static boolean tryRunBuiltinDefault(FileOpener opener, File file, String fileName, File zipFile, String zipEntryPath) {
        if (file == null || fileName == null) return false;
        String key = FileOpener.builtinDefaultKey(fileName);
        String def = UiPortsPrefs.appSettingsPrefs().getString(key, null);
        if (def == null) return false;
        if (FileOpener.isCompareDiffName(fileName) && BUILTIN_ARCHIVE.equals(def)) {
            UiPortsPrefs.appSettingsPrefs().remove(key);
            return false;
        }
        switch (def) {
            case BUILTIN_TEXT:
            case BUILTIN_ARCHIVE:
            case BUILTIN_IMAGE:
            case BUILTIN_IMAGE_EDITOR:
            case BUILTIN_HEX:
            case BUILTIN_MEDIA:
            case BUILTIN_APK:
            case BUILTIN_DEX:
            case BUILTIN_FONT:
            case BUILTIN_PDF:
            case BUILTIN_READER:
            case BUILTIN_OFFICE:
            case BUILTIN_HTML:
            case BUILTIN_ARSC:
            case BUILTIN_XML:
            case BUILTIN_SIG:
            case BUILTIN_DRAWABLE:
            case BUILTIN_SQLITE:
            case BUILTIN_NATIVE_RE:
            case BUILTIN_SO_EDITOR:
            case BUILTIN_BOOT:
            case BUILTIN_DEX_COMPARE:
                confirmThenRun(opener, def, file, fileName, zipFile, zipEntryPath);
                return true;
            default:
                UiPortsPrefs.appSettingsPrefs().remove(key);
                return false;
        }
    }
}