package io.github.abdurazaaqmohammed.re.dex;


import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.DexWorkspaceStore;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.re.apk.ArscEditorActivity;
import io.github.abdurazaaqmohammed.re.apk.ArscEditorPlusActivity;
import io.github.abdurazaaqmohammed.re.apk.DexAntiConfuse;
import io.github.abdurazaaqmohammed.re.apk.DexDebugStripper;
import io.github.abdurazaaqmohammed.re.apk.DexMergeUtil;
import io.github.abdurazaaqmohammed.re.apk.DexRepairEngine;
import io.github.abdurazaaqmohammed.re.apk.DexStringDecryptor;
import io.github.abdurazaaqmohammed.re.apk.DexStringUtil;
import io.github.abdurazaaqmohammed.re.translation.ArscTranslationActivity;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.editor.ChecksumDialogs;
import io.github.abdurazaaqmohammed.ui.editor.DrawablePreviewDialog;
import io.github.abdurazaaqmohammed.ui.editor.TextEditorActivity;
import io.github.abdurazaaqmohammed.ui.viewer.ApkDrawableRenderer;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.hash.HashUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;


import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;
import android.graphics.Color;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;


import com.apk.axml.aXMLDecoder;
import com.apk.axml.serializableItems.XMLEntry;
import com.android.tools.smali.baksmali.Adaptors.ClassDefinition;
import com.android.tools.smali.baksmali.formatter.BaksmaliWriter;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import com.android.tools.smali.baksmali.BaksmaliOptions;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.VersionMap;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedClassDef;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.dexbacked.raw.HeaderItem;
import com.android.tools.smali.dexlib2.iface.ClassDef;

import java.io.BufferedOutputStream;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import modder.hub.dexeditor.activity.DexEditorActivity;
import modder.hub.dexeditor.activity.TranslationModeActivity;


/**
 * DEX/ARSC toolkit extracted from FileOperationsHelper.
 */
public class DexTools {

    /** Opens a staged file with the Open-With dialog. */
    public interface OpenWith {
        void open(File file, String fileName);

        /**
         * Zip-aware variant used for files staged out of an archive. The default
         * keeps existing callers working; the host implements it so the built-in
         * text editor can offer to add the edited file back to the archive.
         */
        default void open(File file, String fileName, File zipFile, String zipEntryPath) {
            open(file, fileName);
        }

        default void openWithDefaults(File file, String name, File archive, String entry, Runnable fallback) {
            fallback.run();
        }
    }

    private final ReHost context;
    private final DialogUtil dialogUtil;
    private final boolean pane1;
    private final OpenWith openWith;

    public DexTools(ReHost context,
                    DialogUtil dialogUtil, boolean pane1, OpenWith openWith) {
        this.context = context;
        this.dialogUtil = dialogUtil;
        this.pane1 = pane1;
        this.openWith = openWith;
        cleanupDexWorkDirs(context.context());
    }

    private void feedback(CharSequence message) {
        android.app.Activity activity =
                context == null ? null : (android.app.Activity) context.context();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(context.context().getString(resId));
    }


