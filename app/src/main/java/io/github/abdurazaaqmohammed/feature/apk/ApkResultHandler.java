package io.github.abdurazaaqmohammed.feature.apk;


import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.DexWorkspaceStore;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.feature.apk.ApkIconHelper;
import io.github.abdurazaaqmohammed.re.apk.ApkSignaturePreserver;
import io.github.abdurazaaqmohammed.re.apk.SignWrapper;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import androidx.appcompat.app.AlertDialog;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBackupUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingCommitter;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.IncrementalZipUpdater;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.CompressionMethod;
import net.lingala.zip4j.model.enums.EncryptionMethod;



import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.concurrent.Future;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Re-injects editor-modified files back into the open APK/ZIP.
 * Extracted from MainActivity.handleModifiedFileResult.
 */
public class ApkResultHandler {

    private static final String TAG = "MPM-ArchiveSave";

    private final MainActivity activity;

    public ApkResultHandler(MainActivity activity) {
        this.activity = activity;
    }

    private void feedback(CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(activity.getString(resId));
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    public void handleModifiedFileResult(Uri uri) {
        handleModifiedFileResult(uri, null, null);
    }

    public void handleModifiedFileResult(Uri uri, String entryPath, String zipFileExtra) {
        File output = uri == null || uri.getPath() == null ? null : new File(uri.getPath());
        DexWorkspaceStore.Lease resultLease = DexWorkspaceStore.takeResult(output);
        try {
            offerModifiedFileResult(uri, entryPath, zipFileExtra, resultLease);
        } catch (RuntimeException e) {
            resultLease.close();
            throw e;
        }
    }

    private void offerModifiedFileResult(Uri uri, String entryPath, String zipFileExtra,
                                         DexWorkspaceStore.Lease resultLease) {
        boolean pane1 = activity.lastPaneSelected == 1;
        String path = uri == null ? null : uri.getPath();
        File resolvedZip = null;
        if (zipFileExtra != null && !zipFileExtra.isEmpty()) {
            File zp = new File(zipFileExtra);
            if (zp.isFile()) resolvedZip = zp;
        }
        if (resolvedZip == null) resolvedZip = pane1 ? activity.pane1Folder : activity.pane2Folder;
        final File zipFile = resolvedZip;
        if (path == null) {
            Log.w(TAG, "modified file result without a path; nothing to offer");
            resultLease.close();
            return;
        }
        boolean inAppPrivateDir = DexWorkspaceStore.workspaceFor(new File(path)) != null
                || path.startsWith(activity.getCacheDir().getPath());
        try {
            inAppPrivateDir = inAppPrivateDir || path.startsWith(activity.getFilesDir().getPath());
        } catch (Exception ignored) {
        }
        if (!inAppPrivateDir) {
            // A real file edited in place: the archive never owned it.
            Log.d(TAG, "not a staged file, no archive prompt: " + path);
            resultLease.close();
            return;
        }
        if (zipFile == null || !zipFile.isFile()) {
            Log.w(TAG, "no archive to write back to for " + path
                    + " (zip=" + (zipFile == null ? "null" : zipFile.getAbsolutePath()) + ")");
            feedback(R.string.archive_no_longer_open);
            resultLease.close();
            return;
        }
        // Save-back rewrites the archive in place, which only zip-family
        // containers support; browsing a 7z/rar/tar is read-only.
        if (!ArchiveBrowseUtil.isZipLike(zipFile)) {
            Log.w(TAG, "archive is not writable in place: " + zipFile.getAbsolutePath());
            feedback(R.string.archive_not_editable);
            resultLease.close();
            return;
        }
        String entryName = (entryPath != null && !entryPath.isEmpty()) ? entryPath : null;
        String modifiedFileName = entryName != null
                ? entryName.substring(entryName.lastIndexOf("/") + 1)
                : path.substring(path.lastIndexOf("/") + 1);
        if (ArchiveStagingStore.shouldStage(activity, zipFile)) {
            stageModifiedFileResult(zipFile, path, entryName, modifiedFileName, pane1, resultLease);
            return;
        }
        Log.d(TAG, "offering archive update: " + path + " -> " + zipFile.getName()
                + " entry=" + entryPath);
                    SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(activity);
                    MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
                    android.content.Context dialogContext = builder.getContext();
                    LinearLayout ll = (LinearLayout) LayoutInflater.from(dialogContext).inflate(R.layout.item_modified_dialog, null);
                    String zipFileName = zipFile.getName();
                    boolean isApk = ApkIconHelper.isApkArchiveName(zipFileName);
                    ll.<TextView>findViewById(R.id.modifiedText).setText(activity.rss.getString(R.string.file_modified_x, modifiedFileName, (isApk ? "APK" : "ZIP")));
                    CheckBox autosign = ll.findViewById(R.id.autosign);
                    boolean[] sign = new boolean[1];
                    // Signing only makes sense for an APK. Plain ZIPs were offered
                    // the sign prompt and then silently ignored it, so hide the
                    // option entirely instead of asking a question with no answer.
                    sign[0] = isApk && settings.getBoolean("autosign", true);
                    autosign.setChecked(sign[0]);
                    View signRow = ll.findViewById(R.id.autosign);
                    View signSettingsRow = ll.findViewById(R.id.sign_settings);
                    if (!isApk && signRow.getParent() instanceof View) {
                        ((View) signRow.getParent()).setVisibility(View.GONE);
                    } else {
                        signRow.setVisibility(View.VISIBLE);
                        signSettingsRow.setVisibility(View.VISIBLE);
                    }
                    autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
                    signSettingsRow.setOnClickListener(activity.uiHelper.showSignSettingsDialog());
                    applyDialogChrome(DialogUtil.showHorizontal(builder
                        .setTitle(activity.getString(R.string.file_modified))
                        .setView(ll)
                        .setPositiveButton(activity.getString(R.string.yes), (dialog, which) -> {
                            dialog.dismiss();
                            SignWrapper[] wrapper = new SignWrapper[1];
                            Runnable doWork = () -> {
                                if (!zipFile.isFile() || !new File(path).isFile()) {
                                    feedback(R.string.file_no_longer_available);
                                    resultLease.close();
                                    return;
                                }
                                ProgressManager pm = new ProgressManager(activity, false)
                                        .setCancellable(true)
                                        .setProgress(0, 100)
                                        .setFile(modifiedFileName)
                                        .show();
                                pm.setText(activity.rss.getString(R.string.adding, modifiedFileName));
                                Future<?> future = AppExecutors.io().submit(() -> {
                                    try (DexWorkspaceStore.Lease writeLease = DexWorkspaceStore.retain(new File(path))) {
                                    pm.control().checkpoint();
                                    pm.setProgress(15, 100);
                                    List<String> addedNames = new ArrayList<>();
                                    byte[] preservedSigBlock = isApk ? ApkSignaturePreserver.extractSigningBlock(zipFile) : null;
                                    char[] cachedPassword = ArchiveBrowseUtil.getCachedPassword(zipFile);
                                    try (ZipFile zf = ZipCompat.openZip(zipFile, cachedPassword)) {
                                        pm.control().checkpoint();
                                        if (modifiedFileName.startsWith("classes") && modifiedFileName.endsWith(".dex")) {
                                            File modifiedFile = new File(path);
                                            File folder = modifiedFile.getParentFile();
                                            File[] dexFiles = folder == null ? null : folder.listFiles((dir, name1) -> name1.endsWith(".dex"));
                                            if (dexFiles == null || dexFiles.length == 0) throw new IOException("No dex files found");
                                            boolean changed = false;
                                            for (File dexFile : dexFiles) {
                                                pm.control().checkpoint();
                                                if (ArchiveBackupUtil.isEntryChanged(zf, dexFile.getName(), dexFile)) changed = true;
                                            }
                                            if (!changed) {
                                                // Nothing actually differs, so leave the
                                                // archive (and its backup) untouched.
                                                activity.handler.post(() -> feedback(R.string.archive_unchanged));
                                                return;
                                            }
                                            pm.control().checkpoint();
                                            pm.setProgress(35, 100);
                                            if (UiPrefs.genBackup(activity)) FileUtils.backupOnce(zipFile);
                                            for (File dexFile : dexFiles) {
                                                addedNames.add(dexFile.getName());
                                            }
                                            Map<String, File> additions = new LinkedHashMap<>();
                                            for (File dexFile : dexFiles) additions.put(dexFile.getName(), dexFile);
                                            if (!tryIncrementalArchiveUpdate(zipFile, zf, additions)) {
                                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                                                    updateArchiveLegacy(zipFile, additions);
                                                } else {
                                                    zf.addFiles(Arrays.asList(dexFiles));
                                                }
                                            }
                                        } else {
                                            File replacement = new File(path);
                                            String targetEntry = entryName != null ? entryName : modifiedFileName;
                                            pm.control().checkpoint();
                                            if (!ArchiveBackupUtil.isEntryChanged(zf, targetEntry, replacement)) {
                                                activity.handler.post(() -> feedback(R.string.archive_unchanged));
                                                return;
                                            }
                                            pm.control().checkpoint();
                                            pm.setProgress(35, 100);
                                            if (UiPrefs.genBackup(activity)) FileUtils.backupOnce(zipFile);
                                            addedNames.add(modifiedFileName);
                                            String target = entryName != null ? entryName : modifiedFileName;
                                            Map<String, File> additions = new LinkedHashMap<>();
                                            additions.put(target, new File(path));
                                            if (!tryIncrementalArchiveUpdate(zipFile, zf, additions)) {
                                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                                                    updateArchiveLegacy(zipFile, additions);
                                                } else {
                                                    ZipParameters zp = new ZipParameters();
                                                    FileHeader origHeader = zf.getFileHeader(targetEntry);
                                                    boolean store;
                                                    if (origHeader != null) {
                                                        store = origHeader.getCompressionMethod() == CompressionMethod.STORE;
                                                    } else {
                                                        store = modifiedFileName.equals("AndroidManifest.xml") || modifiedFileName.equals("resources.arsc");
                                                    }
                                                    zp.setCompressionMethod(store ? CompressionMethod.STORE : CompressionMethod.DEFLATE);
                                                    if (!store) {
                                                        zp.setCompressionLevel(CompressionLevel.ULTRA);
                                                    }
                                                    if (cachedPassword != null && cachedPassword.length > 0
                                                            && ((origHeader != null && origHeader.isEncrypted()) || zf.isEncrypted())) {
                                                        zp.setEncryptFiles(true);
                                                        EncryptionMethod em = origHeader != null ? origHeader.getEncryptionMethod() : EncryptionMethod.AES;
                                                        zp.setEncryptionMethod(em != null && em != EncryptionMethod.NONE ? em : EncryptionMethod.AES);
                                                    }
                                                    if (entryName != null) zp.setFileNameInZip(entryName);
                                                    zf.addFile(path, zp);
                                                }
                                            }
                                        }
                                    } catch (Exception e) {
                                        if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                                            activity.handler.post(() -> feedback(R.string.cancelled));
                                            return;
                                        }
                                        new ErrorUtil(activity).showError(e);
                                        return;
                                    }
                                    try {
                                        pm.control().checkpoint();
                                        pm.setProgress(sign[0] ? 65 : 100, 100);
                                        if (sign[0]) {
                                            wrapper[0].signApk(zipFile, pm, 65, 100);
                                        } else if (preservedSigBlock != null) {
                                            ApkSignaturePreserver.injectSigningBlock(zipFile, preservedSigBlock);
                                        }
                                        activity.handler.post(() -> {
                                            try {
                                                RecyclerView.Adapter a = activity.getCurrentPane().getAdapter();
                                                String zipPath = a instanceof MainFilesArrayAdapter
                                                        ? ((MainFilesArrayAdapter) a).currentZipPath : "";
                                                activity.loadZipFolderInPane(zipFile, zipPath, pane1, false);
                                            } catch (Exception ex) {
                                                new ErrorUtil(activity).showError(ex);
                                            }
                                        });
                                        activity.handler.post(() -> {
                                            for (String n : addedNames) activity.flashPaneItem(pane1, n);
                                        });
                                        activity.handler.post(() -> chainUpdateOuter(zipFile, wrapper, sign[0], pane1, 0));
                                    } catch (Exception e) {
                                        if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                                            new ErrorUtil(activity).showError(e);
                                        }
                                    }
                                    } finally {
                                        pm.onFinished();
                                        pm.dismiss();
                                        resultLease.close();
                                    }
                                });
                                pm.bindFuture(future);
                            };
                            if (sign[0]) SignWrapper.requireAuth(activity, sw -> {
                                wrapper[0] = sw;
                                doWork.run();
                            }, resultLease::close); else doWork.run();
                        }).setNegativeButton(activity.rss.getString(android.R.string.cancel), (dialog, which) -> resultLease.close())
                        .setOnCancelListener(dialog -> resultLease.close())));
    }

    private void stageModifiedFileResult(
            File zipFile,
            String path,
            @Nullable String entryName,
            String modifiedFileName,
            boolean pane1,
            DexWorkspaceStore.Lease resultLease) {
        AppExecutors.io().execute(() -> {
            try (DexWorkspaceStore.Lease writeLease = DexWorkspaceStore.retain(new File(path))) {
                File replacement = new File(path);
                if (!zipFile.isFile() || !replacement.isFile()) {
                    activity.handler.post(() -> feedback(R.string.file_no_longer_available));
                    return;
                }
                MainActivity.ArchiveParent parent = activity.archiveParentOf(zipFile.getAbsolutePath());
                ArchiveStagingSession session = ArchiveStagingStore.getOrCreateSession(
                        activity.getCacheDir(),
                        zipFile,
                        parent != null && parent.outerZip() != null ? parent.outerZip().getAbsolutePath() : null,
                        parent != null ? parent.entryPath() : null);
                char[] cachedPassword = ArchiveBrowseUtil.getCachedPassword(zipFile);
                List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(zipFile, cachedPassword);

                List<String> stagedNames = new ArrayList<>();
                try (ZipFile zf = ZipCompat.openZip(zipFile, cachedPassword)) {
                    if (modifiedFileName.startsWith("classes") && modifiedFileName.endsWith(".dex")) {
                        File folder = replacement.getParentFile();
                        File[] dexFiles = folder == null ? null : folder.listFiles((dir, name1) -> name1.endsWith(".dex"));
                        if (dexFiles == null || dexFiles.length == 0) {
                            throw new IOException("No dex files found");
                        }
                        for (File dexFile : dexFiles) {
                            String dexName = dexFile.getName();
                            if (isEntryEffectiveChanged(session, baseEntries, zf, dexName, dexFile)) {
                                session.stageUpsertFile(dexName, dexFile, hasBaseEntry(baseEntries, dexName), null);
                                stagedNames.add(dexName);
                            }
                        }
                    } else {
                        String targetEntry = entryName != null ? entryName : modifiedFileName;
                        if (isEntryEffectiveChanged(session, baseEntries, zf, targetEntry, replacement)) {
                            session.stageUpsertFile(targetEntry, replacement, hasBaseEntry(baseEntries, targetEntry), null);
                            stagedNames.add(modifiedFileName);
                        }
                    }
                }
                if (stagedNames.isEmpty()) {
                    activity.handler.post(() -> feedback(R.string.archive_unchanged));
                    return;
                }
                final int pending = session.pendingCount();
                activity.handler.post(() -> {
                    activity.refreshPanesViewingArchive(zipFile);
                    for (String n : stagedNames) {
                        activity.flashPaneItem(pane1, n);
                    }
                    feedback(activity.getString(R.string.archive_staged_notice, pending));
                });
            } catch (Exception e) {
                activity.handler.post(() -> new ErrorUtil(activity).showError(e));
            } finally {
                resultLease.close();
            }
        });
    }

    private static boolean hasBaseEntry(List<ArchiveBrowseUtil.RawEntry> baseEntries, String targetEntry) {
        String norm = ArchiveStagingSession.normalizePath(targetEntry, false);
        for (ArchiveBrowseUtil.RawEntry re : baseEntries) {
            if (re != null && !re.isDirectory()
                    && ArchiveStagingSession.normalizePath(re.path(), false).equals(norm)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isEntryEffectiveChanged(
            ArchiveStagingSession session,
            List<ArchiveBrowseUtil.RawEntry> baseEntries,
            ZipFile zf,
            String entryPath,
            File candidate) throws IOException {
        ArchiveStagingSession.ResolvedEntry resolved = ArchiveStagingStore.resolveEntry(session, baseEntries, entryPath);
        if (resolved != null && resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile()) {
            return isFileContentDifferent(resolved.stagedPayloadFile(), candidate);
        }
        String basePath = (resolved != null && resolved.originBasePath() != null)
                ? resolved.originBasePath() : entryPath;
        return ArchiveBackupUtil.isEntryChanged(zf, basePath, candidate);
    }

    private static boolean isFileContentDifferent(File a, File b) throws IOException {
        if (a.length() != b.length()) return true;
        return ArchiveBackupUtil.crc32Of(a) != ArchiveBackupUtil.crc32Of(b);
    }

    /**
     * Commits all deferred changes staged for {@code zipFile}, prompting for APK signing
     * when {@code zipFile} is an APK. Runs {@code onCommitted} only if commit succeeds.
     */
    public void commitStagedArchive(File zipFile, boolean pane1, @Nullable Runnable onCommitted) {
        if (zipFile == null) return;
        ArchiveStagingSession session = ArchiveStagingStore.getSession(zipFile);
        if (session == null || session.isEmpty()) {
            activity.updateArchiveSaveButtons();
            if (onCommitted != null) onCommitted.run();
            return;
        }
        if (session.isExternallyModified()) {
            applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(activity)
                    .setTitle(R.string.warning)
                    .setMessage(activity.getString(R.string.archive_externally_modified, zipFile.getName()))
                    .setPositiveButton(android.R.string.ok, (d, w) -> promptSigningAndCommit(session, pane1, onCommitted))
                    .setNegativeButton(android.R.string.cancel, null)));
            return;
        }
        promptSigningAndCommit(session, pane1, onCommitted);
    }

    private void promptSigningAndCommit(
            ArchiveStagingSession session,
            boolean pane1,
            @Nullable Runnable onCommitted) {
        File zipFile = session.archiveFile();
        boolean isApk = ApkIconHelper.isApkArchiveName(zipFile.getName());
        if (!isApk) {
            executeStagedCommit(session, false, null, pane1, onCommitted);
            return;
        }
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(activity);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout ll = (LinearLayout) LayoutInflater.from(dialogContext).inflate(R.layout.item_modified_dialog, null);
        ll.<TextView>findViewById(R.id.modifiedText).setText(
                activity.getString(R.string.archive_save_apk_message, session.pendingCount(), zipFile.getName()));
        CheckBox autosign = ll.findViewById(R.id.autosign);
        boolean[] sign = {settings.getBoolean("autosign", true)};
        autosign.setChecked(sign[0]);
        View signSettingsRow = ll.findViewById(R.id.sign_settings);
        autosign.setVisibility(View.VISIBLE);
        signSettingsRow.setVisibility(View.VISIBLE);
        autosign.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.edit().putBoolean("autosign", sign[0] = isChecked).apply());
        signSettingsRow.setOnClickListener(activity.uiHelper.showSignSettingsDialog());
        applyDialogChrome(DialogUtil.showHorizontal(builder
                .setTitle(R.string.save_archive_changes)
                .setView(ll)
                .setPositiveButton(R.string.archive_exit_save, (dialog, which) -> {
                    dialog.dismiss();
                    if (sign[0]) {
                        SignWrapper.requireAuth(activity, sw ->
                                executeStagedCommit(session, true, sw, pane1, onCommitted), null);
                    } else {
                        executeStagedCommit(session, false, null, pane1, onCommitted);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)));
    }

    private void executeStagedCommit(
            ArchiveStagingSession session,
            boolean sign,
            @Nullable SignWrapper signer,
            boolean pane1,
            @Nullable Runnable onCommitted) {
        File zipFile = session.archiveFile();
        int count = session.pendingCount();
        ProgressManager pm = new ProgressManager(activity, false)
                .setCancellable(true)
                .setProgress(0, 100)
                .setFile(zipFile.getName())
                .show();
        pm.setText(activity.getString(R.string.archive_saving_changes, count, zipFile.getName()));
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                boolean isApk = ApkIconHelper.isApkArchiveName(zipFile.getName());
                byte[] preservedSigBlock = (isApk && !sign)
                        ? ApkSignaturePreserver.extractSigningBlock(zipFile) : null;
                MainActivity.ArchiveParent outerParent = activity.archiveParentOf(zipFile.getAbsolutePath());
                if (outerParent == null && session.outerArchivePath() != null && session.outerEntryPath() != null) {
                    File outer = new File(session.outerArchivePath());
                    outerParent = new MainActivity.ArchiveParent(outer, session.outerEntryPath());
                    activity.noteArchiveParent(zipFile, outer, session.outerEntryPath());
                }
                final ArchiveStagingCommitter.Result[] resultHolder = new ArchiveStagingCommitter.Result[1];
                final boolean[] signedNow = {false};
                ArchivePasswordPrompt.runWithPassword(activity, zipFile, true, pm::dismiss, password -> {
                    pm.control().checkpoint();
                    pm.setProgress(20, 100);
                    ArchiveStagingCommitter.Result res = ArchiveStagingCommitter.commit(
                            session, password, UiPrefs.genBackup(activity));
                    resultHolder[0] = res;
                    if (res == ArchiveStagingCommitter.Result.SAVED) {
                        pm.control().checkpoint();
                        pm.setProgress(sign ? 65 : 100, 100);
                        if (isApk && sign && signer != null) {
                            signer.signApk(zipFile, pm, 65, 100);
                            signedNow[0] = true;
                        } else if (isApk && preservedSigBlock != null) {
                            ApkSignaturePreserver.injectSigningBlock(zipFile, preservedSigBlock);
                        }
                        ArchiveBrowseUtil.invalidateCache(zipFile);
                        ArchiveBrowseUtil.putCachedPassword(zipFile, password);
                    } else {
                        pm.setProgress(100, 100);
                    }
                });

                ArchiveStagingStore.discard(zipFile);

                File stagedOuterZip = null;
                MainActivity.ArchiveParent promptOuter = null;
                if (resultHolder[0] == ArchiveStagingCommitter.Result.SAVED
                        && outerParent != null
                        && outerParent.outerZip() != null
                        && outerParent.outerZip().isFile()
                        && outerParent.entryPath() != null) {
                    File outerZip = outerParent.outerZip();
                    if (ArchiveStagingStore.shouldStage(activity, outerZip)) {
                        MainActivity.ArchiveParent grandParent = activity.archiveParentOf(outerZip.getAbsolutePath());
                        ArchiveStagingSession outerSession = ArchiveStagingStore.getOrCreateSession(
                                activity.getCacheDir(),
                                outerZip,
                                grandParent != null && grandParent.outerZip() != null
                                        ? grandParent.outerZip().getAbsolutePath() : null,
                                grandParent != null ? grandParent.entryPath() : null);
                        outerSession.stageUpsertFile(outerParent.entryPath(), zipFile, true, null);
                        stagedOuterZip = outerZip;
                    } else {
                        promptOuter = outerParent;
                    }
                }

                final ArchiveStagingCommitter.Result finalRes = resultHolder[0];
                final File finalStagedOuterZip = stagedOuterZip;
                final MainActivity.ArchiveParent finalPromptOuter = promptOuter;
                activity.handler.post(() -> {
                    activity.refreshPanesViewingArchive(zipFile);
                    if (finalRes == ArchiveStagingCommitter.Result.UNCHANGED) {
                        feedback(R.string.archive_unchanged);
                    } else if (finalStagedOuterZip != null) {
                        activity.refreshPanesViewingArchive(finalStagedOuterZip);
                        feedback(activity.getString(
                                R.string.archive_nested_staged, zipFile.getName(), finalStagedOuterZip.getName()));
                    } else {
                        feedback(activity.getString(
                                R.string.archive_changes_saved, zipFile.getName()));
                    }
                    if (onCommitted != null) {
                        onCommitted.run();
                    } else if (finalPromptOuter != null) {
                        chainUpdateOuter(zipFile, new SignWrapper[]{signer}, signedNow[0], pane1, 0);
                    }
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    activity.handler.post(() -> feedback(R.string.cancelled));
                    return;
                }
                activity.handler.post(() -> new ErrorUtil(activity).showError(e));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    public void offerOuterUpdate(File innerZip, boolean pane1) {
        if (innerZip == null) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            activity.handler.post(() -> offerOuterUpdate(innerZip, pane1));
            return;
        }
        boolean sign = false;
        try {
            sign = PreferenceManager.getDefaultSharedPreferences(activity)
                    .getBoolean("autosign", true);
        } catch (Exception ignored) {
        }
        chainUpdateOuter(innerZip, new SignWrapper[1], sign, pane1, 0);
    }

    private void chainUpdateOuter(File innerZip, SignWrapper[] wrapper, boolean sign, boolean pane1, int depth) {
        if (depth > 5 || innerZip == null) return;
        MainActivity.ArchiveParent parent;
        try {
            parent = activity.archiveParentOf(innerZip.getAbsolutePath());
        } catch (Exception e) {
            return;
        }
        if (parent == null || parent.outerZip() == null || parent.entryPath() == null) return;
        if (!parent.outerZip().isFile() || !innerZip.isFile()) return;
        String innerName = innerZip.getName();
        String outerName = parent.outerZip().getName();
        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(activity.getString(R.string.add_to_outer_title))
                .setMessage(activity.getString(R.string.add_to_outer_msg, innerName, outerName))
                .setPositiveButton(activity.getString(R.string.yes), (d, w) -> {
                    try {
                        d.dismiss();
                    } catch (Exception ignored) {}
                    boolean outerApk = ApkIconHelper.isApkArchiveName(parent.outerZip().getName());
                    Runnable apply = () -> {
                        ProgressManager pm = new ProgressManager(activity, false)
                                .setCancellable(true)
                                .setProgress(0, 100)
                                .setFile(outerName)
                                .show();
                        pm.setText(activity.rss.getString(R.string.adding, innerName));
                        Future<?> future = AppExecutors.io().submit(() -> {
                            try {
                                pm.control().checkpoint();
                                boolean[] changed = {false};
                                // Nested extraction caches the password on the outer
                                // archive, independently of the inner archive's key.
                                ArchivePasswordPrompt.runWithPassword(activity, parent.outerZip(), false, pm::dismiss, password -> {
                                    pm.control().checkpoint();
                                    pm.setProgress(25, 100);
                                    try (ZipFile zf = ZipCompat.openZip(parent.outerZip(), password)) {
                                        FileHeader original = zf.getFileHeader(parent.entryPath());
                                        if (original != null) {
                                            // Read this entry with the cached key before
                                            // any mutation. The CRC helper hides read
                                            // errors, and a sibling may use another key.
                                            CRC32 stored = new CRC32();
                                            try (InputStream input = ZipCompat.openEntry(parent.outerZip(), parent.entryPath(), password)) {
                                                byte[] buffer = new byte[16384];
                                                int count;
                                                while ((count = input.read(buffer)) != -1) {
                                                    pm.control().checkpoint();
                                                    stored.update(buffer, 0, count);
                                                }
                                            }
                                            // Unchanged bytes must not rewrite or re-sign.
                                            if (stored.getValue() == ArchiveBackupUtil.crc32Of(innerZip)) return;
                                        }
                                        pm.control().checkpoint();
                                        pm.setProgress(50, 100);
                                        ZipParameters zp = new ZipParameters();
                                        zp.setFileNameInZip(parent.entryPath());
                                        if (original != null) {
                                            // AES stores the real compression method in
                                            // its extra record (the header method is 99).
                                            zp.setCompressionMethod(original.getAesExtraDataRecord() != null
                                                    ? original.getAesExtraDataRecord().getCompressionMethod()
                                                    : original.getCompressionMethod());
                                            zp.setEncryptFiles(original.isEncrypted());
                                            if (original.isEncrypted()) {
                                                zp.setEncryptionMethod(original.getEncryptionMethod());
                                                if (original.getAesExtraDataRecord() != null) {
                                                    zp.setAesKeyStrength(original.getAesExtraDataRecord().getAesKeyStrength());
                                                    zp.setAesVersion(original.getAesExtraDataRecord().getAesVersion());
                                                }
                                            }
                                        }
                                        if (UiPrefs.genBackup(activity)) FileUtils.backupOnce(parent.outerZip());
                                        zf.addFile(innerZip, zp);
                                    }
                                    pm.control().checkpoint();
                                    boolean willSignOuter = sign && outerApk && wrapper[0] != null;
                                    pm.setProgress(willSignOuter ? 65 : 100, 100);
                                    if (willSignOuter)
                                        wrapper[0].signApk(parent.outerZip(), pm, 65, 100);
                                    ArchiveBrowseUtil.invalidateCache(parent.outerZip());
                                    ArchiveBrowseUtil.putCachedPassword(parent.outerZip(), password);
                                    changed[0] = true;
                                });
                                activity.handler.post(() -> {
                                    try {
                                        if (changed[0]) feedback(activity.rss.getString(R.string.outer_updated_f, innerName, outerName));
                                    } catch (Exception ignored) {}
                                    chainUpdateOuter(parent.outerZip(), wrapper, sign, pane1, depth + 1);
                                });
                            } catch (Exception e) {
                                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                                    new ErrorUtil(activity).showError(e);
                                }
                            } finally {
                                pm.onFinished();
                                pm.dismiss();
                            }
                        });
                        pm.bindFuture(future);
                    };
                    if (sign && outerApk && wrapper[0] == null) {
                        SignWrapper.requireAuth(activity, sw -> {
                            wrapper[0] = sw;
                            apply.run();
                        });
                    } else apply.run();
                })
                .setNegativeButton(activity.getString(android.R.string.cancel), null)));
    }

    /**
     * Updates an unencrypted classic ZIP/APK in place while copying untouched entries
     * verbatim, avoiding a full decompress/recompress cycle. Returns false when the
     * archive needs zip4j/legacy handling (encryption, ZIP64, duplicate entry names,
     * or unsupported method); {@code isSupported()} is checked before anything is
     * written, and the updater itself aligns stored entries (4 bytes generally,
     * 16KB for stored native libraries) so unsigned and signed outputs are both
     * installable.
     */
    private static boolean tryIncrementalArchiveUpdate(File zipFile, ZipFile zf,
                                                       Map<String, File> additions) throws IOException {
        if (zf.isEncrypted()) return false;
        try {
            IncrementalZipUpdater updater = new IncrementalZipUpdater(zipFile);
            if (!updater.isSupported()) return false;
            for (Map.Entry<String, File> addition : additions.entrySet()) {
                String name = addition.getKey();
                IncrementalZipUpdater.ZipEntryRecord existing =
                        updater.getExistingEntries().get(name);
                // Entries Android requires uncompressed (manifest, resources.arsc)
                // stay stored even if a non-compliant source deflated them; other
                // entries keep their original method, so a stored native library
                // is rewritten stored (and 16KB-aligned by the updater).
                boolean store = ApkZipAlignUtil.mustStore(name)
                        || (existing != null && existing.method == 0);
                updater.addOrReplace(name, addition.getValue(), !store);
            }
            updater.commitTo(zipFile);
            return true;
        } catch (IOException | RuntimeException e) {
            // The incremental writer leaves the original archive in place on failure;
            // let zip4j or the legacy writer take over. If the archive itself is gone
            // there is nothing the fallback could repair, so report the failure.
            if (!zipFile.exists()) throw e;
            return false;
        }
    }

    /**
     * API<26 fallback for {@code ZipFile.addFiles/addFile}: zip4j's write path
     * needs real java.nio and crashes on the desugared NIO there with a
     * PosixFileAttributeView NPE. Rewrites the archive with java.util.zip,
     * preserving entry methods (STORED for resources.arsc/manifest) and
     * copying untouched entries byte-for-byte.
     */
    private static void updateArchiveLegacy(File zipFile, Map<String, File> additions) throws IOException {
        File temp = new File(zipFile.getParentFile(), zipFile.getName() + ".legacy.tmp");
        Map<String, ZipEntry> storedMeta = new HashMap<>();
        try (ZipInputStream in = new ZipInputStream(
                new FileInputStream(zipFile))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                if (entry.getMethod() == ZipEntry.STORED) {
                    storedMeta.put(entry.getName(), entry);
                }
            }
        }
        try (ZipOutputStream out = new ZipOutputStream(
                new FileOutputStream(temp))) {
            out.setLevel(Deflater.BEST_SPEED);
            byte[] buffer = new byte[16384];
            Set<String> replaced = new HashSet<>();
            try (ZipInputStream in = new ZipInputStream(
                    new FileInputStream(zipFile))) {
                ZipEntry entry;
                while ((entry = in.getNextEntry()) != null) {
                    String name = entry.getName();
                    File replacement = additions.get(name);
                    ZipEntry outEntry = new ZipEntry(name);
                    if (entry.isDirectory()) {
                        out.putNextEntry(outEntry);
                        continue;
                    }
                    if (replacement != null) {
                        replaced.add(name);
                        writeEntry(out, outEntry, name, replacement, storedMeta);
                    } else {
                        ZipEntry meta = storedMeta.get(name);
                        if (meta != null) {
                            outEntry.setMethod(ZipEntry.STORED);
                            outEntry.setSize(meta.getSize());
                            outEntry.setCompressedSize(meta.getCompressedSize());
                            outEntry.setCrc(meta.getCrc());
                        }
                        out.putNextEntry(outEntry);
                        int n;
                        while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                    }
                    out.closeEntry();
                }
            }
            for (Map.Entry<String, File> add : additions.entrySet()) {
                if (replaced.contains(add.getKey())) continue;
                ZipEntry outEntry = new ZipEntry(add.getKey());
                writeEntry(out, outEntry, add.getKey(), add.getValue(), storedMeta);
                out.closeEntry();
            }
        }
        if (!zipFile.delete() || !temp.renameTo(zipFile)) {
            org.apache.commons.io.FileUtils.copyFile(temp, zipFile);
            temp.delete();
        }
    }

    private static void writeEntry(ZipOutputStream out, ZipEntry outEntry,
                                   String name, File replacement,
                                   Map<String, ZipEntry> storedMeta) throws IOException {
        boolean store = name.equals("AndroidManifest.xml") || name.equals("resources.arsc");
        if (store) {
            outEntry.setMethod(ZipEntry.STORED);
            long size = replacement.length();
            outEntry.setSize(size);
            outEntry.setCompressedSize(size);
            CRC32 crc = new CRC32();
            try (InputStream is = new FileInputStream(replacement)) {
                byte[] b = new byte[16384];
                int n;
                while ((n = is.read(b)) != -1) crc.update(b, 0, n);
            }
            outEntry.setCrc(crc.getValue());
        } else {
            outEntry.setMethod(ZipEntry.DEFLATED);
        }
        out.putNextEntry(outEntry);
        try (InputStream is = new FileInputStream(replacement)) {
            byte[] b = new byte[16384];
            int n;
            while ((n = is.read(b)) != -1) out.write(b, 0, n);
        }
    }
}
