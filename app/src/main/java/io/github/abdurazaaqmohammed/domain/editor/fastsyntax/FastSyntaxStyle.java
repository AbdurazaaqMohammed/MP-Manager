package io.github.abdurazaaqmohammed.domain.editor.fastsyntax;

import java.util.Locale;

/**
 * Semantic style slots emitted by the fast single-pass syntax scanner.
 * Concrete light/dark ARGB colors are bound separately by the UI theme layer.
 */
public final class FastSyntaxStyle {

    public static final int DEFAULT = 0;
    public static final int STRING = 1;
    public static final int STR_ESCAPE = 2;
    public static final int COMMENT = 3;
    public static final int META = 4;
    public static final int NUMBER = 5;
    public static final int KEYWORD = 6;
    public static final int KEYWORD2 = 7;
    public static final int CONSTANT = 8;
    public static final int TYPE = 9;
    public static final int LABEL = 10;
    public static final int VARIABLE = 11;
    public static final int OPERATOR = 12;
    public static final int PROP_KEY = 13;
    public static final int PROP_VAL = 14;
    public static final int TAG_NAME = 15;
    public static final int TAG_BRACKET = 16;
    public static final int ATTR_NAME = 17;
    public static final int NAMESPACE = 18;
    public static final int FUNC_NAME = 19;
    public static final int METHOD_START = 20;
    public static final int ERROR = 21;
    public static final int COUNT = 22;

    public static final int FLAG_BOLD = 1;
    public static final int FLAG_ITALIC = 2;

    private FastSyntaxStyle() {
    }

    public static int fromName(String name) {
        if (name == null || name.isEmpty()) return -1;
        switch (name.trim().toLowerCase(Locale.ROOT)) {
            case "default": return DEFAULT;
            case "string": return STRING;
            case "strescape": return STR_ESCAPE;
            case "comment": return COMMENT;
            case "meta": return META;
            case "number": return NUMBER;
            case "keyword": return KEYWORD;
            case "keyword2": return KEYWORD2;
            case "constant": return CONSTANT;
            case "type": return TYPE;
            case "label": return LABEL;
            case "variable": return VARIABLE;
            case "operator": return OPERATOR;
            case "propkey": return PROP_KEY;
            case "propval": return PROP_VAL;
            case "tagname": return TAG_NAME;
            case "tagbracket": return TAG_BRACKET;
            case "attrname": return ATTR_NAME;
            case "namespace": return NAMESPACE;
            case "funcname": return FUNC_NAME;
            case "methodstart": return METHOD_START;
            case "error": return ERROR;
            default: return -1;
        }
    }

    /** Zero-allocation sink receiving strictly ascending style transitions for a line. */
    public interface SpanSink {
        void emit(int column, int styleId, int flags);
    }
}
