package io.github.abdurazaaqmohammed.feature.jasm;

import androidx.annotation.Nullable;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Read-only parser for JVM {@code .class} files (JVMS chapter 4).
 *
 * <p>Deliberately dependency-free: this is the browsing half of the Jasm
 * feature. It reads the constant pool, the class header, and the field and
 * method tables (including attribute names and a {@code SourceFile} value) and
 * never keeps attribute payloads, so a class file is parsed in one pass with
 * memory proportional to its member count. Bytecode disassembly and emitted
 * text round-tripping arrive with the ASM-backed editor.</p>
 *
 * <p>Parsing is strict: anything that does not match the class-file grammar
 * raises an {@link IOException} instead of returning a half-filled model.</p>
 */
public final class ClassFileParser {

    /** Upper bound for a class file this parser accepts; larger files are not class files. */
    public static final long MAX_FILE_BYTES = 64L * 1024 * 1024;

    private static final int MAGIC = 0xCAFEBABE;

    private ClassFileParser() {}

    public static ClassFileInfo parse(File file) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IOException("Not a file: " + file);
        }
        if (file.length() > MAX_FILE_BYTES) {
            throw new IOException("File is larger than " + MAX_FILE_BYTES + " bytes");
        }
        try (DataInputStream in = new DataInputStream(
                new BufferedInputStream(new FileInputStream(file), 64 * 1024))) {
            return parse(in);
        }
    }

    public static ClassFileInfo parse(byte[] data) throws IOException {
        if (data == null) throw new IOException("No data");
        return parse(new DataInputStream(new java.io.ByteArrayInputStream(data)));
    }

    private static ClassFileInfo parse(DataInputStream in) throws IOException {
        try {
            return parseStrict(in);
        } catch (EOFException e) {
            // readUnsignedShort and friends throw EOFException with no message;
            // give the viewer something readable to show.
            throw new IOException("Truncated class file", e);
        }
    }

    private static ClassFileInfo parseStrict(DataInputStream in) throws IOException {
        int magic = in.readInt();
        if (magic != MAGIC) {
            throw new IOException(String.format(Locale.ROOT,
                    "Not a class file (magic 0x%08X)", magic));
        }
        int minor = in.readUnsignedShort();
        int major = in.readUnsignedShort();

        int poolCount = in.readUnsignedShort();
        ConstantPool pool = new ConstantPool(poolCount);
        for (int i = 1; i < poolCount; i++) {
            int tag = in.readUnsignedByte();
            switch (tag) {
                case ConstantPool.TAG_UTF8:
                    pool.put(i, new ConstantPool.Utf8(in.readUTF()));
                    break;
                case ConstantPool.TAG_INTEGER:
                case ConstantPool.TAG_FLOAT:
                    in.skipBytes(4);
                    break;
                case ConstantPool.TAG_LONG:
                case ConstantPool.TAG_DOUBLE:
                    in.skipBytes(8);
                    i++;
                    break;
                case ConstantPool.TAG_CLASS:
                    pool.put(i, new ConstantPool.ClassEntry(in.readUnsignedShort()));
                    break;
                case ConstantPool.TAG_STRING:
                    in.skipBytes(2);
                    break;
                case ConstantPool.TAG_FIELD_REF:
                case ConstantPool.TAG_METHOD_REF:
                case ConstantPool.TAG_INTERFACE_METHOD_REF:
                case ConstantPool.TAG_NAME_AND_TYPE:
                case ConstantPool.TAG_DYNAMIC:
                case ConstantPool.TAG_INVOKE_DYNAMIC:
                    in.skipBytes(4);
                    break;
                case ConstantPool.TAG_METHOD_HANDLE:
                    in.skipBytes(3);
                    break;
                case ConstantPool.TAG_METHOD_TYPE:
                case ConstantPool.TAG_MODULE:
                case ConstantPool.TAG_PACKAGE:
                    in.skipBytes(2);
                    break;
                default:
                    throw new IOException("Unknown constant-pool tag " + tag
                            + " at entry " + i);
            }
        }

        int access = in.readUnsignedShort();
        String className = pool.className(in.readUnsignedShort());
        int superIndex = in.readUnsignedShort();
        String superName = superIndex == 0 ? null : pool.className(superIndex);

        int interfaceCount = in.readUnsignedShort();
        List<String> interfaces = new ArrayList<>(Math.min(interfaceCount, 256));
        for (int i = 0; i < interfaceCount; i++) {
            interfaces.add(pool.className(in.readUnsignedShort()));
        }

        List<ClassFileInfo.Member> fields = readMembers(in, pool, "field");
        List<ClassFileInfo.Member> methods = readMembers(in, pool, "method");

        int classAttributeCount = in.readUnsignedShort();
        List<String> classAttributes = new ArrayList<>(Math.min(classAttributeCount, 64));
        String sourceFile = null;
        for (int i = 0; i < classAttributeCount; i++) {
            int nameIndex = in.readUnsignedShort();
            String name = pool.utf8(nameIndex);
            long length = Integer.toUnsignedLong(in.readInt());
            if ("SourceFile".equals(name) && length == 2) {
                sourceFile = pool.utf8(in.readUnsignedShort());
            } else {
                skipFully(in, length);
            }
            if (classAttributes.size() < 64) classAttributes.add(name);
        }

        return new ClassFileInfo(minor, major, access, pool.size(), className,
                superName, interfaces, fields, methods, classAttributes, sourceFile);
    }

    private static List<ClassFileInfo.Member> readMembers(DataInputStream in,
                                                          ConstantPool pool,
                                                          String kind) throws IOException {
        int count = in.readUnsignedShort();
        List<ClassFileInfo.Member> members = new ArrayList<>(Math.min(count, 4096));
        for (int i = 0; i < count; i++) {
            int access = in.readUnsignedShort();
            String name = pool.utf8(in.readUnsignedShort());
            String descriptor = pool.utf8(in.readUnsignedShort());
            int attributeCount = in.readUnsignedShort();
            List<String> attributes = new ArrayList<>(Math.min(attributeCount, 16));
            for (int a = 0; a < attributeCount; a++) {
                String attributeName = pool.utf8(in.readUnsignedShort());
                long length = Integer.toUnsignedLong(in.readInt());
                skipFully(in, length);
                if (attributes.size() < 16) attributes.add(attributeName);
            }
            members.add(new ClassFileInfo.Member(access, name, descriptor, attributes));
        }
        return members;
    }

    private static void skipFully(DataInputStream in, long count) throws IOException {
        long remaining = count;
        while (remaining > 0) {
            long skipped = in.skip(remaining);
            if (skipped <= 0) {
                if (in.read() < 0) throw new EOFException("Truncated class file");
                skipped = 1;
            }
            remaining -= skipped;
        }
    }

    /** Minimal constant-pool view: only Utf8 and Class entries are kept. */
    private static final class ConstantPool {
        static final int TAG_UTF8 = 1;
        static final int TAG_INTEGER = 3;
        static final int TAG_FLOAT = 4;
        static final int TAG_LONG = 5;
        static final int TAG_DOUBLE = 6;
        static final int TAG_CLASS = 7;
        static final int TAG_STRING = 8;
        static final int TAG_FIELD_REF = 9;
        static final int TAG_METHOD_REF = 10;
        static final int TAG_INTERFACE_METHOD_REF = 11;
        static final int TAG_NAME_AND_TYPE = 12;
        static final int TAG_METHOD_HANDLE = 15;
        static final int TAG_METHOD_TYPE = 16;
        static final int TAG_DYNAMIC = 17;
        static final int TAG_INVOKE_DYNAMIC = 18;
        static final int TAG_MODULE = 19;
        static final int TAG_PACKAGE = 20;

        private final Object[] entries;

        ConstantPool(int count) {
            entries = new Object[Math.max(count, 1)];
        }

        void put(int index, Object entry) {
            entries[index] = entry;
        }

        int size() {
            return entries.length;
        }

        String utf8(int index) throws IOException {
            Object entry = at(index);
            if (!(entry instanceof Utf8)) {
                throw new IOException("Constant pool entry " + index + " is not Utf8");
            }
            return ((Utf8) entry).value;
        }

        String className(int index) throws IOException {
            Object entry = at(index);
            if (!(entry instanceof ClassEntry)) {
                throw new IOException("Constant pool entry " + index + " is not Class");
            }
            return utf8(((ClassEntry) entry).nameIndex).replace('/', '.');
        }

        private Object at(int index) throws IOException {
            if (index <= 0 || index >= entries.length) {
                throw new IOException("Constant pool index out of range: " + index);
            }
            Object entry = entries[index];
            if (entry == null) {
                throw new IOException("Constant pool entry " + index + " is missing");
            }
            return entry;
        }

        private static final class Utf8 {
            final String value;

            Utf8(String value) {
                this.value = value;
            }
        }

        private static final class ClassEntry {
            final int nameIndex;

            ClassEntry(int nameIndex) {
                this.nameIndex = nameIndex;
            }
        }
    }
}
