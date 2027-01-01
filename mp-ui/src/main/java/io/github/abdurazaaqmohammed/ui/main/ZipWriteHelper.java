package io.github.abdurazaaqmohammed.ui.main;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import com.reandroid.apkeditor.Util;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.re.api.ApkSigningApi.SigningKey;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.ui.common.util.CompressionLevelLabels;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveEntryCreation;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.io.ZipTransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.CompressionMethod;
import net.lingala.zip4j.model.enums.EncryptionMethod;

/** Zip write engine: add-to-zip dialogs, zip write flow, and empty entry creation. */
final class ZipWriteHelper {

    private final FileOperationsHelper host;

    ZipWriteHelper(FileOperationsHelper host) {
        this.host = host;
    }
    boolean copyToZip(List items, File zipFile, String currentPath,
                              boolean destinationPane1, boolean createOnly) throws IOException {
        final boolean deferStage = ArchiveStagingStore.shouldStage(host.context, zipFile);
        final boolean isApk = !deferStage && zipFile.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".apk");
        final AppSettingsPrefsPort settings = UiPortsPrefs.appSettingsPrefs();
        final CountDownLatch latch = new CountDownLatch(1);
        final boolean[] proceed = {false};
        final CompressionLevel[] compressionLevel = new CompressionLevel[1];
        final int[] updateMode = {FileOperationsHelper.UPDATE_MODE_REPLACE_ALL};
        final boolean[] autosign = new boolean[1];

        host.dismissActiveProgress();
        host.context.handler.post(() -> {
            if (host.context.isFinishing() || host.context.isDestroyed()) {
                latch.countDown();
                return;
            }
            LinearLayout ll = (LinearLayout) LayoutInflater.from(host.context).inflate(R.layout.dialog_add_to_zip, null);
            ll.<TextView>findViewById(R.id.addToZipText).setText(host.context.rss.getString(R.string.confirm_add_to_zip_f, CopyMoveEntryHelper.summarizeItems(host, items), zipFile.getName()));

            AutoCompleteTextView compressLevelInput = ll.findViewById(R.id.compress_level);
            List<String> compressionLevels = new ArrayList<>();
            for (CompressionLevel cl : CompressionLevel.values()) compressionLevels.add(cl.name());
            List<String> compressionLabels = new ArrayList<>();
            for (String level : compressionLevels) {
                compressionLabels.add(CompressionLevelLabels.label(host.context, level));
            }
            compressLevelInput.setAdapter(new ArrayAdapter<>(host.context, R.layout.dropdownitem, compressionLabels));
            String storedCompressLevel = settings.getString("compressLevel", CompressionLevel.NO_COMPRESSION.name());
            int storedCompressIndex = compressionLevels.indexOf(storedCompressLevel);
            compressLevelInput.setText(compressionLabels.get(storedCompressIndex >= 0 ? storedCompressIndex
                    : compressionLevels.indexOf(CompressionLevel.NO_COMPRESSION.name())), false);
            int[] pickedLevel = {compressionLevels.indexOf(storedCompressLevel) >= 0
                    ? compressionLevels.indexOf(storedCompressLevel)
                    : compressionLevels.indexOf(CompressionLevel.NO_COMPRESSION.name())};
            compressLevelInput.setOnItemClickListener((parent2, view1, position2, id1) -> {
                pickedLevel[0] = position2;
                settings.putString("compressLevel", compressionLevels.get(position2));
            });

            AutoCompleteTextView updateModeInput = ll.findViewById(R.id.update_mode);
            List<String> updateModes = new ArrayList<>(Arrays.asList(
                    host.context.rss.getString(R.string.replace_all),
                    host.context.rss.getString(R.string.update_and_replace),
                    host.context.rss.getString(R.string.skip_all)));
            updateModeInput.setText(updateModes.get(0));
            updateModeInput.setAdapter(new ArrayAdapter<>(host.context, R.layout.dropdownitem, updateModes));
            updateModeInput.setOnItemClickListener((parent2, view1, position2, id1) -> updateMode[0] = position2);

            View signRow = ll.findViewById(R.id.sign_row);
            if (isApk) {
                CheckBox autosignCb = ll.findViewById(R.id.autosign);
                autosignCb.setChecked(autosign[0] = settings.getBoolean("autosign", true));
                autosignCb.setOnCheckedChangeListener((buttonView, isChecked) -> settings.putBoolean("autosign", autosign[0] = isChecked));
                ll.findViewById(R.id.sign_settings).setOnClickListener(host.context.uiHelper.showSignSettingsDialog());
            } else signRow.setVisibility(View.GONE);

            String add = host.context.rss.getString(R.string.add);
            AlertDialog dialog = host.dialogUtil.getDialogBuilder()
                    .setTitle(add)
                    .setView(ll)
                    .setPositiveButton(add, (d, w) -> {
                        // The dropdown shows localized labels; resolve the
                        // token by tracked position instead of parsing the
                        // visible text, which is no longer a valid enum name.
                        String level = (pickedLevel[0] >= 0 && pickedLevel[0] < compressionLevels.size())
                                ? compressionLevels.get(pickedLevel[0])
                                : settings.getString("compressLevel", CompressionLevel.NO_COMPRESSION.name());
                        if (!compressionLevels.contains(level)) {
                            level = CompressionLevel.NO_COMPRESSION.name();
                        }
                        compressionLevel[0] = CompressionLevel.valueOf(level);
                        proceed[0] = true;
                        latch.countDown();
                    })
                    .setNegativeButton(android.R.string.cancel, (d, w) -> latch.countDown())
                    .setOnDismissListener(d -> latch.countDown())
                    .create();
            host.dialogUtil.styleAlertDialog(dialog);
        });
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
        if (!proceed[0]) return false;

