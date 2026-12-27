package io.github.abdurazaaqmohammed.re.impl.viewers;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.viewer.bytecode.BytecodeInspectPort;
import io.github.abdurazaaqmohammed.re.jasm.BytecodeDisassembler;
import io.github.abdurazaaqmohammed.re.jasm.ClassArchiveEditSession;
import io.github.abdurazaaqmohammed.re.jasm.ClassFileInfo;
import io.github.abdurazaaqmohammed.re.jasm.ClassFileParser;

/**
 * Bridges the JVM bytecode/class inspection port to the existing jasm parser
 * and ASM disassembler. Stateless and safe to instantiate per call.
 */
public final class BytecodeInspectBridge implements BytecodeInspectPort {

    public BytecodeInspectBridge() {
    }

    @Override
    public ClassSummary parseClass(File file) throws IOException {
        return toSummary(ClassFileParser.parse(file));
    }

    @Override
    public ClassSummary parseClass(byte[] data) throws IOException {
        return toSummary(ClassFileParser.parse(data));
    }

    @Override
    public String disassembleBytecode(File file) throws IOException {
        return BytecodeDisassembler.disassemble(file);
    }

    @Override
    public String disassembleBytecode(File file, int maxChars) throws IOException {
        return BytecodeDisassembler.disassemble(file, maxChars);
    }

    @Override
    public String disassembleBytecode(byte[] data, int maxChars) throws IOException {
        return BytecodeDisassembler.disassemble(data, maxChars);
    }

    @Override
    public long maxClassFileBytes() {
        return ClassFileParser.MAX_FILE_BYTES;
    }

    @Override
    public int defaultBytecodeMaxChars() {
        return BytecodeDisassembler.DEFAULT_MAX_CHARS;
    }

    @Override
    public ArchiveSession openArchiveSession(String zipPath, String entryPath) {
        final ClassArchiveEditSession session = new ClassArchiveEditSession(zipPath, entryPath);
        return new ArchiveSession() {
            @Override
            public boolean hasArchive() {
                return session.hasArchiveContext();
            }

            @Override
            public void markModified() {
                session.markModified();
            }

            @Override
            public boolean isModified() {
                return session.isModified();
            }

            @Override
            public boolean shouldReturnWriteBack() {
                return session.shouldReturnWriteBack();
            }

            @Override
            public String zipPath() {
                return session.zipPath();
            }

            @Override
            public String entryPath() {
                return session.entryPath();
            }
        };
    }

    private static ClassSummary toSummary(ClassFileInfo info) {
        List<MemberInfo> fields = new ArrayList<>(info.fields.size());
        for (ClassFileInfo.Member m : info.fields) fields.add(toMember(m));
        List<MemberInfo> methods = new ArrayList<>(info.methods.size());
        for (ClassFileInfo.Member m : info.methods) methods.add(toMember(m));
        return new ClassSummary(info.minorVersion, info.majorVersion, info.accessFlags,
                info.constantPoolCount, info.className, info.superName, info.interfaces,
                fields, methods, info.attributes, info.sourceFile, info.toDisplayText());
    }

    private static MemberInfo toMember(ClassFileInfo.Member m) {
        return new MemberInfo(m.accessFlags, m.name, m.descriptor, m.attributes);
    }
}
