package io.github.abdurazaaqmohammed.domain.editor.bytecode;

import org.objectweb.asm.Type;
import java.io.IOException;
import java.util.Locale;

public final class AnnotationValueRulesImpl implements AnnotationValueRules {

    public AnnotationValueRulesImpl() {}

    @Override
        public boolean isScalar(Object value) {
            return value instanceof Byte || value instanceof Boolean || value instanceof Character
                    || value instanceof Short || value instanceof Integer || value instanceof Long
                    || value instanceof Float || value instanceof Double || value instanceof String
                    || value instanceof Type;
        }

    @Override
        public String valueText(Object value) {
            if (value == null) return "null";
            if (value instanceof String) return quote((String) value);
            if (value instanceof Character) {
                char c = (Character) value;
                if (c >= 0x20 && c < 0x7f && c != '\'' && c != '\\') return "'" + c + "'";
                return String.format(Locale.ROOT, "'\\u%04x'", (int) c);
            }
            if (value instanceof Type) return typeText((Type) value);
            return String.valueOf(value);
        }

    @Override
        public String typeText(Type type) {
            return "type(" + type.getDescriptor() + ")";
        }

    @Override
        public String kindName(Object value) {
            if (value == null) return "value";
            if (value instanceof Type) return "class";
            if (value instanceof String) return "String";
            return value.getClass().getSimpleName().toLowerCase(Locale.ROOT);
        }

    @Override
        public Object parseValue(Object current, String text) throws IOException {
            String value = text == null ? "" : text.trim();
            try {
                if (current instanceof Byte) return Byte.parseByte(value);
                if (current instanceof Short) return Short.parseShort(value);
                if (current instanceof Integer) return Integer.parseInt(value);
                if (current instanceof Long) return Long.parseLong(value);
                if (current instanceof Boolean) {
                    if ("true".equals(value)) return Boolean.TRUE;
                    if ("false".equals(value)) return Boolean.FALSE;
                    throw new IllegalArgumentException("boolean must be true or false");
                }
                if (current instanceof Character) {
                    if (value.length() == 3 && value.startsWith("'") && value.endsWith("'")) {
                        return value.charAt(1);
                    }
                    if (value.length() == 8 && value.startsWith("'\\u") && value.endsWith("'")) {
                        return (char) Integer.parseInt(value.substring(3, 7), 16);
                    }
                    throw new IllegalArgumentException("char must be 'x' or '\\uxxxx'");
                }
                if (current instanceof Float) return Float.parseFloat(value);
                if (current instanceof Double) return Double.parseDouble(value);
                if (current instanceof String) {
                    if (value.length() < 2 || !value.startsWith("\"") || !value.endsWith("\"")) {
                        throw new IllegalArgumentException("string must be quoted");
                    }
                    return parseQuoted(value);
                }
                if (current instanceof Type) {
                    if (!value.startsWith("type(") || !value.endsWith(")")) {
                        throw new IllegalArgumentException("type must be type(descriptor)");
                    }
                    String desc = value.substring(5, value.length() - 1).trim();
                    if (!isValidClassTypeDescriptor(desc)) {
                        throw new IllegalArgumentException("invalid type descriptor: " + desc);
                    }
                    return Type.getType(desc);
                }
            } catch (RuntimeException e) {
                throw new IOException("Bad " + current.getClass().getSimpleName() + " value: "
                        + e.getMessage());
            }
            throw new IOException("This element kind is not editable here.");
        }

    @Override
        public boolean isValidClassTypeDescriptor(String desc) {
            if (desc == null || desc.isEmpty()) return false;
            int dims = 0;
            while (dims < desc.length() && desc.charAt(dims) == '[') dims++;
            if (dims > 255 || dims >= desc.length()) return false;
            String elem = desc.substring(dims);
            if (elem.length() == 1) {
                char c = elem.charAt(0);
                if (c == 'V') return dims == 0;
                return "ZBCSIJFD".indexOf(c) >= 0;
            }
            if (!elem.startsWith("L") || !elem.endsWith(";") || elem.length() < 3) return false;
            String internal = elem.substring(1, elem.length() - 1);
            if (internal.startsWith("/") || internal.endsWith("/") || internal.contains("//")) return false;
            for (int i = 0; i < internal.length(); i++) {
                char c = internal.charAt(i);
                if (c == ';' || c == '[' || c == '.' || c == '(' || c == ')' || Character.isWhitespace(c)) {
                    return false;
                }
            }
            return true;
        }

    private static String parseQuoted(String token) {
                StringBuilder sb = new StringBuilder(token.length());
                int limit = token.length() - 1;
                for (int i = 1; i < limit; i++) {
                    char c = token.charAt(i);
                    if (c != '\\') {
                        sb.append(c);
                        continue;
                    }
                    if (i + 1 >= limit) {
                        throw new IllegalArgumentException("unterminated escape sequence");
                    }
                    char e = token.charAt(++i);
                    switch (e) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (i + 5 > limit) {
                                throw new IllegalArgumentException("incomplete unicode escape");
                            }
                            sb.append((char) Integer.parseInt(token.substring(i + 1, i + 5), 16));
                            i += 4;
                            break;
                        default: throw new IllegalArgumentException("unknown escape: \\" + e);
                    }
                }
                return sb.toString();
            }

    private static String quote(String value) {
                StringBuilder sb = new StringBuilder(value.length() + 8);
                sb.append('"');
                for (int i = 0; i < value.length(); i++) {
                    char c = value.charAt(i);
                    switch (c) {
                        case '"': sb.append("\\\""); break;
                        case '\\': sb.append("\\\\"); break;
                        case '\n': sb.append("\\n"); break;
                        case '\r': sb.append("\\r"); break;
                        case '\t': sb.append("\\t"); break;
                        default:
                            if (c < 0x20) sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                            else sb.append(c);
                    }
                }
                sb.append('"');
                return sb.toString();
            }

}
