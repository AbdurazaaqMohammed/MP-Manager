package modder.hub.dexeditor.smali;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure text model for replacing one Smali method body without touching the rest
 * of the class. Line indices are zero-based so callers can replace the exact
 * range in a Sora Content buffer inside one undoable batch edit.
 */
public final class SmaliMethodClearer {

    private SmaliMethodClearer() {
    }

    public static final class MethodBodyEdit {
        public final int methodLine;
        public final int bodyStartLine;
        public final int bodyEndLine;
        public final String bodyText;

        MethodBodyEdit(int methodLine, int bodyStartLine, int bodyEndLine, String bodyText) {
            this.methodLine = methodLine;
            this.bodyStartLine = bodyStartLine;
            this.bodyEndLine = bodyEndLine;
            this.bodyText = bodyText;
        }
    }

    /**
     * Finds methodName + proto (for example "foo" and "(I)V") and builds its
     * replacement body. The match is exact on the signature token, so overloads
     * and similarly named methods never match by accident.
     */
    public static MethodBodyEdit createBodyEdit(String smali, String methodName, String proto) {
        if (smali == null || methodName == null || proto == null) {
            throw new IllegalArgumentException("Method block not found");
        }
        int openParen = proto.indexOf('(');
        int closeParen = proto.indexOf(')');
        if (openParen != 0 || closeParen <= openParen || closeParen == proto.length() - 1) {
            throw new IllegalArgumentException("Invalid method prototype");
        }
        String needle = methodName + proto;
        String[] lines = smali.split("\n", -1);
        int start = -1;
        boolean isStatic = false;
        for (int i = 0; i < lines.length; i++) {
            String trimmed = lines[i].trim();
            if (!isMethodHeader(trimmed)) continue;
            String signature = lastToken(trimmed);
            if (!needle.equals(signature)) continue;
            start = i;
            for (String token : trimmed.split("\\s+")) {
                if ("static".equals(token)) isStatic = true;
                if ("abstract".equals(token) || "native".equals(token)) {
                    throw new IllegalArgumentException("Cannot clear abstract or native method");
                }
            }
            break;
        }
        if (start == -1) throw new IllegalArgumentException("Method block not found");

        int end = -1;
        for (int i = start + 1; i < lines.length; i++) {
            String trimmed = lines[i].trim();
            if (trimmed.equals(".end method")) {
                end = i;
                break;
            }
        }
        if (end == -1) throw new IllegalArgumentException("Method block not found");

        String returnType = proto.substring(closeParen + 1);
        int paramCount = countParameters(proto.substring(openParen + 1, closeParen));
        String body = buildEmptyBody(returnType, isStatic, paramCount);
        return new MethodBodyEdit(start, start + 1, end, body);
    }

    /** Applies a previously computed body edit to plain text (non-editor fallback). */
    public static String applyBodyEdit(String smali, MethodBodyEdit edit) {
        if (smali == null || edit == null) return smali;
        String[] lines = smali.split("\n", -1);
        StringBuilder sb = new StringBuilder(smali.length() + edit.bodyText.length());
        for (int i = 0; i < edit.bodyStartLine && i < lines.length; i++) {
            sb.append(lines[i]).append('\n');
        }
        sb.append(edit.bodyText);
        if (edit.bodyEndLine < lines.length) {
            for (int i = edit.bodyEndLine; i < lines.length; i++) {
                if (i > edit.bodyEndLine) sb.append('\n');
                sb.append(lines[i]);
            }
        }
        return sb.toString();
    }

    private static boolean isMethodHeader(String trimmed) {
        return trimmed.startsWith(".method")
                && trimmed.length() > 7
                && Character.isWhitespace(trimmed.charAt(7));
    }

    private static String lastToken(String line) {
        for (int i = line.length() - 1; i >= 0; i--) {
            if (Character.isWhitespace(line.charAt(i))) return line.substring(i + 1);
        }
        return line;
    }

    static int countParameters(String params) {
        int count = 0;
        int i = 0;
        while (i < params.length()) {
            char c = params.charAt(i);
            if (c == '[') {
                i++;
                continue;
            }
            if (c == 'L') {
                int semi = params.indexOf(';', i);
                i = semi < 0 ? params.length() : semi + 1;
            } else {
                i++;
            }
            count++;
        }
        return count;
    }

    static String buildEmptyBody(String returnType, boolean isStatic, int paramCount) {
        int numParams = paramCount + (isStatic ? 0 : 1);
        char rc = (returnType == null || returnType.isEmpty()) ? 'V' : returnType.charAt(0);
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
        StringBuilder sb = new StringBuilder();
        for (String line : body) sb.append(line).append('\n');
        return sb.toString();
    }
}
