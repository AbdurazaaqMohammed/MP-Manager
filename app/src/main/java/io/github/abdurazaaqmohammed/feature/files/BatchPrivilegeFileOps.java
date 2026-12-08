package io.github.abdurazaaqmohammed.feature.files;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.util.text.ShellQuote;

/**
 * Pure-Java command builders and validators for symlink creation ({@code ln -s})
 * and batch {@code chmod} / {@code chown} operations in authorized Root/Shizuku directories.
 */
public final class BatchPrivilegeFileOps {

    private static final Pattern OCTAL_MODE_PATTERN = Pattern.compile("^[0-7]{3,4}$");
    private static final Pattern OWNER_PATTERN = Pattern.compile("^[A-Za-z0-9_.-]+(:[A-Za-z0-9_.-]+)?$");

    private BatchPrivilegeFileOps() {
    }

    public static boolean isValidOctalMode(@Nullable String mode) {
        return mode != null && OCTAL_MODE_PATTERN.matcher(mode.trim()).matches();
    }

    public static boolean isValidOwnerSpec(@Nullable String owner) {
        return owner != null && OWNER_PATTERN.matcher(owner.trim()).matches();
    }

    @NonNull
    public static String buildSymlinkCommand(@NonNull String targetPath, @NonNull String linkPath) {
        return buildSymlinkCommand(targetPath, linkPath, false);
    }

    @NonNull
    public static String buildSymlinkCommand(@NonNull String targetPath, @NonNull String linkPath,
                                             boolean overwrite) {
        String t = targetPath.trim();
        String l = linkPath.trim();
        if (t.isEmpty() || l.isEmpty()) {
            throw new IllegalArgumentException("Both target and link path are required");
        }
        // Keep -n (no-dereference) exactly like FilePropertiesDialog's symlink
        // fallback: without it, linking onto an existing symlink-to-directory
        // would create the new link inside the target directory instead.
        return "ln " + (overwrite ? "-snf " : "-sn ")
                + ShellQuote.escapeShellArg(t) + " " + ShellQuote.escapeShellArg(l);
    }

    @NonNull
    public static String buildBatchChmodCommand(@NonNull String octalMode,
                                                @NonNull List<String> paths,
                                                boolean recursive) {
        String mode = octalMode.trim();
        if (!isValidOctalMode(mode)) {
            throw new IllegalArgumentException("Invalid octal mode: " + octalMode);
        }
        if (paths.isEmpty()) {
            throw new IllegalArgumentException("No paths selected");
        }
        StringBuilder sb = new StringBuilder("chmod ");
        if (recursive) sb.append("-R ");
        sb.append(mode);
        for (String p : paths) {
            if (p != null && !p.trim().isEmpty()) {
                sb.append(' ').append(ShellQuote.escapeShellArg(p.trim()));
            }
        }
        return sb.toString();
    }

    @NonNull
    public static String buildBatchChownCommand(@NonNull String ownerSpec,
                                                @NonNull List<String> paths,
                                                boolean recursive) {
        String owner = ownerSpec.trim();
        if (!isValidOwnerSpec(owner)) {
            throw new IllegalArgumentException("Invalid owner spec: " + ownerSpec);
        }
        if (paths.isEmpty()) {
            throw new IllegalArgumentException("No paths selected");
        }
        StringBuilder sb = new StringBuilder("chown ");
        if (recursive) sb.append("-R ");
        sb.append(ShellQuote.escapeShellArg(owner));
        for (String p : paths) {
            if (p != null && !p.trim().isEmpty()) {
                sb.append(' ').append(ShellQuote.escapeShellArg(p.trim()));
            }
        }
        return sb.toString();
    }
}
