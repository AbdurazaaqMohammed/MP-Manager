package modder.hub.dexeditor.smali;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SmaliMethodClearerTest {

    private static final String SMALI =
            ".class public Lcom/example/Foo;\n" +
            ".super Ljava/lang/Object;\n\n" +
            ".field public value:I = 0x7\n\n" +
            ".method public barfoo()V\n" +
            "    .locals 1\n" +
            "    const/4 v0, 0x9\n" +
            "    return-void\n" +
            ".end method\n\n" +
            ".method public foo()V\n" +
            "    .locals 0\n" +
            "    return-void\n" +
            ".end method\n\n" +
            ".method private foo(I)V\n" +
            "    .locals 2\n" +
            "    # user unsaved edit and fake .end method comment\n" +
            "    # .end method\n" +
            "    const/4 v0, 0x5\n" +
            "    return-void\n" +
            ".end method\n\n" +
            ".method static bar(J)J\n" +
            "    .locals 1\n" +
            "    return-void\n" +
            ".end method\n";

    @Test
    public void replacesOnlyExactOverloadAndKeepsUnsavedTextOutsideBody() {
        SmaliMethodClearer.MethodBodyEdit edit =
                SmaliMethodClearer.createBodyEdit(SMALI, "foo", "(I)V");
        String out = SmaliMethodClearer.applyBodyEdit(SMALI, edit);

        assertTrue(out.contains(".field public value:I = 0x7"));
        assertTrue(out.contains(".method public barfoo()V\n    .locals 1\n    const/4 v0, 0x9"));
        assertTrue(out.contains(".method public foo()V\n    .locals 0\n    return-void"));
        assertFalse(out.contains("# user unsaved edit"));
        assertTrue(out.contains(".method private foo(I)V\n    .registers 3\n    return-void\n.end method\n"));
        assertEquals(edit.bodyStartLine, countLineIndexOf(out, "    .registers 3\n    return-void"));
        assertEquals(edit.bodyStartLine + 2, countLineIndexOf(out, ".end method", edit.bodyStartLine));
    }

    @Test
    public void wideStaticAndObjectReturnBodies() {
        String wide = SmaliMethodClearer.applyBodyEdit(SMALI,
                SmaliMethodClearer.createBodyEdit(SMALI, "bar", "(J)J"));
        assertTrue(wide.contains(".method static bar(J)J\n    .registers 3\n    const-wide v0, 0x0\n    return-wide v0"));

        String objSmali = ".method public parse(Ljava/lang/String;)Ljava/lang/Object;\n    return-object v1\n.end method\n";
        String objOut = SmaliMethodClearer.applyBodyEdit(objSmali,
                SmaliMethodClearer.createBodyEdit(objSmali, "parse", "(Ljava/lang/String;)Ljava/lang/Object;"));
        assertTrue(objOut.contains("const v0, 0x0\n    return-object v0\n.end method"));
    }

    @Test
    public void preservesBufferWithoutTrailingNewline() {
        String s = ".method public a()V\n    return-void\n.end method";
        String out = SmaliMethodClearer.applyBodyEdit(s, SmaliMethodClearer.createBodyEdit(s, "a", "()V"));
        assertEquals(".method public a()V\n    .registers 2\n    return-void\n.end method", out);
    }

    @Test(expected = IllegalArgumentException.class)
    public void abstractMethodCannotBeCleared() {
        String s = ".method public abstract a()V\n.end method\n";
        SmaliMethodClearer.createBodyEdit(s, "a", "()V");
    }

    @Test(expected = IllegalArgumentException.class)
    public void unknownMethodThrows() {
        SmaliMethodClearer.createBodyEdit(SMALI, "missing", "()V");
    }

    private static int countLineIndexOf(String text, String needle) {
        return countLineIndexOf(text, needle, 0);
    }

    private static int countLineIndexOf(String text, String needle, int fromLine) {
        String[] lines = text.split("\n", -1);
        StringBuilder prefix = new StringBuilder();
        for (int i = 0; i < fromLine; i++) prefix.append(lines[i]).append('\n');
        int relative = text.indexOf(needle, prefix.length());
        if (relative < 0) throw new AssertionError("needle missing: " + needle);
        int lineNo = 0;
        for (int i = 0; i < relative; i++) if (text.charAt(i) == '\n') lineNo++;
        return lineNo;
    }
}
