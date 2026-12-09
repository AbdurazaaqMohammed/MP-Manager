package io.github.abdurazaaqmohammed.feature.re.elf;

/**
 * JNI naming helpers: recognises exported JNI entry points and turns the
 * mangled {@code Java_pkg_Class_method__sig} form into a readable
 * {@code pkg.Class.method(args)} signature for the UI. Display only; the raw
 * symbol name is always kept alongside.
 */
public final class JniNames {

    private JniNames() {
    }

    public static boolean isJniExport(String name) {
        if (name == null || name.isEmpty()) return false;
        return name.startsWith("Java_") || name.equals("JNI_OnLoad") || name.equals("JNI_OnUnload");
    }

    /**
     * Decodes a JNI symbol name. Returns the original string when the name is
     * not a JNI export; returns a best-effort readable form otherwise.
     */
    public static String describe(String name) {
        if (name == null) return "";
        if (name.equals("JNI_OnLoad") || name.equals("JNI_OnUnload")) return name;
        if (!name.startsWith("Java_")) return name;
        String rest = name.substring(5);
        String signature = null;
        int sep = rest.indexOf("__");
        if (sep >= 0) {
            signature = rest.substring(sep + 2);
            rest = rest.substring(0, sep);
        }
        String decoded = decodePart(rest);
        if (decoded == null || decoded.isEmpty()) return name;
        int lastDot = decoded.lastIndexOf('.');
        StringBuilder readable = new StringBuilder(decoded.length() + 16);
        if (lastDot > 0) {
            readable.append(decoded, 0, lastDot).append('.');
            readable.append(decoded.substring(lastDot + 1));
        } else {
            readable.append(decoded);
        }
        readable.append('(');
        if (signature != null) {
            readable.append(decodeSignature(signature));
        }
        readable.append(')');
        return readable.toString();
    }

    /** Class or method portion: '_' is the separator; _1/_2/_3/_0xxxx escapes. */
    public static String decodePart(String encoded) {
        StringBuilder out = new StringBuilder(encoded.length());
        for (int i = 0; i < encoded.length(); i++) {
            char c = encoded.charAt(i);
            if (c != '_') {
                out.append(c);
                continue;
            }
            if (i + 1 >= encoded.length()) {
                out.append('_');
                break;
            }
            char next = encoded.charAt(i + 1);
            if (next == '1') { out.append('_'); i++; }
            else if (next == '2') { out.append(';'); i++; }
            else if (next == '3') { out.append('['); i++; }
            else if (next == '0' && i + 5 < encoded.length()) {
                try {
                    int code = Integer.parseInt(encoded.substring(i + 2, i + 6), 16);
                    out.append((char) code);
                    i += 5;
                } catch (NumberFormatException e) {
                    out.append('.');
                }
            } else {
                out.append('.');
            }
        }
        return out.toString();
    }

    /**
     * Decodes the JNI signature tail (the part after the double underscore),
     * e.g. {@code ILjava_lang_String_2} -> {@code int, String}. The encoded
     * ';' inside descriptors arrives as '_2', so normalise then walk the
     * descriptor grammar.
     */
    public static String decodeSignature(String encoded) {
        if (encoded == null || encoded.isEmpty()) return "";
        // JNI encodes ';' as _2, '[' as _3, '_' inside identifiers as _1, and
        // the package separator '/' inside an object descriptor as a plain '_'.
        String normalized = encoded
                .replace("_1", "\u0001")
                .replace("_2", ";")
                .replace("_3", "[")
                .replace("_", ".")
                .replace("\u0001", "_");
        StringBuilder out = new StringBuilder();
        int[] pos = {0};
        boolean first = true;
        while (pos[0] < normalized.length()) {
            String type = readDescriptor(normalized, pos);
            if (type == null) {
                return encoded; // unknown shape: share the raw tail honestly
            }
            if (!first) out.append(", ");
            out.append(type);
            first = false;
        }
        return out.toString();
    }

    private static String readDescriptor(String s, int[] pos) {
        int start = pos[0];
        while (pos[0] < s.length() && s.charAt(pos[0]) == '[') pos[0]++;
        int dims = pos[0] - start;
        if (pos[0] >= s.length()) return null;
        char ch = s.charAt(pos[0]);
        String base;
        switch (ch) {
            case 'V': pos[0]++; base = "void"; break;
            case 'Z': pos[0]++; base = "boolean"; break;
            case 'B': pos[0]++; base = "byte"; break;
            case 'C': pos[0]++; base = "char"; break;
            case 'S': pos[0]++; base = "short"; break;
            case 'I': pos[0]++; base = "int"; break;
            case 'J': pos[0]++; base = "long"; break;
            case 'F': pos[0]++; base = "float"; break;
            case 'D': pos[0]++; base = "double"; break;
            case 'L': {
                int end = s.indexOf(';', pos[0]);
                if (end < 0) return null;
                base = s.substring(pos[0] + 1, end).replace('/', '.');
                pos[0] = end + 1;
                break;
            }
            default: return null;
        }
        if (dims == 0) return base;
        StringBuilder sb = new StringBuilder(base);
        for (int i = 0; i < dims; i++) sb.append("[]");
        return sb.toString();
    }
}
