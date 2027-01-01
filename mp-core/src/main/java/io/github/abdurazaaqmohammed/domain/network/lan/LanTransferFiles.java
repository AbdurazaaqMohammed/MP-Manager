package io.github.abdurazaaqmohammed.domain.network.lan;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

/** Shared receive/download storage. Neither staging nor publication replaces a path. */
final class LanTransferFiles implements AutoCloseable {
    // Per-instance seam for deterministic publication and unsupported-link tests.
    @FunctionalInterface
    interface Linker {
        void createLink(Path target, Path source) throws IOException;
    }

    private final Path staging;
    private final Linker linker;

    LanTransferFiles(File directory) throws IOException {
        this(directory, Files::createLink);
    }

    LanTransferFiles(File directory, Linker linker) throws IOException {
        this.linker = linker;
        Files.createDirectories(directory.toPath());
        // Exclusive creation, unrelated to any peer-supplied name (including *.part).
        staging = Files.createTempFile(directory.toPath(), ".mp-lan-", ".tmp");
    }

    OutputStream output() throws IOException {
        return new BufferedOutputStream(Files.newOutputStream(staging,
                StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING));
    }

    /** Called only after the entire payload has been written and its stream closed. */
    File commit(File requested) throws IOException {
        String name = requested.getName();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        for (int index = 0; ; index++) {
            String candidate = index == 0 ? name : index < 1000
                    ? base + " (" + index + ")" + extension : UUID.randomUUID() + extension;
            Path target = new File(requested.getAbsoluteFile().getParentFile(), candidate).toPath();
            try {
                publish(target);
                return target.toFile();
            } catch (FileAlreadyExistsException collision) {
                // Atomic no-clobber creation decides the winner, never exists()+rename().
            }
        }
    }

    private void publish(Path target) throws IOException {
        try {
            // link(2) publishes complete bytes atomically and fails if target already exists.
            // Staging is on the same filesystem. close() removes only our staging name.
            linker.createLink(target, staging);
            return;
        } catch (FileAlreadyExistsException collision) {
            throw collision;
        } catch (UnsupportedOperationException | IOException unsupportedLink) {
            // Emulated external storage may forbid hard links. CREATE_NEW still guarantees
            // no overwrite; only this newly created destination can be removed on failure.
            copyExclusively(staging, target);
        }
    }

    static void copyExclusively(Path source, Path target) throws IOException {
        // Keep creation outside the cleanup try: a collision must NEVER delete its winner.
        OutputStream owned = Files.newOutputStream(target,
                StandardOpenOption.WRITE, StandardOpenOption.CREATE_NEW);
        boolean complete = false;
        try {
            try (OutputStream out = new BufferedOutputStream(owned);
                 InputStream in = new BufferedInputStream(Files.newInputStream(source))) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            }
            complete = true;
        } finally {
            if (!complete) Files.deleteIfExists(target);
        }
    }

    @Override public void close() throws IOException {
        Files.deleteIfExists(staging);
    }
}
