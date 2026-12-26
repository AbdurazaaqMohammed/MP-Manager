package io.github.abdurazaaqmohammed.util.archive;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Collection;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.ZipParameters;

import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Naming and transaction boundary for creating one entry in an existing ZIP/APK. */
public final class ArchiveEntryCreation {
    private ArchiveEntryCreation() {}

    @FunctionalInterface public interface Edit { void run(File workingArchive) throws IOException; }
    @FunctionalInterface public interface Backup { void copy(File source, File destination) throws IOException; }

    public static String unusedName(Collection<String> entries, String currentPath, String requested) {
        String parent = normalize(currentPath);
        String prefix = parent.isEmpty() ? "" : parent + "/";
        String name = requested;
        int suffix = 1;
        while (occupied(entries, prefix + name)) name = requested + " (" + suffix++ + ")";
        return name;
    }

    public static void requireAvailable(Collection<String> entries, String target) throws IOException {
        String path = normalize(target);
        if (occupied(entries, path)) throw new IOException("Already exists: " + path);
        // An existing file must not become the parent of the new entry.
        for (String entry : entries) {
            String normalized = normalize(entry);
            boolean directory = entry.endsWith("/") || entry.endsWith("\\");
            if (!directory && path.startsWith(normalized + "/")) {
                throw new IOException("A file occupies the parent folder: " + normalized);
            }
        }
    }

    private static boolean occupied(Collection<String> entries, String target) {
        for (String entry : entries) {
            String name = normalize(entry);
            if (name.equals(target) || name.startsWith(target + "/")) return true;
        }
        return false;
    }

    private static String normalize(String path) {
        if (path == null) return "";
        String clean = path.replace('\\', '/');
        while (clean.endsWith("/")) clean = clean.substring(0, clean.length() - 1);
        return clean;
    }

    /** Uses the add flow's compression/encryption settings and decoded names. */
    public static void addStagedEntry(ZipFile zip, File entry, String currentPath,
                                       ZipParameters parameters, Collection<String> displayedNames) throws IOException {
        String parent = normalize(currentPath);
        String target = (parent.isEmpty() ? "" : parent + "/") + entry.getName();
        requireAvailable(displayedNames, target);
        ZipParameters params = new ZipParameters(parameters);
        if (entry.isDirectory()) {
            if (!parent.isEmpty()) params.setRootFolderNameInZip(parent);
            zip.addFolder(entry, params);
        } else {
            params.setFileNameInZip(target);
            zip.addFile(entry, params);
        }
    }

    /**
     * Edits and signs a private sibling copy before touching the original. Cancel,
     * password/signing failure, or backup failure leaves the original intact.
     * The existing .bak is retained, and a new backup uses the app's copy routine.
     */
    public static void commit(File archive, boolean backup, TransferControl control,
                              Backup backupCopy, Edit edit) throws IOException {
        checkpoint(control);
        long originalSize = archive.length();
        long originalModified = archive.lastModified();
        File working = File.createTempFile("archive-create-", "." + archive.getName(), archive.getAbsoluteFile().getParentFile());
        try {
            try (FileInputStream in = new FileInputStream(archive);
                 FileOutputStream out = new FileOutputStream(working)) {
                byte[] buffer = new byte[65536];
                int count;
                while ((count = in.read(buffer)) != -1) {
                    checkpoint(control);
                    out.write(buffer, 0, count);
                }
            }
            checkpoint(control);
            edit.run(working);
            checkpoint(control);
            requireUnchanged(archive, originalSize, originalModified);
            File bak = new File(archive.getPath() + ".bak");
            if (backup && !bak.exists()) {
                try {
                    backupCopy.copy(archive, bak);
                } catch (IOException failure) {
                    // A partial first backup must not suppress future backups.
                    if (bak.exists() && !bak.delete()) failure.addSuppressed(new IOException("Could not remove incomplete backup"));
                    throw failure;
                }
            }
            checkpoint(control);
            requireUnchanged(archive, originalSize, originalModified);
            File v4Signature = signatureFile(working);
            File previousSignature = null;
            boolean signatureMoved = false;
            try {
                if (v4Signature != null && v4Signature.isFile()) {
                    File destination = signatureFile(archive);
                    if (destination.exists()) {
                        previousSignature = File.createTempFile("archive-create-", ".idsig-backup", archive.getAbsoluteFile().getParentFile());
                        Files.copy(destination.toPath(), previousSignature.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    }
                    Files.move(v4Signature.toPath(), destination.toPath(), StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE);
                    signatureMoved = true;
                }
                // Both files are siblings. Refuse unsupported atomic replacement
                // instead of falling back to truncating/copying the original.
                Files.move(working.toPath(), archive.toPath(), StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException failure) {
                if (signatureMoved) {
                    try {
                        if (previousSignature != null) {
                            Files.move(previousSignature.toPath(), signatureFile(archive).toPath(),
                                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                        } else Files.deleteIfExists(signatureFile(archive).toPath());
                    } catch (IOException rollback) { failure.addSuppressed(rollback); }
                }
                throw failure;
            } finally {
                if (previousSignature != null && previousSignature.exists() && !previousSignature.delete()) {
                    previousSignature.deleteOnExit();
                }
            }
        } finally {
            if (working.exists() && !working.delete()) working.deleteOnExit();
            File idsig = signatureFile(working);
            if (idsig != null && idsig.exists() && !idsig.delete()) idsig.deleteOnExit();
            File signingTemp = new File(working.getPath() + ".tmp");
            if (signingTemp.exists() && !signingTemp.delete()) signingTemp.deleteOnExit();
        }
    }

    private static File signatureFile(File archive) {
        if (!archive.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".apk")) return null;
        return new File(archive.getParentFile(), archive.getName().replaceFirst("(?i)\\.(xapk|aspk|apk[sm]|apk)$", ".idsig"));
    }

    private static void requireUnchanged(File archive, long size, long modified) throws IOException {
        if (!archive.isFile() || archive.length() != size || archive.lastModified() != modified) {
            throw new IOException("Archive changed during creation: " + archive.getName());
        }
    }

    private static void checkpoint(TransferControl control) {
        if (control != null) control.checkpoint();
    }
}
