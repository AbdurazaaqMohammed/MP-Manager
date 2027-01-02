package io.github.abdu.ui.files;
import io.github.abdu.feature.files.FileOpsPort;

import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.settings.main.UiPrefsPort;
import io.github.abdu.domain.files.OpenTargetRules;
import io.github.abdu.domain.files.ZipEntryInfo;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.files.ChecksumDialogs;
import io.github.abdu.ui.apk.ApkToolsHandler;

import io.github.abdu.util.archive.ArchiveBrowseUtil;
import io.github.abdu.util.archive.SplitArchiveUtil;
import io.github.abdu.util.io.SafFs;
import io.github.abdu.util.text.MimeUtil;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;





import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.util.List;
import java.util.Locale;

import io.github.abdu.domain.files.OpenTargetNameRules;
import io.github.abdu.domain.files.FileClickRules;

/** File-open workflows extracted from MainFilesArrayAdapter: click dispatch,
 * open-with, font/XML/signature viewers, root-aware staging, and ARSC menus. */
public class FileOpener {
    /** UI surface the file-open workflows need from the host activity. */
    public interface Host {
        Context hostContext();
        android.os.Handler mainHandler();
        android.content.res.Resources rss();
        boolean uiAlive();
        void feedback(CharSequence message);
        void recordOpenedFileHistory(boolean pane1, File file);
        void openImageViewer(String path);
        void openImageViewer(String path, File zipFile, String zipEntryPath);
        void noteArchiveParent(File file, File zipFile, String zipEntryPath);
        void loadZipFolderInPane(File file, String path, boolean pane1, boolean addToHistory);
        void loadFolderInPane(File folder, boolean pane1);
        void clearGreen(boolean pane1);
        void playMediaFile(String path);
        void reloadCurrentFolder();
    void showAntisplitDialog(File file);
    }
    final Host host;
    final DialogUtil dialogUtil;
    final boolean pane1;
    final ApkToolsHandler apkTools;
    final ChecksumDialogs checksumDialogs;
    final FileOpsPort fileOps;
    /** Ordered dispatch handlers, ranks 1..32. Order is behavior; see FileHandlerRegistry. */
    private final List<FileHandlerRegistry.Route> dispatchHandlers;

    public FileOpener(Host host, DialogUtil dialogUtil, boolean pane1,
            ApkToolsHandler apkTools, ChecksumDialogs checksumDialogs,
            FileOpsPort fileOps) {
        this.host = host;
        this.dialogUtil = dialogUtil;
        this.pane1 = pane1;
        this.apkTools = apkTools;
        this.checksumDialogs = checksumDialogs;
        this.fileOps = fileOps;
        this.dispatchHandlers = FileHandlerRegistry.handlers(this);
    }

