package io.github.abdurazaaqmohammed.ui.viewer.image;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;

/** State-free helpers for the nine-patch editor. */
final class NinePatchEditorOps {

    private NinePatchEditorOps() {
    }

    public static void writeAtomic(File target, byte[] data) throws IOException {
        File parent = target.getAbsoluteFile().getParentFile();
        File temp = Files.createTempFile(parent.toPath(), target.getName() + ".", ".tmp").toFile();
        boolean moved = false;
        try {
            try (FileOutputStream out = new FileOutputStream(temp)) {
                out.write(data);
                out.getFD().sync();
            }
            if (!temp.renameTo(target)) {
                throw new IOException("Could not replace " + target.getName());
            }
            moved = true;
        } finally {
            if (!moved) {
                try {
                    Files.deleteIfExists(temp.toPath());
                } catch (IOException ignored) {
                    // Best-effort cleanup; the target was never touched.
                }
            }
        }
    }
}