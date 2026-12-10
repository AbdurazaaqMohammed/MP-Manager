package io.github.abdurazaaqmohammed.feature.jasm;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.util.Textifier;
import org.objectweb.asm.util.TraceClassVisitor;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;

/**
 * Read-only JVM bytecode disassembler backed by ASM.
 *
 * <p>Companion to {@link ClassFileParser}: the parser covers the class header
 * and member tables without third-party code, while this class decodes the
 * {@code Code} attributes into a javap-style listing. It never writes back to
 * disk, so the listing cannot corrupt the input.</p>
 *
 * <p>Output is capped while it is produced, not afterwards: a textifier over a
 * pathological class can emit hundreds of megabytes, and the viewer only shows
 * the first {@link #DEFAULT_MAX_CHARS} characters with a truncation marker.</p>
 */
public final class BytecodeDisassembler {

    /** Upper bound for a class file this viewer accepts; larger files are not class files. */
    public static final long MAX_FILE_BYTES = ClassFileParser.MAX_FILE_BYTES;

    /** Default character cap for one listing. */
    public static final int DEFAULT_MAX_CHARS = 2 * 1024 * 1024;

    private BytecodeDisassembler() {}

    public static String disassemble(File file) throws IOException {
        return disassemble(file, DEFAULT_MAX_CHARS);
    }

    public static String disassemble(File file, int maxChars) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IOException("Not a file: " + file);
        }
        if (file.length() > MAX_FILE_BYTES) {
            throw new IOException("File is larger than " + MAX_FILE_BYTES + " bytes");
        }
        return disassemble(Files.readAllBytes(file.toPath()), maxChars);
    }

    public static String disassemble(byte[] data, int maxChars) throws IOException {
        if (data == null) throw new IOException("No data");
        if (maxChars <= 0) throw new IllegalArgumentException("maxChars must be positive");

        Textifier textifier = new Textifier();
        CappedWriter writer = new CappedWriter(maxChars);
        try {
            // SKIP_FRAMES keeps the listing close to javap -c: stack map frames
            // are verifier scaffolding, not source-level instructions.
            // TraceClassVisitor prints through the printer when the class ends.
            TraceClassVisitor tracer = new TraceClassVisitor(
                    null, textifier, new PrintWriter(writer));
            new ClassReader(data).accept(tracer, ClassReader.SKIP_FRAMES);
        } catch (RuntimeException e) {
            // ASM reports malformed input as unchecked exceptions.
            String message = e.getMessage() == null ? e.toString() : e.getMessage();
            throw new IOException("Cannot read class file: " + message, e);
        }
        if (!writer.truncated) return writer.toString();
        return writer.toString() + "\n// … listing truncated at " + maxChars
                + " characters; the class file disassembles to more than "
                + writer.totalChars + " characters.\n";
    }

    /**
     * {@link StringWriter} that stops accepting characters once the cap is
     * reached, so memory stays bounded by {@code limit} even for very large
     * classes.
     */
    private static final class CappedWriter extends StringWriter {
        private final int limit;
        private long totalChars;
        private boolean truncated;

        CappedWriter(int limit) {
            this.limit = limit;
        }

        @Override
        public void write(int c) {
            totalChars++;
            if (truncated) return;
            if (getBuffer().length() >= limit) {
                truncated = true;
                return;
            }
            super.write(c);
        }

        @Override
        public void write(char[] cbuf, int off, int len) {
            totalChars += len;
            if (truncated || len <= 0) return;
            int room = limit - getBuffer().length();
            if (len > room) {
                super.write(cbuf, off, room);
                truncated = true;
            } else {
                super.write(cbuf, off, len);
            }
        }

        @Override
        public void write(String str, int off, int len) {
            totalChars += len;
            if (truncated || len <= 0) return;
            int room = limit - getBuffer().length();
            if (len > room) {
                super.write(str, off, room);
                truncated = true;
            } else {
                super.write(str, off, len);
            }
        }
    }
}