        if (deferStage) {
            return host.stageItemsIntoZipSession(items, zipFile, currentPath,
                    compressionLevel[0], updateMode[0], createOnly);
        }

        // Authorize before editing so abandoning APK signing cancels creation
        // without leaving an unsigned change in the original archive.
        SigningKey signer = isApk && autosign[0] ? ZipSignerHelper.requireZipSigner(host) : null;
        try {
            ArchivePasswordPrompt.runWithPassword(host.context, zipFile, true, host::dismissActiveProgress, password -> {
                // Adding a new encrypted entry does not read old payloads.
                // Verify first; otherwise even a wrong cached password can
                // silently create an entry encrypted under a different key.
                ArchiveBrowseUtil.verifyPassword(zipFile, password);
                host.showActiveProgress(host.context.rss.getString(R.string.adding_to, CopyMoveEntryHelper.summarizeItems(host, items), zipFile.getName()));
                ArchiveEntryCreation.Edit edit = working -> {
                    performAddToZip(items, working, currentPath, compressionLevel[0], updateMode[0], password, createOnly);
                    if (signer != null) {
                        ProgressManager pm = host.progress.activeProgress();
                        if (pm != null) {
                            pm.setBytes(0L, 0L);
                            pm.setProgress(0, 100);
                            pm.setText(host.context.rss.getString(R.string.signing, zipFile.getName()));
                        }
                        try {
                            signer.signApk(working, pm, 0, 100);
                        } catch (Exception e) {
                            if (TransferCancelledException.isCancellation(e)) {
                                throw e instanceof RuntimeException re ? re : new TransferCancelledException();
                            }
                            throw new IOException("Could not sign " + zipFile.getName(), e);
                        }
                    }
                };
                if (createOnly) {
                    ArchiveEntryCreation.commit(zipFile, host.uiPrefs().genBackup(), host.transferControl(),
                            FileUtils::backupCopy, edit);
                } else edit.run(zipFile);
                ArchiveBrowseUtil.invalidateCache(zipFile);
                ArchiveBrowseUtil.putCachedPassword(zipFile, password);
            });
        } finally {
            host.finishActiveProgress();
        }
        host.context.handler.post(() -> {
            host.context.loadZipFolderInPane(zipFile, currentPath == null ? "" : currentPath, destinationPane1, false);
            host.context.lifecycleOps.offerOuterUpdate(zipFile, destinationPane1);
        });
        return true;
    }
    private void performAddToZip(List items, File zipFile, String currentPath, CompressionLevel compressionLevel,
                                  int updateMode, char[] destPassword, boolean createOnly) throws IOException {
        ZipParameters zipParameters = new ZipParameters();
        zipParameters.setCompressionLevel(compressionLevel);
        if (compressionLevel == CompressionLevel.NO_COMPRESSION)
            zipParameters.setCompressionMethod(CompressionMethod.STORE);

        String targetDir = TextUtils.isEmpty(currentPath) ? ""
                : currentPath.replace('\\', '/').replaceAll("/+$", "") + "/";

        File bak = new File(zipFile.getParent(), zipFile.getName() + ".bak");
        if (!createOnly && host.uiPrefs().genBackup() && !bak.exists()) FileUtils.backupCopy(zipFile, bak);
        File tempFileDir = null;
        // Lets the dialog pause and stop the work while the archive is written.
        ZipTransferControl zipControl = null;
        // Charset applied so existing entry names decode exactly like the
        // names the user saw while browsing (legacy Chinese zips).
        try (ZipFile sourceZip = ZipCompat.openZip(zipFile, destPassword)) {
            if (destPassword != null && destPassword.length > 0) {
                if (sourceZip.isEncrypted()) {
                    zipParameters.setEncryptFiles(true);
                    zipParameters.setEncryptionMethod(EncryptionMethod.AES);
                }
            }
            zipControl = ZipTransferControl.attach(sourceZip, host.transferControl());
            // Existing entries are keyed by the names the browser showed
            // (per-entry charset decode), so update/replace logic matches what
            // the user sees. Removals are translated back to zip4j's spelling
            // through the local-header offset, which also works for archives
            // where one charset cannot decode every entry (mixed legacy GBK +
            // UTF-8-flagged names).
            Map<String, Long> existingEntries = new LinkedHashMap<>();
            Map<String, String> ourKeyByName = new LinkedHashMap<>();
            for (FileHeader fh : ZipCompat.listHeaders(zipFile)) {
                String name = fh.getFileName().replace('\\', '/');
                existingEntries.put(name, fh.getLastModifiedTime());
                ourKeyByName.put(name, ZipCompat.offsetKey(fh.getDiskNumberStart(), fh.getOffsetLocalHeader()));
            }
            if (createOnly) {
                for (Object item : items) {
                    ArchiveEntryCreation.addStagedEntry(sourceZip, (File) item, currentPath,
                            zipParameters, existingEntries.keySet());
                }
                return;
            }
            Map<String, String> zip4jNameByKey = new LinkedHashMap<>();
            for (FileHeader fh : sourceZip.getFileHeaders()) {
                zip4jNameByKey.put(ZipCompat.offsetKey(fh.getDiskNumberStart(), fh.getOffsetLocalHeader()),
                        fh.getFileName());
            }
            Set<String> toRemove = new LinkedHashSet<>();
            // {file, entryName}; a null entryName marks a directory added under targetDir keeping its own name
            List<Object[]> namedAdds = new ArrayList<>();
            List<File> plainFilesToAdd = new ArrayList<>();
            List<String> emptyFolders = new ArrayList<>();

            if (items.get(0) instanceof File) {
                for (Object itemObj : items) {
                    File f = (File) itemObj;
                    String entryName = targetDir.isEmpty() ? f.getName() : targetDir + f.getName();
                    if (!shouldAdd(entryName, f.lastModified(), existingEntries, updateMode, toRemove)) continue;
                    if (f.isDirectory()) namedAdds.add(new Object[] {f, null});
                    else if (targetDir.isEmpty()) plainFilesToAdd.add(f);
                    else namedAdds.add(new Object[] {f, entryName});
                }
            } else {
                tempFileDir = new File(host.context.getCacheDir(), UUID.randomUUID().toString());
                tempFileDir.mkdirs();
                int counter = 0;
                Map<String, List<ArchiveBrowseUtil.RawEntry>> entriesByArchive = new HashMap<>();
                for (Object itemObj : items) {
                    ZipEntryInfo zipEntry = (ZipEntryInfo) itemObj;
                    File srcArchive = zipEntry.getZipFile();
                    String fullPath = zipEntry.getFullPath();
                    if (srcArchive == null || fullPath == null || "..".equals(zipEntry.getName())) continue;
                    String archiveKey = srcArchive.getAbsolutePath();
                    List<ArchiveBrowseUtil.RawEntry> sourceEntries = entriesByArchive.get(archiveKey);
                    if (sourceEntries == null) {
                        sourceEntries = ArchiveBrowseUtil.listEntries(srcArchive);
                        entriesByArchive.put(archiveKey, sourceEntries);
                    }
                    String dirPath = ZipEntryPathUtils.normalizeEntryPath(fullPath);
                    boolean isDir = zipEntry.isDirectory()
                            || fullPath.endsWith("/")
                            || ZipEntryPathUtils.hasRawDescendant(sourceEntries, dirPath);
                    if (isDir) {
                        if (dirPath.isEmpty()) continue;
                        String dirEntryName = targetDir + zipEntry.getName();
                        Map<String, File> batchTargets = new LinkedHashMap<>();
                        List<Object[]> pendingBatchAdds = new ArrayList<>();
                        for (ArchiveBrowseUtil.RawEntry child : sourceEntries) {
                            if (child.isDirectory()) continue;
                            String childName = ZipEntryPathUtils.normalizeEntryPath(child.path());
                            if (!childName.startsWith(dirPath + "/")) continue;
                            String entryName = dirEntryName + "/" + childName.substring(dirPath.length() + 1);
                            if (!shouldAdd(entryName, child.lastModified(), existingEntries, updateMode, toRemove))
                                continue;
                            File staged = new File(tempFileDir, "entry_" + (counter++));
                            batchTargets.put(child.path(), staged);
                            pendingBatchAdds.add(new Object[]{staged, entryName});
                        }
                        if (batchTargets.isEmpty()) {
                            emptyFolders.add(dirEntryName);
                        } else {
                            ArchivePasswordPrompt.extractEntries(host.context, srcArchive, batchTargets, host.transferListener());
                            namedAdds.addAll(pendingBatchAdds);
                        }
                    } else {
                        long srcMtime = zipEntry.getLastModified();
                        for (ArchiveBrowseUtil.RawEntry re : sourceEntries) {
                            if (ZipEntryPathUtils.normalizeEntryPath(re.path()).equals(dirPath)) {
                                srcMtime = re.lastModified();
                                break;
                            }
                        }
                        String entryName = targetDir + zipEntry.getName();
                        if (!shouldAdd(entryName, srcMtime, existingEntries, updateMode, toRemove)) continue;
                        File staged = new File(tempFileDir, "entry_" + (counter++));
                        ArchivePasswordPrompt.extractEntry(host.context, srcArchive, fullPath, staged);
                        namedAdds.add(new Object[]{staged, entryName});
                    }
                }
            }
            if (!toRemove.isEmpty()) {
                List<String> translatedRemove = new ArrayList<>(toRemove.size());
                for (String name : toRemove) {
                    String key = ourKeyByName.get(name);
                    String zip4jName = key == null ? name
                            : zip4jNameByKey.getOrDefault(key, name);
                    translatedRemove.add(zip4jName);
                }
                sourceZip.removeFiles(translatedRemove);
            }

            if (!plainFilesToAdd.isEmpty()) sourceZip.addFiles(plainFilesToAdd, zipParameters);
            for (Object[] add : namedAdds) {
                // The checkpoint sits between entries, so a pause stops the
                // work here and a cancel unwinds it before the next entry.
                TransferControl control = host.transferControl();
                if (control != null) control.checkpoint();
                File f = (File) add[0];
                ZipParameters params = new ZipParameters(zipParameters);
                if (add[1] == null) {
                    if (!targetDir.isEmpty())
                        params.setRootFolderNameInZip(targetDir.substring(0, targetDir.length() - 1));
                    sourceZip.addFolder(f, params);
                } else {
                    params.setFileNameInZip((String) add[1]);
                    sourceZip.addFile(f, params);
                }
            }
            ZipEntryPathUtils.addEmptyFolders(tempFileDir != null ? tempFileDir : host.context.getCacheDir(), sourceZip, emptyFolders);
        } finally {
            if (zipControl != null) zipControl.detach();
            if (tempFileDir != null) Util.deleteDir(tempFileDir);
        }
    }


    private boolean shouldAdd(String targetName, long sourceModified, Map<String, Long> existingEntries, int updateMode, Set<String> toRemove) {
        Long existingTime = null;
        for (Map.Entry<String, Long> e : existingEntries.entrySet()) {
            if (e.getKey().equals(targetName) || e.getKey().startsWith(targetName + "/")) {
                existingTime = e.getValue();
                break;
            }
        }
        switch (updateMode) {
            case FileOperationsHelper.UPDATE_MODE_SKIP_ALL:
                return existingTime == null;
            case FileOperationsHelper.UPDATE_MODE_UPDATE_AND_REPLACE:
                if (existingTime != null && sourceModified <= existingTime) return false;
                markExistingForRemoval(existingEntries.keySet(), targetName, toRemove);
                return true;
            default:
                markExistingForRemoval(existingEntries.keySet(), targetName, toRemove);
                return true;
        }
    }

    private void markExistingForRemoval(Set<String> existingNames, String targetName, Set<String> toRemove) {
        for (String name : existingNames)
            if (name.equals(targetName) || name.startsWith(targetName + "/")) toRemove.add(name);
    }
    /**
     * Creates an empty file or folder inside the zip-family archive the pane is
     * browsing. Existing names are never overwritten: a numeric suffix is
     * appended when the requested name is taken. The pane reloads after the
     * write so the new entry appears in place.
     */
    public void createArchiveEntry(String rawName, boolean directory) {
        final File zipFile = host.adapter.getUpZipFile();
        final String currentPath = host.adapter.currentZipPath == null ? "" : host.adapter.currentZipPath;
        final String requested = rawName == null ? "" : rawName.trim();
        if (zipFile == null || !zipFile.isFile() || !ArchiveBrowseUtil.isZipLike(zipFile)) {
            host.feedback(R.string.archive_not_editable);
            return;
        }
        if (requested.isEmpty() || ".".equals(requested) || "..".equals(requested)
                || requested.contains("/") || requested.contains("\\") || requested.contains("\0")) {
            host.feedback(R.string.invalid_file_path);
            return;
        }
        AppExecutors.io().execute(() -> {
            File stage = new File(host.context.getCacheDir(), "archive_create_" + UUID.randomUUID());
            try {
                List<String> existing = new ArrayList<>();
                ArchiveStagingSession activeSession = ArchiveStagingStore.getSession(zipFile);
                if (activeSession != null && !activeSession.isEmpty()) {
                    for (ArchiveBrowseUtil.RawEntry re : ArchiveStagingStore.applyOverlay(activeSession,
                            ArchiveBrowseUtil.listEntries(zipFile, ArchiveBrowseUtil.getCachedPassword(zipFile)))) {
                        existing.add(re.path());
                    }
                } else {
                    for (FileHeader header : ZipCompat.listHeaders(zipFile)) existing.add(header.getFileName());
                }
                String name = ArchiveEntryCreation.unusedName(existing, currentPath, requested);
                if (!stage.mkdirs()) throw new IOException("Could not create staging folder");
                File empty = new File(stage, name);
                if (!(directory ? empty.mkdir() : empty.createNewFile())) {
                    throw new IOException("Could not stage the new entry");
                }
                // Use the same add/compression/password/backup/APK signing and
                // outer-archive writeback path as adding an existing file.
                copyToZip(List.of(empty), zipFile, currentPath, host.adapter.pane1, true);
            } catch (Exception e) {
                if (!TransferCancelledException.isCancellation(e)) {
                    host.context.handler.post(() -> new ErrorUtil(host.context).showError(e));
                }
            } finally {
                Util.deleteDir(stage);
            }
        });
    }
}