    public void openWithForFile(File file, String fileName) { FileOpenerBuiltinTools.openWithForFile(this, file, fileName); }
    public void openWithForFile(File file, String fileName, File zipFile, String zipEntryPath) { FileOpenerBuiltinTools.openWithForFile(this, file, fileName, zipFile, zipEntryPath); }
    public void showOpenWithDialog(File file, String fileName) { FileOpenerOpenWithDialogs.showOpenWithDialog(this, file, fileName); }
    public void showOpenWithDialog(File file, String fileName, File zipFile, String zipEntryPath) { FileOpenerOpenWithDialogs.showOpenWithDialog(this, file, fileName, zipFile, zipEntryPath); }
    public void showOpenWithDialog(File file, String fileName, File zipFile, String zipEntryPath, File originalFile) { FileOpenerOpenWithDialogs.showOpenWithDialog(this, file, fileName, zipFile, zipEntryPath, originalFile); }
    void runBuiltinTool(String id, File file, String fileName, File zipFile, String zipEntryPath) { FileOpenerBuiltinTools.runBuiltinTool(this, id, file, fileName, zipFile, zipEntryPath); }
    void runBuiltinTool(String id, File file, String fileName, File zipFile, String zipEntryPath, File originalFile) { FileOpenerBuiltinTools.runBuiltinTool(this, id, file, fileName, zipFile, zipEntryPath, originalFile); }
    private boolean tryRunBuiltinDefault(File file, String fileName) { return FileOpenerBuiltinTools.tryRunBuiltinDefault(this, file, fileName); }
    private boolean tryRunBuiltinDefault(File file, String fileName, File zipFile, String zipEntryPath) { return FileOpenerBuiltinTools.tryRunBuiltinDefault(this, file, fileName, zipFile, zipEntryPath); }
    static boolean isCompareDiffContent(File file) { return FileOpenerClickDispatch.isCompareDiffContent(file); }
    public void handleFileClick(File file, String fileName) { FileOpenerClickDispatch.handleFileClick(this, file, fileName); }
    public void withReadableCopy(File file, ReadableCallback cb) { FileOpenerClickDispatch.withReadableCopy(this, file, cb); }
    void notifyFileOpened(File opened) { FileOpenerClickDispatch.notifyFileOpened(this, opened); }
    boolean hasSavedExternalDefault(File file, String fileName) { return FileOpenerClickDispatch.hasSavedExternalDefault(this, file, fileName); }
    boolean tryLaunchExternalDefault(Uri uri, File readable, String logicalName) { return FileOpenerClickDispatch.tryLaunchExternalDefault(this, uri, readable, logicalName); }
    Uri fileProviderUri(File file) { return FileOpenerClickDispatch.fileProviderUri(this, file); }
    void showAppsForMime(File file, String fileName, boolean useActual) { FileOpenerClickDispatch.showAppsForMime(this, file, fileName, useActual); }
    void openSqliteViewer(File file) { FileOpenerViewers.openSqliteViewer(this, file); }
    void openCompareDex(File file) { FileOpenerViewers.openCompareDex(this, file); }
    void showFontPreview(File file, String fileName) { FileOpenerViewers.showFontPreview(this, file, fileName); }
    void showRiveViewer(File file, String fileName) { FileOpenerViewers.showRiveViewer(this, file, fileName); }
    void showPdfViewer(File file, String fileName) { FileOpenerViewers.showPdfViewer(this, file, fileName); }
    void showEpubReader(File file, String fileName) { FileOpenerViewers.showEpubReader(this, file, fileName); }
    void showOfficeReader(File file, String fileName) { FileOpenerViewers.showOfficeReader(this, file, fileName); }
    void showUnifiedReader(File file, String fileName) { FileOpenerViewers.showUnifiedReader(this, file, fileName); }
    void showMarkdownOpeningDialog(File file, String fileName) { FileOpenerViewers.showMarkdownOpeningDialog(this, file, fileName); }
    void showHtmlViewer(File readable, String fileName) { FileOpenerViewers.showHtmlViewer(this, readable, fileName); }
    void openClassViewer(File file, String fileName) { FileOpenerViewers.openClassViewer(this, file, fileName); }
    void openClassViewer(File file, String fileName, File zipFile, String zipEntryPath) { FileOpenerViewers.openClassViewer(this, file, fileName, zipFile, zipEntryPath); }
    public static int elfMachineOf(File file) { return FileOpenerEditors.elfMachineOf(file); }
    boolean isValidElfFile(File file) { return FileOpenerEditors.isValidElfFile(this, file); }
    void openElfFileDefault(File file, String fileName, File originalFile) { FileOpenerEditors.openElfFileDefault(this, file, fileName, originalFile); }
    void showElfOptionsDialog(File file, String fileName, File originalFile) { FileOpenerEditors.showElfOptionsDialog(this, file, fileName, originalFile); }
    void showElfOptionsDialog(File file, String fileName, File originalFile, File zipFile, String zipEntryPath) { FileOpenerEditors.showElfOptionsDialog(this, file, fileName, originalFile, zipFile, zipEntryPath); }
    void openNativeRe(File file, File originalFile) { FileOpenerEditors.openNativeRe(this, file, originalFile); }
    void openNativeRe(File file, File originalFile, File archive, String entry) { FileOpenerEditors.openNativeRe(this, file, originalFile, archive, entry); }
    void openSoEditor(File file, File originalFile, File archive, String entry) { FileOpenerEditors.openSoEditor(this, file, originalFile, archive, entry); }
    Intent rootAwareEditorIntent(File readable, File original) { return FileOpenerEditors.rootAwareEditorIntent(this, readable, original); }
    public void openTextEditors(List<File> files) { FileOpenerEditors.openTextEditors(this, files); }
    void openTextEditorRootAware(File file) { FileOpenerEditors.openTextEditorRootAware(this, file); }
    void openTextEditorWithOriginal(File readable, File original) { FileOpenerEditors.openTextEditorWithOriginal(this, readable, original); }
    void openPagedTextEditor(File readable, File original) { FileOpenerEditors.openPagedTextEditor(this, readable, original); }
    void openHexEditorWithOriginal(File readable, File original) { FileOpenerEditors.openHexEditorWithOriginal(this, readable, original); }
    void openHexEditorWithOriginal(File readable, File original, long offset) { FileOpenerEditors.openHexEditorWithOriginal(this, readable, original, offset); }
    void openTextEditor(File file, File zipFile, String zipEntryPath) { FileOpenerEditors.openTextEditor(this, file, zipFile, zipEntryPath); }
    void openHexEditorRootAware(File file) { FileOpenerEditors.openHexEditorRootAware(this, file); }
    void openHexEditorRootAware(File file, File zipFile, String zipEntryPath) { FileOpenerEditors.openHexEditorRootAware(this, file, zipFile, zipEntryPath); }
    public static boolean isKernelFile(File file, String fileName) { return FileOpenerToolDialogs.isKernelFile(file, fileName); }
    void showKernelOptionsDialog(File file, String fileName, File originalFile) { FileOpenerToolDialogs.showKernelOptionsDialog(this, file, fileName, originalFile); }
    void showXmlFunctions(File file, String fileName, File zipFile, String zipEntryPath, File originalFile) { FileOpenerToolDialogs.showXmlFunctions(this, file, fileName, zipFile, zipEntryPath, originalFile); }
    void importSignature(File file, String fileName) { FileOpenerToolDialogs.importSignature(this, file, fileName); }
    void showArscOpenWith(File arscFile, File apkFile, String entryPath, String sourceFilePath) { FileOpenerToolDialogs.showArscOpenWith(this, arscFile, apkFile, entryPath, sourceFilePath); }
    void showSplitApkMenu(File readable, String displayName) { FileOpenerToolDialogs.showSplitApkMenu(this, readable, displayName); }
    void showShellScriptDialog(File readable, File original, String fileName) { FileOpenerToolDialogs.showShellScriptDialog(this, readable, original, fileName); }
    public void shareZipEntry(Object item, String fileName) { FileOpenerEntryShare.shareZipEntry(this, item, fileName); }
    public void shareZipEntries(List<ZipEntryInfo> entries) { FileOpenerEntryShare.shareZipEntries(this, entries); }
    public void openWithZipEntry(Object item, String fileName) { FileOpenerEntryShare.openWithZipEntry(this, item, fileName); }
    public void shareFolderAsZip(File folder) { FileOpenerEntryShare.shareFolderAsZip(this, folder); }
    public void shareFoldersAsZip(List<File> files) { FileOpenerEntryShare.shareFoldersAsZip(this, files); }
    public void shareMixedFilesAndFolders(List<File> folders, List<File> plainFiles) { FileOpenerEntryShare.shareMixedFilesAndFolders(this, folders, plainFiles); }
    public void shareZipFolderAsZip(ZipEntryInfo entry) { FileOpenerEntryShare.shareZipFolderAsZip(this, entry); }


