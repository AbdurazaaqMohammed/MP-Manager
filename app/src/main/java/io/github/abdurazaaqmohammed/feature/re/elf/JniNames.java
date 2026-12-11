package io.github.abdurazaaqmohammed.feature.re.elf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Decodes JNI entry-point symbol names into the Java declaration they serve.
 *
 * <p>The VM mangles a native method name as
 * {@code Java_<mangled class>_<mangled method>[__<mangled signature>]}. This
 * class reverses that transform for display only; it does not resolve or load
 * anything. Unknown or malformed names return {@code null} so callers can fall
 * back to the raw symbol.
 */
public final class JniNames {

    /** Decoded view of one JNI symbol. */
    public static final class Parsed {
        public final String rawName;
        public final String className;
        public final String methodName;
        public final String signature;
        public final List<String> parameterTypes;
        public final String returnType;
        public final boolean special;

        Parsed(String rawName, String className, String methodName, String signature,
               List<String> parameterTypes, String returnType, boolean special) {
            this.rawName = rawName;
            this.className = className;
            this.methodName = methodName;
            this.signature = signature;
            this.parameterTypes = parameterTypes == null
                    ? Collections.<String>emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(parameterTypes));
            this.returnType = returnType;
            this.special = special;
        }

        /** Java-side display form: {@code pkg.Class.method(args)}. */
        public String display() {
            if (special) return rawName;
            StringBuilder sb = new StringBuilder();
            if (className != null && !className.isEmpty()) sb.append(className).append('.');
            sb.append(methodName).append('(');
            for (int i = 0; i < parameterTypes.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(parameterTypes.get(i));
            }
            sb.append(')');
            return sb.toString();
        }

