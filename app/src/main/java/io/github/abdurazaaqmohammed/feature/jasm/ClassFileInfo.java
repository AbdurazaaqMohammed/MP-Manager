package io.github.abdurazaaqmohammed.feature.jasm;

import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.List;

/**
 * Read-only summary of a parsed JVM class file. Produced by
 * {@link ClassFileParser}; rendered as text by {@link #toDisplayText()}.
 */
public final class ClassFileInfo {

    public final int minorVersion;
    public final int majorVersion;
    public final int accessFlags;
    /** Number of constant-pool slots, including the unused slot 0. */
    public final int constantPoolCount;
    public final String className;
    /** Null for {@code java.lang.Object} and module-info classes. */
    @Nullable public final String superName;
    public final List<String> interfaces;
    public final List<Member> fields;
    public final List<Member> methods;
    public final List<String> attributes;
    @Nullable public final String sourceFile;

    ClassFileInfo(int minorVersion, int majorVersion, int accessFlags,
                  int constantPoolCount, String className, @Nullable String superName,
                  List<String> interfaces, List<Member> fields, List<Member> methods,
                  List<String> attributes, @Nullable String sourceFile) {
        this.minorVersion = minorVersion;
        this.majorVersion = majorVersion;
        this.accessFlags = accessFlags;
        this.constantPoolCount = constantPoolCount;
        this.className = className;
        this.superName = superName;
        this.interfaces = Collections.unmodifiableList(interfaces);
        this.fields = Collections.unmodifiableList(fields);
        this.methods = Collections.unmodifiableList(methods);
        this.attributes = Collections.unmodifiableList(attributes);
        this.sourceFile = sourceFile;
    }

    /** One field or method table row. */
    public static final class Member {
        public final int accessFlags;
        public final String name;
        /** Raw JVM descriptor, e.g. {@code (Ljava/lang/String;)V}. */
        public final String descriptor;
        public final List<String> attributes;

        Member(int accessFlags, String name, String descriptor, List<String> attributes) {
            this.accessFlags = accessFlags;
            this.name = name;
            this.descriptor = descriptor;
            this.attributes = Collections.unmodifiableList(attributes);
        }
    }

    /** Renders a javap-like summary; plain text, monospace-friendly. */
    public String toDisplayText() {
        StringBuilder sb = new StringBuilder(512);
        sb.append("Class: ").append(className).append('\n');
        sb.append("Source: ").append(sourceFile != null ? sourceFile : "(none)").append('\n');
        sb.append("Version: ").append(majorVersion).append('.').append(minorVersion)
                .append(" (").append(javaVersionName(majorVersion)).append(")\n");
        String classAccess = describeAccess(accessFlags, AccessTarget.CLASS);
        sb.append("Access: ").append(classAccess.isEmpty() ? "(package-private)" : classAccess)
                .append('\n');
        sb.append("Super: ").append(superName != null ? superName : "(none)").append('\n');
        if (interfaces.isEmpty()) {
            sb.append("Interfaces: (none)\n");
        } else {
            sb.append("Interfaces (").append(interfaces.size()).append("):\n");
            for (String name : interfaces) sb.append("  ").append(name).append('\n');
        }
        sb.append("Constant pool: ").append(Math.max(0, constantPoolCount - 1))
                .append(" entries\n");

        sb.append('\n').append("Fields (").append(fields.size()).append("):\n");
        if (fields.isEmpty()) {
            sb.append("  (none)\n");
        } else {
            for (Member field : fields) {
                sb.append("  ").append(memberPrefix(field.accessFlags, AccessTarget.FIELD))
                        .append(typeName(field.descriptor))
                        .append(' ').append(field.name);
                if (!field.attributes.isEmpty()) {
                    sb.append("  // ").append(String.join(", ", field.attributes));
                }
                sb.append('\n');
            }
        }

        sb.append('\n').append("Methods (").append(methods.size()).append("):\n");
        if (methods.isEmpty()) {
            sb.append("  (none)\n");
        } else {
            for (Member method : methods) {
                sb.append("  ").append(memberPrefix(method.accessFlags, AccessTarget.METHOD))
                        .append(methodName(method.name))
                        .append(methodParameters(method.descriptor))
                        .append(" : ").append(returnType(method.descriptor));
                if (!method.attributes.isEmpty()) {
                    sb.append("  // ").append(String.join(", ", method.attributes));
                }
                sb.append('\n');
            }
        }

        if (!attributes.isEmpty()) {
            sb.append('\n').append("Class attributes: ")
                    .append(String.join(", ", attributes)).append('\n');
        }
        return sb.toString();
    }

    static String javaVersionName(int major) {
        int feature = major - 44;
        if (feature <= 0) return "pre-Java 1.1";
        if (feature == 1) return "Java 1.1";
        if (feature <= 8) return "Java 1." + feature;
        return "Java " + feature;
    }

