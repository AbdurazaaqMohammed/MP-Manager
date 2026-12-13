package io.github.abdurazaaqmohammed.re.jasm;

import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Edits single-valued constant elements of class, field and method
 * annotations.
 *
 * <p>Only scalar elements are writable: byte, boolean, char, short, int, long,
 * float, double, String and class literals ({@link Type}). Array, enum and
 * nested-annotation values stay read-only because their text form would need a
 * whole annotation grammar. Saves keep the same one-time {@code .bak} and
 * atomic replace as the method and access-flag editors.</p>
 */
public final class ClassAnnotationEditor {

    /** Which row of the class file the annotation belongs to. */
    public enum Target { CLASS, FIELD, METHOD }

    /** One annotation header or one editable element row. */
    public static final class Entry {
        public final Target target;
        public final String memberName;
        public final String memberDesc;
        public final String annotationDesc;
        public final boolean visible;
        public final boolean header;
        public final String elementName;
        public final Object value;
        public final String display;
        public final boolean editable;
        public final String reason;

        Entry(Target target, String memberName, String memberDesc, String annotationDesc,
              boolean visible, boolean header, String elementName, Object value,
              String display, boolean editable, String reason) {
            this.target = target;
            this.memberName = memberName;
            this.memberDesc = memberDesc;
            this.annotationDesc = annotationDesc;
            this.visible = visible;
            this.header = header;
            this.elementName = elementName;
            this.value = value;
            this.display = display;
            this.editable = editable;
            this.reason = reason;
        }
    }

    private ClassAnnotationEditor() {
    }

    /** Lists class annotations followed by field and method annotations. */
    public static List<Entry> list(File file) throws IOException {
        ClassNode node = ClassAssembler.readClass(file);
        List<Entry> out = new ArrayList<>();
        collect(out, Target.CLASS, node.name, null, node.visibleAnnotations,
                node.invisibleAnnotations);
        for (FieldNode field : node.fields) {
            collect(out, Target.FIELD, field.name, field.desc, field.visibleAnnotations,
                    field.invisibleAnnotations);
        }
        for (MethodNode method : node.methods) {
            collect(out, Target.METHOD, method.name, method.desc, method.visibleAnnotations,
                    method.invisibleAnnotations);
        }
        return out;
    }

    private static void collect(List<Entry> out, Target target, String memberName,
                                String memberDesc, List<AnnotationNode> visible,
                                List<AnnotationNode> invisible) {
        append(out, target, memberName, memberDesc, visible, true, countByDesc(visible));
        append(out, target, memberName, memberDesc, invisible, false, countByDesc(invisible));
    }

    private static java.util.Map<String, Integer> countByDesc(List<AnnotationNode> nodes) {
        java.util.Map<String, Integer> counts = new java.util.HashMap<>();
        if (nodes == null) return counts;
        for (AnnotationNode node : nodes) {
            Integer before = counts.get(node.desc);
            counts.put(node.desc, before == null ? 1 : before + 1);
        }
        return counts;
    }

    private static void append(List<Entry> out, Target target, String memberName,
                               String memberDesc, List<AnnotationNode> nodes, boolean visible,
                               java.util.Map<String, Integer> counts) {
        if (nodes == null) return;
        for (AnnotationNode node : nodes) {
            boolean duplicate = counts.get(node.desc) > 1;
            String where = target == Target.CLASS ? "class"
                    : target == Target.FIELD ? "field " + memberName
                    : "method " + memberName
                    + ClassFileInfo.methodParameters(memberDesc);
            out.add(new Entry(target, memberName, memberDesc, node.desc, visible, true,
                    null, null, where + " @" + node.desc, false,
                    duplicate ? "duplicate annotation descriptor" : null));
            if (node.values == null) continue;
            for (int i = 0; i + 1 < node.values.size(); i += 2) {
                String name = String.valueOf(node.values.get(i));
                Object value = node.values.get(i + 1);
                boolean editable = isScalar(value) && !duplicate;
                out.add(new Entry(target, memberName, memberDesc, node.desc, visible, false,
                        name, value, name + " = " + valueText(value), editable,
                        editable ? null : duplicate ? "duplicate annotation descriptor"
                                : "array, enum or nested values stay read-only"));
            }
        }
    }

