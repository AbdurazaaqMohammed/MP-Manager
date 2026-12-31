package io.github.abdurazaaqmohammed.domain.privilege;

/** Immutable outcome of one elevated command. Mirrors the privilege shell results. */
public record ShellRunResult(boolean success, int exitCode, String output, String error) {

    public ShellRunResult {
        if (output == null) output = "";
        if (error == null) error = "";
    }

    public boolean isSuccess() {
        return success;
    }
}