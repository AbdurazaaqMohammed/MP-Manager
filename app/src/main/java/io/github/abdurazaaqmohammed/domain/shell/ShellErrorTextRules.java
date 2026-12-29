package io.github.abdurazaaqmohammed.domain.shell;

public final class ShellErrorTextRules {

    public static final ShellErrorTextRules defaultInstance = new ShellErrorTextRules();

    private ShellErrorTextRules() {
    }

    public String describeFailure(int exit, String stderr) {
        String detail = stderr == null ? "" : stderr.trim();
        if (detail.isEmpty()) return "Shell command failed (exit " + exit + ")";
        if (detail.contains("Is a directory")) return "Cannot open as a file: it is a directory";
        if (detail.contains("Not a directory")) return "Cannot open as a file: not a directory";
        if (detail.contains("No such file")) return "No such file or directory";
        if (detail.contains("Permission denied")) {
            return detail + " (this path is not accessible to the shell user; "
                    + "grant elevated file access or use root)";
        }
        return detail;
    }
}
