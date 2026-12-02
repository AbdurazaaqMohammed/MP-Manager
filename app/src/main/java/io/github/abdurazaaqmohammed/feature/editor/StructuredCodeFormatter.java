package io.github.abdurazaaqmohammed.feature.editor;

import java.util.function.UnaryOperator;

import io.github.abdurazaaqmohammed.ui.editor.CodeFormatter;
import io.github.rosemoe.sora.lang.format.AsyncFormatter;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.TextRange;
import modder.hub.dexeditor.smali.SmaliIndentFormatter;

/**
 * Pure formatters and {@link AsyncFormatter} bridges for structured languages
 * (Smali and JSON) supported by Sora's {@code formatCodeAsync()} action.
 */
public final class StructuredCodeFormatter {

    private static final String INDENT_UNIT = SmaliIndentFormatter.INDENT_UNIT;

    private StructuredCodeFormatter() {
    }

    /** Creates an {@link AsyncFormatter} for the given TextMate scope, or {@code null} if unsupported. */
    public static AsyncFormatter forScope(String scope) {
        if ("source.smali".equals(scope)) {
            return new TransformFormatter(SmaliIndentFormatter::format);
        }
        if ("source.json".equals(scope)) {
            return new TransformFormatter(StructuredCodeFormatter::formatJson);
        }
        return null;
    }

    /**
     * Creates an {@link AsyncFormatter} applying hierarchical Smali indentation.
     */
    public static AsyncFormatter forSmali() {
        return new TransformFormatter(SmaliIndentFormatter::format);
    }

    /**
     * Pretty-prints JSON using 4-space indentation while preserving object key
     * order, numeric representations, and string escapes verbatim. Returns the
     * input unchanged when quotes or brackets are unbalanced.
     */
    public static String formatJson(String raw) {
        return CodeFormatter.formatJson(raw, INDENT_UNIT);
    }

    private static final class TransformFormatter extends AsyncFormatter {
        private final UnaryOperator<String> transform;

        TransformFormatter(UnaryOperator<String> transform) {
            this.transform = transform;
        }

        @Override
        public TextRange formatAsync(Content text, TextRange cursorRange) {
            String original = text.toString();
            String formatted = transform.apply(original);
            if (formatted != null && !formatted.equals(original)) {
                int lastLine = Math.max(0, text.getLineCount() - 1);
                int lastCol = text.getColumnCount(lastLine);
                text.replace(0, 0, lastLine, lastCol, formatted);
            }
            // Returning null tells CodeEditor to preserve/clamp the prior cursor safely.
            return null;
        }

        @Override
        public TextRange formatRegionAsync(
                Content text, TextRange rangeToFormat, TextRange cursorRange) {
            return formatAsync(text, cursorRange);
        }
    }
}
