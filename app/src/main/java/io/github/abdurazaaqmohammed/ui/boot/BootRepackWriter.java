package io.github.abdurazaaqmohammed.ui.boot;

import android.content.Context;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionMethod;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.text.ShellQuote;

/**
 * Commits a repacked boot image back to its source file or archive.
 * Stages updates for writable ZIPs via {@link ArchiveStagingStore} and keeps
 * direct {@code .bak} write-back for standalone files and root-staged archives.
 */
final class BootRepackWriter {

    record Result(String targetName, boolean staged, File stagedZip, int pendingCount) {
        static Result direct(String targetName) {
            return new Result(targetName, false, null, 0);
        }
    }

    private BootRepackWriter() {
    }

    static Result commit(MainActivity context, BootInspectManager.Session session,
                         File repackedTemp) throws IOException {
        if (session.returnZipFile != null && session.returnZipEntryPath != null
                && !session.returnZipEntryPath.isEmpty()) {
            return commitIntoZip(context, session, repackedTemp);
        }

        File target = resolveStandaloneTarget(session);
        String realOrigin = PrivilegeManager.Staging.originOf(session.originalImg);
        if (realOrigin != null && !realOrigin.isEmpty()) {
            commitToProtectedFile(context, new File(realOrigin), repackedTemp);
            // Keep the staged reference image in sync for subsequent repacks.
            replaceLocalFile(repackedTemp, session.originalImg, false);
            return Result.direct(new File(realOrigin).getName());
        }
        if (target != null && !canWriteDirectly(target)) {
            commitToProtectedFile(context, target, repackedTemp);
            if (!target.equals(session.originalImg)) {
                replaceLocalFile(repackedTemp, session.originalImg, false);
            }
            return Result.direct(target.getName());
        }

        File dest = target != null ? target : session.originalImg;
        replaceLocalFile(repackedTemp, dest, true);
        if (!dest.equals(session.originalImg)) {
            replaceLocalFile(repackedTemp, session.originalImg, false);
        }
        return Result.direct(dest.getName());
    }

    private static Result commitIntoZip(MainActivity context, BootInspectManager.Session session,
                                        File repackedTemp) throws IOException {
        File workingZip = session.returnZipFile;
        String entryPath = session.returnZipEntryPath.replace('\\', '/');
        while (entryPath.startsWith("/")) entryPath = entryPath.substring(1);

        String realZipOrigin = PrivilegeManager.Staging.originOf(workingZip);
        if (realZipOrigin != null && !realZipOrigin.isEmpty()) {
            backupProtectedFileIfMissing(context, new File(realZipOrigin));
            replaceZipEntry(workingZip, entryPath, repackedTemp);
            PrivilegeManager.Staging.writeBack(context, workingZip, realZipOrigin);
            replaceLocalFile(repackedTemp, session.originalImg, false);
            return Result.direct(new File(realZipOrigin).getName());
        }

        if (!canWriteDirectly(workingZip)) {
            File stagedZip = PrivilegeManager.Staging.stageForRead(context, workingZip.getAbsolutePath());
            try {
                backupProtectedFileIfMissing(context, workingZip);
                replaceZipEntry(stagedZip, entryPath, repackedTemp);
                PrivilegeManager.Staging.writeBack(context, stagedZip, workingZip.getAbsolutePath());
            } finally {
                //noinspection ResultOfMethodCallIgnored
                stagedZip.delete();
            }
            replaceLocalFile(repackedTemp, session.originalImg, false);
            return Result.direct(workingZip.getName());
        }

        if (ArchiveStagingStore.isWritableEditableArchive(workingZip)) {
            return stageIntoZip(context, workingZip, entryPath, session, repackedTemp);
        }

        backupLocalFileIfMissing(workingZip);
        replaceZipEntry(workingZip, entryPath, repackedTemp);
        replaceLocalFile(repackedTemp, session.originalImg, false);
        return Result.direct(workingZip.getName());
    }

    private static Result stageIntoZip(MainActivity context, File workingZip, String entryPath,
                                       BootInspectManager.Session session, File repackedTemp) throws IOException {
        ArchiveParent parent = context.archiveParentOf(workingZip.getAbsolutePath());
        String outerPath = parent != null && parent.outerZip() != null
                && !parent.outerZip().getAbsolutePath().equals(workingZip.getAbsolutePath())
                ? parent.outerZip().getAbsolutePath() : null;
        ArchiveStagingSession staging = ArchiveStagingStore.getOrCreateSession(
                context.getCacheDir(),
                workingZip,
                outerPath,
                outerPath != null ? parent.entryPath() : null);
        boolean existedInBase = false;
        Boolean storeOverride = null;
        try (ZipFile zf = ZipCompat.openZip(workingZip, ArchiveBrowseUtil.getCachedPassword(workingZip))) {
            FileHeader existing = zf.getFileHeader(entryPath);
            if (existing != null) {
                existedInBase = true;
                if (existing.getCompressionMethod() == CompressionMethod.STORE) {
                    storeOverride = Boolean.TRUE;
                }
            }
        }
        backupLocalFileIfMissing(workingZip);
        staging.stageUpsertFile(entryPath, repackedTemp, existedInBase, storeOverride);
        replaceLocalFile(repackedTemp, session.originalImg, false);
        return new Result(workingZip.getName(), true, workingZip, staging.pendingCount());
    }

