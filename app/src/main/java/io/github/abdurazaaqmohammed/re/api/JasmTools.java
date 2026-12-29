package io.github.abdurazaaqmohammed.re.api;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.re.jasm.ClassAccessEditor;
import io.github.abdurazaaqmohammed.re.jasm.ClassAnnotationEditor;
import io.github.abdurazaaqmohammed.re.jasm.ClassAssembler;
import io.github.abdurazaaqmohammed.re.jasm.ClassMethodDraft;
import io.github.abdurazaaqmohammed.re.jasm.JasmMethodParser;
import io.github.abdurazaaqmohammed.re.jasm.JasmMethodWriter;
import io.github.abdurazaaqmohammed.re.jasm.JasmUnsupportedException;

/**
 * Operation-level facade over the re.jasm bytecode engine.
 *
 * <p>Screen code calls this facade instead of the engine classes. The engine
 * stays inside the re domain. Method signatures expose only plain data:
 * files, strings, numbers, booleans, and the result types defined here.
 *
 * <p>Each list method converts engine entries into the matching result type
 * below. Each save method passes the same values back to the engine.
 * {@link MethodDraft} delegates every call to the engine draft.
 *
 * <p>NOTE: The engine raises two checked exceptions that live in re.jasm.
 * {@link #readMethodBody} and {@link #saveMethodBody} wrap both in
 * {@link IOException} and keep the original message and cause. Callers
 * observe the same error text.
 */
public final class JasmTools {

    /** Maximum method text length. The editor input filter uses this limit. */
    public static final int MAX_METHOD_CHARS = JasmMethodWriter.MAX_METHOD_CHARS;

    private JasmTools() {
    }

    // ------------------------------------------------------------------
    // Access flags
    // ------------------------------------------------------------------

    /** One selectable row with its current flags and rendered summary. */
    public static final class AccessEntry {
        /** Row kind. One of CLASS, FIELD, METHOD. */
        public final String target;
        public final String name;
        /** Type descriptor. Null on the class header row. */
        @Nullable
        public final String descriptor;
        public final int access;
        public final String display;
        public final boolean editable;
        /** Edit restriction note. Null when the row is editable. */
        @Nullable
        public final String reason;

        AccessEntry(String target, String name, @Nullable String descriptor, int access,
                    String display, boolean editable, @Nullable String reason) {
            this.target = target;
            this.name = name;
            this.descriptor = descriptor;
            this.access = access;
            this.display = display;
            this.editable = editable;
            this.reason = reason;
        }
    }

    /** Lists the class header, then every field and method in declaration order. */
    public static List<AccessEntry> listAccess(File file) throws IOException {
        List<ClassAccessEditor.Entry> source = ClassAccessEditor.list(file);
        List<AccessEntry> out = new ArrayList<>(source.size());
        for (ClassAccessEditor.Entry entry : source) {
            out.add(new AccessEntry(entry.target.name(), entry.name, entry.descriptor,
                    entry.access, entry.display, entry.editable, entry.reason));
        }
        return out;
    }

    /**
     * Saves the requested flags into the file atomically.
     * Pass the target value that {@link #listAccess} returned for the row.
     */
    public static void saveAccess(File file, String target, String name,
                                  @Nullable String descriptor, int requested) throws IOException {
        ClassAccessEditor.save(file, ClassAccessEditor.Target.valueOf(target),
                name, descriptor, requested);
    }

    // ------------------------------------------------------------------
    // Annotations
    // ------------------------------------------------------------------

    /** One annotation header or one editable element row. */
    public static final class AnnotationEntry {
        public final boolean header;
        public final String display;
        public final boolean editable;
        /** Edit restriction note. Null when the row is editable. */
        @Nullable
        public final String reason;
        /** Element name. Null on header rows. */
        @Nullable
        public final String elementName;
        /** Current element value. Domain rules read this value. */
        public final Object value;
        /** Engine entry for the save call. Facade code only. */
        private final ClassAnnotationEditor.Entry source;

