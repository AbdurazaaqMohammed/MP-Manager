package io.github.abdurazaaqmohammed.ui.files;

import io.github.abdurazaaqmohammed.domain.files.FileClickRules;
import io.github.abdurazaaqmohammed.domain.files.OpenTargetNameRules;
import io.github.abdurazaaqmohammed.feature.boot.BootImageEngine;
import io.github.abdurazaaqmohammed.feature.system.SuperImageEngine;
import io.github.abdurazaaqmohammed.feature.system.SystemImageEngine;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.boot.BootInspectManager;
import io.github.abdurazaaqmohammed.ui.database.DatabaseOpen;
import io.github.abdurazaaqmohammed.ui.system.SuperImageDialog;
import io.github.abdurazaaqmohammed.ui.system.SystemImageMountManager;
import io.github.abdurazaaqmohammed.ui.viewer.image.StickerPreviewDialog;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveUtil;
import io.github.abdurazaaqmohammed.util.archive.payload.PayloadParser;
import io.github.abdurazaaqmohammed.util.hash.HashUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.misc.StickerUtil;
import io.github.abdurazaaqmohammed.util.text.MarkdownHtmlRenderer;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Ordered dispatch handlers for the FileOpener file-click chain.
 * List position is behavior: rank 1 is evaluated first, rank 32 last.
 * The builtin-default and saved-external-default hooks run above this
 * chain, inside FileOpener.openWithSavedDefaults. Zip-entry flows keep
 * their (zipFile, entryPath) context in FileOpener; this chain never
 * carries it. Ranks 1-32 live here in strict order; rank 32 is the
 * unconditional fallback (open-with default).
 */
public final class FileHandlerRegistry {

    /** One dispatch branch: a predicate and the action it runs when true. */
    public interface Route {
        boolean matches(File file, String fileName, String lowerName, String ext);

        void handle(File file, String fileName, String lowerName, String ext);
    }

    private FileHandlerRegistry() {}

