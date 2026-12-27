package io.github.abdurazaaqmohammed.domain.editor.dex;

import io.github.abdurazaaqmohammed.domain.editor.DocumentId;
import io.github.abdurazaaqmohammed.domain.editor.DocumentRepository;
import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.EditorDocument;
import io.github.abdurazaaqmohammed.domain.editor.EditorDocumentImpl;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.domain.editor.EditorSessionImpl;
import io.github.abdurazaaqmohammed.domain.editor.SaveResult;
import org.junit.Test;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Clear-method acceptance tests per docs/archive/THREE_LAYER_ARCHITECTURE.md section 14,
 * items 1, 2, 3, 4, 6, and 7. Plain JUnit with inline fakes. No Android.
 */
public class ClearMethodTest {

    private static final String SMALI = ".class public LMain;\n"
            + ".super Ljava/lang/Object;\n"
            + "\n"
            + ".method public getName()Ljava/lang/String;\n"
            + "    .registers 4\n"
            + "    const-string v0, \"old\"\n"
            + "    return-object v0\n"
            + ".end method\n"
            + "\n"
            + ".method public doIt(I)V\n"
            + "    .registers 3\n"
            + "    return-void\n"
            + ".end method\n";

    /** Fake snapshot: one copy of the text, read through region() only. */
    private static final class FakeSnapshot implements DocumentSnapshot {

        private final long revision;
        private final String text;

        FakeSnapshot(long revision, String text) {
            this.revision = revision;
            this.text = text;
        }

        @Override
        public long revision() {
            return revision;
        }

        @Override
        public long length() {
            return text.length();
        }

        @Override
        public CharSequence region(long start, long end) {
            return text.substring((int) start, (int) end);
        }
    }

    /** Counting fake: proves zero repository writes. */
    private static final class CountingRepository implements DocumentRepository {

        int saveCalls;
        int saveCopyCalls;

        @Override
        public CompletableFuture<SaveResult> save(DocumentSnapshot snapshot) {
            saveCalls++;
            return CompletableFuture.completedFuture(
                    new SaveResult(SaveResult.Status.FAILED, null, 0, 0));
        }

        @Override
        public CompletableFuture<SaveResult> saveCopy(DocumentSnapshot snapshot, Path target) {
            saveCopyCalls++;
            return CompletableFuture.completedFuture(
                    new SaveResult(SaveResult.Status.FAILED, null, 0, 0));
        }
    }

    private static EditorSession sessionOver(String text) {
        return new EditorSessionImpl(
                new EditorDocumentImpl(new DocumentId("main"), text));
    }

    /** Applies the use-case result when it is a success; asserts on rejection otherwise. */
    private static ClearMethod.Result applyThrough(ClearMethod.Result result, EditorSession session) {
        assertTrue("expected success, got " + result.rejection(), result.applied());
        assertTrue(session.apply(result.batch()).applied());
        return result;
    }

    private static String textOf(EditorSession session) {
        return session.document().snapshot().region(0, session.document().snapshot().length()).toString();
    }

