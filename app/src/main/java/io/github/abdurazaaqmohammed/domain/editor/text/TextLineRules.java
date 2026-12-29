package io.github.abdurazaaqmohammed.domain.editor.text;

/** Text helpers extracted verbatim from TextEditorActivity. */
public final class TextLineRules {

    public static final TextLineRules defaultInstance = new TextLineRules();

    private TextLineRules() {
    }

    /** Line 1845 save error detail expression. */
    public String extractExceptionCauseMessage(Throwable cause) {
        return cause == null ? "" : cause.toString() + "\n\n";
    }

    /** Lines 1170 and 2523 cache file name path replacement expression. */
    public String pathToDotNotation(String path) {
        if (path == null) {
            return null;
        }
        return path.replace(java.io.File.separator, ".");
    }
}
