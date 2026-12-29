package io.github.abdurazaaqmohammed.feature.system.shell;

import io.github.abdurazaaqmohammed.util.text.ShellQuote;

/** Keeps every shell backend in the directory used for the safety audit. */
public final class ShellExecutionCommand {
    private ShellExecutionCommand() { }

    public static String inDirectory(String command, String cwd) {
        if (cwd == null || !cwd.startsWith("/") || cwd.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("An absolute execution directory is required");
        }
        // `&& command1; command2` would still run command2 after a failed cd.
        return "cd " + ShellQuote.quoteForSh(cwd) + " || exit $?\n" + command;
    }
}