    static boolean isScalar(Object value) {
        return value instanceof Byte || value instanceof Boolean || value instanceof Character
                || value instanceof Short || value instanceof Integer || value instanceof Long
                || value instanceof Float || value instanceof Double || value instanceof String
                || value instanceof Type;
    }

    public static String valueText(Object value) {
        if (value == null) return "null";
        if (value instanceof String) return JasmMethodWriter.quote((String) value);
        if (value instanceof Character) {
            char c = (Character) value;
            if (c >= 0x20 && c < 0x7f && c != '\'' && c != '\\') return "'" + c + "'";
            return String.format("'\\u%04x'", (int) c);
        }
        if (value instanceof Type) return typeText((Type) value);
        return String.valueOf(value);
    }

    static String typeText(Type type) {
        return "type(" + type.getDescriptor() + ")";
    }

    /**
     * Replaces one scalar element and saves the class atomically.
     *
     * @param text new value in {@link #valueText} form
     */
    public static void save(File file, Entry entry, String text) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IOException("Not a file: " + file);
        }
        if (file.length() > ClassAssembler.MAX_FILE_BYTES) {
            throw new IOException("File is larger than " + ClassAssembler.MAX_FILE_BYTES + " bytes");
        }
        if (entry == null || entry.header || entry.elementName == null || !entry.editable) {
            throw new IOException("Only editable annotation values can be changed.");
        }
        Object replacement = parseValue(entry.value, text);
        byte[] bytes = Files.readAllBytes(file.toPath());
        ClassNode original = new ClassNode();
        new ClassReader(bytes).accept(original, 0);
        int elementCount = countElements(original, entry);
        // Re-resolve against the fresh file: the entry was captured at list
        // time, so a changed file must not let a now-duplicated descriptor
        // be edited in every matching annotation, nor a wrong-typed value.
        if (matchingAnnotations(original, entry).size() != 1) {
            throw new IOException("Annotation descriptor is no longer unique; reload before editing.");
        }
        Object current = findElement(original, entry);
        if (current == null || current.getClass() != entry.value.getClass()) {
            throw new IOException("Annotation value changed type since listing; reload before editing.");
        }
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                AnnotationVisitor next = super.visitAnnotation(desc, visible);
                if (entry.target == Target.CLASS && matches(entry, desc, visible)) {
                    return new ElementEditor(next, entry.elementName, replacement);
                }
                return next;
            }

            @Override
            public FieldVisitor visitField(int access, String name, String fieldDesc,
                                           String signature, Object value) {
                FieldVisitor next = super.visitField(access, name, fieldDesc, signature, value);
                if (entry.target != Target.FIELD || !name.equals(entry.memberName)
                        || !fieldDesc.equals(entry.memberDesc)) {
                    return next;
                }
                return new FieldVisitor(Opcodes.ASM9, next) {
                    @Override
                    public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                        AnnotationVisitor inner = super.visitAnnotation(desc, visible);
                        if (matches(entry, desc, visible)) {
                            return new ElementEditor(inner, entry.elementName, replacement);
                        }
                        return inner;
                    }
                };
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String methodDesc,
                                             String signature, String[] exceptions) {
                MethodVisitor next = super.visitMethod(access, name, methodDesc, signature,
                        exceptions);
                if (entry.target != Target.METHOD || !name.equals(entry.memberName)
                        || !methodDesc.equals(entry.memberDesc)) {
                    return next;
                }
                return new MethodVisitor(Opcodes.ASM9, next) {
                    @Override
                    public AnnotationVisitor visitAnnotation(String desc, boolean visible) {
                        AnnotationVisitor inner = super.visitAnnotation(desc, visible);
                        if (matches(entry, desc, visible)) {
                            return new ElementEditor(inner, entry.elementName, replacement);
                        }
                        return inner;
                    }
                };
            }
        }, 0);

        byte[] out = writer.toByteArray();
        verify(out, entry, replacement, elementCount);
        ClassAssembler.writeAtomically(file, out);
    }

    static Object parseValue(Object current, String text) throws IOException {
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

    private static boolean isValidClassTypeDescriptor(String desc) {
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

    private static boolean matches(Entry entry, String desc, boolean visible) {
        return desc.equals(entry.annotationDesc) && visible == entry.visible;
    }

    /** Writes the replacement element through to the delegate annotation. */
    private static final class ElementEditor extends AnnotationVisitor {
        private final String elementName;
        private final Object replacement;

        ElementEditor(AnnotationVisitor next, String elementName, Object replacement) {
            super(Opcodes.ASM9, next);
            this.elementName = elementName;
            this.replacement = replacement;
        }

        @Override
        public void visit(String name, Object value) {
            super.visit(name, elementName.equals(name) ? replacement : value);
        }
    }

    private static void verify(byte[] bytes, Entry entry, Object expected,
                               int expectedCount) throws IOException {
        try {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            Object actual = findElement(node, entry);
            if (actual == null || !actual.equals(expected)) {
                throw new IOException("Assembled annotation value does not match; file not written");
            }
            if (countElements(node, entry) != expectedCount) {
                throw new IOException("Assembled annotation element count changed; file not written");
            }
        } catch (RuntimeException e) {
            throw new IOException("Assembled class failed to re-read: " + e.getMessage(), e);
        }
    }

    private static Object findElement(ClassNode node, Entry entry) throws IOException {
        for (AnnotationNode annotation : matchingAnnotations(node, entry)) {
            if (annotation.values == null) continue;
            for (int i = 0; i + 1 < annotation.values.size(); i += 2) {
                if (entry.elementName.equals(annotation.values.get(i))) {
                    return annotation.values.get(i + 1);
                }
            }
        }
        throw new IOException("Annotation element not found");
    }

    private static int countElements(ClassNode node, Entry entry) throws IOException {
        int count = 0;
        for (AnnotationNode annotation : matchingAnnotations(node, entry)) {
            if (annotation.values != null) count += annotation.values.size() / 2;
        }
        return count;
    }

    private static List<AnnotationNode> matchingAnnotations(ClassNode node, Entry entry)
            throws IOException {
        List<AnnotationNode> nodes;
        if (entry.target == Target.CLASS) {
            nodes = entry.visible ? node.visibleAnnotations : node.invisibleAnnotations;
        } else if (entry.target == Target.FIELD) {
            FieldNode field = null;
            for (FieldNode candidate : node.fields) {
                if (candidate.name.equals(entry.memberName)
                        && candidate.desc.equals(entry.memberDesc)) field = candidate;
            }
            if (field == null) throw new IOException("Field not found");
            nodes = entry.visible ? field.visibleAnnotations : field.invisibleAnnotations;
        } else {
            MethodNode method = null;
            for (MethodNode candidate : node.methods) {
                if (candidate.name.equals(entry.memberName)
                        && candidate.desc.equals(entry.memberDesc)) method = candidate;
            }
            if (method == null) throw new IOException("Method not found");
            nodes = entry.visible ? method.visibleAnnotations : method.invisibleAnnotations;
        }
        if (nodes == null) throw new IOException("Annotation not found");
        List<AnnotationNode> matched = new ArrayList<>();
        for (AnnotationNode annotation : nodes) {
            if (annotation.desc.equals(entry.annotationDesc)) matched.add(annotation);
        }
        if (matched.isEmpty()) throw new IOException("Annotation not found");
        return matched;
    }
}
