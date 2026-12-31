package io.github.abdurazaaqmohammed.domain.shell;

/**
 * Typed failure contract for shell command failures.
 *
 * <p>This class is JVM-pure. It carries machine fields only.
 * Assemble user-visible text at the adapter or UI edge.
 * Use {@link #classify(int, String)} to build a {@link Failure}.
 */
public final class ShellErrorTextRules {

    private ShellErrorTextRules() {
    }

    /** Machine-readable kind of a shell failure. */
    public enum Kind {
        /** Stderr is empty. Only the exit code is known. */
        EMPTY_OUTPUT,
        /** The target is a directory but was opened as a file. */
        DIRECTORY_AS_FILE,
        /** A path component is a file but was used as a directory. */
        FILE_AS_DIRECTORY,
        /** The target path does not exist. */
        MISSING_PATH,
        /** The shell user cannot access the target path. */
        PERMISSION_DENIED,
        /** Stderr did not match a known pattern. */
        UNCLASSIFIED
    }

    /**
     * One shell failure as machine fields.
     *
     * @param kind      the failure kind
     * @param exitCode  the process exit code (the raw code)
     * @param target    the failing path, or an empty string when unknown
     * @param rawDetail the trimmed stderr, or an empty string
     */
    public record Failure(Kind kind, int exitCode, String target, String rawDetail) {
    }

    /**
     * Classifies an exit code and stderr into a typed failure.
     *
     * <p>This method matches the same stderr patterns and order as the
     * legacy text rules. It never returns user-visible prose.
     */
    public static Failure classify(int exit, String stderr) {
        String detail = stderr == null ? "" : stderr.trim();
        if (detail.isEmpty()) return new Failure(Kind.EMPTY_OUTPUT, exit, "", "");
        if (detail.contains("Is a directory")) return new Failure(Kind.DIRECTORY_AS_FILE, exit, "", detail);
        if (detail.contains("Not a directory")) return new Failure(Kind.FILE_AS_DIRECTORY, exit, "", detail);
        if (detail.contains("No such file")) return new Failure(Kind.MISSING_PATH, exit, "", detail);
        if (detail.contains("Permission denied")) return new Failure(Kind.PERMISSION_DENIED, exit, "", detail);
        return new Failure(Kind.UNCLASSIFIED, exit, "", detail);
    }
}