        AnnotationEntry(ClassAnnotationEditor.Entry source) {
            this.source = source;
            this.header = source.header;
            this.display = source.display;
            this.editable = source.editable;
            this.reason = source.reason;
            this.elementName = source.elementName;
            this.value = source.value;
        }
    }

    /** Lists class annotations, then field and method annotations. */
    public static List<AnnotationEntry> listAnnotations(File file) throws IOException {
        List<ClassAnnotationEditor.Entry> source = ClassAnnotationEditor.list(file);
        List<AnnotationEntry> out = new ArrayList<>(source.size());
        for (ClassAnnotationEditor.Entry entry : source) {
            out.add(new AnnotationEntry(entry));
        }
        return out;
    }

    /**
     * Replaces one scalar element and saves the class atomically.
     * Pass the new value in the text form that the value reader produced.
     */
    public static void saveAnnotation(File file, AnnotationEntry entry, String text)
            throws IOException {
        ClassAnnotationEditor.save(file, entry.source, text);
    }

    // ------------------------------------------------------------------
    // Method bodies
    // ------------------------------------------------------------------

    /** One selectable method row for the editor picker. */
    public static final class MethodInfo {
        public final String name;
        public final String descriptor;
        public final boolean editable;
        /** Edit restriction note. Null when the row is editable. */
        @Nullable
        public final String reason;

        MethodInfo(String name, String descriptor, boolean editable,
                   @Nullable String reason) {
            this.name = name;
            this.descriptor = descriptor;
            this.editable = editable;
            this.reason = reason;
        }

        public String signature() {
            return name + descriptor;
        }
    }

    /** Lists every method in declaration order with its editability. */
    public static List<MethodInfo> listMethods(File file) throws IOException {
        List<ClassAssembler.MethodEntry> source = ClassAssembler.listMethods(file);
        List<MethodInfo> out = new ArrayList<>(source.size());
        for (ClassAssembler.MethodEntry entry : source) {
            out.add(new MethodInfo(entry.name, entry.descriptor, entry.editable, entry.reason));
        }
        return out;
    }

    /**
     * Returns the current body text of one method.
     * The engine raises JasmUnsupportedException for unsupported bodies.
     * This method wraps that exception in IOException and keeps the message.
     */
    public static String readMethodBody(File file, String name, String descriptor)
            throws IOException {
        try {
            return ClassAssembler.readMethod(file, name, descriptor);
        } catch (JasmUnsupportedException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    /**
     * Assembles the text and replaces the method body in the file.
     * Syntax errors arrive as IOException with the parser message.
     */
    public static void saveMethodBody(File file, String name, String descriptor, String text)
            throws IOException {
        try {
            ClassAssembler.saveMethod(file, name, descriptor, text);
        } catch (JasmMethodParser.JasmSyntaxException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    // ------------------------------------------------------------------
    // Method draft
    // ------------------------------------------------------------------

    /**
     * Editable method draft. Baseline and text stay separate, so selection,
     * failed save, and discard are lossless. Every call delegates to the
     * engine draft.
     */
    public static final class MethodDraft {
        private final ClassMethodDraft delegate;

        public MethodDraft(String baseline) {
            this.delegate = new ClassMethodDraft(baseline);
        }

        private MethodDraft(ClassMethodDraft delegate) {
            this.delegate = delegate;
        }

        public String text() {
            return delegate.text();
        }

        public void edit(String text) {
            delegate.edit(text);
        }

        public boolean dirty() {
            return delegate.dirty();
        }

        public void discard() {
            delegate.discard();
        }

        /** A successful save commits its snapshot and keeps newer draft text. */
        public void saved(String snapshot) {
            delegate.saved(snapshot);
        }

        /** Writes the draft to private storage, away from Binder parcels. */
        public void writeTo(File file) throws IOException {
            delegate.writeTo(file);
        }

        public static MethodDraft readFrom(File file) throws IOException {
            return new MethodDraft(ClassMethodDraft.readFrom(file));
        }
    }
}