    private AlertDialog showDialog(MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        applyDialogChrome(dialog);
        return dialog;
    }

    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }
    private void showArscOpenWith(File arscFile, File zipFile, String entryPath) {
        String[] options = {context.context().getString(R.string.arsc_editor_plus), context.context().getString(R.string.arsc_editor), context.context().getString(R.string.translation_mode), context.context().getString(R.string.querier_title)};
        String[] modes = {
                ArscEditorPlusActivity.MODE_PLUS,
                ArscEditorPlusActivity.MODE_EDITOR,
                ArscEditorPlusActivity.MODE_TRANSLATE,
                ArscEditorPlusActivity.MODE_QUERIER};
        showDialog(BaseDialog.builder(context.context())
                .setTitle(context.context().getString(R.string.open_with))
                .setSingleChoiceItems(options, -1, (dialog, which) -> {
                    dialog.dismiss();
                    if (ArscEditorPlusActivity.MODE_TRANSLATE.equals(modes[which])) {
                        Intent arscIntent = new Intent(context.context(), ArscTranslationActivity.class)
                                .putExtra("path", arscFile.getAbsolutePath())
                                .putExtra("apkPath", zipFile == null ? null : zipFile.getAbsolutePath())
                                .putExtra("zipEntryPath", entryPath);
                        if (zipFile != null) context.startActivityForResult(arscIntent, 757);
                        else context.context().startActivity(arscIntent);
                        return;
                    }
                    // Simple MT-style "ARSC Editor" lives in its own activity;
                    // Plus / Translation / Querier stay in ArscEditorPlusActivity.
                    Class<?> target = ArscEditorPlusActivity.MODE_EDITOR.equals(modes[which])
                            ? ArscEditorActivity.class
                            : ArscEditorPlusActivity.class;
                    Intent arscIntent = new Intent(context.context(), target)
                            .putExtra("path", arscFile.getAbsolutePath())
                            .putExtra("apkPath", zipFile == null ? null : zipFile.getAbsolutePath())
                            .putExtra("zipEntryPath", entryPath)
                            .putExtra("arscMode", modes[which]);
                    // Inside an archive the editor only edits the extracted copy and
                    // returns it via setResult(757); MainActivity then shows the
                    // "APK/ZIP updated" prompt and injects the file itself.
                    if (zipFile != null) context.startActivityForResult(arscIntent, 757);
                    else context.context().startActivity(arscIntent);
                }));
    }

    public void showDexOptionsDialog(File dexFile, File zipFile, String entryPath, String displayName) {
        String[] options = {
                context.context().getString(R.string.dex_editor_plus),
                context.context().getString(R.string.repair_dex),
                context.context().getString(R.string.dex_properties),
                context.context().getString(R.string.dex_to_smali),
                context.context().getString(R.string.dex_to_java),
                context.context().getString(R.string.translation_mode),
                context.context().getString(R.string.dex_replace_strings),
                context.context().getString(R.string.dex_decrypt_strings),
                "Anti Confuse (remove array-payload junk)",
                context.context().getString(R.string.dex_merge),
                context.context().getString(R.string.dex_browser)};
        showDialog(BaseDialog.builder(context.context())
                .setTitle(displayName)
                .setSingleChoiceItems(options, -1, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == 1) {
                        repairDex(dexFile, zipFile);
                    } else if (which == 2) {
                        showDexProperties(dexFile);
                    } else if (which == 3) {
                        dexToSmali(dexFile, zipFile);
                    } else if (which == 4) {
                        dexToJava(dexFile, zipFile, entryPath);
                    } else if (which == 6) {
                        showDexStringReplaceDialog(dexFile, zipFile);
                    } else if (which == 7) {
                        showDexStringDecryptDialog(dexFile, zipFile);
                    } else if (which == 8) {
                        showDexAntiConfuseDialog(dexFile, zipFile);
                    } else if (which == 9) {
                        mergeDexOption(dexFile, zipFile);
                    } else if (which == 10) {
                        Intent browser = new Intent(context.context(), DexBrowserActivity.class);
                        File target = zipFile != null ? zipFile : dexFile;
                        browser.putExtra(DexBrowserActivity.EXTRA_APK, target.getAbsolutePath());
                        context.context().startActivity(browser);
                    } else if (which == 5) {
                        // MT-style standalone translation mode (multidex dialog
                        // first when the dex comes from an archive).
                        if (zipFile != null) {
                            openDexPlusInZip(zipFile, dexFile.getName(), 3);
                        } else {
                            openTranslationActivity(singleDexList(dexFile), null, null);
                        }
                    } else if (zipFile != null) {
                        openDexPlusInZip(zipFile, dexFile.getName(), null);
                    } else {
                        openDexPlusFiles(singleDexList(dexFile), null);
                    }
                }));
    }

    public void dexToJava(File dexFile, File zipFile, String entryPath) {
        if (zipFile != null) {
            DexPreExtract session = preExtractAllDex(context.context(), zipFile, false);
            List<String> dexFiles;
            try {
                dexFiles = listAllDexNames(zipFile);
            } catch (Exception e) {
                new ErrorUtil((android.app.Activity) context.context()).showError(e);
                return;
            }
            if (dexFiles.isEmpty()) {
                feedback(R.string.no_files_found);
                return;
            }
            if (dexFiles.size() == 1) {
                proceedWithDexToJava(zipFile, session, dexFiles, entryPath);
                return;
            }
            List<String> dexNames = new ArrayList<>(dexFiles);
            boolean[] selectedItems = new boolean[dexNames.size()];
            String classesNo = dexFile == null ? "" : dexFile.getName().replace("classes", "").replace(".dex", "");
            try {
                int initialIndex = TextUtils.isEmpty(classesNo) ? 0 : (Integer.parseInt(classesNo) - 1);
                if (initialIndex >= 0 && initialIndex < selectedItems.length) selectedItems[initialIndex] = true;
            } catch (NumberFormatException ignored) {}

            showMultiDexPickerDialog(dexNames, selectedItems, null, sel -> {
                List<String> selectedNames = new ArrayList<>();
                for (int k = 0; k < sel.length; k++) {
                    if (sel[k]) selectedNames.add(dexNames.get(k));
                }
                if (!selectedNames.isEmpty()) {
                    proceedWithDexToJava(zipFile, session, selectedNames, entryPath);
                }
            });
        } else {
            File parent = dexFile.getParentFile();
            File[] siblingDexes = parent != null ? parent.listFiles((dir, name) -> name.endsWith(".dex")) : null;
            if (siblingDexes != null && siblingDexes.length > 1) {
                Arrays.sort(siblingDexes, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
                List<String> dexNames = new ArrayList<>(siblingDexes.length);
                boolean[] selectedItems = new boolean[siblingDexes.length];
                for (int j = 0; j < siblingDexes.length; j++) {
                    String name = siblingDexes[j].getName();
                    dexNames.add(name);
                    if (name.equals(dexFile.getName())) {
                        selectedItems[j] = true;
                    }
                }
                showMultiDexPickerDialog(dexNames, selectedItems, null, sel -> {
                    List<File> chosenFiles = new ArrayList<>();
                    ArrayList<String> chosenPaths = new ArrayList<>();
                    for (int k = 0; k < sel.length; k++) {
                        if (sel[k]) {
                            chosenFiles.add(siblingDexes[k]);
                            chosenPaths.add(siblingDexes[k].getAbsolutePath());
                        }
                    }
                    if (!chosenFiles.isEmpty()) {
                        String base = dexFile.getName().replaceFirst("\\.[^.]+$", "");
                        JadxDecompileHelper.promptDecompileAction((android.app.Activity) context.context(), chosenFiles, null, base,
                                () -> openDexPlusFiles(chosenPaths, null, null, null, true));
                    }
                });
            } else {
                List<File> single = new ArrayList<>();
                single.add(dexFile);
                String base = dexFile.getName().replaceFirst("\\.[^.]+$", "");
                JadxDecompileHelper.promptDecompileAction((android.app.Activity) context.context(), single, null, base,
                        () -> openDexPlusFiles(singleDexList(dexFile), null, null, null, true));
            }
        }
    }

    private void proceedWithDexToJava(File zipFile, DexPreExtract session, List<String> selectedNames, String entryPath) {
        AppExecutors.io().execute(() -> {
            try {
                session.done.await();
            } catch (InterruptedException e) {
                return;
            }
            if (session.error != null) {
                AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () -> new ErrorUtil((android.app.Activity) context.context()).showError(session.error));
                return;
            }
            List<File> files = new ArrayList<>();
            ArrayList<String> paths = new ArrayList<>();
            for (String name : selectedNames) {
                File f = new File(session.outputDir, name);
                files.add(f);
                paths.add(f.getAbsolutePath());
            }
            String base = zipFile.getName().replaceFirst("\\.[^.]+$", "");
            AppExecutors.runOnUiIfAlive((android.app.Activity) context.context(), () -> JadxDecompileHelper.promptDecompileAction((android.app.Activity) context.context(), files, zipFile, base,
                    () -> openDexPlusFiles(paths, null, zipFile, entryPath, true)));
        });
    }

    private static ArrayList<String> singleDexList(File dexFile) {
        ArrayList<String> single = new ArrayList<>();
        single.add(dexFile.getPath());
        return single;
    }

    public void openDexPlusFiles(ArrayList<String> paths, Integer openTab) {
        openDexPlusFiles(paths, openTab, null, null, false);
    }

    public void openDexPlusFiles(ArrayList<String> paths, Integer openTab,
                                  File zipFile, String entryPath) {
        openDexPlusFiles(paths, openTab, zipFile, entryPath, false);
    }

    public void openDexPlusFiles(ArrayList<String> paths, Integer openTab,
                                  File zipFile, String entryPath, boolean javaMode) {
        Intent intent = new Intent(context.context(), DexEditorActivity.class)
                .putExtra("theme", context.theme())
                .putStringArrayListExtra("SelectedDexFiles", paths);
        if (openTab != null) intent.putExtra("openTab", openTab);
        if (javaMode) intent.putExtra("java_mode", true);
        if (zipFile != null) {
            intent.putExtra("zipFilePath", zipFile.getAbsolutePath());
            if (entryPath != null) intent.putExtra("zipEntryPath", entryPath);
        }
        startDexActivity(intent, paths);
    }

    private void startDexActivity(Intent intent, List<String> paths) {
        // Android may create the editor after another pane starts staging an archive.
        // Keep its inputs leased through that handoff, then let the session own them.
        for (String path : paths) DexWorkspaceStore.keepForResult(new File(path));
        try {
            context.startActivityForResult(intent, 757);
        } catch (RuntimeException e) {
            for (String path : paths) DexWorkspaceStore.finishResult(new File(path));
            throw e;
        }
    }

    private static final Map<String, DexPreExtract> dexPreExtracts = new LinkedHashMap<>();
    private static final List<DexPreExtract> retiredDexPreExtracts = new ArrayList<>();

    public static class DexPreExtract {
        public final File zipFile;
        public final File outputDir;
        public final long stagingRevision;
        public final List<String> dexNames = new ArrayList<>();
        public final CountDownLatch done = new CountDownLatch(1);
        public volatile String error;
        public volatile int extracted;
        public volatile int total;

        public DexPreExtract(File zipFile, File outputDir, long stagingRevision) {
            this.zipFile = zipFile;
            this.outputDir = outputDir;
            this.stagingRevision = stagingRevision;
        }
    }

    /**
     * The archive a pre-extracted (staged) file came from, or null when the path
     * is not one of ours.
     *
     * <p>Lets the caller recover the "update the archive?" prompt for any editor
     * that returns nothing but the staged file path — the extras are the fast
     * path, this is the fallback when they are missing or the pane moved on.</p>
     */
    public static File archiveForStagedFile(String stagedPath) {
        if (stagedPath == null) return null;
        List<DexPreExtract> sessions;
        synchronized (DexTools.class) {
            sessions = new ArrayList<>(dexPreExtracts.values());
            sessions.addAll(retiredDexPreExtracts);
        }
        for (DexPreExtract session : sessions) {
            if (session == null || session.zipFile == null || session.outputDir == null) continue;
            String dir = session.outputDir.getAbsolutePath();
            if (stagedPath.startsWith(dir + File.separator)) return session.zipFile;
        }
        return DexWorkspaceStore.archiveFor(new File(stagedPath));
    }

    public static synchronized DexPreExtract preExtractAllDex(Context ctx, File zipFile, boolean force) {
        cleanupDexWorkDirs(ctx);
        String key = zipFile.getAbsolutePath();
        final long stagingRevision = ArchiveStagingStore.revisionOf(zipFile);
        DexPreExtract existing = dexPreExtracts.get(key);
        if (!force && existing != null && existing.error == null
                && existing.outputDir.isDirectory()
                && existing.stagingRevision == stagingRevision) return existing;
        if (existing != null) {
            dexPreExtracts.remove(key);
            retiredDexPreExtracts.add(existing);
        }
        DexWorkspaceStore.Lease extraction;
        try {
            extraction = DexWorkspaceStore.create(ctx.getFilesDir(), DexWorkspaceStore.EXTRACT_PREFIX);
        } catch (IOException e) {
            DexPreExtract failed = new DexPreExtract(zipFile, new File(ctx.getFilesDir(), "unavailable_dex_workspace"), stagingRevision);
            failed.error = Log.getStackTraceString(e);
            failed.done.countDown();
            return failed;
        }
        try {
            DexWorkspaceStore.recordArchive(extraction.directory, zipFile);
        } catch (IOException e) {
            DexWorkspaceStore.deleteWhenUnused(extraction.directory);
            extraction.close();
            DexPreExtract failed = new DexPreExtract(zipFile, extraction.directory, stagingRevision);
            failed.error = Log.getStackTraceString(e);
            failed.done.countDown();
            return failed;
        }
        // These bytes remain essential until the editor and archive update have both finished.
        DexPreExtract session = new DexPreExtract(zipFile, extraction.directory, stagingRevision);
        dexPreExtracts.put(key, session);
        pruneDexPreExtracts();
        AppExecutors.io().execute(() -> {
            // Extracted with the platform ZipFile instead of zip4j: zip4j
            // applies stored permissions/timestamps to every extracted entry
            // through the desugared java.nio.file, whose POSIX attribute view
            // throws a bare UnsupportedOperationException on old Android
            // (API 24/25), failing the whole extraction. Plain stream copy
            // keeps only what matters here: the bytes.
            try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(zipFile)) {
                ZipEntry fh = zf.getEntry("classes.dex");
                int i = 2;
                while (fh != null) {
                    session.dexNames.add(fh.getName());
                    fh = zf.getEntry("classes" + i + ".dex");
                    i++;
                }
                session.total = session.dexNames.size();
                byte[] buf = new byte[65536];
                for (int j = 0; j < session.dexNames.size(); j++) {
                    String name = session.dexNames.get(j);
                    ZipEntry entry = zf.getEntry(name);
                    if (entry == null) throw new IOException("Entry vanished: " + name);
                    File out = new File(session.outputDir, name);
                    long expected = entry.getSize();
                    try (InputStream is = zf.getInputStream(entry);
                         FileOutputStream fos = new FileOutputStream(out)) {
                        int read;
                        while ((read = is.read(buf)) != -1) fos.write(buf, 0, read);
                    }
                    if (!out.isFile() || (expected > 0 && out.length() != expected)) {
                        throw new IOException("Extract failed: " + out.getAbsolutePath());
                    }
                    session.extracted = j + 1;
                }
                ArchiveStagingSession stagedSession = ArchiveStagingStore.getSession(zipFile);
                if (stagedSession != null && !stagedSession.isEmpty()) {
                    List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(
                            zipFile, ArchiveBrowseUtil.getCachedPassword(zipFile));
                    List<ArchiveBrowseUtil.RawEntry> overlay = ArchiveStagingStore.applyOverlay(stagedSession, baseEntries);
                    List<String> effectiveDexNames = new ArrayList<>();
                    for (ArchiveBrowseUtil.RawEntry re : overlay) {
                        if (re.isDirectory()) continue;
                        String n = re.path();
                        if (!n.contains("/") && n.startsWith("classes") && n.endsWith(".dex")) {
                            effectiveDexNames.add(n);
                        }
                    }
                    for (String oldDex : session.dexNames) {
                        if (!effectiveDexNames.contains(oldDex)) {
                            File staleOut = new File(session.outputDir, oldDex);
                            if (staleOut.isFile()) //noinspection ResultOfMethodCallIgnored
                                staleOut.delete();
                        }
                    }
                    for (String dexName : effectiveDexNames) {
                        ArchiveStagingSession.ResolvedEntry resolved = ArchiveStagingStore.resolveEntry(stagedSession, baseEntries, dexName);
                        File out = new File(session.outputDir, dexName);
                        if (resolved != null && resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile()) {
                            FileUtils.copyFile(resolved.stagedPayloadFile(), out);
                        } else if (resolved != null && resolved.originBasePath() != null
                                && !dexName.equals(resolved.originBasePath())) {
                            ArchiveBrowseUtil.extractEntry(zipFile, resolved.originBasePath(), out);
                        }
                    }
                    session.dexNames.clear();
                    session.dexNames.addAll(effectiveDexNames);
                    session.total = session.dexNames.size();
                    session.extracted = session.dexNames.size();
                }
            } catch (Exception e) {
                // Full trace rather than getMessage(): wrappers like zip4j's
                // ZipException only carry the cause's toString() as message.
                session.error = Log.getStackTraceString(e);
            } finally {
                session.done.countDown();
                extraction.close();
            }
        });
        return session;
    }

    /** Only unused pre-extractions count toward the warm-cache limit. */
    private static final int MAX_DEX_PRE_EXTRACTS = 6;

    static synchronized void cleanupDexWorkDirs(Context ctx) {
        pruneDexPreExtracts();
        DexWorkspaceStore.cleanup(ctx.getFilesDir(), ctx.getCacheDir());
        dexPreExtracts.values().removeIf(session -> session.done.getCount() == 0 && !session.outputDir.isDirectory());
    }

    private static void pruneDexPreExtracts() {
        Iterator<DexPreExtract> retired = retiredDexPreExtracts.iterator();
        while (retired.hasNext()) {
            DexPreExtract session = retired.next();
            if (session.done.getCount() != 0 || DexWorkspaceStore.isInUse(session.outputDir)) continue;
            DexWorkspaceStore.deleteWhenUnused(session.outputDir);
            retired.remove();
        }
        int unused = 0;
        for (DexPreExtract session : dexPreExtracts.values()) {
            if (session.done.getCount() == 0 && !DexWorkspaceStore.isInUse(session.outputDir)) unused++;
        }
        Iterator<DexPreExtract> sessions = dexPreExtracts.values().iterator();
        while (unused > MAX_DEX_PRE_EXTRACTS && sessions.hasNext()) {
            DexPreExtract session = sessions.next();
            if (session.done.getCount() != 0 || DexWorkspaceStore.isInUse(session.outputDir)) continue;
            sessions.remove();
            DexWorkspaceStore.deleteWhenUnused(session.outputDir);
            unused--;
        }
    }

    public static List<String> listAllDexNames(File zipFile) throws IOException {
        List<String> dexNames = new ArrayList<>();
        try (ZipFile zf = new ZipFile(zipFile)) {
            FileHeader fh = zf.getFileHeader("classes.dex");
            int i = 2;
            while (fh != null) {
                dexNames.add(fh.getFileName());
                fh = zf.getFileHeader("classes" + i + ".dex");
                i++;
            }
        }
        return dexNames;
    }

    public void openDexPlusInZip(File zipFile, String preselected) {
        openDexPlusInZip(zipFile, preselected, null);
    }

    private void openDexPlusInZip(File zipFile, String preselected, Integer openTab) {
        DexPreExtract session = preExtractAllDex(context.context(), zipFile, false);
        List<String> dexFiles;
        try {
            dexFiles = listAllDexNames(zipFile);
        } catch (Exception e) {
            new ErrorUtil((android.app.Activity) context.context()).showError(e);
            return;
        }
        if (dexFiles.isEmpty()) {
            feedback(R.string.no_files_found);
            return;
        }
        if (dexFiles.size() == 1) {
            proceedWithSelectedDex(zipFile, session, dexFiles, openTab);
            return;
        }
        List<String> dexNames = new ArrayList<>(dexFiles);
        boolean[] selectedItems = new boolean[dexNames.size()];
        String classesNo = preselected == null ? "" : preselected.replace("classes", "").replace(".dex", "");
        try {
            int initialIndex = TextUtils.isEmpty(classesNo) ? 0 : (Integer.parseInt(classesNo) - 1);
            if (initialIndex >= 0 && initialIndex < selectedItems.length) selectedItems[initialIndex] = true;
        } catch (NumberFormatException ignored) { }

        DexWorkspaceStore.Lease selectionLease = DexWorkspaceStore.retain(session.outputDir);
        showMultiDexPickerDialog(dexNames, selectedItems, selectionLease::close, sel -> {
            List<String> selectedNames = new ArrayList<>();
            for (int k = 0; k < sel.length; k++) {
                if (sel[k]) selectedNames.add(dexNames.get(k));
            }
            if (!selectedNames.isEmpty()) {
                proceedWithSelectedDex(zipFile, session, selectedNames, openTab);
            }
        });
    }

    private void showMultiDexPickerDialog(
            List<String> names,
            boolean[] selectedItems,
            Runnable onDismiss,
            java.util.function.Consumer<boolean[]> onConfirm) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context.context());
        LinearLayout panel = UiButtons.createMultiChoicePanel(
                builder.getContext(),
                names,
                selectedItems,
                context.context().getString(android.R.string.selectAll),
                context.context().getString(R.string.invert_selection));
        AlertDialog dialog = showDialog(builder
                .setTitle(context.context().getString(R.string.fo_multidex))
                .setView(panel)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, which) -> onConfirm.accept(selectedItems)));
        if (onDismiss != null) {
            dialog.setOnDismissListener(d -> onDismiss.run());
        }
    }

    private void proceedWithSelectedDex(File zipFile, DexPreExtract session, List<String> selectedNames) {
        proceedWithSelectedDex(zipFile, session, selectedNames, null);
    }

    private void proceedWithSelectedDex(File zipFile, DexPreExtract session, List<String> selectedNames, Integer openTab) {
        DexPreExtract useSession = session;
        boolean allThere = useSession.error == null;
        if (allThere) {
            for (String n : selectedNames) {
                if (!new File(useSession.outputDir, n).isFile()) {
                    allThere = false;
                    break;
                }
            }
        }
        if (!allThere) useSession = preExtractAllDex(context.context(), zipFile, true);
        final DexPreExtract waitSession = useSession;
        final DexWorkspaceStore.Lease launchLease = DexWorkspaceStore.retain(waitSession.outputDir);
        if (waitSession.done.getCount() == 0 && waitSession.error == null) {
            try {
                openExtractedDex(waitSession, selectedNames, openTab);
            } finally {
                launchLease.close();
            }
            return;
        }
        ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), false)
                .setOperation(R.string.loading)
                .setCancellable(true)
                .setHideable(false)
                .show();
        int total = Math.max(1, selectedNames.size());
        pm.setProgress(0, total);
        pm.setItems(0, selectedNames.size());
        pm.setText(context.context().getString(R.string.extracting, selectedNames.get(0)));
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                while (waitSession.done.getCount() > 0 && !pm.isCancelling()) {
                    int done = Math.min(waitSession.extracted, total);
                    pm.setProgress(done, total);
                    pm.setItems(done, selectedNames.size());
                    pm.setText(context.context().getString(R.string.extracting, done + "/" + total));
                    try {
                        Thread.sleep(150);
                    } catch (InterruptedException ignored) {
                        break;
                    }
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            context.uiHandler().post(() -> {
                try {
                    if (pm.isCancelling()) {
                        feedback(context.context().getString(R.string.op_cancelled));
                        return;
                    }
                    if (waitSession.error != null) {
                        new ErrorUtil((android.app.Activity) context.context()).showError(new Exception(waitSession.error));
                        return;
                    }
                    openExtractedDex(waitSession, selectedNames, openTab);
                } finally {
                    launchLease.close();
                }
            });
        });
        pm.bindFuture(future);
    }

    private void openExtractedDex(DexPreExtract session, List<String> selectedNames) {
        openExtractedDex(session, selectedNames, null);
    }

    private void openTranslationActivity(ArrayList<String> paths, File zipFile, String entryPath) {
        Intent intent = new Intent(context.context(), TranslationModeActivity.class)
                .putExtra("theme", context.theme())
                .putStringArrayListExtra("SelectedDexFiles", paths);
        if (zipFile != null) {
            intent.putExtra("zipFilePath", zipFile.getAbsolutePath());
            if (entryPath != null) intent.putExtra("zipEntryPath", entryPath);
        }
        startDexActivity(intent, paths);
    }

    private void openExtractedDex(DexPreExtract session, List<String> selectedNames, Integer openTab) {
        ArrayList<String> selectedPaths = new ArrayList<>();
        String missing = null;
        String firstEntry = null;
        for (String n : selectedNames) {
            File f = new File(session.outputDir, n);
            if (f.isFile() && f.length() > 0) {
                selectedPaths.add(f.getPath());
                if (firstEntry == null) firstEntry = n;
            } else if (missing == null) {
                missing = f.getAbsolutePath();
            }
        }
        if (missing != null || selectedPaths.isEmpty()) {
            feedback(missing != null ? missing : context.context().getString(R.string.file_no_longer_available));
            return;
        }
        if (openTab != null && openTab == 3) {
            // openTab 3 == translation mode -> standalone activity.
            openTranslationActivity(selectedPaths, session.zipFile, firstEntry);
            return;
        }
        openDexPlusFiles(selectedPaths, openTab, session.zipFile, firstEntry);
    }

    private void repairDex(File dexFile, File zipFile) {
        ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), false)
                .setOperation(R.string.loading)
                .setText(context.context().getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        AppExecutors.io().execute(() -> {
            try {
                pm.control().checkpoint();
                if (zipFile == null) {
                    if (UiPrefs.genBackup(context.context())) FileUtils.backupOnce(dexFile);
                }
                // Pre-repair corrupted/zeroed headers and recalculate checksums if needed
                DexRepairEngine.repairHeader(dexFile);
                DexBackedDexFile dex = DexFileFactory.loadDexFile(dexFile, null);
                DexPool pool = new DexPool(dex.getOpcodes());
                List<? extends ClassDef> classes = new ArrayList<>(dex.getClasses());
                int classCount = classes.size();
                int total = Math.max(1, classCount);
                int done = 0;
                pm.setProgress(0, total);
                pm.setItems(0, classCount);
                for (ClassDef cd : classes) {
                    pm.control().checkpoint();
                    pool.internClass(DexDebugStripper.strip(cd));
                    done++;
                    if (done % 32 == 0 || done == classCount) {
                        pm.setProgress(done, total);
                        pm.setItems(done, classCount);
                    }
                }
                pm.control().checkpoint();
                MemoryDataStore store = new MemoryDataStore();
                pool.writeTo(store);
                pm.control().checkpoint();
                try (OutputStream os = new FileOutputStream(dexFile)) {
                    os.write(store.getData(), 0, store.getSize());
                }
                if (zipFile != null) {
                    context.uiHandler().post(() -> context.handleModifiedFileResult(Uri.fromFile(dexFile)));
                } else {
                    context.uiHandler().post(() -> {
                        feedback(context.context().getString(R.string.repaired_to, dexFile.getName()));
                        context.loadFolderInPane(dexFile.getParentFile(), pane1);
                    });
                }
            } catch (TransferCancelledException ignored) {
                context.uiHandler().post(() -> feedback(context.context().getString(R.string.op_cancelled)));
            } catch (Exception e) {
                new ErrorUtil((android.app.Activity) context.context()).showError(e);
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
    }

    private void showDexProperties(File dexFile) {
        ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), false)
                .setOperation(R.string.loading)
                .setText(context.context().getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                byte[] head = new byte[64];
                try (FileInputStream fis = new FileInputStream(dexFile)) {
                    int n = fis.read(head);
                    if (n < 32) throw new IOException(context.context().getString(R.string.dex_not_dex));
                }
                String version = new String(head, 4, 3, StandardCharsets.US_ASCII);
                int api;
                try {
                    api = VersionMap.mapDexVersionToApi(Integer.parseInt(version));
                } catch (Exception e) {
                    api = -1;
                }
                long checksum = ((head[8] & 0xFFL) | ((head[9] & 0xFFL) << 8) | ((head[10] & 0xFFL) << 16) | ((head[11] & 0xFFL) << 24));
                StringBuilder sig = new StringBuilder();
                for (int i = 12; i < 32; i++) sig.append(String.format(Locale.US, "%02x", head[i]));
                DexBackedDexFile dex = DexFileFactory.loadDexFile(dexFile, null);
                int strings = dex.getStringReferences().size();
                int types = dex.getTypeReferences().size();
                int classes = dex.getClasses().size();
                int total = Math.max(1, classes);
                pm.setProgress(0, total);
                pm.setItems(0, classes);
                int methods = 0;
                int fields = 0;
                int done = 0;
                for (ClassDef c : dex.getClasses()) {
                    pm.control().checkpoint();
                    if (c instanceof DexBackedClassDef bc) {
                        for (Object ignored : bc.getMethods()) methods++;
                        for (Object ignored : bc.getFields()) fields++;
                    }
                    done++;
                    if (done % 64 == 0 || done == classes) {
                        pm.setProgress(done, total);
                        pm.setItems(done, classes);
                    }
                }
                String info = "Version: dex " + version + (api > 0 ? " (API " + api + ")" : "")
                        + "\nSize: " + dexFile.length() + " bytes"
                        + "\nChecksum: " + String.format(Locale.US, "%08x", checksum)
                        + "\nSignature: " + sig
                        + "\nStrings: " + strings
                        + "\nTypes: " + types
                        + "\nClasses: " + classes
                        + "\nMethods: " + methods
                        + "\nFields: " + fields;
                String title = dexFile.getName();
                context.uiHandler().post(() -> showDialog(BaseDialog.builder(context.context())
                        .setTitle(title)
                        .setMessage(info)
                        .setPositiveButton(android.R.string.ok, null)));
            } catch (TransferCancelledException ignored) {
            } catch (Exception e) {
                new ErrorUtil((android.app.Activity) context.context()).showError(e);
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void dexToSmali(File dexFile, File zipFile) {
        File base = zipFile != null ? zipFile.getParentFile() : dexFile.getParentFile();
        String dexBaseName = dexFile.getName().replaceFirst("\\.[^.]+$", "");
        File outZip = FileUtils.getUnusedFile(new File(base, dexBaseName + "_smali.zip"));
        ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), false)
                .setOperation(R.string.loading)
                .setText(context.context().getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        final java.util.concurrent.atomic.AtomicReference<ExecutorService> execRef = new java.util.concurrent.atomic.AtomicReference<>();
        final java.util.concurrent.atomic.AtomicReference<Thread> writerRef = new java.util.concurrent.atomic.AtomicReference<>();
        pm.onCancel(() -> {
            ExecutorService ex = execRef.get();
            if (ex != null) ex.shutdownNow();
            Thread wt = writerRef.get();
            if (wt != null) wt.interrupt();
        });
        Future<?> future = AppExecutors.io().submit(() -> {
            ExecutorService executor = null;
            Thread writerThread = null;
            try {
                pm.control().checkpoint();
                byte[] bytes = java.nio.file.Files.readAllBytes(dexFile.toPath());
                int version = HeaderItem.getVersion(bytes, 0);
                int api = VersionMap.mapDexVersionToApi(version);
                BaksmaliOptions options = new BaksmaliOptions();
                options.apiLevel = api;
                DexBackedDexFile dex = new DexBackedDexFile(Opcodes.forApi(api), bytes);

                List<? extends ClassDef> classDefs = new ArrayList<>(dex.getClasses());
                int totalClasses = classDefs.size();
                int total = Math.max(1, totalClasses);
                pm.setProgress(0, total);
                pm.setItems(0, totalClasses);
                AtomicInteger written = new AtomicInteger(0);
                int jobs = Math.max(1, Runtime.getRuntime().availableProcessors());
                executor = Executors.newFixedThreadPool(jobs);
                execRef.set(executor);
                BlockingQueue<FastSmaliEntry> queue = new LinkedBlockingQueue<>(512);

                writerThread = new Thread(() -> {
                    try (ZipOutputStream zos = new ZipOutputStream(
                            new BufferedOutputStream(new FileOutputStream(outZip), 131072))) {
                        zos.setLevel(1);
                        while (true) {
                            if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                            FastSmaliEntry entry = queue.take();
                            if (entry == FastSmaliEntry.POISON) break;
                            ZipEntry ze = new ZipEntry(entry.path);
                            ze.setTime(0);
                            zos.putNextEntry(ze);
                            zos.write(entry.bytes);
                            zos.closeEntry();
                            int c = written.incrementAndGet();
                            if (c % 32 == 0 || c == totalClasses) {
                                pm.setProgress(c, total);
                                pm.setItems(c, totalClasses);
                            }
                        }
                    } catch (InterruptedException ignored) {
                    } catch (Exception e) {
                        if (!pm.isCancelling()) {
                            new ErrorUtil((android.app.Activity) context.context()).showError(e);
                        }
                    }
                });
                writerRef.set(writerThread);
                writerThread.start();

                for (ClassDef cd : classDefs) {
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) break;
                    executor.submit(() -> {
                        if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                        try {
                            String desc = cd.getType();
                            if (desc.charAt(0) != 'L' || desc.charAt(desc.length() - 1) != ';') return;
                            String path = desc.substring(1, desc.length() - 1) + ".smali";
                            ByteArrayOutputStream bos = new ByteArrayOutputStream(2048);
                            BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(bos, StandardCharsets.UTF_8), 2048);
                            BaksmaliWriter bwWriter =
                                    new BaksmaliWriter(bw, options.implicitReferences ? cd.getType() : null);
                            new ClassDefinition(options, cd).writeTo(bwWriter);
                            bwWriter.close();
                            if (!pm.isCancelling() && !Thread.currentThread().isInterrupted()) {
                                queue.put(new FastSmaliEntry(path, bos.toByteArray()));
                            }
                        } catch (Exception ignored) {
                        }
                    });
                }

                executor.shutdown();
                if (!pm.isCancelling()) {
                    executor.awaitTermination(1, TimeUnit.HOURS);
                    if (!pm.isCancelling()) {
                        queue.put(FastSmaliEntry.POISON);
                        writerThread.join();
                    }
                }
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                    executor.shutdownNow();
                    writerThread.interrupt();
                    writerThread.join(2000);
                    outZip.delete();
                    context.uiHandler().post(() -> feedback(context.context().getString(R.string.op_cancelled)));
                    return;
                }

                context.uiHandler().post(() -> {
                    feedback(context.context().getString(R.string.smali_saved_to, outZip.getName()));
                    context.loadFolderInPane(outZip.getParentFile(), pane1);
                    if (context.paneFolder(true) != null && context.paneFolder(true).equals(context.paneFolder(false))) {
                        context.loadFolderInPane(outZip.getParentFile(), !pane1);
                    }
                });
            } catch (TransferCancelledException | InterruptedException ignored) {
                outZip.delete();
                context.uiHandler().post(() -> feedback(context.context().getString(R.string.op_cancelled)));
            } catch (Exception e) {
                if (pm.isCancelling()) {
                    outZip.delete();
                } else {
                    new ErrorUtil((android.app.Activity) context.context()).showError(e);
                }
            } finally {
                if (executor != null && !executor.isShutdown()) executor.shutdownNow();
                if (writerThread != null && writerThread.isAlive()) writerThread.interrupt();
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static class FastSmaliEntry {
        static final FastSmaliEntry POISON = new FastSmaliEntry(null, null);
        final String path;
        final byte[] bytes;
        FastSmaliEntry(String path, byte[] bytes) {
            this.path = path;
            this.bytes = bytes;
        }
    }

    public void handleZipEntryClick(ZipEntryInfo zipEntry) {
        File zipFile = zipEntry.getZipFile();
        String fullPath = zipEntry.getFullPath();
        if(zipEntry.isDirectory()) context.loadZipFolderInPane(zipFile, fullPath, pane1, false);
        else {
            final String name = zipEntry.getName();
            AppExecutors.io().execute(() -> {
                try {
                    if (ArchiveBrowseUtil.isZipLike(zipFile) && ArchiveBrowseUtil.isPayloadFileName(name)) {
                        boolean isPayload = false;
                        try (InputStream in = io.github.abdurazaaqmohammed.util.archive.ZipCompat.openEntry(zipFile, fullPath)) {
                            isPayload = io.github.abdurazaaqmohammed.feature.payload.PayloadParser.isPayload(in);
                        } catch (Exception ignored) {
                        }
                        if (isPayload) {
                            context.uiHandler().post(() -> context.loadZipFolderInPane(zipFile, fullPath, pane1, true));
                            return;
                        }
                    }
                    String outputDir = context.context().getCacheDir() + File.separator + UUID.randomUUID();
                    File tempFolder = new File(outputDir);
                    tempFolder.mkdir();
                    File tempFile = new File(tempFolder, name);
                    tempFile.createNewFile();
                    // One generic stage covers every browsable archive format; if there is
                    // an un-committed edit/add/rename in ArchiveStagingStore, serve it directly.
                    ArchiveStagingSession stagedSession = ArchiveStagingStore.getSession(zipFile);
                    if (stagedSession != null && !stagedSession.isEmpty()) {
                        List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(
                                zipFile, ArchiveBrowseUtil.getCachedPassword(zipFile));
                        ArchiveStagingSession.ResolvedEntry resolved = ArchiveStagingStore.resolveEntry(stagedSession, baseEntries, fullPath);
                        if (resolved != null && resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile()) {
                            FileUtils.copyFile(resolved.stagedPayloadFile(), tempFile);
                        } else if (resolved != null && resolved.originBasePath() != null) {
                            ArchivePasswordPrompt.extractEntry((android.app.Activity) context.context(),
                                    zipFile, resolved.originBasePath(), tempFile);
                        } else {
                            ArchivePasswordPrompt.extractEntry((android.app.Activity) context.context(), zipFile, fullPath, tempFile);
                        }
                    } else {
                        ArchivePasswordPrompt.extractEntry((android.app.Activity) context.context(), zipFile, fullPath, tempFile);
                    }
                    if (isNonBaseSplitApkInBundle(context.context(), zipFile, name, tempFile)) {
                        context.uiHandler().post(() -> {
                            context.noteArchiveParent(tempFile, zipFile, fullPath);
                            context.loadZipFolderInPane(tempFile, "", pane1, true);
                        });
                        return;
                    }
                    context.uiHandler().post(() -> openWith.openWithDefaults(tempFile, name, zipFile, fullPath, () -> {
                    if(name.endsWith(".dex")) {
                        if (ArchiveBrowseUtil.isZipLike(zipFile))
                            preExtractAllDex(context.context(), zipFile, false);
                        context.uiHandler().post(() -> showDexOptionsDialog(tempFile, zipFile, fullPath, name));
                    } else if (name.endsWith(".xml")) {
                        if (ApkDrawableRenderer.isDrawableXmlEntry(zipFile, fullPath)) {
                            // res/drawable* / res/mipmap* / res/color* XMLs are
                            // pictures, not documents: show the rendered preview and
                            // keep the AXML editor one button away.
                            context.uiHandler().post(() -> DrawablePreviewDialog.show(
                                    (android.app.Activity) context.context(), zipFile, fullPath,
                                    () -> openXmlInEditor(tempFile, zipFile, fullPath)));
                        } else {
                            openXmlInEditor(tempFile, zipFile, fullPath);
                        }
                    } else if (name.endsWith(".smali")) {
                        context.startActivityForResult(new Intent(context.context(), TextEditorActivity.class)
                                .putExtra("zf", zipFile.getPath())
                                .putExtra("zipEntryPath", fullPath)
                                .putExtra("path", tempFile.getPath()), 757);
                    } else if (name.equals("resources.arsc")) {
                        context.uiHandler().post(() -> showArscOpenWith(tempFile, zipFile, fullPath));
                    } else if (HashUtil.isChecksumFile(name)) {
                        // Tapping a .sfv/.md5 entry verifies it against its sibling
                        // archive entries instead of falling through to open-with.
                        context.uiHandler().post(() -> new ChecksumDialogs((android.app.Activity) context.context(), dialogUtil)
                                .showZipChecksumVerifyDialog(zipFile, fullPath));
                    } else if (io.github.abdurazaaqmohammed.feature.files.FileOpener.isCompareDiffName(name)) {
                        context.uiHandler().post(() -> context.context().startActivity(
                                io.github.abdurazaaqmohammed.re.compare.CompareDexActivity.intentForDiffFile(context.context(), tempFile)));
                    } else {
                        openWith.open(tempFile, name, zipFile, fullPath);
                    }
                    }));
                } catch (Exception e) {
                    if (!TransferCancelledException.isCancellation(e)) {
                        new ErrorUtil((android.app.Activity) context.context()).showError(e);
                    }
                }
            });
        }
    }

    /**
     * Opens an XML entry in the text editor, staging resources.arsc next to it
     * when it is binary AXML so the editor can resolve/decompile it and save
     * edits back into the archive. Shared by the normal click path and the
     * "XML source" button of the drawable preview.
     */
    private void openXmlInEditor(File tempFile, File zipFile, String fullPath) {
        AppExecutors.io().execute(() -> {
            boolean isAxml;
            try (InputStream is = new FileInputStream(tempFile)) {
                isAxml = FileUtils.isAxml(is);
            } catch (Exception e) {
                isAxml = false;
            }
            File tmpRss = null;
            if (isAxml) {
                try {
                    tmpRss = File.createTempFile("rss_", ".arsc", context.context().getCacheDir());
                    ArchiveStagingSession stagedSession = ArchiveStagingStore.getSession(zipFile);
                    ArchiveStagingSession.ResolvedEntry resolved = null;
                    if (stagedSession != null && !stagedSession.isEmpty()) {
                        resolved = ArchiveStagingStore.resolveEntry(
                                stagedSession,
                                ArchiveBrowseUtil.listEntries(zipFile, ArchiveBrowseUtil.getCachedPassword(zipFile)),
                                "resources.arsc");
                    }
                    if (resolved != null && resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile()) {
                        FileUtils.copyFile(resolved.stagedPayloadFile(), tmpRss);
                    } else {
                        String origin = resolved != null && resolved.originBasePath() != null
                                ? resolved.originBasePath() : "resources.arsc";
                        ArchiveBrowseUtil.extractEntry(zipFile, origin, tmpRss);
                    }
                } catch (Exception rssFailure) {
                    // No resources.arsc alongside the binary xml: fall back
                    // to the plain text editor instead of failing the click.
                    if (tmpRss != null) //noinspection ResultOfMethodCallIgnored
                        tmpRss.delete();
                    tmpRss = null;
                }
            }
            final String rssPath = tmpRss == null ? null : tmpRss.getPath();
            context.uiHandler().post(() -> {
                Intent intent = new Intent(context.context(), TextEditorActivity.class)
                        .putExtra("zf", zipFile.getPath())
                        .putExtra("zipEntryPath", fullPath)
                        .putExtra("path", tempFile.getPath());
                if (rssPath != null) {
                    intent.putExtra("rssPath", rssPath).putExtra("axml", true);
                }
                context.startActivityForResult(intent, 757);
            });
        });
    }

    private void showDexStringReplaceDialog(File dexFile, File zipFileOrNull) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context.context());
        Context dialogContext = builder.getContext();
        TextInputLayout findLayout = MpFields.outlinedText(dialogContext,
                dialogContext.getString(R.string.find), null, false);
        com.google.android.material.textfield.TextInputEditText findInput =
                (com.google.android.material.textfield.TextInputEditText) findLayout.getEditText();
        findInput.setSingleLine(true);
        TextInputLayout replaceLayout = MpFields.outlinedText(dialogContext,
                dialogContext.getString(R.string.replace_with), null, false);
        com.google.android.material.textfield.TextInputEditText replaceInput =
                (com.google.android.material.textfield.TextInputEditText) replaceLayout.getEditText();
        replaceInput.setSingleLine(true);
        com.google.android.material.checkbox.MaterialCheckBox matchCase = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.match_case), true, null);
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 16);
        layout.setPadding(pad, pad, pad, pad);
        layout.addView(findLayout);
        layout.addView(replaceLayout, layoutParams(UiButtons.dp(dialogContext, 8)));
        layout.addView(matchCase);
        showDialog(builder
                .setTitle(dexFile.getName())
                .setView(layout)
                .setPositiveButton(context.context().getString(R.string.replace), (d, w) -> {
                    String find = findInput.getText().toString();
                    String replacement = replaceInput.getText().toString();
                    boolean cs = matchCase.isChecked();
                    if (find.isEmpty()) {
                        feedback(context.context().getString(R.string.fo_enter_find));
                        return;
                    }
                    runDexStringReplace(dexFile, zipFileOrNull, find, replacement, cs);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    private LinearLayout.LayoutParams layoutParams(int bottomMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = bottomMargin;
        return lp;
    }

    private void runDexStringReplace(File dexFile, File zipFileOrNull, String find, String replacement, boolean matchCase) {
        ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), true)
                .setOperation(R.string.loading)
                .setText(context.context().getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File tmpOut = null;
            try {
                tmpOut = File.createTempFile("dexstr", ".dex", context.context().getCacheDir());
                int count = DexStringUtil.replaceStrings(dexFile, tmpOut, find, replacement, matchCase);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                    tmpOut.delete();
                    return;
                }
                final File finalTmp = tmpOut;
                context.uiHandler().post(() -> showDialog(BaseDialog.builder(context.context())
                        .setMessage(context.context().getString(R.string.fo_replacements_apply, count))
                        .setPositiveButton(context.context().getString(R.string.apply), (d2, w2) -> applyDexStringReplace(dexFile, zipFileOrNull, finalTmp))
                        .setNegativeButton(android.R.string.cancel, (d2, w2) -> finalTmp.delete())));
            } catch (Exception e) {
                if (tmpOut != null) tmpOut.delete();
                if (!pm.isCancelling()) {
                    new ErrorUtil((android.app.Activity) context.context()).showError(e);
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void applyDexStringReplace(File dexFile, File zipFileOrNull, File tmpOut) {
        ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), false)
                .setOperation(R.string.saving)
                .setText(context.context().getString(R.string.saving))
                .setBytes(0, tmpOut.length())
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File staged = new File(dexFile.getParentFile(), "." + dexFile.getName() + "." + System.nanoTime() + ".tmp");
            try {
                pm.control().checkpoint();
                FileUtils.copyFile(tmpOut, staged, pm.listener());
                pm.control().checkpoint();
                if (zipFileOrNull != null) {
                    if (!staged.renameTo(dexFile)) FileUtils.copyFile(staged, dexFile);
                    //noinspection ResultOfMethodCallIgnored
                    tmpOut.delete();
                    context.uiHandler().post(() -> context.handleModifiedFileResult(Uri.fromFile(dexFile)));
                } else {
                    if (UiPrefs.genBackup(context.context())) FileUtils.backupOnce(dexFile);
                    if (!staged.renameTo(dexFile)) FileUtils.copyFile(staged, dexFile);
                    //noinspection ResultOfMethodCallIgnored
                    tmpOut.delete();
                    context.uiHandler().post(() -> {
                        feedback(context.context().getString(R.string.fo_replaced, dexFile.getName()));
                        context.loadFolderInPane(dexFile.getParentFile(), pane1);
                    });
                }
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    //noinspection ResultOfMethodCallIgnored
                    tmpOut.delete();
                    context.uiHandler().post(() -> feedback(context.context().getString(R.string.cancelled)));
                    return;
                }
                new ErrorUtil((android.app.Activity) context.context()).showError(e);
            } finally {
                //noinspection ResultOfMethodCallIgnored
                staged.delete();
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void showDexStringDecryptDialog(File dexFile, File zipFileOrNull) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context.context());
        Context dialogContext = builder.getContext();
        TextInputLayout methodLayout = MpFields.outlinedText(dialogContext, null,
                "Custom method or signature (optional)", false);
        com.google.android.material.textfield.TextInputEditText methodInput =
                (com.google.android.material.textfield.TextInputEditText) methodLayout.getEditText();
        methodInput.setSingleLine(true);
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 16);
        layout.setPadding(pad, pad, pad, pad);
        TextView desc = new TextView(dialogContext);
        desc.setText("Scans and decrypts static encrypted strings (Base64, XOR, Caesar, or custom decryptor) and replaces them with plaintext const-strings.");
        desc.setTextColor(com.google.android.material.color.MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
        AppFont.applyTo(desc);
        desc.setPadding(0, 0, 0, pad / 2);
        layout.addView(desc);
        layout.addView(methodLayout);

        showDialog(builder
                .setTitle(context.context().getString(R.string.dex_decrypt_strings))
                .setView(layout)
                .setPositiveButton("Decrypt", (d, w) -> {
                    String custom = methodInput.getText().toString().trim();
                    runDexStringDecrypt(dexFile, zipFileOrNull, custom);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    /**
     * Dex Anti Confuse: removes the dead array-payload junk that APKEditor-style dex
     * "protect"/confuse injects after every method body (odd element width 3..19,
     * unreferenced). Only that transformation is undone — no mappings needed, no
     * renaming reversal, no string decryption; those are separate/impossible without
     * the original mapping file. The scanner reports exact counts and a true no-op
     * (nothing written, honest toast) when the dex carries no junk.
     */
    private void showDexAntiConfuseDialog(File dexFile, File zipFileOrNull) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context.context());
        Context dialogContext = builder.getContext();
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = UiButtons.dp(dialogContext, 16);
        layout.setPadding(pad, pad, pad, pad);
        TextView desc = new TextView(dialogContext);
        desc.setText("Removes the unreachable array-data payload junk that Protect/confuse (APKEditor) appends to every method (odd element width 3-19, nothing references it). No mappings needed. It does NOT reverse renamed classes/methods or encrypted strings — de-renaming needs the original mapping file, and other string fog needs its algorithm and key.");
        desc.setTextColor(com.google.android.material.color.MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
        AppFont.applyTo(desc);
        desc.setPadding(0, 0, 0, pad / 2);
        layout.addView(desc);

        showDialog(builder
                .setTitle("Anti Confuse")
                .setView(layout)
                .setPositiveButton("Scan", (d, w) -> runDexAntiConfuse(dexFile, zipFileOrNull))
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void runDexAntiConfuse(File dexFile, File zipFileOrNull) {
        ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), true)
                .setOperation(R.string.loading)
                .setText(context.context().getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File tmpOut = null;
            try {
                tmpOut = File.createTempFile("dexanti", ".dex", context.context().getCacheDir());
                DexAntiConfuse.Result result = DexAntiConfuse.cleanDex(dexFile, tmpOut);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                    tmpOut.delete();
                    tmpOut = null;
                    return;
                }
                if (!result.changed()) {
                    // Honest no-op: nothing was written, the dex on disk is untouched.
                    File noopOut = tmpOut;
                    tmpOut = null;
                    noopOut.delete();
                    context.uiHandler().post(() -> feedback(context.context().getString(
                            R.string.dex_anti_confuse_noop, result.methodsScanned)));
                    return;
                }
                final File applyOut = tmpOut;
                tmpOut = null; // ownership: Apply hands the file to applyDexStringReplace (deletes after copy);
                               // any other dialog exit deletes it via the dismiss listener.
                AtomicBoolean applied = new AtomicBoolean(false);
                context.uiHandler().post(() -> {
                    AlertDialog resultDialog = showDialog(BaseDialog.builder(context.context())
                            .setMessage(result.summary())
                            .setPositiveButton(context.context().getString(R.string.apply), (d2, w2) -> {
                                applied.set(true);
                                applyDexStringReplace(dexFile, zipFileOrNull, applyOut);
                            })
                            .setNegativeButton(android.R.string.cancel, null));
                    resultDialog.setOnDismissListener(d2 -> {
                        if (!applied.get()) applyOut.delete();
                    });
                });
            } catch (Exception e) {
                if (tmpOut != null) tmpOut.delete();
                if (!pm.isCancelling()) {
                    context.uiHandler().post(() -> new ErrorUtil((android.app.Activity) context.context()).showError(e));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void runDexStringDecrypt(File dexFile, File zipFileOrNull, String customSig) {
        ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), true)
                .setOperation(R.string.loading)
                .setText(context.context().getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File tmpOut = null;
            try {
                tmpOut = File.createTempFile("dexdec", ".dex", context.context().getCacheDir());
                int count = DexStringDecryptor.decryptDexStrings(dexFile, tmpOut, customSig);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                    tmpOut.delete();
                    return;
                }
                if (count == 0) {
                    tmpOut.delete();
                    context.uiHandler().post(() -> feedback(context.context().getString(R.string.dex_no_strings_decrypted)));
                    return;
                }
                final File finalTmp = tmpOut;
                context.uiHandler().post(() -> showDialog(BaseDialog.builder(context.context())
                        .setMessage(context.context().getString(R.string.dex_decrypted_n, count, dexFile.getName()))
                        .setPositiveButton(context.context().getString(R.string.apply), (d2, w2) -> applyDexStringReplace(dexFile, zipFileOrNull, finalTmp))
                        .setNegativeButton(android.R.string.cancel, (d2, w2) -> finalTmp.delete())));
            } catch (Exception e) {
                if (tmpOut != null) tmpOut.delete();
                if (!pm.isCancelling()) {
                    new ErrorUtil((android.app.Activity) context.context()).showError(e);
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void mergeDexOption(File dexFile, File zipFile) {
        ProgressManager pm = new ProgressManager((android.app.Activity) context.context(), true)
                .setOperation(R.string.loading)
                .setText(context.context().getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File tmpDir = null;
            File outDir = null;
            List<File> generated = null;
            try {
                if (zipFile != null) {
                    tmpDir = new File(context.context().getCacheDir(), "dexmerge" + UUID.randomUUID());
                    tmpDir.mkdirs();
                    List<File> inputs = new ArrayList<>();
                    try (ZipFile zf = new ZipFile(zipFile)) {
                        List<String> names = new ArrayList<>();
                        for (FileHeader fh : zf.getFileHeaders()) {
                            pm.control().checkpoint();
                            String n = fh.getFileName();
                            if (n != null && n.matches("classes(\\d*)\\.dex")) {
                                names.add(n);
                            }
                        }
                        Collections.sort(names, (a, b) -> Integer.compare(dexNameNumber(a), dexNameNumber(b)));
                        if (names.size() > 20) {
                            names = names.subList(0, 20);
                        }
                        if (names.size() < 2) {
                            context.uiHandler().post(() -> feedback(context.context().getString(R.string.fo_need_dex)));
                            return;
                        }
                        for (String n : names) {
                            pm.control().checkpoint();
                            File out0 = new File(tmpDir, n);
                            try (InputStream is = zf.getInputStream(zf.getFileHeader(n))) {
                                FileUtils.copyFile(is, out0);
                            }
                            inputs.add(out0);
                        }
                    }
                    pm.control().checkpoint();
                    int api = detectDexApi(inputs.get(0));
                    outDir = new File(context.context().getCacheDir(), "dexmergeout" + UUID.randomUUID());
                    outDir.mkdirs();
                    File merged = new File(outDir, "classes_merged.dex");
                    generated = DexMergeUtil.mergeDexFiles(inputs, merged, api);
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                        FileUtils.deleteTree(outDir, null);
                        return;
                    }
                    final File first = generated.get(0);
                    context.uiHandler().post(() -> context.handleModifiedFileResult(Uri.fromFile(first)));
                } else {
                    pm.control().checkpoint();
                    File dir = dexFile.getParentFile();
                    File[] found = dir.listFiles((d, name) -> name.matches("classes(\\d*)\\.dex"));
                    List<File> inputs = new ArrayList<>();
                    if (found != null) {
                        Arrays.sort(found, (a, b) -> Integer.compare(dexNameNumber(a.getName()), dexNameNumber(b.getName())));
                        for (int i = 0; i < found.length && inputs.size() < 20; i++) {
                            inputs.add(found[i]);
                        }
                    }
                    if (inputs.size() < 2) {
                        context.uiHandler().post(() -> feedback(context.context().getString(R.string.dex_need_two_to_merge)));
                        return;
                    }
                    pm.control().checkpoint();
                    int api = detectDexApi(inputs.get(0));
                    File merged = FileUtils.getUnusedFile(new File(dir, "classes_merged.dex"));
                    generated = DexMergeUtil.mergeDexFiles(inputs, merged, api);
                    if (pm.isCancelling() || Thread.currentThread().isInterrupted()) {
                        for (File g : generated) g.delete();
                        return;
                    }
                    final List<File> finalGenerated = generated;
                    context.uiHandler().post(() -> {
                        String msg = finalGenerated.size() > 1
                                ? context.context().getString(R.string.fo_merged_n, inputs.size()) + " (" + finalGenerated.size() + " DEX)"
                                : context.context().getString(R.string.fo_merged_n, inputs.size());
                        feedback(msg);
                        context.loadFolderInPane(dir, pane1);
                    });
                }
            } catch (TransferCancelledException ignored) {
                if (outDir != null) FileUtils.deleteTree(outDir, null);
            } catch (Exception e) {
                if (pm.isCancelling()) {
                    if (outDir != null) FileUtils.deleteTree(outDir, null);
                } else {
                    new ErrorUtil((android.app.Activity) context.context()).showError(e);
                }
            } finally {
                if (tmpDir != null) FileUtils.deleteTree(tmpDir, null);
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private int detectDexApi(File dexFile) {
        try (FileInputStream fis = new FileInputStream(dexFile)) {
            byte[] magic = new byte[8];
            int read = 0;
            while (read < 8) {
                int n = fis.read(magic, read, 8 - read);
                if (n < 0) {
                    break;
                }
                read += n;
            }
            if (read >= 7) {
                int version = HeaderItem.getVersion(magic, 0);
                int api = VersionMap.mapDexVersionToApi(version);
                if (api > 0) {
                    return api;
                }
            }
        } catch (Exception ignored) {
        }
        return 28;
    }

    private static boolean isSplitBundleArchive(File archive) {
        if (archive == null) return false;
        String lower = archive.getName().toLowerCase(Locale.ROOT);
        return lower.endsWith(".apks") || lower.endsWith(".xapk")
                || lower.endsWith(".apkm") || lower.endsWith(".aspk");
    }

    private static boolean isExplicitBaseApkName(String lowerSimpleName) {
        return "base.apk".equals(lowerSimpleName)
                || "base-master.apk".equals(lowerSimpleName)
                || "base_master.apk".equals(lowerSimpleName)
                || "master.apk".equals(lowerSimpleName)
                || "main.apk".equals(lowerSimpleName)
                || "standalone.apk".equals(lowerSimpleName);
    }

    private static boolean isExplicitSplitApkName(String lowerSimpleName) {
        return lowerSimpleName.startsWith("split_")
                || lowerSimpleName.startsWith("split.")
                || lowerSimpleName.startsWith("split-")
                || lowerSimpleName.startsWith("config.")
                || lowerSimpleName.startsWith("config_")
                || lowerSimpleName.startsWith("config-")
                || lowerSimpleName.startsWith("base-")
                || lowerSimpleName.startsWith("base_")
                || lowerSimpleName.contains(".config.")
                || lowerSimpleName.contains("-config.")
                || lowerSimpleName.contains("_config.");
    }

    private static boolean bundleContainsExplicitBaseApk(File outerArchive) {
        try (ZipFile zf = new ZipFile(outerArchive)) {
            List<FileHeader> headers = zf.getFileHeaders();
            if (headers == null) return false;
            for (FileHeader fh : headers) {
                if (fh == null || fh.isDirectory() || fh.getFileName() == null) continue;
                String simple = new File(fh.getFileName()).getName().toLowerCase(Locale.ROOT);
                if (isExplicitBaseApkName(simple)) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static boolean hasManifestSplitAttribute(File apkFile) {
        try (ZipFile zf = new ZipFile(apkFile)) {
            FileHeader fh = zf.getFileHeader("AndroidManifest.xml");
            if (fh == null) return false;
            try (InputStream is = zf.getInputStream(fh)) {
                List<XMLEntry> entries = new aXMLDecoder(is).decode();
                if (entries == null) return false;
                for (XMLEntry entry : entries) {
                    if (entry == null) continue;
                    String rawTag = entry.getTag();
                    if (rawTag == null) continue;
                    String trimmed = rawTag.trim();
                    if ("=\"".equals(entry.getMiddleTag())) {
                        if (("split".equals(trimmed) || "android:split".equals(trimmed))
                                && !TextUtils.isEmpty(entry.getValue())) {
                            return true;
                        }
                        continue;
                    }
                    if ("<application".equals(trimmed) || "<application>".equals(trimmed)
                            || "<application/>".equals(trimmed) || trimmed.startsWith("<application ")) {
                        break;
                    }
                    if (trimmed.startsWith("<manifest ")
                            && (trimmed.contains(" split=\"") || trimmed.contains(" android:split=\""))) {
                        return true;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static boolean isNonBaseSplitApkInBundle(Context ctx, File outerArchive, String entryName, File stagedApk) {
        if (!isSplitBundleArchive(outerArchive) || entryName == null) return false;
        String lowerSimple = new File(entryName).getName().toLowerCase(Locale.ROOT);
        if (!lowerSimple.endsWith(".apk") || !ArchiveBrowseUtil.isBrowsable(stagedApk)) return false;
        if (isExplicitBaseApkName(lowerSimple)) return false;
        if (isExplicitSplitApkName(lowerSimple)) return true;
        if (bundleContainsExplicitBaseApk(outerArchive)) return true;
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageArchiveInfo(stagedApk.getPath(), 0);
            if (pi == null || pi.applicationInfo == null) return true;
        } catch (Exception ignored) {
            return true;
        }
        return hasManifestSplitAttribute(stagedApk);
    }

    private int dexNameNumber(String name) {
        if ("classes.dex".equals(name)) {
            return 1;
        }
        try {
            return Integer.parseInt(name.substring(7, name.length() - 4));
        } catch (Exception e) {
            return Integer.MAX_VALUE;
        }
    }
}