    void feedback(CharSequence message) {
        if (host == null || !host.uiAlive()) return;
        host.feedback(message);
    }

    void feedback(@androidx.annotation.StringRes int resId) {
        feedback(host.hostContext().getString(resId));
    }

    public interface ReadableCallback {
        void onReady(File readable) throws Exception;
    }




    public static boolean isCompareDiffName(String fileName) {
        return OpenTargetRules.defaultInstance.isCompareDiffName(fileName);
    }


    static String builtinDefaultKey(String fileName) {
        return OpenTargetRules.defaultInstance.builtinDefaultKey(fileName);
    }


    /**
     * App databases often have no extension ("settings", "user"), so an
     * extension-only check hides the advertised editor exactly where users
     * need it. Anything inside an app's databases/ folder is a DB candidate;
     * SQLite journal sidecars are not.
     */
    static boolean isDatabaseFile(File file, String name) {
        if (file == null || name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith("-wal") || lower.endsWith("-shm") || lower.endsWith("-journal")) return false;
        return file.getAbsolutePath().replace('\\', '/').contains("/databases/");
    }



    /**
     * Shared automatic-open path used by the normal file click and by archive
     * entry taps (via {@link #openZipEntryWithDefault}): the built-in
     * extension override wins first (run with the archive context when one is
     * given), then a saved external MIME default is launched from a readable
     * staged copy, and only when neither applies does {@code fallback} run the
     * ordinary dispatch. When no saved external default exists for any of the
     * file's MIME candidates, no staged copy is made at all, so plain local
     * files dispatch exactly as they did before. The fallback keeps the
     * original {@code file} reference so writeback context is preserved.
     */
    public void openWithSavedDefaults(File file, String fileName,
                                      File zipFile, String zipEntryPath, Runnable fallback) {
        if (file == null || fileName == null) {
            if (fallback != null) fallback.run();
            return;
        }
        if (tryRunBuiltinDefault(file, fileName, zipFile, zipEntryPath)) return;
        if (!hasSavedExternalDefault(file, fileName)) {
            if (fallback != null) fallback.run();
            return;
        }
        withReadableCopy(file, readable -> {
            Uri uri = fileProviderUri(readable);
            if (uri == null || !tryLaunchExternalDefault(uri, readable, MimeUtil.logicalDisplayName(fileName))) {
                if (fallback != null) fallback.run();
            }
        });
    }

    public void openWithSavedDefaults(File file, String fileName, Runnable fallback) {
        openWithSavedDefaults(file, fileName, null, null, fallback);
    }

