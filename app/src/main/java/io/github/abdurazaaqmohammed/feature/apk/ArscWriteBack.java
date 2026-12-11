package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import android.system.Os;
import android.system.StructStat;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.util.io.SafFs;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Writes a staged standalone {@code resources.arsc} back over its source file
 * when an editor exits.
 *
 * <p>Three hazards shaped this helper: the staged file is often the source
 * file itself (when the opener could read it directly), in which case copying
 * it onto itself truncates the original before a byte is read; the source may
 * be a Storage Access Framework document addressed by a {@code saf:} path that
 * is not a real filesystem path at all; and a direct overwrite destroys the
 * original if the copy dies halfway. The same-file case is a no-op (the
 * editor already saved in place), SAF sources go through
 * {@link SafFs#writeBack}, and regular files are replaced atomically via a
 * sibling temp file so the original survives any failure before the move.
 */
public final class ArscWriteBack {

    private ArscWriteBack() {
    }

    /**
     * Copies {@code staged} over the file addressed by {@code sourceFilePath}.
     *
     * @param context        used only for the privileged fallback copy
     * @param staged         the edited file (may be the source file itself)
     * @param sourceFilePath absolute path of the original, or a {@code saf:} path
     * @throws IOException if the staged file is missing/null, the source path
     *                     is null, or neither the direct nor the privileged
     *                     copy could land; the original is left intact whenever
     *                     the direct path fails before its atomic move
     */
    public static void writeBack(Context context, File staged, String sourceFilePath) throws IOException {
        // Same-file first: when the opener handed us the original itself, the
        // editor's saves already landed in place and copying it onto itself
        // would truncate it to zero bytes.
        if (staged != null && sourceFilePath != null
                && isSameFile(staged, new File(sourceFilePath))) {
            return;
        }
        if (staged == null) throw new IOException("Nothing to write back: no staged file");
        if (sourceFilePath == null) throw new IOException("Nothing to write back: no source path");

        if (SafFs.isSafPath(sourceFilePath)) {
            SafFs.writeBack(staged, sourceFilePath);
            return;
        }

        File source = new File(sourceFilePath);
        Path target = source.toPath();
        Path temp = null;
        try {
            Path parent = source.getAbsoluteFile().toPath().getParent();
            if (parent == null) throw new IOException("Source has no parent directory: " + sourceFilePath);
            temp = Files.createTempFile(parent, source.getName() + ".tmp-writeback-", ".tmp");
            Files.copy(staged.toPath(), temp, StandardCopyOption.REPLACE_EXISTING);
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            temp = null;
        } catch (IOException directFailure) {
            // One privileged attempt (root/Shizuku) for sources this uid
            // cannot write directly; the original direct failure is what the
            // caller sees when that also fails.
            try {
                PrivilegeManager.Files.copyFile(context, staged.getAbsolutePath(), sourceFilePath, true);
            } catch (Throwable privilegedFailure) {
                throw directFailure;
            }
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException | RuntimeException ignored) {
                }
            }
        }
    }

    /**
     * Same-file test: canonical-path equality first (resolves {@code .},
     * {@code ..} and symlinks), plus a device/inode comparison through
     * {@code Os.lstat} so bind-mount aliases of one file (e.g.
     * {@code /mnt/media_rw/...} vs {@code /storage/emulated/...}) also match.
     * The stat portion is best-effort only: on the host JVM used by unit
     * tests {@code android.system.Os} is a stub, so any failure there simply
     * falls back to the canonical result.
     */
    private static boolean isSameFile(File a, File b) {
        try {
            if (a.getCanonicalPath().equals(b.getCanonicalPath())) return true;
        } catch (IOException | RuntimeException ignored) {
        }
        try {
            if (a.exists() && b.exists()) {
                StructStat statA = Os.lstat(a.getAbsolutePath());
                StructStat statB = Os.lstat(b.getAbsolutePath());
                if (statA != null && statB != null
                        && statA.st_dev == statB.st_dev && statA.st_ino == statB.st_ino) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // Host JVM stub / no native stat: canonical equality already ran.
        }
        return false;
    }
}
