package io.github.abdurazaaqmohammed.feature.files;

import android.content.Intent;
import android.net.Uri;

import androidx.core.content.FileProvider;

import java.io.File;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.domain.files.ZipShareRules;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.archive.ZipProgressPump;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.ZipTransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.CompressionMethod;

/** Share-zip transfer workflows extracted from FileOpener: zip-folder,
 * zip-files, zip-entry transfer, and their size-measurement helpers.
 * Stateless; every method is static and takes explicit params. */
public class FileOpenerShareZipTransfer {

    public static long calculateTotalSize(List<File> files, FileOpener.Host host) {
        if (files == null || files.isEmpty()) return 0;
        long total = 0;
        ArrayDeque<File> stack = new ArrayDeque<>();
        HashSet<String> seen = new HashSet<>();
        for (File f : files) {
            if (f == null) continue;
            if (f.isFile()) {
                total += f.length();
            } else if (f.isDirectory()) {
                stack.add(f);
            }
        }
        while (!stack.isEmpty()) {
            File d = stack.poll();
            if (d == null) continue;
            String canon;
            try {
                canon = d.getCanonicalPath();
            } catch (Exception e) {
                continue;
            }
            if (!seen.add(canon)) continue;
            File[] kids = d.listFiles();
            if (kids == null) {
                long rootSize = getRootFolderSize(d.getAbsolutePath(), host);
                if (rootSize > 0) total += rootSize;
                continue;
            }
            for (File k : kids) {
                if (k == null) continue;
                if (k.isFile()) {
                    total += k.length();
                } else if (k.isDirectory()) {
                    stack.add(k);
                }
            }
        }
        return total;
    }

    public static long getRootFolderSize(String path, FileOpener.Host host) {
        try {
            if (!PrivilegeManager.Files.fileOpsOn(host.hostContext())) return 0;
            String cmd = "du -sb " + ShellQuote.escapeShellArg(path);
            String out = null;
            if (PrivilegeManager.Files.fileBackend(host.hostContext()) == PrivilegeManager.Backend.ROOT) {
                ShellSession.ShellResult r = PrivilegeManager.Root.execute(host.hostContext(), cmd, 5);
                if (r != null && r.isSuccess()) out = r.output();
            } else if (PrivilegeManager.Shizuku.ready()) {
                ShellSession.Result r = PrivilegeManager.shizuku().exec(cmd, 5);
                if (r != null && r.success) out = r.stdout;
            }
            if (out != null) {
                String first = out.trim().split("\\s+")[0];
                return Long.parseLong(first);
            }
        } catch (Exception ignored) {}
        return 0;
    }

    public static long calculateZipEntryFolderSize(ZipEntryInfo entry) {
        if (entry == null || entry.getZipFile() == null) return 0;
        // Charset applied so the prefix matches the browsed entry names.
        try (ZipFile srcZip = ZipCompat.openZip(entry.getZipFile())) {
            String prefix = entry.getFullPath();
            prefix = ZipShareRules.defaultInstance.withTrailingSlash(prefix);
            long total = 0;
            for (FileHeader fh : srcZip.getFileHeaders()) {
                if (fh.getFileName().startsWith(prefix) && !fh.isDirectory()) {
                    total += fh.getUncompressedSize();
                }
            }
            return total;
        } catch (Exception ignored) {
            return 0;
        }
    }

    public static long measureBytes(File target, ProgressManager pm) {
        if (target == null) return 0L;
        long total = 0L;
        java.util.ArrayDeque<File> stack = new java.util.ArrayDeque<>();
        stack.push(target);
        while (!stack.isEmpty()) {
            pm.control().checkpoint();
            File cur = stack.pop();
            if (cur.isFile()) {
                total += cur.length();
            } else if (cur.isDirectory()) {
                File[] children = cur.listFiles();
                if (children != null) {
                    for (File child : children) stack.push(child);
                }
            }
        }
        return total;
    }

    public static long measureBytes(List<File> targets, ProgressManager pm) {
        long total = 0L;
        if (targets != null) {
            for (File f : targets) total += measureBytes(f, pm);
        }
        return total;
    }

