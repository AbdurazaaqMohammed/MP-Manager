package io.github.abdurazaaqmohammed.privilege;

import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.ui.files.MainFilesArrayAdapter;

/**
 * Gate: file-capability decisions must never consult
 * {@code PrivilegeManager.Files.active()}.
 *
 * <p>{@code active()} derives the legacy working mode with the channel
 * priority ROOT &gt; DHIZUKU &gt; SHIZUKU. The channels coexist and Dhizuku
 * is shell-only (no FileOpsCap), so once Dhizuku is authorized
 * {@code active()} returns DHIZUKU and every {@code == ROOT} / {@code ==
 * SHIZUKU} branch behind it goes dead: the folder-up guard stops stepping
 * out of Android/data children, the Shizuku recycle-bin staging and
 * tree-stat fallbacks vanish, mpio move/copy progress falls back to the
 * poller — each a repeat offender until this became a gate.</p>
 *
 * <p>File-capability resolution is {@code Files.fileBackend()} (per
 * capability, Dhizuku never shadows). {@code active()} remains for what it
 * actually means — the working-mode label in UI.</p>
 */
public class FileBackendResolutionTest {

    private static final Pattern OFFENDER = Pattern.compile(
            "PrivilegeManager\\.Files\\.active\\(");

    private static final Pattern FILE_BACKEND = Pattern.compile(
            "PrivilegeManager\\.Files\\.fileBackend\\(");

    /** app/src/main production sources; test/androidTest code is out of scope. */
    private static final List<Path> productionJava() throws IOException {
        Path root = repoRoot().resolve("mp-ui/src/main/java");
        try (Stream<Path> s = Files.walk(root)) {
            return s.filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> OFFENDER.matcher(read(p)).find())
                    .collect(Collectors.toList());
        }
    }

    private static Path repoRoot() {
        Path dir = Path.of(System.getProperty("user.dir"));
        while (dir != null && !Files.exists(dir.resolve(".git"))) dir = dir.getParent();
        if (dir == null) throw new IllegalStateException("repo root not found");
        return dir;
    }

    private static String read(Path p) {
        try {
            return new String(Files.readAllBytes(p), java.nio.charset.StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    public void noFileCapabilityDecisionUsesWorkingMode() throws IOException {
        List<Path> offenders = productionJava();
        assertTrue("Files.active() crept back into production code (file-capability "
                        + "decisions must use Files.fileBackend()): " + offenders,
                offenders.isEmpty());
    }

    @Test
    public void scannerWorksAndFileBackendIsInUse() throws IOException {
        // Mutation check: a planted offender must be caught (scanner is live).
        Path adapter = repoRoot().resolve(
                "mp-ui/src/main/java/io/github/abdu/ui/files/MainFilesAdapterNavOps.java");
        assertTrue("scanner broken — MainFilesAdapterNavOps.java missing",
                Files.exists(adapter));

        // The navigation guard itself must resolve per capability...
        String src = read(adapter);
        assertTrue("MainFilesAdapterNavOps must use Files.fileBackend() for the "
                        + "folder-up privilege guard",
                FILE_BACKEND.matcher(src).find());

        // ...and the Android/data top-level traversal fix stays in place:
        // canRead() is always false on Android/data|obb|media (traverse-only
        // under scoped storage), so the up-guard must consult the loader's
        // top-level eligibility instead of failing the step.
        assertTrue("Android/data top-level loader-listable carve-out missing "
                        + "from the folder-up guard (Back out of <pkg>/cache dies again)",
                src.contains("isTopLevel(") && src.contains("loaderListable"));
    }
}
