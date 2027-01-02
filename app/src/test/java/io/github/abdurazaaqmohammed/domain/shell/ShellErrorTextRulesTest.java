package io.github.abdurazaaqmohammed.domain.shell;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import io.github.abdu.domain.shell.ShellErrorTextRules;

public class ShellErrorTextRulesTest {

    @Test
    public void classify_emptyStderr_returnsEmptyOutput() {
        ShellErrorTextRules.Failure nullStderr = ShellErrorTextRules.classify(1, null);
        assertEquals(ShellErrorTextRules.Kind.EMPTY_OUTPUT, nullStderr.kind());
        assertEquals(1, nullStderr.exitCode());
        assertEquals("", nullStderr.target());
        assertEquals("", nullStderr.rawDetail());

        ShellErrorTextRules.Failure blankStderr = ShellErrorTextRules.classify(2, "  ");
        assertEquals(ShellErrorTextRules.Kind.EMPTY_OUTPUT, blankStderr.kind());
        assertEquals(2, blankStderr.exitCode());
    }

    @Test
    public void classify_knownErrors_returnsTypedKind() {
        assertEquals(ShellErrorTextRules.Kind.DIRECTORY_AS_FILE,
                ShellErrorTextRules.classify(1, "ls: Is a directory").kind());
        assertEquals(ShellErrorTextRules.Kind.FILE_AS_DIRECTORY,
                ShellErrorTextRules.classify(1, "Not a directory: x").kind());
        assertEquals(ShellErrorTextRules.Kind.MISSING_PATH,
                ShellErrorTextRules.classify(1, "No such file").kind());

        ShellErrorTextRules.Failure denied = ShellErrorTextRules.classify(1, "Permission denied");
        assertEquals(ShellErrorTextRules.Kind.PERMISSION_DENIED, denied.kind());
        assertEquals(1, denied.exitCode());
        assertEquals("Permission denied", denied.rawDetail());
    }

    @Test
    public void classify_unknownStderr_returnsUnclassifiedWithRawDetail() {
        ShellErrorTextRules.Failure custom = ShellErrorTextRules.classify(5, "custom error");
        assertEquals(ShellErrorTextRules.Kind.UNCLASSIFIED, custom.kind());
        assertEquals(5, custom.exitCode());
        assertEquals("custom error", custom.rawDetail());
    }

    @Test
    public void classify_patternMatching_isCaseSensitive() {
        assertEquals(ShellErrorTextRules.Kind.UNCLASSIFIED,
                ShellErrorTextRules.classify(1, "no such file").kind());
        assertEquals(ShellErrorTextRules.Kind.UNCLASSIFIED,
                ShellErrorTextRules.classify(1, "permission denied").kind());
    }
}