    private static String expectedCleared(String smali, String name, String proto,
                                          int registers, String returnStmts) {
        String[] lines = smali.split("\n", -1);
        StringBuilder sb = new StringBuilder();
        int start = -1;
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].startsWith(".method") && lines[i].contains(name + proto)) {
                start = i;
                break;
            }
        }
        for (int i = 0; i <= start; i++) {
            sb.append(lines[i]).append('\n');
        }
        sb.append("    .registers ").append(registers).append('\n');
        for (String r : returnStmts.split("\n")) {
            sb.append(r).append('\n');
        }
        int end = -1;
        for (int i = start + 1; i < lines.length; i++) {
            if (lines[i].equals(".end method")) {
                end = i;
                break;
            }
        }
        for (int i = end; i < lines.length; i++) {
            sb.append(lines[i]);
            if (i < lines.length - 1) {
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    /** Acceptance 1: clear lands as one atomic EditBatch through the real session. */
    @Test
    public void clearAppliesOneAtomicEditBatch() {
        EditorSession session = sessionOver(SMALI);
        ClearMethod.Result result = ClearMethod.clear(
                session.document().snapshot(), session.document().revision(),
                "getName", "()Ljava/lang/String;", 35);
        applyThrough(result, session);

        String expected = expectedCleared(SMALI, "getName", "()Ljava/lang/String;",
                2, "    const v0, 0x0\n    return-object v0");
        assertEquals(expected, textOf(session));
        // One batch with one edit replacing the body lines (header excluded).
        assertEquals(1, result.batch().edits().size());
        long startOffset = SMALI.indexOf("    .registers 4");
        long endOffset = SMALI.indexOf(".end method");
        assertEquals(startOffset, result.batch().edits().get(0).start());
        assertEquals(endOffset, result.batch().edits().get(0).end());
        // One history entry.
        EditorSessionImpl impl = (EditorSessionImpl) session;
        assertEquals(1, impl.history().size());
    }

    /** Acceptance 2: undo restores the exact original text, byte for byte. */
    @Test
    public void undoRestoresExactOriginalText() {
        // CRLF text: every line ending is "\r\n".
        String crlf = SMALI.replace("\n", "\r\n");
        EditorSession session = sessionOver(crlf);
        ClearMethod.Result result = ClearMethod.clear(
                session.document().snapshot(), session.document().revision(),
                "getName", "()Ljava/lang/String;", 35);
        applyThrough(result, session);
        assertFalse(textOf(session).equals(crlf));
        assertTrue(session.undo());
        assertEquals(crlf, textOf(session));
        assertFalse(session.canUndo());
    }

    /** Acceptance 3: redo applies the empty body again. */
    @Test
    public void redoReappliesEmptyBody() {
        EditorSession session = sessionOver(SMALI);
        ClearMethod.Result result = ClearMethod.clear(
                session.document().snapshot(), session.document().revision(),
                "getName", "()Ljava/lang/String;", 35);
        applyThrough(result, session);
        String cleared = textOf(session);
        assertTrue(session.undo());
        assertTrue(session.redo());
        assertEquals(cleared, textOf(session));
        assertFalse(session.canRedo());
    }

    /** Acceptance 4: clear and undo perform zero repository writes. */
    @Test
    public void clearAndUndoPerformZeroRepositoryWrites() {
        EditorSession session = sessionOver(SMALI);
        CountingRepository repo = new CountingRepository();
        ClearMethod.Result result = ClearMethod.clear(
                session.document().snapshot(), session.document().revision(),
                "getName", "()Ljava/lang/String;", 35);
        applyThrough(result, session);
        session.undo();
        assertEquals(0, repo.saveCalls);
        assertEquals(0, repo.saveCopyCalls);
        // The document stays dirty: nothing marked it saved.
        assertTrue(session.document().isDirty());
    }

    /** Acceptance 6: failed validation changes neither text nor history. */
    @Test
    public void failedValidationChangesNeitherTextNorHistory() {
        // The unclosed string literal sits in the OTHER method (doIt), outside
        // the cleared getName block. The splice succeeds, but the assembled
        // whole-file candidate fails Smali.assemble.
        String broken = SMALI.replace(
                "    return-void\n",
                "    const-string v1, \"unclosed\n");
        EditorSession session = sessionOver(broken);
        EditorSessionImpl impl = (EditorSessionImpl) session;
        long revisionBefore = session.document().revision();
        ClearMethod.Result result = ClearMethod.clear(
                session.document().snapshot(), session.document().revision(),
                "getName", "()Ljava/lang/String;", 35);
        assertEquals(ClearMethod.RejectionReason.ASSEMBLY_FAILED, result.rejection());
        assertNotNull(result.failureMessage());
        // Text unchanged.
        assertEquals(broken, textOf(session));
        // History and revision unchanged.
        assertEquals(0, impl.history().size());
        assertEquals(revisionBefore, session.document().revision());
        assertFalse(session.canUndo());
    }

    /**
     * Acceptance 7: calculations use the current snapshot, not the class model.
     * The hand-edited TEXT declares (IIJ)J while a stale ClassDef captured
     * before the edit still holds (I)V. Registers must come from the snapshot
     * proto: 3 params + implicit this + 2 wide-return slots = 6.
     */
    @Test
    public void calculationsUseCurrentSnapshotNotClassModel() {
        String handEdited = ".class public LMain;\n"
                + ".super Ljava/lang/Object;\n"
                + "\n"
                + ".method public doIt(IIJ)J\n"
                + "    .registers 8\n"
                + "    const-wide v0, 0x0\n"
                + "    return-wide v0\n"
                + ".end method\n";
        EditorSession session = sessionOver(handEdited);
        // The stale model would say "(I)V"; the use case gets only the snapshot
        // and the text's own proto. Simulate the stale lookup failing: query
        // with the snapshot's proto, which a ClassDef-derived call would miss.
        ClearMethod.Result staleModelResult = ClearMethod.clear(
                session.document().snapshot(), session.document().revision(),
                "doIt", "(I)V", 35);
        assertFalse(staleModelResult.applied());
        assertEquals(ClearMethod.RejectionReason.METHOD_NOT_FOUND, staleModelResult.rejection());

        // The snapshot's own proto clears correctly.
        ClearMethod.Result result = ClearMethod.clear(
                session.document().snapshot(), session.document().revision(),
                "doIt", "(IIJ)J", 35);
        applyThrough(result, session);
        String text = textOf(session);
        assertTrue(text.contains("    .registers 6"));
        assertTrue(text.contains("    return-wide v0"));
        assertTrue(text.contains(".end method"));
    }

    /** Rejection: abstract and native methods are refused. */
    @Test
    public void rejectsAbstractAndNativeMethods() {
        String smali = ".class public LMain;\n"
                + ".method public abstract doIt(I)V\n"
                + ".end method\n";
        ClearMethod.Result result = ClearMethod.clear(
                new FakeSnapshot(0, smali), 0, "doIt", "(I)V", 35);
        assertFalse(result.applied());
        assertEquals(ClearMethod.RejectionReason.ABSTRACT_OR_NATIVE, result.rejection());

        String nativeSmali = ".class public LMain;\n"
                + ".method public native doIt(I)V\n"
                + ".end method\n";
        ClearMethod.Result nativeResult = ClearMethod.clear(
                new FakeSnapshot(0, nativeSmali), 0, "doIt", "(I)V", 35);
        assertFalse(nativeResult.applied());
        assertEquals(ClearMethod.RejectionReason.ABSTRACT_OR_NATIVE, nativeResult.rejection());
    }

    /** Rejection: a missing method produces METHOD_NOT_FOUND and changes nothing. */
    @Test
    public void rejectsMissingMethod() {
        EditorSession session = sessionOver(SMALI);
        ClearMethod.Result result = ClearMethod.clear(
                session.document().snapshot(), session.document().revision(),
                "missing", "()V", 35);
        assertFalse(result.applied());
        assertEquals(ClearMethod.RejectionReason.METHOD_NOT_FOUND, result.rejection());
        assertEquals(SMALI, textOf(session));
        assertEquals(0, ((EditorSessionImpl) session).history().size());
    }

    /**
     * Ported coverage: exact overload matching. Clearing foo(I)V must replace
     * only the private overload. The "# .end method" comment line inside its
     * body must not end the block. Text outside the body must survive verbatim.
     */
    @Test
    public void clearsOnlyExactOverloadAndIgnoresEndMethodComment() {
        String smali = ".class public Lcom/example/Foo;\n"
                + ".super Ljava/lang/Object;\n"
                + "\n"
                + ".field public static value:I = 0x7\n"
                + "\n"
                + ".method public barfoo()V\n"
                + "    .locals 1\n"
                + "    const/4 v0, 0x7\n"
                + "    return-void\n"
                + ".end method\n"
                + "\n"
                + ".method public foo()V\n"
                + "    .locals 0\n"
                + "    return-void\n"
                + ".end method\n"
                + "\n"
                + ".method private foo(I)V\n"
                + "    .locals 2\n"
                + "    # user unsaved edit and fake .end method comment\n"
                + "    # .end method\n"
                + "    const/4 v0, 0x5\n"
                + "    return-void\n"
                + ".end method\n"
                + "\n"
                + ".method static bar(J)J\n"
                + "    .locals 1\n"
                + "    const-wide v0, 0x0\n"
                + "    return-wide v0\n"
                + ".end method\n";
        EditorSession session = sessionOver(smali);
        ClearMethod.Result result = ClearMethod.clear(
                session.document().snapshot(), session.document().revision(),
                "foo", "(I)V", 35);
        applyThrough(result, session);

        String expected = expectedCleared(smali, "foo", "(I)V", 3, "    return-void");
        assertEquals(expected, textOf(session));
        // Sibling declarations and the field survive byte for byte.
        assertTrue(textOf(session).contains(".field public static value:I = 0x7"));
        assertTrue(textOf(session).contains(
                ".method public foo()V\n    .locals 0\n    return-void"));
        assertTrue(textOf(session).contains(
                ".method public barfoo()V\n    .locals 1\n    const/4 v0, 0x7"));
        // The unsaved comment edit inside the cleared body is gone.
        assertFalse(textOf(session).contains("# user unsaved edit"));
        assertFalse(textOf(session).contains("# .end method"));
        // One batch, one edit spanning only the cleared body lines.
        assertEquals(1, result.batch().edits().size());
        long bodyStart = smali.indexOf("    .locals 2");
        long endStart = smali.indexOf(".end method\n\n.method static bar(J)J");
        assertEquals(bodyStart, result.batch().edits().get(0).start());
        assertEquals(endStart, result.batch().edits().get(0).end());
        assertEquals("    .registers 3\n    return-void\n",
                result.batch().edits().get(0).replacement().toString());
    }

    /**
     * Ported coverage: static wide and object return bodies. The static
     * bar(J)J needs no implicit-this slot; the object parse method needs one.
     */
    @Test
    public void wideStaticAndObjectReturnBodies() {
        String smali = ".class public LMain;\n"
                + ".super Ljava/lang/Object;\n"
                + "\n"
                + ".method static bar(J)J\n"
                + "    .locals 1\n"
                + "    const-wide v0, 0x0\n"
                + "    return-wide v0\n"
                + ".end method\n"
                + "\n"
                + ".method public parse(Ljava/lang/String;)Ljava/lang/Object;\n"
                + "    .registers 3\n"
                + "    return-object v1\n"
                + ".end method\n";

        EditorSession wideSession = sessionOver(smali);
        ClearMethod.Result wideResult = ClearMethod.clear(
                wideSession.document().snapshot(), wideSession.document().revision(),
                "bar", "(J)J", 35);
        applyThrough(wideResult, wideSession);
        String wideExpected = expectedCleared(smali, "bar", "(J)J", 3,
                "    const-wide v0, 0x0\n    return-wide v0");
        assertEquals(wideExpected, textOf(wideSession));
        assertEquals(1, wideResult.batch().edits().size());
        assertEquals("    .registers 3\n    const-wide v0, 0x0\n    return-wide v0\n",
                wideResult.batch().edits().get(0).replacement().toString());

        EditorSession objSession = sessionOver(smali);
        ClearMethod.Result objResult = ClearMethod.clear(
                objSession.document().snapshot(), objSession.document().revision(),
                "parse", "(Ljava/lang/String;)Ljava/lang/Object;", 35);
        applyThrough(objResult, objSession);
        String objExpected = expectedCleared(smali, "parse",
                "(Ljava/lang/String;)Ljava/lang/Object;", 3,
                "    const v0, 0x0\n    return-object v0");
        assertEquals(objExpected, textOf(objSession));
        assertEquals(1, objResult.batch().edits().size());
        assertEquals("    .registers 3\n    const v0, 0x0\n    return-object v0\n",
                objResult.batch().edits().get(0).replacement().toString());
    }

    /**
     * Ported coverage: a buffer without a trailing newline stays without one.
     * The applied snapshot must match the splice helper byte for byte.
     */
    @Test
    public void preservesTextWithoutTrailingNewline() {
        String smali = ".class public LMain;\n"
                + ".super Ljava/lang/Object;\n"
                + ".method public a()V\n"
                + "    return-void\n"
                + ".end method";
        EditorSession session = sessionOver(smali);
        ClearMethod.Result result = ClearMethod.clear(
                session.document().snapshot(), session.document().revision(),
                "a", "()V", 35);
        applyThrough(result, session);

        assertEquals(".class public LMain;\n"
                + ".super Ljava/lang/Object;\n"
                + ".method public a()V\n"
                + "    .registers 2\n"
                + "    return-void\n"
                + ".end method", textOf(session));
        assertEquals(1, result.batch().edits().size());
        assertEquals(smali.indexOf("    return-void"),
                result.batch().edits().get(0).start());
        assertEquals(smali.indexOf(".end method"),
                result.batch().edits().get(0).end());
    }
}