    private static void replaceZipEntry(File zipFile, String entryPath, File newEntryFile) throws IOException {
        try (ZipFile zf = ZipCompat.openZip(zipFile)) {
            FileHeader existing = zf.getFileHeader(entryPath);
            CompressionMethod method = CompressionMethod.DEFLATE;
            if (existing != null && existing.getCompressionMethod() == CompressionMethod.STORE) {
                method = CompressionMethod.STORE;
            }
            ZipParameters params = new ZipParameters();
            params.setFileNameInZip(entryPath);
            params.setCompressionMethod(method);
            params.setOverrideExistingFilesInZip(true);
            zf.addFile(newEntryFile, params);
        }
    }

    private static void commitToProtectedFile(Context context, File target,
                                              File repackedTemp) throws IOException {
        backupProtectedFileIfMissing(context, target);
        String cmd = "cp -f " + ShellQuote.quoteForSh(repackedTemp.getAbsolutePath())
                + " " + ShellQuote.quoteForSh(target.getAbsolutePath());
        ShellSession.ShellResult res = PrivilegeManager.Root.executeFs(context, cmd, 300);
        if (!res.isSuccess()) {
            throw new IOException("Failed to write repacked image: "
                    + (res.error() != null && !res.error().isEmpty() ? res.error() : res.output()));
        }
        File parent = target.getParentFile();
        if (parent != null) {
            PrivilegeManager.Root.invalidatePath(context, parent.getAbsolutePath());
        }
    }

    private static void backupProtectedFileIfMissing(Context context, File target) throws IOException {
        File parent = target.getParentFile();
        if (parent == null) return;
        File bakFile = new File(parent, target.getName() + ".bak");
        String cmd = "if [ ! -e " + ShellQuote.quoteForSh(bakFile.getAbsolutePath()) + " ]; then cp -pf "
                + ShellQuote.quoteForSh(target.getAbsolutePath()) + " "
                + ShellQuote.quoteForSh(bakFile.getAbsolutePath()) + "; fi";
        ShellSession.ShellResult res = PrivilegeManager.Root.executeFs(context, cmd, 300);
        if (!res.isSuccess()) {
            throw new IOException("Failed to create backup " + bakFile.getName() + ": "
                    + (res.error() != null && !res.error().isEmpty() ? res.error() : res.output()));
        }
    }

    private static void backupLocalFileIfMissing(File target) throws IOException {
        File parent = target.getParentFile();
        if (parent == null || !target.exists()) return;
        File bakFile = new File(parent, target.getName() + ".bak");
        if (bakFile.isFile()) return;
        if (!bakFile.createNewFile()) throw new IOException("Cannot create backup: " + bakFile);
        long mtime = target.lastModified();
        try {
            FileUtils.copyFile(target, bakFile);
        } catch (IOException e) {
            bakFile.delete();
            throw e;
        }
        //noinspection ResultOfMethodCallIgnored
        bakFile.setLastModified(mtime);
    }

    private static void replaceLocalFile(File source, File dest, boolean createBackup) throws IOException {
        File parent = dest.getAbsoluteFile().getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            throw new IOException("Cannot create parent directory for " + dest);
        }
        // Keep the source for the reference image. The caller removes it after both writes.
        File pending = File.createTempFile(".boot-", ".tmp", parent);
        try {
            FileUtils.copyFile(source, pending);
            if (createBackup) backupLocalFileIfMissing(dest);
            if (!pending.renameTo(dest)) throw new IOException("Cannot replace " + dest);
        } finally {
            pending.delete();
        }
    }

    private static File resolveStandaloneTarget(BootInspectManager.Session session) {
        if (session.writeBackFile != null) return session.writeBackFile;
        return session.originalImg;
    }

    private static boolean canWriteDirectly(File file) {
        if (file == null) return false;
        File parent = file.getParentFile();
        boolean parentOk = parent != null && parent.isDirectory() && parent.canWrite();
        if (file.exists()) return file.canWrite() && parentOk;
        return parentOk;
    }
}