    public static void doShareFolderAsZip(FileOpener.Host host, File folder) {
        ProgressManager pm = new ProgressManager(((android.app.Activity) host.hostContext()), false)
                .setOperation(R.string.compressing)
                .setText(host.hostContext().getString(R.string.compressing))
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            File zipFile = null;
            File stagedDir = null;
            try {
                pm.control().checkpoint();
                File cacheDir = new File(host.hostContext().getCacheDir(), "shared_zips");
                if (!cacheDir.exists()) cacheDir.mkdirs();
                File[] existing = cacheDir.listFiles();
                if (existing != null) {
                    long cutoff = System.currentTimeMillis() - (60 * 60 * 1000L);
                    for (File f : existing) {
                        if (f.lastModified() < cutoff) FileUtils.deleteTree(f, null);
                    }
                }
                zipFile = new File(cacheDir, ZipShareRules.defaultInstance.folderZipName(folder.getName()));
                if (zipFile.exists()) zipFile.delete();

                File sourceToCompress = folder;
                if (PrivilegeManager.Staging.needsStaging(host.hostContext(), folder)) {
                    stagedDir = new File(host.hostContext().getCacheDir(), "stage_share_" + System.currentTimeMillis());
                    stagedDir.mkdirs();
                    sourceToCompress = new File(stagedDir, folder.getName());
                    PrivilegeManager.Files.stageTree(host.hostContext(), folder.getAbsolutePath(), sourceToCompress);
                }
                pm.control().checkpoint();
                pm.setBytes(0, Math.max(1L, measureBytes(sourceToCompress, pm)));

                ZipParameters params = new ZipParameters();
                params.setCompressionMethod(CompressionMethod.DEFLATE);
                params.setCompressionLevel(CompressionLevel.NORMAL);
                try (ZipFile zf = new ZipFile(zipFile)) {
                    ZipTransferControl zControl = ZipTransferControl.attach(zf, pm.control());
                    ZipProgressPump pump = new ZipProgressPump(
                            zControl != null ? zControl.monitor() : zf.getProgressMonitor(),
                            pm.listener(), null);
                    pump.start();
                    try {
                        zf.addFolder(sourceToCompress, params);
                    } finally {
                        pump.stop();
                        if (zControl != null) zControl.detach();
                    }
                }
                pm.control().checkpoint();

                final File finalZip = zipFile;
                host.mainHandler().post(() -> {
                    if (pm.isCancelling()) return;
                    try {
                        Uri uri = FileProvider.getUriForFile(host.hostContext(), host.hostContext().getPackageName() + ".provider", finalZip);
                        Intent intent = new Intent(Intent.ACTION_SEND);
                        intent.setType("application/zip");
                        intent.putExtra(Intent.EXTRA_STREAM, uri);
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        host.hostContext().startActivity(Intent.createChooser(intent, host.hostContext().getString(R.string.share) + " " + finalZip.getName()));
                    } catch (Exception e) {
                        new ErrorUtil(((android.app.Activity) host.hostContext())).showError(e);
                    }
                });
            } catch (Exception e) {
                if (zipFile != null && zipFile.exists()) zipFile.delete();
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    host.mainHandler().post(() -> new ErrorUtil(((android.app.Activity) host.hostContext())).showError(e));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
                if (stagedDir != null) {
                    FileUtils.deleteTree(stagedDir, null);
                }
            }
        });
        pm.bindFuture(future);
    }

    public static void doShareFilesAsZip(FileOpener.Host host, List<File> files, String baseName) {
        ProgressManager pm = new ProgressManager(((android.app.Activity) host.hostContext()), false)
                .setOperation(R.string.compressing)
                .setText(host.hostContext().getString(R.string.compressing))
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            File zipFile = null;
            File stagedDir = null;
            try {
                pm.control().checkpoint();
                File cacheDir = new File(host.hostContext().getCacheDir(), "shared_zips");
                if (!cacheDir.exists()) cacheDir.mkdirs();
                File[] existing = cacheDir.listFiles();
                if (existing != null) {
                    long cutoff = System.currentTimeMillis() - (60 * 60 * 1000L);
                    for (File f : existing) {
                        if (f.lastModified() < cutoff) FileUtils.deleteTree(f, null);
                    }
                }
                zipFile = new File(cacheDir, ZipShareRules.defaultInstance.baseNameOrArchiveZipName(baseName));
                if (zipFile.exists()) zipFile.delete();
                pm.setBytes(0, Math.max(1L, measureBytes(files, pm)));

                ZipParameters params = new ZipParameters();
                params.setCompressionMethod(CompressionMethod.DEFLATE);
                params.setCompressionLevel(CompressionLevel.NORMAL);
                try (ZipFile zf = new ZipFile(zipFile)) {
                    ZipTransferControl zControl = ZipTransferControl.attach(zf, pm.control());
                    ZipProgressPump pump = new ZipProgressPump(
                            zControl != null ? zControl.monitor() : zf.getProgressMonitor(),
                            pm.listener(), null);
                    pump.start();
                    try {
                        for (int i = 0; i < files.size(); i++) {
                            pm.control().checkpoint();
                            pm.setItems(i, files.size());
                            File f = files.get(i);
                            File source = f;
                            if (PrivilegeManager.Staging.needsStaging(host.hostContext(), f)) {
                                if (stagedDir == null) {
                                    stagedDir = new File(host.hostContext().getCacheDir(), "stage_share_" + System.currentTimeMillis());
                                    stagedDir.mkdirs();
                                }
                                source = new File(stagedDir, f.getName());
                                if (f.isDirectory()) PrivilegeManager.Files.stageTree(host.hostContext(), f.getAbsolutePath(), source);
                                else PrivilegeManager.Files.stageFile(host.hostContext(), f.getAbsolutePath(), source);
                            }
                            pm.control().checkpoint();
                            if (source.isDirectory()) zf.addFolder(source, params);
                            else zf.addFile(source, params);
                            pm.setItems(i + 1, files.size());
                        }
                    } finally {
                        pump.stop();
                        if (zControl != null) zControl.detach();
                    }
                }
                pm.control().checkpoint();

                final File finalZip = zipFile;
                host.mainHandler().post(() -> {
                    if (pm.isCancelling()) return;
                    try {
                        Uri uri = FileProvider.getUriForFile(host.hostContext(), host.hostContext().getPackageName() + ".provider", finalZip);
                        Intent intent = new Intent(Intent.ACTION_SEND);
                        intent.setType("application/zip");
                        intent.putExtra(Intent.EXTRA_STREAM, uri);
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        host.hostContext().startActivity(Intent.createChooser(intent, host.hostContext().getString(R.string.share) + " " + finalZip.getName()));
                    } catch (Exception e) {
                        new ErrorUtil(((android.app.Activity) host.hostContext())).showError(e);
                    }
                });
            } catch (Exception e) {
                if (zipFile != null && zipFile.exists()) zipFile.delete();
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    host.mainHandler().post(() -> new ErrorUtil(((android.app.Activity) host.hostContext())).showError(e));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
                if (stagedDir != null) {
                    FileUtils.deleteTree(stagedDir, null);
                }
            }
        });
        pm.bindFuture(future);
    }

    public static void doShareZipFolderAsZip(FileOpener.Host host, ZipEntryInfo entry) {
        ProgressManager pm = new ProgressManager(((android.app.Activity) host.hostContext()), false)
                .setOperation(R.string.compressing)
                .setText(host.hostContext().getString(R.string.compressing))
                .setCancellable(true)
                .setHideable(false)
                .show();
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            File zipFile = null;
            File stageExtractDir = null;
            try {
                pm.control().checkpoint();
                File cacheDir = new File(host.hostContext().getCacheDir(), "shared_zips");
                if (!cacheDir.exists()) cacheDir.mkdirs();
                zipFile = new File(cacheDir, ZipShareRules.defaultInstance.sanitizedEntryZipName(entry.getName()));
                if (zipFile.exists()) zipFile.delete();

                stageExtractDir = new File(host.hostContext().getCacheDir(), "stage_zip_share_" + System.currentTimeMillis());
                File extractTarget = new File(stageExtractDir, entry.getName());
                extractTarget.mkdirs();

                String prefix = entry.getFullPath();
                prefix = ZipShareRules.defaultInstance.withTrailingSlash(prefix);
                ArchiveStagingSession stagedSession = ArchiveStagingStore.getSession(entry.getZipFile());
                if (stagedSession != null && !stagedSession.isEmpty()) {
                    List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(
                            entry.getZipFile(), ArchiveBrowseUtil.getCachedPassword(entry.getZipFile()));
                    List<ArchiveBrowseUtil.RawEntry> overlay = ArchiveStagingStore.applyOverlay(stagedSession, baseEntries);
                    for (ArchiveBrowseUtil.RawEntry re : overlay) {
                        pm.control().checkpoint();
                        if (!re.path().startsWith(prefix)) continue;
                        String rel = re.path().substring(prefix.length());
                        if (rel.isEmpty()) continue;
                        File dest = new File(extractTarget, rel);
                        if (re.isDirectory()) {
                            //noinspection ResultOfMethodCallIgnored
                            dest.mkdirs();
                        } else {
                            if (dest.getParentFile() != null) //noinspection ResultOfMethodCallIgnored
                                dest.getParentFile().mkdirs();
                            ArchiveStagingSession.ResolvedEntry resolved = ArchiveStagingStore.resolveEntry(stagedSession, baseEntries, re.path());
                            if (resolved != null && resolved.stagedPayloadFile() != null && resolved.stagedPayloadFile().isFile()) {
                                FileUtils.copyFile(resolved.stagedPayloadFile(), dest);
                            } else {
                                String origin = resolved != null && resolved.originBasePath() != null
                                        ? resolved.originBasePath() : re.path();
                                ArchivePasswordPrompt.extractEntry(((android.app.Activity) host.hostContext()), entry.getZipFile(), origin, dest);
                            }
                        }
                    }
                } else {
                    try (ZipFile srcZip = ZipCompat.openZip(entry.getZipFile())) {
                        for (FileHeader fh : srcZip.getFileHeaders()) {
                            pm.control().checkpoint();
                            if (fh.getFileName().startsWith(prefix)) {
                                String rel = fh.getFileName().substring(prefix.length());
                                if (rel.isEmpty()) continue;
                                if (fh.isDirectory()) {
                                    new File(extractTarget, rel).mkdirs();
                                } else {
                                    File dest = new File(extractTarget, rel);
                                    if (dest.getParentFile() != null) dest.getParentFile().mkdirs();
                                    srcZip.extractFile(fh, extractTarget.getAbsolutePath(), rel);
                                }
                            }
                        }
                    }
                }
                pm.control().checkpoint();
                pm.setBytes(0, Math.max(1L, measureBytes(extractTarget, pm)));

                ZipParameters params = new ZipParameters();
                params.setCompressionMethod(CompressionMethod.DEFLATE);
                params.setCompressionLevel(CompressionLevel.NORMAL);
                try (ZipFile outZf = new ZipFile(zipFile)) {
                    ZipTransferControl zControl = ZipTransferControl.attach(outZf, pm.control());
                    ZipProgressPump pump = new ZipProgressPump(
                            zControl != null ? zControl.monitor() : outZf.getProgressMonitor(),
                            pm.listener(), null);
                    pump.start();
                    try {
                        outZf.addFolder(extractTarget, params);
                    } finally {
                        pump.stop();
                        if (zControl != null) zControl.detach();
                    }
                }
                pm.control().checkpoint();

                final File finalZip = zipFile;
                host.mainHandler().post(() -> {
                    if (pm.isCancelling()) return;
                    try {
                        Uri uri = FileProvider.getUriForFile(host.hostContext(), host.hostContext().getPackageName() + ".provider", finalZip);
                        Intent intent = new Intent(Intent.ACTION_SEND);
                        intent.setType("application/zip");
                        intent.putExtra(Intent.EXTRA_STREAM, uri);
                        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        host.hostContext().startActivity(Intent.createChooser(intent, host.hostContext().getString(R.string.share) + " " + finalZip.getName()));
                    } catch (Exception e) {
                        new ErrorUtil(((android.app.Activity) host.hostContext())).showError(e);
                    }
                });
            } catch (Exception e) {
                if (zipFile != null && zipFile.exists()) zipFile.delete();
                if (!TransferCancelledException.isCancellation(e) && !pm.isCancelling()) {
                    host.mainHandler().post(() -> new ErrorUtil(((android.app.Activity) host.hostContext())).showError(e));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
                if (stageExtractDir != null) {
                    FileUtils.deleteTree(stageExtractDir, null);
                }
            }
        });
        pm.bindFuture(future);
    }

}
