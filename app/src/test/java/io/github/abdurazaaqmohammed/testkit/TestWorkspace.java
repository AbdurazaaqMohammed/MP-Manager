package io.github.abdurazaaqmohammed.testkit;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * Disposable directory for a single test, deleted on {@link #close()}.
 *
 * <p>Every path is relative to {@link #root()}; attempting to escape the root
 * (absolute path or {@code ..}) throws, so a fixture writer cannot silently
 * touch the developer's disk. Use try-with-resources:
 *
 * <pre>{@code
 * try (TestWorkspace workspace = TestWorkspace.create()) {
 *     File payload = workspace.writeText("payload.txt", "hello");
 * }
 * }</pre>
 */
public final class TestWorkspace implements AutoCloseable {

    private final Path root;

    private TestWorkspace(Path root) {
        this.root = root;
    }

    /** Creates a uniquely named directory under the system temp directory. */
    public static TestWorkspace create() throws IOException {
        return new TestWorkspace(Files.createTempDirectory("mp-testkit-"));
    }

    /** Root directory of this workspace. */
    public Path root() {
        return root;
    }

    /**
     * Resolves {@code relative} under the root and creates parent directories.
     *
     * @throws IllegalArgumentException when the path is absolute or escapes the root
     */
    public File file(String relative) throws IOException {
        Path resolved = root.resolve(relative).normalize();
        if (!resolved.startsWith(root))
            throw new IllegalArgumentException("Workspace path escapes the root: " + relative);
        Path parent = resolved.getParent();
        if (parent != null) Files.createDirectories(parent);
        return resolved.toFile();
    }

    /** Resolves {@code relative} without creating anything. */
    public File existingFile(String relative) {
        Path resolved = root.resolve(relative).normalize();
        if (!resolved.startsWith(root))
            throw new IllegalArgumentException("Workspace path escapes the root: " + relative);
        return resolved.toFile();
    }

    /** Writes bytes to {@code relative}, replacing any existing file. */
    public File write(String relative, byte[] data) throws IOException {
        File file = file(relative);
        Files.write(file.toPath(), data, StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        return file;
    }

    /** Writes UTF-8 text to {@code relative}, replacing any existing file. */
    public File writeText(String relative, String text) throws IOException {
        return write(relative, text.getBytes(StandardCharsets.UTF_8));
    }

    /** Reads all bytes of {@code relative}. */
    public byte[] read(String relative) throws IOException {
        return Files.readAllBytes(existingFile(relative).toPath());
    }

    /** Deletes the workspace tree. Missing files are ignored; close never throws. */
    @Override
    public void close() {
        try (Stream<Path> paths = Files.walk(root)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Best effort: a leaked temp directory is better than a failed test.
                }
            });
        } catch (IOException ignored) {
            // Root already gone or unreadable; nothing to clean.
        }
    }
}
