package io.github.abdurazaaqmohammed.domain.editor.dex;

import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.EditBatch;
import io.github.abdurazaaqmohammed.domain.editor.TextEdit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Clear-method business use case. Reads ONLY the document snapshot.
 * Locates the .method/.end method lines, computes the empty body from the
 * current declaration, generates one method-range EditBatch, and validates
 * the candidate with Smali.assemble. Validation failure produces a typed
 * rejection and never throws across the boundary. Writes no files.
 */
public final class ClearMethod {

    private ClearMethod() {
    }

    /** Typed rejections. UI text is composed at the UI boundary. */
    public enum RejectionReason {
        METHOD_NOT_FOUND,
        END_METHOD_NOT_FOUND,
        ABSTRACT_OR_NATIVE,
        ASSEMBLY_FAILED,
        READ_FAILED
    }

    /** Pure result: one batch, or one typed rejection. */
    public static final class Result {

        private final EditBatch batch;
        private final RejectionReason rejection;
        private final String failureMessage;

        private Result(EditBatch batch, RejectionReason rejection, String failureMessage) {
            this.batch = batch;
            this.rejection = rejection;
            this.failureMessage = failureMessage;
        }

        static Result success(EditBatch batch) {
            return new Result(batch, null, null);
        }

        static Result reject(RejectionReason reason, String message) {
            return new Result(null, reason, message);
        }

        public boolean applied() {
            return batch != null;
        }

        public EditBatch batch() {
            return batch;
        }

        public RejectionReason rejection() {
            return rejection;
        }

        public String failureMessage() {
            return failureMessage;
        }
    }