        /** Short class label without the package prefix. */
        public String shortClassName() {
            if (className == null) return "";
            int dot = className.lastIndexOf('.');
            return dot < 0 ? className : className.substring(dot + 1);
        }
    }

    private JniNames() {
    }

    /** Returns the decoded form, or null when the name is not a parseable JNI symbol. */
    public static Parsed parse(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        if ("JNI_OnLoad".equals(raw) || "JNI_OnUnload".equals(raw)) {
            return new Parsed(raw, null, raw, null, null, "jint", true);
        }
        if (!raw.startsWith("Java_")) return null;
        String body = raw.substring(5);
        if (body.isEmpty()) return null;

        int overload = findOverload(body);
        String namePart = overload < 0 ? body : body.substring(0, overload);
        String rawSignature = overload < 0 ? null : body.substring(overload + 2);

        List<String> tokens = splitUnescaped(namePart);
        if (tokens.size() < 1) return null;
        String methodToken = tokens.remove(tokens.size() - 1);
        if (methodToken.isEmpty()) return null;
        String method = decodeEscapes(methodToken);
        if (method.isEmpty()) return null;
        if (tokens.isEmpty()) return null;

        StringBuilder cls = new StringBuilder();
        for (String token : tokens) {
            String part = decodeEscapes(token);
            if (part.isEmpty()) continue;
            if (cls.length() > 0) cls.append('.');
            cls.append(part);
        }
        if (cls.length() == 0) return null;

        List<String> params = null;
        String returnType = null;
        String signature = null;
        if (rawSignature != null) {
            List<String> types = parseSignature(rawSignature);
            if (types == null || types.isEmpty()) return null;
            returnType = types.get(types.size() - 1);
            params = new ArrayList<>(types.subList(0, types.size() - 1));
            signature = decodeMangledSignature(rawSignature);
        }
        return new Parsed(raw, cls.toString(), method, signature,
                params == null ? Collections.<String>emptyList() : params, returnType, false);
    }

    /**
     * Finds the overload separator. It is the first {@code __} whose tail is a
     * complete JNI signature; class/method underscores are always escaped, so a
     * double underscore cannot occur in the name part.
     */
    private static int findOverload(String body) {
        for (int i = 1; i + 2 < body.length(); i++) {
            if (body.charAt(i) != '_' || body.charAt(i + 1) != '_') continue;
            String candidate = body.substring(i + 2);
            if (parseSignature(candidate) != null) return i;
        }
        return -1;
    }

    private static List<String> splitUnescaped(String text) {
        List<String> out = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch != '_') continue;
            if (i + 1 < text.length() && text.charAt(i + 1) >= '0'
                    && text.charAt(i + 1) <= '9') {
                // Escape sequence, not a separator.
                continue;
            }
            out.add(text.substring(start, i));
            start = i + 1;
        }
        out.add(text.substring(start));
        return out;
    }

    private static String decodeEscapes(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '_' && i + 1 < text.length()) {
                char next = text.charAt(i + 1);
                if (next == '1') {
                    sb.append('_');
                    i++;
                    continue;
                }
                if (next == '2') {
                    sb.append(';');
                    i++;
                    continue;
                }
                if (next == '3') {
                    sb.append('[');
                    i++;
                    continue;
                }
                if (next == '0' && i + 5 < text.length()) {
                    try {
                        int value = Integer.parseInt(text.substring(i + 2, i + 6), 16);
                        sb.append((char) value);
                        i += 5;
                        continue;
                    } catch (NumberFormatException ignored) {
                        // fall through and keep the underscore
                    }
                }
            }
            sb.append(ch);
        }
        return sb.toString();
    }

    /**
     * Decodes a mangled JNI descriptor. Here a bare underscore is a package
     * separator ({@code /}); the escaped forms are the same as in names.
     */
    private static String decodeMangledSignature(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch != '_') {
                sb.append(ch);
                continue;
            }
            if (i + 1 < text.length()) {
                char next = text.charAt(i + 1);
                if (next == '1') {
                    sb.append('_');
                    i++;
                    continue;
                }
                if (next == '2') {
                    sb.append(';');
                    i++;
                    continue;
                }
                if (next == '3') {
                    sb.append('[');
                    i++;
                    continue;
                }
                if (next == '0' && i + 5 < text.length()) {
                    try {
                        int value = Integer.parseInt(text.substring(i + 2, i + 6), 16);
                        sb.append((char) value);
                        i += 5;
                        continue;
                    } catch (NumberFormatException ignored) {
                        // fall through and keep the underscore
                    }
                }
                if (!Character.isDigit(next)) {
                    sb.append('/');
                    continue;
                }
            }
            sb.append(ch);
        }
        return sb.toString();
    }

    /**
     * Parses a complete JNI type signature (parameters followed by the return
     * type). Returns null when the signature is not valid or is not exhausted.
     */
    private static List<String> parseSignature(String signature) {
        String decoded = decodeMangledSignature(signature);
        List<String> types = new ArrayList<>();
        int[] pos = {0};
        while (pos[0] < decoded.length()) {
            String type = readType(decoded, pos);
            if (type == null) return null;
            types.add(type);
        }
        return types.isEmpty() ? null : types;
    }

    private static String readType(String s, int[] pos) {
        if (pos[0] >= s.length()) return null;
        char ch = s.charAt(pos[0]++);
        switch (ch) {
            case 'V': return "void";
            case 'Z': return "boolean";
            case 'B': return "byte";
            case 'C': return "char";
            case 'S': return "short";
            case 'I': return "int";
            case 'J': return "long";
            case 'F': return "float";
            case 'D': return "double";
            case '[': {
                String inner = readType(s, pos);
                return inner == null ? null : inner + "[]";
            }
            case 'L': {
                int semi = s.indexOf(';', pos[0]);
                if (semi < 0) return null;
                String name = s.substring(pos[0], semi);
                pos[0] = semi + 1;
                if (name.isEmpty()) return null;
                return name.replace('/', '.');
            }
            default:
                return null;
        }
    }
}