    /** Returns the handlers in strict rank order 1..32. */
    public static List<Route> handlers(final FileOpener opener) {
        List<Route> handlers = new ArrayList<>();
        // Rank 1: office preview name.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return FileOpener.isOfficePreviewName(fileName);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                // First-party office preview: straight to the dedicated activity,
                // ahead of every legacy gate; saved defaults already ran earlier.
                opener.showOfficeReader(file, fileName);
            }
        });
        // Rank 2: unified reader formats.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat.isDirectReaderName(fileName);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                // Unified reader formats (pdf/epub/fb2/mobi/azw3/djvu/docx/odt/rtf/cbz/cbr).
                // TXT intentionally stays with the text editor above all reader routing.
                opener.showUnifiedReader(file, fileName);
            }
        });
        // Rank 3: markdown.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return MarkdownHtmlRenderer.isMarkdownName(fileName);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.showMarkdownOpeningDialog(file, fileName);
            }
        });
        // Rank 4: text extensions.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return FileUtils.matchExt(ext, FileUtils.TEXT_EXTS)
                    || lowerName.endsWith(".txt") || lowerName.endsWith(".json")
                    || lowerName.endsWith(".java") || lowerName.endsWith(".smali") || lowerName.endsWith(".pro")
                    || lowerName.endsWith(".gradle") || lowerName.endsWith(".properties") || lowerName.endsWith(".prop")
                    || lowerName.endsWith(".conf") || lowerName.endsWith(".cfg") || lowerName.endsWith(".ini")
                    || lowerName.endsWith(".log") || lowerName.endsWith(".csv")
                    || lowerName.endsWith(".yaml") || lowerName.endsWith(".yml") || lowerName.endsWith(".toml")
                    || lowerName.endsWith(".rc");
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.openTextEditorRootAware(file);
            }
        });
        // Rank 5: ELF binaries.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return FileUtils.isElf(fileName) || FileUtils.isElfFile(file);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.withReadableCopy(file, readable -> opener.openElfFileDefault(readable, fileName, file));
            }
        });
        // Rank 6: class files.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return FileOpener.isClassFileName(fileName);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.openClassViewer(file, fileName);
            }
        });
        // Rank 7: kernel images.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return FileOpener.isKernelFile(file, fileName);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.withReadableCopy(file, readable -> opener.showKernelOptionsDialog(readable, fileName, file));
            }
        });
        // Rank 8: boot/sparse/super/mountable images and block devices.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return lowerName.endsWith(".img") || lowerName.endsWith(".iso")
                    || file.getAbsolutePath().startsWith("/dev/block/");
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                if (BootImageEngine.isBootImage(file)) {
                    BootInspectManager.showBootOptionsDialog(((io.github.abdurazaaqmohammed.ui.main.MainActivity) opener.host.hostContext()), opener, file, fileName, opener.pane1, null, null, null);
                } else if (SystemImageEngine.isSparseImage(file)) {
                    SystemImageMountManager.promptUnsparseImage(((io.github.abdurazaaqmohammed.ui.main.MainActivity) opener.host.hostContext()), file, fileName, null,
                            () -> opener.openWithDefaultOrDialog(file, fileName));
                } else if (SuperImageEngine.isSuperImage(file)) {
                    SuperImageDialog.showForSuperImage(((io.github.abdurazaaqmohammed.ui.main.MainActivity) opener.host.hostContext()), file);
                } else if (SystemImageMountManager.isMountableImage(file)) {
                    SystemImageMountManager.showImageOptionsDialog(((io.github.abdurazaaqmohammed.ui.main.MainActivity) opener.host.hostContext()), opener, file, fileName, opener.pane1);
                } else {
                    opener.openWithDefaultOrDialog(file, fileName);
                }
            }
        });
        // Rank 9: Magisk payload packages.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return OpenTargetNameRules.defaultInstance.isPayloadName(lowerName) && PayloadParser.isPayload(file);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.openArchiveOrDefault(file, fileName);
            }
        });
        // Rank 10: checksum files.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return HashUtil.isChecksumFile(fileName);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                // Entry names resolve next to the manifest: when the manifest was
                // staged from an elevated folder, keep the original parent as the
                // base dir instead of the staging cache.
                opener.withReadableCopy(file, readable -> {
                    if (opener.checksumDialogs != null) opener.checksumDialogs.showHashVerifyDialog(readable, file.getParentFile(), file.getName());
                    else opener.openWithDefaultOrDialog(readable, fileName);
                });
            }
        });
        // Rank 11: XML and binary XML.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return lowerName.endsWith(".xml") || lowerName.endsWith(".axml")
                    || FileUtils.isAxml(file) || FileUtils.isAbx(file);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.withReadableCopy(file, readable -> {
                    try {
                        // Binary XML (ABX/AXML) is decoded by TextEditorActivity from
                        // the staged copy; decoding here and shipping the text through
                        // the intent can exceed the binder transaction limit on big
                        // system XMLs (/data/system/packages.xml) and crash with
                        // "Failure from system" (TransactionTooLargeException).
                        opener.host.hostContext().startActivity(opener.rootAwareEditorIntent(readable, file)
                                .putExtra("path", readable.getPath()));
                        opener.notifyFileOpened(readable);
                    } catch (Exception e) {
                        new ErrorUtil(((android.app.Activity) opener.host.hostContext())).showError(e);
                    }
                });
            }
        });
        // Rank 12: image extensions.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return FileUtils.matchExt(ext, FileUtils.IMAGE_EXTS);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.withReadableCopy(file, readable -> {
                    if (StickerUtil.isLottieSticker(readable)) {
                        StickerPreviewDialog.show(((android.app.Activity) opener.host.hostContext()), readable);
                    } else {
                        opener.host.openImageViewer(readable.getPath());
                    }
                    opener.notifyFileOpened(readable);
                });
            }
        });
        // Rank 13: audio and video extensions.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return FileUtils.matchExt(ext, FileUtils.AUDIO_EXTS) || FileUtils.matchExt(ext, FileUtils.VIDEO_EXTS);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.withReadableCopy(file, readable -> {
                    opener.host.playMediaFile(readable.getPath());
                    opener.notifyFileOpened(readable);
                });
            }
        });
        // Rank 14: APK files.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return ext.equals(".apk");
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.withReadableCopy(file, readable -> {
                    if (opener.apkTools != null) opener.apkTools.showApkInfoDialog(readable, fileName);
                    else opener.openWithDefaultOrDialog(readable, fileName);
                    opener.notifyFileOpened(readable);
                });
            }
        });
        // Rank 15: Rive animation files.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return ext.equals(".riv");
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.showRiveViewer(file, fileName);
            }
        });
        // Rank 16: EPUB files.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return ext.equals(".epub");
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.withReadableCopy(file, readable -> opener.showEpubReader(readable, fileName));
            }
        });
        // Rank 17: office document extensions.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return FileOpener.isOfficeDocumentExt(ext);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                // OOXML and ODF files are zip containers, but a document is
                // expected to open in a reader or the user's office app, not
                // the archive browser listing word/document.xml.
                opener.openWithDefaultOrDialog(file, fileName);
            }
        });
        // Rank 18: compiled Android resource table.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return lowerName.endsWith(".arsc");
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.withReadableCopy(file, readable -> opener.showArscOpenWith(readable, null, "resources.arsc", file.getAbsolutePath()));
            }
        });
        // Rank 19: archive extensions.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return ArchiveUtil.isSupportedArchive(fileName);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                // Extension says archive: honor the user's default app first,
                // then the bytes-check, then the archive viewer.
                opener.openArchiveOrDefault(file, fileName);
            }
        });
        // Rank 20: split-package suffixes.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return FileClickRules.defaultInstance.isSplitPackageSuffix(lowerName);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.withReadableCopy(file, readable -> opener.showSplitApkMenu(readable, fileName));
            }
        });
        // Rank 21: DEX files.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return lowerName.endsWith(".dex");
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                if (opener.fileOps != null) opener.fileOps.showDexOptionsDialog(file, null, null, fileName);
                else opener.openWithDefaultOrDialog(file, fileName);
            }
        });
        // Rank 22: shell scripts.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return lowerName.endsWith(".sh");
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.withReadableCopy(file, readable -> opener.showShellScriptDialog(readable, file, fileName));
            }
        });
        // Rank 23: font extensions.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return FileUtils.matchExt(ext, FileUtils.FONT_EXTS);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.withReadableCopy(file, readable -> opener.showFontPreview(readable, fileName));
            }
        });
        // Rank 24: PDF files.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return ext.equals(".pdf");
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.withReadableCopy(file, readable -> opener.showPdfViewer(readable, fileName));
            }
        });
        // Rank 25: HTML extensions.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return FileUtils.matchExt(ext, FileUtils.HTML_EXTS);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.withReadableCopy(file, readable -> opener.showHtmlViewer(readable, fileName));
            }
        });
        // Rank 26: dex compare diff names.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return FileOpener.isCompareDiffName(fileName);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.openCompareDex(file);
            }
        });
        // Rank 27: Flutter shared-library tools dialog.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return lowerName.equals("libapp.so") || lowerName.equals("libflutter.so");
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.withReadableCopy(file, readable -> ReGatewayHolder.gateway()
                        .showFlutterToolsDialog(((android.app.Activity) opener.host.hostContext()), readable, fileName));
            }
        });
        // Rank 28: SQLite database files.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return ext.equals(".db") || ext.equals(".sqlite") || ext.equals(".sqlite3") || ext.equals(".db3")
                        || lowerName.endsWith(".realm")
                        || opener.isDatabaseFile(file, fileName);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.openSqliteViewer(file);
            }
        });
        // Rank 29: SQLite sidecar names.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return DatabaseOpen.isSqliteSidecarName(fileName);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                File candidate = DatabaseOpen.mainDatabaseCandidateForSidecar(file);
                if (candidate != null
                        && PrivilegeManager.Files.exists(opener.host.hostContext(), candidate.getAbsolutePath())) {
                    opener.feedback("Opening main database: " + candidate.getName());
                    opener.openSqliteViewer(candidate);
                } else {
                    opener.withReadableCopy(file, readable -> DatabaseOpen.openFile(opener.host.hostContext(), readable, file));
                }
            }
        });
        // Rank 30: dex compare diff contents.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return FileOpener.isCompareDiffContent(file);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.openCompareDex(file);
            }
        });
        // Rank 31: browsable archives by content sniff.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return ArchiveBrowseUtil.isBrowsable(file);
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                // Unhandled extension but the bytes are an archive (zip/7z/rar/
                // tar/gz/...): an .epub lands here. The user's default app wins
                // over the archive viewer; without one we open the viewer as before.
                opener.openArchiveOrDefault(file, fileName);
            }
        });
        // Rank 32: fallback — no extension matched; open with the user's
        // default app or the open-with dialog.
        handlers.add(new Route() {
            @Override
            public boolean matches(File file, String fileName, String lowerName, String ext) {
                return true;
            }

            @Override
            public void handle(File file, String fileName, String lowerName, String ext) {
                opener.openWithDefaultOrDialog(file, fileName);
            }
        });
        return handlers;
    }
}