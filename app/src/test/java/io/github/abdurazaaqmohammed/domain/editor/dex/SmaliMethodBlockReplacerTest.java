package io.github.abdurazaaqmohammed.domain.editor.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import io.github.abdu.domain.editor.dex.SmaliMethodBlockReplacer;

/**
 * Contract tests for the pure extraction of the method-block splice in
 * SmaliMethodFieldListFragment.clearMethod(). The needle and line-ending
 * semantics below intentionally mirror the legacy inline code. They are
 * parity, not bugs to fix.
 */
public class SmaliMethodBlockReplacerTest {

    private static final String CLASS_HEADER = ".class public LMain;\n";

    @Test
    public void replacesBodyAndKeepsHeaderAndNeighborsVerbatim() {
        String smali = CLASS_HEADER
                + ".method public getName()Ljava/lang/String;\n"
                + "    .registers 1\n"
                + "    const-string v0, \"old\"\n"
                + "    return-object v0\n"
                + ".end method\n"
                + ".source \"Main.java\"\n";
        List<String> newBody = Arrays.asList(
                "    const-string v0, \"new\"",
                "    return-object v0");
        String result = SmaliMethodBlockReplacer.replaceMethodBlock(
                smali, "getName", "()Ljava/lang/String;", newBody);
        String expected = CLASS_HEADER
                + ".method public getName()Ljava/lang/String;\n"
                + "    const-string v0, \"new\"\n"
                + "    return-object v0\n"
                + ".end method\n"
                + ".source \"Main.java\"\n";
        assertEquals(expected, result);
        // Byte-identical header line, preserved verbatim.
        assertEquals(".method public getName()Ljava/lang/String;",
                result.split("\n", -1)[1]);
    }

    @Test
    public void replacesVoidMethodBodyIncludingRegistersDirective() {
        String smali = CLASS_HEADER
                + ".method public doIt()V\n"
                + "    .registers 2\n"
                + "    const v0, 0x0\n"
                + "    return-void\n"
                + ".end method\n";
        List<String> newBody = Arrays.asList("    .registers 1", "    return-void");
        String expected = CLASS_HEADER
                + ".method public doIt()V\n"
                + "    .registers 1\n"
                + "    return-void\n"
                + ".end method\n";
        assertEquals(expected, SmaliMethodBlockReplacer.replaceMethodBlock(
                smali, "doIt", "()V", newBody));
    }

    @Test
    public void returnsNullWhenMethodNotFound() {
        String smali = CLASS_HEADER
                + ".method public other()V\n"
                + "    return-void\n"
                + ".end method\n";
        assertNull(SmaliMethodBlockReplacer.replaceMethodBlock(
                smali, "missing", "()V", Collections.singletonList("    return-void")));
        assertNull(SmaliMethodBlockReplacer.replaceMethodBlock(
                "", "missing", "()V", Collections.singletonList("    return-void")));
    }

    @Test
    public void returnsNullWhenEndMethodMissing() {
        String smali = CLASS_HEADER
                + ".method public broken()V\n"
                + "    return-void\n";
        assertNull(SmaliMethodBlockReplacer.replaceMethodBlock(
                smali, "broken", "()V", Collections.singletonList("    return-void")));
    }

    @Test
    public void protoSelectsTheRightOverload() {
        String first = CLASS_HEADER
                + ".method public foo(I)V\n"
                + "    .registers 2\n"
                + "    const v0, 0x1\n"
                + "    return-void\n"
                + ".end method\n"
                + ".method public foo(Ljava/lang/String;)V\n"
                + "    .registers 2\n"
                + "    const-string v0, \"s\"\n"
                + "    return-void\n"
                + ".end method\n";
        String expectedFirstReplaced = CLASS_HEADER
                + ".method public foo(I)V\n"
                + "    .registers 2\n"
                + "    const v0, 0x2\n"
                + "    return-void\n"
                + ".end method\n"
                + ".method public foo(Ljava/lang/String;)V\n"
                + "    .registers 2\n"
                + "    const-string v0, \"s\"\n"
                + "    return-void\n"
                + ".end method\n";
        assertEquals(expectedFirstReplaced, SmaliMethodBlockReplacer.replaceMethodBlock(
                first, "foo", "(I)V",
                Arrays.asList("    .registers 2", "    const v0, 0x2", "    return-void")));

        String expectedSecondReplaced = CLASS_HEADER
                + ".method public foo(I)V\n"
                + "    .registers 2\n"
                + "    const v0, 0x1\n"
                + "    return-void\n"
                + ".end method\n"
                + ".method public foo(Ljava/lang/String;)V\n"
                + "    .registers 2\n"
                + "    const-string v0, \"t\"\n"
                + "    return-void\n"
                + ".end method\n";
        assertEquals(expectedSecondReplaced, SmaliMethodBlockReplacer.replaceMethodBlock(
                first, "foo", "(Ljava/lang/String;)V",
                Arrays.asList("    .registers 2", "    const-string v0, \"t\"", "    return-void")));
    }

