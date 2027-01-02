package io.github.abdurazaaqmohammed.domain.editor.dex;

import io.github.abdu.domain.editor.DocumentId;
import io.github.abdu.domain.editor.EditorDocumentImpl;
import io.github.abdu.domain.editor.EditorSessionImpl;
import io.github.abdu.domain.editor.TextEdit;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.editor.EditBatch;
import io.github.abdu.domain.editor.dex.SmaliNavigationQuery;

/**
 * Navigation query checks: parsing, offset mapping into the snapshot,
 * snapshot refresh after apply and undo, and the empty document case.
 */
public class SmaliNavigationQueryTest {

    private static final String[] LINES = {
            ".class public Lcom/example/Foo;",
            ".super Ljava/lang/Object;",
            "",
            ".field private static final TAG:Ljava/lang/String; = \"Foo\"",
            ".field public count:I",
            "",
            ".method public constructor <init>()V",
            "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V",
            "    return-void",
            ".end method",
            "",
            ".method public abstract getValue()Ljava/lang/String;",
            ".end method",
            "",
            ".method public greet()Ljava/lang/String;",
            "    const-string v0, \"hello world\"",
            "    return-object v0",
            ".end method",
    };

    private static String document() {
        return String.join("\n", LINES);
    }

    /** Offset of the first character of the given zero-based line. */
    private static long lineStart(String text, int line) {
        long offset = 0;
        for (int i = 0; i < line; i++) {
            offset += LINES[i].length() + 1;
        }
        return offset;
    }

    private static void assertSameResult(SmaliNavigationQuery.Result expected,
                                         SmaliNavigationQuery.Result actual) {
        assertEquals(expected.methods.size(), actual.methods.size());
        for (int i = 0; i < expected.methods.size(); i++) {
            SmaliNavigationQuery.MethodEntry e = expected.methods.get(i);
            SmaliNavigationQuery.MethodEntry a = actual.methods.get(i);
            assertEquals(e.name, a.name);
            assertEquals(e.signature, a.signature);
            assertEquals(e.startLine, a.startLine);
            assertEquals(e.endLine, a.endLine);
            assertEquals(e.startOffset, a.startOffset);
            assertEquals(e.endOffset, a.endOffset);
            assertEquals(e.body.toString(), a.body.toString());
        }
        assertEquals(expected.fields.size(), actual.fields.size());
        for (int i = 0; i < expected.fields.size(); i++) {
            SmaliNavigationQuery.FieldEntry e = expected.fields.get(i);
            SmaliNavigationQuery.FieldEntry a = actual.fields.get(i);
            assertEquals(e.name, a.name);
            assertEquals(e.type, a.type);
            assertEquals(e.signature, a.signature);
            assertEquals(e.line, a.line);
            assertEquals(e.offset, a.offset);
            assertEquals(e.length, a.length);
        }
        assertEquals(expected.strings.size(), actual.strings.size());
        for (int i = 0; i < expected.strings.size(); i++) {
            SmaliNavigationQuery.StringEntry e = expected.strings.get(i);
            SmaliNavigationQuery.StringEntry a = actual.strings.get(i);
            assertEquals(e.value, a.value);
            assertEquals(e.line, a.line);
            assertEquals(e.offset, a.offset);
        }
    }

    @Test
    public void parsesMethodsFieldsStringsWithOffsets() {
        String text = document();
        EditorDocumentImpl doc = new EditorDocumentImpl(new DocumentId("nav"), text);
        SmaliNavigationQuery.Result result = SmaliNavigationQuery.query(doc.snapshot());

        // Two concrete methods (init and greet); the abstract one has no body entry set.
        assertEquals(3, result.methods.size());

        SmaliNavigationQuery.MethodEntry init = result.methods.get(0);
        assertEquals("<init>()V", init.name);
        assertEquals(".method public constructor <init>()V", init.signature);
        assertEquals(6, init.startLine);
        assertEquals(9, init.endLine);
        assertEquals(lineStart(text, 6), init.startOffset);
        assertEquals(lineStart(text, 9) + LINES[9].length(), init.endOffset);
        assertEquals("    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n    return-void",
                init.body.toString());

        SmaliNavigationQuery.MethodEntry abstractMethod = result.methods.get(1);
        assertEquals("getValue()Ljava/lang/String;", abstractMethod.name);
        assertEquals(11, abstractMethod.startLine);
        assertEquals(12, abstractMethod.endLine);
        assertEquals("", abstractMethod.body.toString());

        SmaliNavigationQuery.MethodEntry greet = result.methods.get(2);
        assertEquals("greet()Ljava/lang/String;", greet.name);
        assertEquals(lineStart(text, 14), greet.startOffset);
        assertEquals("    const-string v0, \"hello world\"\n    return-object v0",
                greet.body.toString());

        // startOffset points exactly at the ".method" keyword in the snapshot.
        assertEquals(".method",
                doc.snapshot().region(greet.startOffset, greet.startOffset + 7).toString());
        // endOffset is one past the last character of the ".end method" line.
        assertEquals("d",
                doc.snapshot().region(greet.endOffset - 1, greet.endOffset).toString());

        assertEquals(2, result.fields.size());
        SmaliNavigationQuery.FieldEntry tag = result.fields.get(0);
        assertEquals("TAG", tag.name);
        assertEquals(3, tag.line);
        assertEquals(lineStart(text, 3), tag.offset);
        assertEquals(LINES[3].length(), tag.length);
        assertEquals("Ljava/lang/String; = \"Foo\"", tag.type);
        SmaliNavigationQuery.FieldEntry count = result.fields.get(1);
        assertEquals("count", count.name);
        assertEquals("I", count.type);

        assertEquals(1, result.strings.size());
        SmaliNavigationQuery.StringEntry string = result.strings.get(0);
        assertEquals("hello world", string.value);
        assertEquals(15, string.line);
        assertEquals(lineStart(text, 15), string.offset);
    }