    /**
     * Automatic saved-default handling for an archive entry tap, callable from
     * DexTools: resolves the built-in default with the archive context, then
     * the saved external MIME default for {@code name}, and only then runs
     * {@code fallback} (the caller's own open-with dispatch).
     */
    public void openZipEntryWithDefault(File staged, String name, File archive, String entry, Runnable fallback) {
        openWithSavedDefaults(staged, name, archive, entry, fallback);
    }


    /**
     * Routes a file whose bytes look like an archive (epub, .zip and friends)
     * either to the user's chosen default app or — when none was set — into
     * MP's archive viewer, exactly as before. Built-in defaults win before
     * this method is reached; SAF/root-staged copies keep opening externally
     * because the in-app archive browser cannot write them back.
     */
    void openArchiveOrDefault(File file, String fileName) {
        withReadableCopy(file, readable -> {
            boolean staged;
            try {
                staged = !readable.getAbsolutePath().equals(file.getAbsolutePath());
            } catch (Exception e) {
                staged = true;
            }
            Uri uri = fileProviderUri(readable);
            if (uri != null && tryLaunchExternalDefault(uri, readable, fileName)) return;
            if (staged || !ArchiveBrowseUtil.isBrowsable(readable)) {
                openWithDefaultOrDialog(readable, fileName);
                return;
            }
            openArchiveSafe(readable);
        });
    }

    public void openWithDefaultOrDialog(File file, String fileName) {
        openWithSavedDefaults(file, fileName, null, null, () -> {
            withReadableCopy(file, readable -> {
                if (fileProviderUri(readable) == null) {
                    showOpenWithDialog(readable, fileName);
                    return;
                }
                showOpenWithDialog(readable, fileName, null, null, file);
            });
        });
    }

    /**
     * Opens an archive on the usual read-dispatch. A provider-backed archive
     * only has a staged copy here, and the archive browser rewrites that copy
     * in place - edits would never reach the provider - so for SAF sources the
     * archive opens with an external app instead; the SAF pane's own Extract
     * and Compress actions cover working with it inside the app.
     */
    private void openArchiveSafe(File file) {
        if (SafFs.isSaf(file)) {
            openWithDefaultOrDialog(file, file.getName());
            return;
        }
        File target = file;
        if (SplitArchiveUtil.isRarSplit(file) || SplitArchiveUtil.isSevenZSplit(file) || SplitArchiveUtil.isZipSplit(file)) {
            File firstPart = SplitArchiveUtil.findFirstPart(file);
            if (firstPart != null && firstPart.exists()) target = firstPart;
        } else if (ArchiveBrowseUtil.detectArchiveType(file) == ArchiveBrowseUtil.ArchiveType.NONE) {
            File firstPart = SplitArchiveUtil.findFirstPart(file);
            if (firstPart != null && firstPart.exists() && ArchiveBrowseUtil.detectArchiveType(firstPart) != ArchiveBrowseUtil.ArchiveType.NONE) {
                target = firstPart;
            }
        }
        withReadableCopy(target, readable -> {
            host.loadZipFolderInPane(readable, "", pane1, true);
            notifyFileOpened(readable);
        });
    }


    /** True for extensions the dedicated office preview opens (xlsx/pptx and compound zip names). */
    static boolean isOfficePreviewName(String fileName) {
        String name = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        return OpenTargetNameRules.defaultInstance.isOfficePreviewName(name);
    }

    /** True for JVM class-file names, including entries inside a jar. */
    static boolean isClassFileName(String fileName) {
        return OpenTargetNameRules.defaultInstance.isClassFileName(fileName);
    }


    static boolean isOfficeDocumentExt(String ext) {
        return ".doc".equals(ext) || ".docx".equals(ext) || ".odt".equals(ext)
                || ".xls".equals(ext) || ".xlsx".equals(ext) || ".ods".equals(ext)
                || ".ppt".equals(ext) || ".pptx".equals(ext) || ".odp".equals(ext)
                || ".pages".equals(ext) || ".numbers".equals(ext) || ".key".equals(ext);
    }

    /** Ordinary dispatch after explicit defaults and backup routing have been resolved. */
    void dispatchFileClick(File file, String fileName) {
        String lowerName = FileClickRules.defaultInstance.normalizeName(fileName);
        String ext = '.' + FilenameUtils.getExtension(FileClickRules.defaultInstance.stripDuplicateSuffix(fileName)).toLowerCase(Locale.ROOT);
        // Ranks 1-32: typed handler registry, strict order preserved.
        // Rank 32 is the unconditional fallback (open-with default).
        for (FileHandlerRegistry.Route handler : dispatchHandlers) {
            if (handler.matches(file, fileName, lowerName, ext)) {
                handler.handle(file, fileName, lowerName, ext);
                return;
            }
        }
    }

    static UiPrefsPort uiPrefs() {
        return UiPortsPrefs.uiPrefs();
    }
}