    /**
     * Computes the clear-method batch from the snapshot text at the given
     * base revision. The snapshot supplies every fact: header text, register
     * count, and validation target. The ClassDef model is never consulted.
     */
    public static Result clear(DocumentSnapshot snapshot, long baseRevision,
                               String methodSimpleName, String methodProto, int dexVersion) {
        final String text;
        try {
            text = snapshot.region(0, snapshot.length()).toString();
            if (text == null) {
                return Result.reject(RejectionReason.READ_FAILED, "Cannot read snapshot");
            }
        } catch (Throwable t) {
            return Result.reject(RejectionReason.READ_FAILED, String.valueOf(t.getMessage()));
        }

        // Parse the method block from the snapshot, mirroring the legacy
        // needle semantics of SmaliMethodBlockReplacer.
        String[] lines = text.split("\n", -1);
        String needle = methodSimpleName + methodProto;
        int start = -1;
        for (int i = 0; i < lines.length; i++) {
            String t = lines[i].trim();
            if (t.startsWith(".method") && t.contains(needle)) {
                start = i;
                break;
            }
        }
        if (start == -1) {
            return Result.reject(RejectionReason.METHOD_NOT_FOUND, "Method block not found");
        }
        int end = -1;
        for (int i = start + 1; i < lines.length; i++) {
            if (lines[i].trim().startsWith(".end method")) {
                end = i;
                break;
            }
        }
        if (end == -1) {
            return Result.reject(RejectionReason.END_METHOD_NOT_FOUND, "Method block not found");
        }

        // Compute the empty body from the CURRENT snapshot declaration.
        String headerLine = lines[start].trim();
        int parenIdx = headerLine.indexOf('(');
        if (parenIdx == -1) {
            return Result.reject(RejectionReason.METHOD_NOT_FOUND, "Malformed method header");
        }
        // Smali parameter descriptors contain no ')', so the first close
        // parenthesis ends the parameter list; the rest is the return type.
        String protoAndReturn = headerLine.substring(parenIdx);
        int close = protoAndReturn.indexOf(')');
        if (close == -1) {
            return Result.reject(RejectionReason.METHOD_NOT_FOUND, "Malformed method header");
        }
        String proto = protoAndReturn.substring(0, close + 1);
        String returnType = protoAndReturn.substring(close + 1);

        // Modifier tokens sit between the .method keyword and the '('.
        // Abstract and native methods carry no body to clear; the snapshot
        // header alone answers this, without the ClassDef model.
        boolean isStatic = false;
        for (String token : headerLine.substring(0, parenIdx).split("\\s+")) {
            if (token.equals("abstract") || token.equals("native")) {
                return Result.reject(RejectionReason.ABSTRACT_OR_NATIVE,
                        "Cannot clear abstract or native method");
            }
            if (token.equals("static")) {
                isStatic = true;
            }
        }
        int paramCount = countParams(proto);
        int numParams = paramCount + (isStatic ? 0 : 1);
        char rc = returnType.isEmpty() ? 'V' : returnType.charAt(0);
        boolean wide = rc == 'J' || rc == 'D';
        int registers = numParams + (wide ? 2 : 1);

        List<String> body = new ArrayList<>();
        body.add("    .registers " + registers);
        if (rc == 'V') {
            body.add("    return-void");
        } else if (rc == 'Z' || rc == 'B' || rc == 'S' || rc == 'C' || rc == 'I') {
            body.add("    const/4 v0, 0x0");
            body.add("    return v0");
        } else if (rc == 'F') {
            body.add("    const v0, 0x0");
            body.add("    return v0");
        } else if (wide) {
            body.add("    const-wide v0, 0x0");
            body.add("    return-wide v0");
        } else {
            body.add("    const v0, 0x0");
            body.add("    return-object v0");
        }

        // Candidate result through the moved splice helper.
        String candidate = SmaliMethodBlockReplacer.replaceMethodBlock(
                text, methodSimpleName, methodProto, body);
        if (candidate == null) {
            return Result.reject(RejectionReason.METHOD_NOT_FOUND, "Method block not found");
        }

        // Validate the candidate. The smali library is JVM-callable.
        try {
            com.android.tools.smali.smali2.Smali.assemble(
                    candidate,
                    io.github.abdurazaaqmohammed.domain.editor.dex.SmaliAssembleOptions.OPTIONS,
                    dexVersion);
        } catch (Throwable t) {
            return Result.reject(RejectionReason.ASSEMBLY_FAILED, String.valueOf(t.getMessage()));
        }

        // One TextEdit spanning the body lines. start points at the header
        // line, so the edit range begins at the line AFTER the header and
        // ends at the start of the ".end method" line. The header survives
        // verbatim, exactly like the splice helper output.
        long editStart = startLineOffset(lines, start + 1);
        long editEnd = startLineOffset(lines, end);
        TextEdit edit = TextEdit.replace(editStart, editEnd, bodyText(body));

        EditBatch batch;
        try {
            batch = EditBatch.of(baseRevision, Collections.singletonList(edit));
        } catch (IllegalArgumentException e) {
            return Result.reject(RejectionReason.READ_FAILED, String.valueOf(e.getMessage()));
        }
        return Result.success(batch);
    }

    /** Counts top-level parameter types in a smali proto like (IIJLjava/lang/String;)V. */
    private static int countParams(String proto) {
        String params = proto.substring(1, proto.lastIndexOf(')'));
        int count = 0;
        int i = 0;
        while (i < params.length()) {
            char c = params.charAt(i);
            if (c == 'L') {
                i = params.indexOf(';', i);
                if (i == -1) {
                    break;
                }
                i++;
            } else if (c == '[') {
                // The array prefix belongs to the following type; keep scanning.
                i++;
            } else {
                i++;
            }
            if (c != '[') {
                count++;
            }
        }
        return count;
    }

    /** Start offset of a line, counting the "\n" separators split() consumed. */
    private static long startLineOffset(String[] lines, int lineIndex) {
        long offset = 0;
        for (int i = 0; i < lineIndex; i++) {
            offset += lines[i].length() + 1;
        }
        return offset;
    }

    /** Joins body lines the same way the splice helper does. */
    private static String bodyText(List<String> body) {
        StringBuilder sb = new StringBuilder();
        for (String b : body) {
            sb.append(b).append('\n');
        }
        return sb.toString();
    }
}