    private enum AccessTarget { CLASS, FIELD, METHOD }

    private static String memberPrefix(int flags, AccessTarget target) {
        String access = describeAccess(flags, target);
        return access.isEmpty() ? "" : access + " ";
    }

    private static String describeAccess(int flags, AccessTarget target) {
        StringBuilder sb = new StringBuilder();
        appendFlag(sb, flags, 0x0001, "public");
        appendFlag(sb, flags, 0x0002, "private");
        appendFlag(sb, flags, 0x0004, "protected");
        appendFlag(sb, flags, 0x0008, "static");
        appendFlag(sb, flags, 0x0010, "final");
        switch (target) {
            case CLASS:
                appendFlag(sb, flags, 0x0020, "super");
                appendFlag(sb, flags, 0x0200, "interface");
                appendFlag(sb, flags, 0x0400, "abstract");
                appendFlag(sb, flags, 0x1000, "synthetic");
                appendFlag(sb, flags, 0x2000, "annotation");
                appendFlag(sb, flags, 0x4000, "enum");
                appendFlag(sb, flags, 0x8000, "module");
                break;
            case FIELD:
                appendFlag(sb, flags, 0x0040, "volatile");
                appendFlag(sb, flags, 0x0080, "transient");
                appendFlag(sb, flags, 0x1000, "synthetic");
                appendFlag(sb, flags, 0x4000, "enum");
                break;
            case METHOD:
                appendFlag(sb, flags, 0x0020, "synchronized");
                appendFlag(sb, flags, 0x0040, "bridge");
                appendFlag(sb, flags, 0x0080, "varargs");
                appendFlag(sb, flags, 0x0100, "native");
                appendFlag(sb, flags, 0x0400, "abstract");
                appendFlag(sb, flags, 0x0800, "strictfp");
                appendFlag(sb, flags, 0x1000, "synthetic");
                break;
        }
        return sb.toString();
    }

    private static void appendFlag(StringBuilder sb, int flags, int mask, String name) {
        if ((flags & mask) == 0) return;
        if (sb.length() > 0) sb.append(' ');
        sb.append(name);
    }

    private static String methodName(String name) {
        return "<init>".equals(name) ? "constructor" : name;
    }

    /** {@code (Ljava/lang/String;I)V} becomes {@code (java.lang.String, int)}. */
    static String methodParameters(String descriptor) {
        int open = descriptor.indexOf('(');
        int close = descriptor.indexOf(')');
        if (open != 0 || close < 0) return "()";
        StringBuilder sb = new StringBuilder("(");
        int i = open + 1;
        boolean first = true;
        while (i < close) {
            int end = descriptorEnd(descriptor, i);
            if (!first) sb.append(", ");
            sb.append(typeName(descriptor.substring(i, end)));
            first = false;
            i = end;
        }
        return sb.append(')').toString();
    }

    /** Returns the readable return type of a method descriptor. */
    static String returnType(String descriptor) {
        int close = descriptor.indexOf(')');
        if (close < 0 || close + 1 >= descriptor.length()) return "?";
        return typeName(descriptor.substring(close + 1));
    }

    /** Renders one field descriptor (also used for parameter slices). */
    static String typeName(String descriptor) {
        if (descriptor == null || descriptor.isEmpty()) return "?";
        int arrayDepth = 0;
        int i = 0;
        while (i < descriptor.length() && descriptor.charAt(i) == '[') {
            arrayDepth++;
            i++;
        }
        if (i >= descriptor.length()) return "?";
        String base;
        char c = descriptor.charAt(i);
        switch (c) {
            case 'B': base = "byte"; break;
            case 'C': base = "char"; break;
            case 'D': base = "double"; break;
            case 'F': base = "float"; break;
            case 'I': base = "int"; break;
            case 'J': base = "long"; break;
            case 'S': base = "short"; break;
            case 'Z': base = "boolean"; break;
            case 'V': base = "void"; break;
            case 'L': {
                int semi = descriptor.indexOf(';', i);
                if (semi < 0) {
                    base = descriptor.substring(i + 1);
                } else {
                    base = descriptor.substring(i + 1, semi);
                }
                base = base.replace('/', '.');
                break;
            }
            default:
                base = String.valueOf(c);
                break;
        }
        if (arrayDepth == 0) return base;
        StringBuilder sb = new StringBuilder(base);
        for (int d = 0; d < arrayDepth; d++) sb.append("[]");
        return sb.toString();
    }

    /** End offset of the descriptor that starts at {@code start}. */
    private static int descriptorEnd(String descriptor, int start) {
        int i = start;
        while (i < descriptor.length() && descriptor.charAt(i) == '[') i++;
        if (i >= descriptor.length()) return descriptor.length();
        if (descriptor.charAt(i) == 'L') {
            int semi = descriptor.indexOf(';', i);
            return semi < 0 ? descriptor.length() : semi + 1;
        }
        return i + 1;
    }

}