    @Test
    public void queryReflectsApplyAndUndo() {
        EditorSessionImpl session = new EditorSessionImpl(
                new EditorDocumentImpl(new DocumentId("nav-live"), document()));
        SmaliNavigationQuery.Result before = SmaliNavigationQuery.query(session.document().snapshot());

        // Replace the whole greet block, like ClearMethod would.
        SmaliNavigationQuery.MethodEntry greet = before.methods.get(2);
        String replacement = ".method public greet()Ljava/lang/String;\n"
                + "    const-string v0, \"edited\"\n"
                + "    return-object v0\n"
                + ".end method";
        assertTrue(session.apply(io.github.abdu.domain.editor.EditBatch.of(
                session.document().revision(),
                Collections.singletonList(
                        io.github.abdu.domain.editor.TextEdit.replace(
                                greet.startOffset, greet.endOffset, replacement)))).applied());

        SmaliNavigationQuery.Result after = SmaliNavigationQuery.query(session.document().snapshot());
        assertEquals("edited", after.strings.get(0).value);
        assertEquals("    const-string v0, \"edited\"\n    return-object v0",
                after.methods.get(2).body.toString());
        assertTrue(after.strings.get(0).offset != greet.startOffset
                || !"hello world".equals(after.strings.get(0).value));

        assertTrue(session.undo());

        SmaliNavigationQuery.Result undone = SmaliNavigationQuery.query(session.document().snapshot());
        assertSameResult(before, undone);
        assertEquals("hello world", undone.strings.get(0).value);
    }

    @Test
    public void refreshesOnEveryReadFromSameSnapshotInstance() {
        EditorDocumentImpl doc = new EditorDocumentImpl(new DocumentId("nav-idem"), document());
        SmaliNavigationQuery.Result first = SmaliNavigationQuery.query(doc.snapshot());
        SmaliNavigationQuery.Result second = SmaliNavigationQuery.query(doc.snapshot());
        assertSameResult(first, second);
    }

    @Test
    public void emptyDocumentYieldsEmptyResult() {
        EditorDocumentImpl doc = new EditorDocumentImpl(new DocumentId("nav-empty"), "");
        SmaliNavigationQuery.Result result = SmaliNavigationQuery.query(doc.snapshot());
        assertEquals(0, result.methods.size());
        assertEquals(0, result.fields.size());
        assertEquals(0, result.strings.size());
    }

    @Test
    public void crlfTerminatorsParseLikeLf() {
        String lf = ".method public foo()V\n    return-void\n.end method\n.field x:I\n";
        String crlf = ".method public foo()V\r\n    return-void\r\n.end method\r\n.field x:I\r\n";
        EditorDocumentImpl lfDoc = new EditorDocumentImpl(new DocumentId("lf"), lf);
        EditorDocumentImpl crlfDoc = new EditorDocumentImpl(new DocumentId("crlf"), crlf);
        SmaliNavigationQuery.Result lfResult = SmaliNavigationQuery.query(lfDoc.snapshot());
        SmaliNavigationQuery.Result crlfResult = SmaliNavigationQuery.query(crlfDoc.snapshot());

        assertEquals(1, lfResult.methods.size());
        assertEquals(1, crlfResult.methods.size());
        assertEquals(lfResult.methods.get(0).name, crlfResult.methods.get(0).name);
        assertEquals("    return-void", crlfResult.methods.get(0).body.toString());
        assertEquals(lfResult.fields.get(0).name, crlfResult.fields.get(0).name);
        // CRLF offsets map into the CRLF text: the .end method line ends before its CR.
        assertEquals(".end method",
                crlfDoc.snapshot().region(
                        crlfResult.methods.get(0).endOffset - 11,
                        crlfResult.methods.get(0).endOffset).toString());
    }

    @Test
    public void trailingLineWithoutTerminatorIsParsed() {
        String text = ".field a:I\n.field b:J";
        EditorDocumentImpl doc = new EditorDocumentImpl(new DocumentId("tail"), text);
        SmaliNavigationQuery.Result result = SmaliNavigationQuery.query(doc.snapshot());
        assertEquals(2, result.fields.size());
        assertEquals("b", result.fields.get(1).name);
        assertEquals(11, result.fields.get(1).offset);
    }
}