    /**
     * Documented behavior: line endings are preserved via split("\n", -1), exactly
     * like the legacy splice. "\r" stays attached to untouched line content. The
     * header keeps its "\r" because trim() strips it only for matching. Inserted
     * body lines join with plain "\n".
     */
    @Test
    public void crlfEndingsArePreservedOnUntouchedLines() {
        String smali = ".class public LMain;\r\n"
                + ".method public getName()Ljava/lang/String;\r\n"
                + "    .registers 1\r\n"
                + "    const-string v0, \"old\"\r\n"
                + "    return-object v0\r\n"
                + ".end method\r\n";
        String expected = ".class public LMain;\r\n"
                + ".method public getName()Ljava/lang/String;\r\n"
                + "    const-string v0, \"bye\"\n"
                + ".end method\r\n";
        assertEquals(expected, SmaliMethodBlockReplacer.replaceMethodBlock(
                smali, "getName", "()Ljava/lang/String;",
                Collections.singletonList("    const-string v0, \"bye\"")));
    }

    @Test
    public void joinsBodyLinesOnePerLineAndPreservesTrailingNewline() {
        String smali = CLASS_HEADER
                + ".method public a()V\n"
                + "    return-void\n"
                + ".end method\n";
        List<String> newBody = Arrays.asList(
                "    const v0, 0x1",
                "    const v1, 0x2",
                "    return v1");
        // The input ends with "\n". split("\n", -1) keeps a final "" element, so
        // the trailing newline survives the splice.
        String expected = CLASS_HEADER
                + ".method public a()V\n"
                + "    const v0, 0x1\n"
                + "    const v1, 0x2\n"
                + "    return v1\n"
                + ".end method\n";
        assertEquals(expected, SmaliMethodBlockReplacer.replaceMethodBlock(
                smali, "a", "()V", newBody));

        // Pins the splice algorithm: the final line element is emitted without an
        // appended newline, so input without a trailing newline stays without one.
        String noTrailing = CLASS_HEADER
                + ".method public a()V\n"
                + "    return-void\n"
                + ".end method";
        String expectedNoTrailing = CLASS_HEADER
                + ".method public a()V\n"
                + "    const v0, 0x1\n"
                + "    return v0\n"
                + ".end method";
        assertEquals(expectedNoTrailing, SmaliMethodBlockReplacer.replaceMethodBlock(
                noTrailing, "a", "()V", Arrays.asList("    const v0, 0x1", "    return v0")));
    }

    /**
     * Parity with the legacy clearMethod() splice: the needle is located with a
     * plain {@code contains(methodSimpleName + methodProto)} on the trimmed line.
     * A substring hit without token boundaries matches. This is intentional
     * parity with the current behavior, not a bug to fix.
     */
    @Test
    public void needleMatchesWithPlainContainsSemantics() {
        String smali = CLASS_HEADER
                + ".method public getName()Ljava/lang/String;\n"
                + "    const-string v0, \"x\"\n"
                + "    return-object v0\n"
                + ".end method\n";
        // "ame()Ljava/lang/String;" is a substring of "getName()Ljava/lang/String;".
        List<String> newBody = Collections.singletonList("    const-string v0, \"y\"");
        String expected = CLASS_HEADER
                + ".method public getName()Ljava/lang/String;\n"
                + "    const-string v0, \"y\"\n"
                + ".end method\n";
        assertEquals(expected, SmaliMethodBlockReplacer.replaceMethodBlock(
                smali, "ame()Ljava/lang/String", ";", newBody));
    }
}
