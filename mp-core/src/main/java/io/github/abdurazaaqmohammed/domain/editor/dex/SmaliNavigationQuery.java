package io.github.abdurazaaqmohammed.domain.editor.dex;

import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Parses smali navigation data from one document snapshot.
 * Call {@link #query} again after every document change.
 * The result is regenerated from the current snapshot per read.
 * The query reads only through {@link DocumentSnapshot#region}.
 * It never reads files, never reads a class model, never writes data.
 * Output is pure data: methods with bodies, fields, and string constants.
 * All offsets map into the snapshot text.
 * All line numbers are zero based.
 */
public final class SmaliNavigationQuery {

    /** One parsed method with its body and snapshot offsets. */
    public static final class MethodEntry {
        /** Last token of the declaration line: method name with proto. */
        public final String name;
        /** Full trimmed declaration line, for example ".method public foo()V". */
        public final String signature;
        public final int startLine;
        public final int endLine;
        /** Offset of the first character of the declaration line. */
        public final long startOffset;
        /** Offset one past the last character of the ".end method" line. */
        public final long endOffset;
        /**
         * Snapshot region between the declaration line and the ".end method" line.
         * Excludes both boundary lines. Empty for abstract methods.
         */
        public final CharSequence body;

        MethodEntry(String name, String signature, int startLine, int endLine,
                    long startOffset, long endOffset, CharSequence body) {
            this.name = name;
            this.signature = signature;
            this.startLine = startLine;
            this.endLine = endLine;
            this.startOffset = startOffset;
            this.endOffset = endOffset;
            this.body = body;
        }
    }

    /** One parsed field declaration. */
    public static final class FieldEntry {
        /** Last token before the type colon. */
        public final String name;
        /** Text after the type colon. */
        public final String type;
        /** Full trimmed declaration line. */
        public final String signature;
        public final int line;
        /** Offset of the first character of the declaration line. */
        public final long offset;
        /** Length of the raw declaration line without its terminator. */
        public final long length;

        FieldEntry(String name, String type, String signature,
                   int line, long offset, long length) {
            this.name = name;
            this.type = type;
            this.signature = signature;
            this.line = line;
            this.offset = offset;
            this.length = length;
        }
    }

    /** One parsed string constant. */
    public static final class StringEntry {
        /** Text between the first and the last quote of the line. */
        public final String value;
        public final int line;
        /** Offset of the first character of the const-string line. */
        public final long offset;

        StringEntry(String value, int line, long offset) {
            this.value = value;
            this.line = line;
            this.offset = offset;
        }
    }

    /** Pure data result of one query run. */
    public static final class Result {
        public final List<MethodEntry> methods;
        public final List<FieldEntry> fields;
        public final List<StringEntry> strings;

        Result(List<MethodEntry> methods, List<FieldEntry> fields,
               List<StringEntry> strings) {
            this.methods = methods;
            this.fields = fields;
            this.strings = strings;
        }
    }

    private SmaliNavigationQuery() {
    }

    /**
     * Parses the snapshot into navigation data.
     * Call again after every apply, undo, and redo.
     */
    public static Result query(DocumentSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        Parser parser = new Parser(snapshot);
        parser.run();
        return parser.result();
    }

    /**
     * Line-based state machine over snapshot regions.
     * The parse rules mirror the legacy navigation parser:
     * ".method"/".end method" pairs, ".field" declarations, and
     * const-string constants. Terminators are CR, LF, and CRLF.
     */
    private static final class Parser {

        private static final int BLOCK = 8192;

        private final DocumentSnapshot snapshot;
        private final long length;

        private final List<MethodEntry> methods = new ArrayList<>();
        private final List<FieldEntry> fields = new ArrayList<>();
        private final List<StringEntry> strings = new ArrayList<>();

        private final StringBuilder line = new StringBuilder();
        private long lineStart;
        private int lineNo;
        private long nextLineStart;
        private boolean lineStartPending;
        private boolean skipLf;

        private boolean inMethod;
        private String methodName = "";
        private String methodSignature = "";
        private int methodStartLine = -1;
        private long methodStartOffset;
        private long methodBodyStart;
        private boolean bodyStartPending;

        Parser(DocumentSnapshot snapshot) {
            this.snapshot = snapshot;
            this.length = snapshot.length();
        }

        Result result() {
            return new Result(methods, fields, strings);
        }

        void run() {
            long offset = 0;
            while (offset < length) {
                long end = Math.min(offset + BLOCK, length);
                CharSequence chunk = snapshot.region(offset, end);
                int chunkLength = chunk.length();
                for (int i = 0; i < chunkLength; i++) {
                    char c = chunk.charAt(i);
                    long abs = offset + i;
                    if (skipLf) {
                        skipLf = false;
                        if (c == '\n') {
                            nextLineStart = abs + 1;
                            continue;
                        }
                    }
                    if (lineStartPending) {
                        lineStart = nextLineStart;
                        lineStartPending = false;
                        if (bodyStartPending) {
                            methodBodyStart = lineStart;
                            bodyStartPending = false;
                        }
                    }
                    if (c == '\n' || c == '\r') {
                        emitLine();
                        nextLineStart = abs + 1;
                        lineStartPending = true;
                        skipLf = c == '\r';
                    } else {
                        line.append(c);
                    }
                }
                offset = end;
            }
            if (line.length() > 0) {
                if (lineStartPending) {
                    lineStart = nextLineStart;
                    lineStartPending = false;
                }
                emitLine();
            }
        }

        private void emitLine() {
            processLine(line.toString(), lineNo, lineStart, line.length());
            line.setLength(0);
            lineNo++;
        }

        private void processLine(String text, int no, long start, long rawLength) {
            String trimmed = text.trim();
            // Skip empty lines. Same rule as the legacy parser.
            if (trimmed.isEmpty()) return;

            // Extract string constants.
            if (trimmed.startsWith("const-string") || trimmed.startsWith("const-string/jumbo")) {
                int firstQuote = trimmed.indexOf('"');
                int lastQuote = trimmed.lastIndexOf('"');
                if (firstQuote != -1 && lastQuote != -1) {
                    strings.add(new StringEntry(
                            trimmed.substring(firstQuote + 1, lastQuote), no, start));
                }
            }

            String[] tokens = trimmed.split("\\s+");

            if (tokens[0].equals(".method")) {
                inMethod = true;
                methodName = tokens[tokens.length - 1];
                methodSignature = trimmed;
                methodStartLine = no;
                methodStartOffset = start;
                // Body starts on the first character of the next line.
                bodyStartPending = true;
                methodBodyStart = start + rawLength;
            } else if (tokens.length > 1 && tokens[0].equals(".end") && tokens[1].equals("method")) {
                if (inMethod && methodStartLine != -1) {
                    bodyStartPending = false;
                    // Drop the trailing line terminator of the last body line.
                    long bodyEnd = start;
                    if (bodyEnd > methodBodyStart) {
                        CharSequence tail = snapshot.region(bodyEnd - 1, bodyEnd);
                        if (tail.charAt(0) == '\n') bodyEnd--;
                        if (bodyEnd > methodBodyStart
                                && snapshot.region(bodyEnd - 1, bodyEnd).charAt(0) == '\r') {
                            bodyEnd--;
                        }
                    }
                    methods.add(new MethodEntry(
                            methodName,
                            methodSignature,
                            methodStartLine,
                            no,
                            methodStartOffset,
                            start + rawLength,
                            snapshot.region(methodBodyStart, bodyEnd)));
                }
                inMethod = false;
                methodName = "";
                methodSignature = "";
                methodStartLine = -1;
            } else if (tokens[0].equals(".field")) {
                String fieldSignature = trimmed.substring(trimmed.indexOf(".field") + 7).trim();
                int colonIndex = fieldSignature.indexOf(':');
                if (colonIndex != -1) {
                    String beforeColon = fieldSignature.substring(0, colonIndex).trim();
                    fields.add(new FieldEntry(
                            beforeColon.substring(beforeColon.lastIndexOf(' ') + 1),
                            fieldSignature.substring(colonIndex + 1).trim(),
                            trimmed,
                            no,
                            start,
                            rawLength));
                }
            }
        }
    }
}
