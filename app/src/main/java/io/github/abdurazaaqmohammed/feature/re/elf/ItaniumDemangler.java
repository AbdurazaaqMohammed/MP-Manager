package io.github.abdurazaaqmohammed.feature.re.elf;

/**
 * Minimal Itanium C++ ABI demangler covering the shapes that appear in Android
 * NDK libraries: free functions, nested names (Foo::bar), basic types,
 * pointers/references/const, constructors/destructors and the common operator
 * names. Anything outside the supported grammar returns the input unchanged,
 * so callers can always display a string and never a partial guess.
 */
public final class ItaniumDemangler {

    private ItaniumDemangler() {
    }

    public static boolean looksMangled(String name) {
        return name != null && name.length() > 2 && name.startsWith("_Z");
    }

    /** Returns a human-readable form, or the original name when unsupported. */
    public static String demangle(String name) {
        if (!looksMangled(name)) return name;
        try {
            Cursor c = new Cursor(name, 2);
            boolean nested = false;
            if (c.peek() == 'N') {
                nested = true;
                c.pos++;
            }
            boolean constMember = false;
            while (!c.done() && (c.peek() == 'K' || c.peek() == 'V')) {
                if (c.next() == 'K') constMember = true;
            }
            String base = readName(c);
            if (base == null) return name;
            if (nested) {
                StringBuilder sb = new StringBuilder(base);
                while (!c.done() && c.peek() != 'E') {
                    while (!c.done() && (c.peek() == 'K' || c.peek() == 'V')) {
                        if (c.next() == 'K') constMember = true;
                    }
                    if (c.done() || c.peek() == 'E') break;
                    String part = readName(c);
                    if (part == null) return name;
                    sb.append("::").append(part);
                }
                if (!c.done()) c.pos++; // 'E'
                base = sb.toString();
            }
            String params = readTypeList(c);
            if (params == null) return name;
            return base + "(" + params + ")" + (constMember ? " const" : "");
        } catch (RuntimeException e) {
            return name;
        }
    }

    private static String readTypeList(Cursor c) {
        StringBuilder out = new StringBuilder();
        boolean first = true;
        while (!c.done()) {
            String t = readType(c);
            if (t == null) return null;
            if (first && "void".equals(t)) {
                return "";
            }
            if (!first) out.append(", ");
            out.append(t);
            first = false;
        }
        return out.toString();
    }

    private static String readType(Cursor c) {
        if (c.done()) return null;
        char ch = c.next();
        switch (ch) {
            case 'v': return "void";
            case 'w': return "wchar_t";
            case 'b': return "bool";
            case 'c': return "char";
            case 'a': return "signed char";
            case 'h': return "unsigned char";
            case 's': return "short";
            case 't': return "unsigned short";
            case 'i': return "int";
            case 'j': return "unsigned int";
            case 'l': return "long";
            case 'm': return "unsigned long";
            case 'x': return "long long";
            case 'y': return "unsigned long long";
            case 'f': return "float";
            case 'd': return "double";
            case 'e': return "long double";
            case 'z': return "...";
            case 'n': return "__int128";
            case 'o': return "unsigned __int128";
            case 'P': return readType(c) + "*";
            case 'R': return readType(c) + "&";
            case 'O': return readType(c) + "&&";
            case 'K': {
                String inner = readType(c);
                return inner == null ? null : inner + " const";
            }
            case 'V': {
                String inner = readType(c);
                return inner == null ? null : inner + " volatile";
            }
            case 'N': {
                String inner = readType(c);
                if (inner == null) return null;
                if (c.peek() == 'E') c.pos++;
                return inner;
            }
            case 'F': return readFunctionType(c);
            default:
                return null;
        }
    }

    private static String readFunctionType(Cursor c) {
        boolean externC = false;
        if (c.peek() == 'Y') { c.pos++; externC = true; }
        c.pos++; // parameter type count byte (ignored; parse sequentially)
        String params = readTypeListUntilE(c);
        if (params == null) return null;
        c.pos++; // 'E'
        return "void(" + params + ")";
    }

    private static String readTypeListUntilE(Cursor c) {
        StringBuilder out = new StringBuilder();
        boolean first = true;
        while (!c.done() && c.peek() != 'E') {
            String t = readType(c);
            if (t == null) return null;
            if (!first) out.append(", ");
            out.append(t);
            first = false;
        }
        return out.toString();
    }

    private static String readName(Cursor c) {
        if (c.done()) return null;
        char ch = c.peek();
        if (ch == 'S' && c.pos + 1 < c.s.length() && c.s.charAt(c.pos + 1) == 't') {
            c.pos += 2;
            return "std";
        }
        if (ch == 'I') {
            // Template arguments: consume up to the matching 'E' so the next
            // nested component remains parseable. Display keeps the base name.
            return skipTemplates(c);
        }
        if (ch == 'C' || ch == 'D') {
            char kind = c.next();
            if (c.done()) return null;
            char num = c.next();
            if (kind == 'C' && (num == '1' || num == '2' || num == '3')) {
                return null; // constructor: name is the enclosing class
            }
            if (kind == 'D' && (num == '0' || num == '1' || num == '2')) {
                return "~";
            }
            return null;
        }
        if (isDigit(ch)) {
            int len = 0;
            while (!c.done() && isDigit(c.peek())) {
                len = len * 10 + (c.next() - '0');
                if (len > 4096) return null;
            }
            if (len <= 0 || c.pos + len > c.s.length()) return null;
            String out = c.s.substring(c.pos, c.pos + len);
            c.pos += len;
            return out;
        }
        String op = readOperator(c);
        if (op != null) return op;
        return null;
    }

    private static String skipTemplates(Cursor c) {
        int depth = 0;
        while (!c.done()) {
            char ch = c.next();
            if (ch == 'I') depth++;
            else if (ch == 'E') {
                depth--;
                if (depth == 0) break;
            }
        }
        return "<>";
    }

    private static String readOperator(Cursor c) {
        if (c.pos + 1 >= c.s.length()) return null;
        String pair = c.s.substring(c.pos, c.pos + 2);
        switch (pair) {
            case "pl": c.pos += 2; return "operator+";
            case "mi": c.pos += 2; return "operator-";
            case "ml": c.pos += 2; return "operator*";
            case "dv": c.pos += 2; return "operator/";
            case "eq": c.pos += 2; return "operator==";
            case "ne": c.pos += 2; return "operator!=";
            case "lt": c.pos += 2; return "operator<";
            case "gt": c.pos += 2; return "operator>";
            case "le": c.pos += 2; return "operator<=";
            case "ge": c.pos += 2; return "operator>=";
            case "co": c.pos += 2; return "operator~";
            case "nt": c.pos += 2; return "operator!";
            case "aa": c.pos += 2; return "operator&&";
            case "oo": c.pos += 2; return "operator||";
            case "aS": c.pos += 2; return "operator=";
            default: return null;
        }
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static final class Cursor {
        final String s;
        int pos;

        Cursor(String s, int pos) {
            this.s = s;
            this.pos = pos;
        }

        boolean done() {
            return pos >= s.length();
        }

        char peek() {
            return s.charAt(pos);
        }

        char next() {
            return s.charAt(pos++);
        }
    }
}
