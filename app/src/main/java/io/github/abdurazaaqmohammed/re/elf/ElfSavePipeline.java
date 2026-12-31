package io.github.abdurazaaqmohammed.re.elf;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.re.api.ElfPatch;
import io.github.abdurazaaqmohammed.re.api.ElfStructureReader;

/**
 * Secure save pipeline for patched ELF files:
 * validate patches, create a verified backup, build a temp copy with applied
 * patches, fsync it, and atomically replace the target. The original file is
 * never modified until the temp copy is complete and verified.
 */
public final class ElfSavePipeline {

    public static final class Result {
        public File target;
        public File backup;
        public int appliedCount;
        public String sha256Before = "";
        public String sha256After = "";
    }

    private ElfSavePipeline() {
    }

    public static boolean hasElfMagic(File file) {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            if (raf.length() < 4) return false;
            return raf.read() == 0x7F && raf.read() == 'E' && raf.read() == 'L' && raf.read() == 'F';
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean hasElfMagic(byte[] data) {
        return data != null && data.length >= 4 && data[0] == 0x7F
                && data[1] == 'E' && data[2] == 'L' && data[3] == 'F';
    }

    /** Builds a patched copy in the given directory and returns it. */
    public static File buildPatchedCopy(File source, List<ElfPatch> patches, File workDir) throws IOException {
        List<ElfPatch> active = enabledSorted(patches);
        validatePatches(source, active);
        if (workDir == null || !workDir.isDirectory() && !workDir.mkdirs()) {
            throw new IOException("Work directory is not available");
        }
        File temp = File.createTempFile("mp-elf-patch-", ".tmp", workDir);
        boolean ok = false;
        try {
            copyWithPatches(source, temp, active);
            verifyPatched(temp, active);
            ok = true;
            return temp;
        } finally {
            if (!ok) {
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
            }
        }
    }

    /** Saves patches to target with a backup and an atomic same-directory swap. */
    public static Result saveWithBackup(File target, List<ElfPatch> patches, File backupDir) throws IOException {
        if (target == null || !target.isFile()) throw new IOException("Target file is missing");
        if (!hasElfMagic(target)) throw new IOException("Target is not an ELF file");
        List<ElfPatch> active = enabledSorted(patches);
        validatePatches(target, active);
        File dir = target.getParentFile();
        if (dir == null || !dir.isDirectory() || !dir.canWrite()) {
            throw new IOException("Target directory is not writable");
        }
        Result result = new Result();
        result.target = target;
        result.appliedCount = active.size();
        result.sha256Before = ElfStructureReader.sha256(target);

        // Build temp copy next to target so the final rename stays atomic.
        File temp = File.createTempFile("mp-elf-patch-", ".tmp", dir);
        boolean committed = false;
        try {
            copyWithPatches(target, temp, active);
            verifyPatched(temp, active);
            result.sha256After = ElfStructureReader.sha256(temp);
            if (result.sha256Before.equals(result.sha256After)) {
                throw new IOException("Patch produced no file change");
            }

            // Backup before touching the original.
            File backupRoot = backupDir != null ? backupDir : dir;
            if (!backupRoot.isDirectory() && !backupRoot.mkdirs()) {
                throw new IOException("Backup directory is not available");
            }
            result.backup = backupFileFor(target, backupRoot);
            if (!result.backup.exists()) {
                File backupTemp = File.createTempFile("mp-elf-bak-", ".tmp", backupRoot);
                boolean backupOk = false;
                try {
                    copyAndSync(target, backupTemp);
                    String before = ElfStructureReader.sha256(target);
                    String after = ElfStructureReader.sha256(backupTemp);
                    if (!before.equals(after) || !hasElfMagic(backupTemp)) {
                        throw new IOException("Backup verification failed");
                    }
                    long mtime = target.lastModified();
                    if (backupTemp.renameTo(result.backup)) {
                        if (mtime > 0) {
                            //noinspection ResultOfMethodCallIgnored
                            result.backup.setLastModified(mtime);
                        }
                        backupOk = true;
                    } else {
                        throw new IOException("Cannot create backup file");
                    }
                } finally {
                    if (!backupOk) {
                        //noinspection ResultOfMethodCallIgnored
                        backupTemp.delete();
                    }
                }
            }

            if (!temp.renameTo(target)) {
                throw new IOException("Atomic replace failed; original file was not changed");
            }
            committed = true;
            return result;
        } finally {
            if (!committed) {
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
            }
        }
    }

    public static File backupFileFor(File target, File backupDir) {
        File dir = backupDir != null ? backupDir : target.getParentFile();
        return new File(dir, target.getName() + ".bak");
    }

    private static List<ElfPatch> enabledSorted(List<ElfPatch> patches) throws IOException {
        List<ElfPatch> active = new ArrayList<>();
        if (patches != null) {
            for (ElfPatch p : patches) {
                if (p != null && p.enabled && p.replacement != null && p.replacement.length > 0) active.add(p);
            }
        }
        if (active.isEmpty()) throw new IOException("No patches to apply");
        Collections.sort(active, (a, b) -> Long.compare(a.offset, b.offset));
        return active;
    }

    private static void validatePatches(File source, List<ElfPatch> active) throws IOException {
        if (!source.isFile()) throw new IOException("Source file is missing");
        long length = source.length();
        ElfPatch prev = null;
        try (RandomAccessFile raf = new RandomAccessFile(source, "r")) {
            for (ElfPatch p : active) {
                if (p.offset < 0 || p.offset > length - p.replacement.length) {
                    throw new IOException("Patch exceeds end of file");
                }
                if (prev != null && prev.overlaps(p)) throw new IOException("Patches overlap");
                if (p.original != null && p.original.length > 0) {
                    byte[] current = new byte[p.replacement.length];
                    raf.seek(p.offset);
                    raf.readFully(current);
                    if (p.matchesOriginal(current) == false) {
                        throw new IOException("File bytes changed at 0x" + Long.toHexString(p.offset)
                                + " since the patch was queued");
                    }
                }
                prev = p;
            }
        }
    }

    private static void copyWithPatches(File source, File dest, List<ElfPatch> active) throws IOException {
        int patchIdx = 0;
        long pos = 0;
        byte[] buf = new byte[64 * 1024];
        try (FileInputStream in = new FileInputStream(source);
             FileOutputStream out = new FileOutputStream(dest)) {
            long total = source.length();
            while (pos < total) {
                // If a patch starts here, apply it before more raw bytes.
                if (patchIdx < active.size() && active.get(patchIdx).offset == pos) {
                    ElfPatch p = active.get(patchIdx++);
                    out.write(p.replacement);
                    skipFully(in, p.replacement.length);
                    pos += p.replacement.length;
                    continue;
                }
                long nextStop = total;
                if (patchIdx < active.size()) nextStop = Math.min(nextStop, active.get(patchIdx).offset);
                int want = (int) Math.min(buf.length, nextStop - pos);
                if (want <= 0) {
                    throw new IOException("Patch ordering error at 0x" + Long.toHexString(pos));
                }
                int n = in.read(buf, 0, want);
                if (n <= 0) throw new IOException("Unexpected end of source file");
                out.write(buf, 0, n);
                pos += n;
            }
            if (patchIdx != active.size()) {
                throw new IOException("Not all patches were applied");
            }
            out.flush();
            out.getFD().sync();
        }
    }

    private static void verifyPatched(File patched, List<ElfPatch> active) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(patched, "r")) {
            if (raf.length() < 4) throw new IOException("Patched file is too small");
            byte[] magic = new byte[4];
            raf.readFully(magic);
            if (!hasElfMagic(magic)) throw new IOException("Patched file lost its ELF header");
            for (ElfPatch p : active) {
                byte[] verify = new byte[p.replacement.length];
                raf.seek(p.offset);
                raf.readFully(verify);
                if (!java.util.Arrays.equals(verify, p.replacement)) {
                    throw new IOException("Patch verification failed at 0x" + Long.toHexString(p.offset));
                }
            }
        }
    }

    private static void copyAndSync(File src, File dst) throws IOException {
        byte[] buf = new byte[64 * 1024];
        try (FileInputStream in = new FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dst)) {
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
            out.getFD().sync();
        }
    }

    private static void skipFully(FileInputStream in, long count) throws IOException {
        long remaining = count;
        while (remaining > 0) {
            long skipped = in.skip(remaining);
            if (skipped <= 0) {
                if (in.read() < 0) throw new IOException("Unexpected end of source file");
                skipped = 1;
            }
            remaining -= skipped;
        }
    }
}
