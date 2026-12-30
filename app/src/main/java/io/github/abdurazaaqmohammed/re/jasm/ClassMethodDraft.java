package io.github.abdurazaaqmohammed.re.jasm;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import io.github.abdurazaaqmohammed.re.api.JasmTools;

/** Baseline and draft are separate so selection, failed save and discard are lossless. */
public final class ClassMethodDraft implements JasmTools.MethodDraft {
    private String baseline;
    private String text;

    public ClassMethodDraft(String baseline) {
        this.baseline = baseline;
        this.text = baseline;
    }

    public String text() { return text; }
    public void edit(String text) { this.text = text; }
    public boolean dirty() { return !baseline.equals(text); }
    public void discard() { text = baseline; }

    /** A successful save commits its snapshot, preserving any newer draft text. */
    public void saved(String snapshot) { baseline = snapshot; }

    /** Private draft storage keeps large editor text out of saved-state Binder parcels. */
    public void writeTo(File file) throws IOException {
        Path temporary = Files.createTempFile(file.toPath().getParent(), "draft-", ".tmp");
        try {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temporary)))) {
                out.writeInt(1);
                writeText(out, baseline);
                writeText(out, text);
            }
            Files.move(temporary, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static ClassMethodDraft readFrom(File file) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file.toPath())))) {
            if (in.readInt() != 1) throw new IOException("Unknown method draft version");
            ClassMethodDraft draft = new ClassMethodDraft(readText(in));
            draft.edit(readText(in));
            return draft;
        }
    }

    private static void writeText(DataOutputStream out, String value) throws IOException {
        if (value.length() > JasmMethodWriter.MAX_METHOD_CHARS) throw new IOException("Method draft too large");
        out.writeInt(value.length());
        // Preserve literal UTF-16, including isolated surrogates in ldc strings.
        for (int i = 0; i < value.length(); i++) out.writeChar(value.charAt(i));
    }

    private static String readText(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > JasmMethodWriter.MAX_METHOD_CHARS) throw new IOException("Method draft too large");
        char[] chars = new char[length];
        for (int i = 0; i < length; i++) chars[i] = in.readChar();
        return new String(chars);
    }
}
