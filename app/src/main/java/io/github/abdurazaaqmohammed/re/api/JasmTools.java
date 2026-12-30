package io.github.abdurazaaqmohammed.re.api;

import java.io.File;
import java.io.IOException;
import java.util.List;

import androidx.annotation.Nullable;

/**
 * Operation-level API over the bytecode (jasm) engine.
 *
 * <p>Screen code obtains one instance from {@link ReGateway#jasmTools()} and
 * calls these methods instead of the engine classes. The engine stays inside
 * the re domain. Method signatures expose only plain data: files, strings,
 * numbers, booleans, and the result types defined here.
 *
 * <p>Each list method converts engine entries into the matching result type
 * below. Each save method passes the same values back to the engine.
 * {@link MethodDraft} is implemented by the engine draft type.
 *
 * <p>NOTE: The engine raises two checked exceptions that live in re.jasm.
 * {@link #readMethodBody} and {@link #saveMethodBody} wrap both in
 * {@link IOException} and keep the original message and cause. Callers
 * observe the same error text.
 */
public interface JasmTools {

    /**
     * Maximum method text length. The editor input filter uses this limit.
     * Mirrors {@code re.jasm.JasmMethodWriter.MAX_METHOD_CHARS}.
     */
    int MAX_METHOD_CHARS = 256 * 1024;

    // ------------------------------------------------------------------
    // Access flags
    // ------------------------------------------------------------------

    /** One selectable row with its current flags and rendered summary. */
    final class AccessEntry {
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

        public AccessEntry(String target, String name, @Nullable String descriptor, int access,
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
    List<AccessEntry> listAccess(File file) throws IOException;

    /**
     * Saves the requested flags into the file atomically.
     * Pass the target value that {@link #listAccess} returned for the row.
     */
    void saveAccess(File file, String target, String name,
                    @Nullable String descriptor, int requested) throws IOException;

    // ------------------------------------------------------------------
    // Annotations
    // ------------------------------------------------------------------

    /** One annotation header or one editable element row. */
    final class AnnotationEntry {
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
        /**
         * Opaque engine handle for the save call. Produced by
         * {@link #listAnnotations}; consumed only by {@link #saveAnnotation}.
         * Screen code must not read it.
         */
        public final Object engineToken;

        public AnnotationEntry(Object engineToken, boolean header, String display,
                               boolean editable, @Nullable String reason,
                               @Nullable String elementName, Object value) {
            this.engineToken = engineToken;
            this.header = header;
            this.display = display;
            this.editable = editable;
            this.reason = reason;
            this.elementName = elementName;
            this.value = value;
        }
    }

    /** Lists class annotations, then field and method annotations. */
    List<AnnotationEntry> listAnnotations(File file) throws IOException;

    /**
     * Replaces one scalar element and saves the class atomically.
     * Pass the new value in the text form that the value reader produced.
     */
    void saveAnnotation(File file, AnnotationEntry entry, String text)
            throws IOException;

    // ------------------------------------------------------------------
    // Method bodies
    // ------------------------------------------------------------------

    /** One selectable method row for the editor picker. */
    final class MethodInfo {
        public final String name;
        public final String descriptor;
        public final boolean editable;
        /** Edit restriction note. Null when the row is editable. */
        @Nullable
        public final String reason;

        public MethodInfo(String name, String descriptor, boolean editable,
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
    List<MethodInfo> listMethods(File file) throws IOException;

    /**
     * Returns the current body text of one method.
     * The engine raises JasmUnsupportedException for unsupported bodies.
     * This method wraps that exception in IOException and keeps the message.
     */
    String readMethodBody(File file, String name, String descriptor)
            throws IOException;

    /**
     * Assembles the text and replaces the method body in the file.
     * Syntax errors arrive as IOException with the parser message.
     */
    void saveMethodBody(File file, String name, String descriptor, String text)
            throws IOException;

    // ------------------------------------------------------------------
    // Method draft
    // ------------------------------------------------------------------

    /**
     * Editable method draft. Baseline and text stay separate, so selection,
     * failed save, and discard are lossless. Implemented by the engine draft
     * type; obtained through {@link #newDraft} and {@link #readDraft}.
     */
    interface MethodDraft {
        String text();

        void edit(String text);

        boolean dirty();

        void discard();

        /** A successful save commits its snapshot and keeps newer draft text. */
        void saved(String snapshot);

        /** Writes the draft to private storage, away from Binder parcels. */
        void writeTo(File file) throws IOException;
    }

    /** Creates an empty draft around the given baseline text. */
    MethodDraft newDraft(String baseline);

    /** Restores a draft previously written with {@link MethodDraft#writeTo}. */
    MethodDraft readDraft(File file) throws IOException;
}
