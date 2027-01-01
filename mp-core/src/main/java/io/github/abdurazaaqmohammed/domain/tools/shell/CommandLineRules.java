package io.github.abdurazaaqmohammed.domain.tools.shell;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure string rules for the command shell.
 * Every method was copied from CommandShellActivity.
 * The original method name and line number sit in each comment.
 */
public final class CommandLineRules {

    public static final CommandLineRules defaultInstance = new CommandLineRules();

    // Copied constant SU_CMD from CommandShellActivity line 110.
    private static final String SU_CMD = "s" + "u";

    private CommandLineRules() {
    }

    /**
     * Extracted from CommandShellActivity.translateToDeviceShell, line 747.
     * Translates PC/ADB styled commands into native on-device shell commands.
     */
    public String translateToDeviceShell(String rawCommand) {
        if (rawCommand == null) return "";
        String cmd = rawCommand.trim();

        // Strip leading adb variations
        if (cmd.startsWith("adb ")) {
            cmd = cmd.substring(4).trim();
            // Handle optional device selectors like -d, -e, -s <serial>
            while (cmd.startsWith("-")) {
                if (cmd.startsWith("-s ") || cmd.startsWith("-t ")) {
                    int nextSpace = cmd.indexOf(' ', 3);
                    if (nextSpace != -1) {
                        cmd = cmd.substring(nextSpace + 1).trim();
                    } else {
                        cmd = "";
                        break;
                    }
                } else if (cmd.startsWith("-d ") || cmd.startsWith("-e ")) {
                    cmd = cmd.substring(3).trim();
                } else {
                    break;
                }
            }
            if (cmd.startsWith("shell ")) {
                cmd = cmd.substring(6).trim();
            } else if (cmd.equals("shell")) {
                cmd = "whoami";
            }
        } else if (cmd.startsWith("adb\t")) {
            cmd = cmd.substring(4).trim();
            if (cmd.startsWith("shell")) {
                cmd = cmd.substring(5).trim();
            }
        }

        // Strip unwrapped su -c wrappers if user typed them manually
        if (cmd.startsWith(SU_CMD + " -c ")) {
            cmd = cmd.substring(6).trim();
            if ((cmd.startsWith("\"") && cmd.endsWith("\"")) || (cmd.startsWith("'") && cmd.endsWith("'"))) {
                if (cmd.length() >= 2) {
                    cmd = cmd.substring(1, cmd.length() - 1);
                }
            }
        } else if (cmd.equals(SU_CMD)) {
            cmd = "id";
        }

        return cmd.trim();
    }

    /**
     * Extracted from CommandShellActivity.matchesCurrentFilter, line 1423.
     * TextUtils.isEmpty(query) expanded to query == null || query.isEmpty().
     */
    public boolean matchesCurrentFilter(String line, String query) {
        return (query == null || query.isEmpty())
                || line.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
    }

    /**
     * Extracted from the history parsing block in
     * CommandShellActivity.loadBookmarksAndHistory, lines 340-347.
     * Splits stored history, trims entries, drops empty and duplicate entries.
     */
    public String[] parseHistoryEntries(String hist) {
        List<String> parsed = new ArrayList<>();
        if (hist == null || hist.isEmpty()) {
            return new String[0];
        }
        String[] arr = hist.split("\n");
        for (String h : arr) {
            if (!h.trim().isEmpty() && !parsed.contains(h.trim())) {
                parsed.add(h.trim());
            }
        }
        return parsed.toArray(new String[0]);
    }

    /**
     * Extracted from the STDERR_CHUNK branch in
     * CommandShellActivity.flushPendingOutputOnUi, lines 1359-1364.
     * Normalizes line endings and prefixes each non-empty line with "[stderr] ".
     */
    public String[] formatStderrLines(String text) {
        List<String> out = new ArrayList<>();
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        String[] parts = normalized.split("\n", -1);
        for (int i = 0; i < parts.length; i++) {
            if (i == parts.length - 1 && parts[i].isEmpty()) break;
            out.add("[stderr] " + parts[i]);
        }
        return out.toArray(new String[0]);
    }
}
