package io.github.abdurazaaqmohammed.domain.shell;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ShellErrorTextRulesTest {

    private final ShellErrorTextRules rules = ShellErrorTextRules.defaultInstance;

    @Test
    public void describeFailure_emptyStderr_returnsGenericMessage() {
        assertEquals("Shell command failed (exit 1)", rules.describeFailure(1, null));
        assertEquals("Shell command failed (exit 2)", rules.describeFailure(2, "  "));
    }

    @Test
    public void describeFailure_knownErrorsAndCustomText_returnsMappedMessage() {
        assertEquals("Cannot open as a file: it is a directory", rules.describeFailure(1, "ls: Is a directory"));
        assertEquals("Cannot open as a file: not a directory", rules.describeFailure(1, "Not a directory: x"));
        assertEquals("No such file or directory", rules.describeFailure(1, "No such file"));
        assertEquals(
                "Permission denied (this path is not accessible to the shell user; grant elevated file access or use root)",
                rules.describeFailure(1, "Permission denied"));
        assertEquals("custom error", rules.describeFailure(5, "custom error"));
        assertEquals("no such file", rules.describeFailure(1, "no such file"));
    }
}
