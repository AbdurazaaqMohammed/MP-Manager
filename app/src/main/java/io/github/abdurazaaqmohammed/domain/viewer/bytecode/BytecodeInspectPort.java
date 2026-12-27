package io.github.abdurazaaqmohammed.domain.viewer.bytecode;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Read-only port for inspecting JVM {@code .class} files: class summary,
 * field and method tables, javap-style bytecode listings, and archive
 * staging state for an entry opened from a zip or jar.
 */
public interface BytecodeInspectPort {

    /** Parses a {@code .class} file into a structured summary. */
    ClassSummary parseClass(File file) throws IOException;

    /** Parses raw {@code .class} bytes into a structured summary. */
    ClassSummary parseClass(byte[] data) throws IOException;

    /** Renders a capped javap-style bytecode listing for a class file. */
    String disassembleBytecode(File file) throws IOException;

    /** Renders a capped javap-style bytecode listing bounded by maxChars. */
    String disassembleBytecode(File file, int maxChars) throws IOException;

    /** Renders a capped javap-style bytecode listing from raw class bytes. */
    String disassembleBytecode(byte[] data, int maxChars) throws IOException;

    /** Upper bound in bytes accepted by the class file parser. */
    long maxClassFileBytes();

    /** Default output character budget for bytecode listings. */
    int defaultBytecodeMaxChars();

    /**
     * Opens an archive staging tracker for a viewer session. When opened from
     * a plain file (null or empty zip/entry), archive context is absent.
     */
    ArchiveSession openArchiveSession(String zipPath, String entryPath);

    /** One field or method table row. */
    final class MemberInfo {
        public final int accessFlags;
        public final String name;
        public final String descriptor;
        public final List<String> attributes;

        public MemberInfo(int accessFlags, String name, String descriptor,
                          List<String> attributes) {
            this.accessFlags = accessFlags;
            this.name = name;
            this.descriptor = descriptor;
            this.attributes = immutableList(attributes);
        }
    }

    /** Read-only summary of one parsed JVM class file. */
    final class ClassSummary {
        public final int minorVersion;
        public final int majorVersion;
        public final int accessFlags;
        public final int constantPoolCount;
        public final String className;
        public final String superName;
        public final List<String> interfaces;
        public final List<MemberInfo> fields;
        public final List<MemberInfo> methods;
        public final List<String> attributes;
        public final String sourceFile;
        private final String displayText;

        public ClassSummary(int minorVersion, int majorVersion, int accessFlags,
                            int constantPoolCount, String className, String superName,
                            List<String> interfaces, List<MemberInfo> fields,
                            List<MemberInfo> methods, List<String> attributes,
                            String sourceFile, String displayText) {
            this.minorVersion = minorVersion;
            this.majorVersion = majorVersion;
            this.accessFlags = accessFlags;
            this.constantPoolCount = constantPoolCount;
            this.className = className;
            this.superName = superName;
            this.interfaces = immutableList(interfaces);
            this.fields = immutableList(fields);
            this.methods = immutableList(methods);
            this.attributes = immutableList(attributes);
            this.sourceFile = sourceFile;
            this.displayText = displayText == null ? "" : displayText;
        }

        /** Renders the javap-like plain text summary for display. */
        public String toDisplayText() {
            return displayText;
        }
    }

    /** Tracks whether an archive-staged class entry needs write-back. */
    interface ArchiveSession {
        /** True when both archive path and entry path are present. */
        boolean hasArchive();

        void markModified();

        boolean isModified();

        boolean shouldReturnWriteBack();

        String zipPath();

        String entryPath();
    }

    private static <T> List<T> immutableList(List<T> source) {
        if (source == null || source.isEmpty()) return Collections.emptyList();
        return Collections.unmodifiableList(new ArrayList<>(source));
    }
}
