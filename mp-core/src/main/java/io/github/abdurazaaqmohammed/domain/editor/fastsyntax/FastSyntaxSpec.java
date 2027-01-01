package io.github.abdurazaaqmohammed.domain.editor.fastsyntax;

import java.util.Collections;
import java.util.Set;

/**
 * Immutable compact syntax specification loaded from flat JSON assets.
 * Pure Java with zero Android dependencies so scanners stay JVM-testable.
 */
public final class FastSyntaxSpec {

    public static final class BlockComment {
        public final String start;
        public final String end;
        public final boolean nested;

        public BlockComment(String start, String end, boolean nested) {
            this.start = start;
            this.end = end;
            this.nested = nested;
        }
    }

    public static final class StyleOverride {
        public final int styleId;
        public final int dayFg;
        public final int nightFg;
        public final int flags;

        public StyleOverride(int styleId, int dayFg, int nightFg, int flags) {
            this.styleId = styleId;
            this.dayFg = dayFg;
            this.nightFg = nightFg;
            this.flags = flags;
        }
    }

    public final String name;
    public final String scopeName;
    public final String mode;
    public final boolean caseInsensitive;
    public final boolean hashPreprocessor;
    public final boolean doubleQuoteString;
    public final boolean singleQuoteString;
    public final boolean singleQuoteChar;
    public final boolean backtickStrings;
    public final boolean tripleStrings;
    public final boolean rawStrings;
    public final boolean regexLiterals;
    public final boolean multilineStrings;
    public final boolean shellDollarVars;
    public final boolean annotations;
    public final boolean decoratorAt;
    public final boolean dollarIdent;
    public final boolean hyphenIdent;
    public final boolean highlightFuncCalls;
    public final boolean rustLifetimes;
    public final boolean luaLongBrackets;
    public final boolean braceIndent;
    public final boolean colonIndent;
    public final String[] lineComments;
    public final BlockComment[] blockComments;
    public final String numberSuffixes;
    public final Set<String> keywords;
    public final Set<String> keywords2;
    public final Set<String> constants;
    public final Set<String> types;
    public final Set<String> builtins;
    public final Set<String> wordOperators;
    public final StyleOverride[] styleOverrides;

    FastSyntaxSpec(Builder b) {
        this.name = b.name;
        this.scopeName = b.scopeName;
        this.mode = b.mode;
        this.caseInsensitive = b.caseInsensitive;
        this.hashPreprocessor = b.hashPreprocessor;
        this.doubleQuoteString = b.doubleQuoteString;
        this.singleQuoteString = b.singleQuoteString;
        this.singleQuoteChar = b.singleQuoteChar;
        this.backtickStrings = b.backtickStrings;
        this.tripleStrings = b.tripleStrings;
        this.rawStrings = b.rawStrings;
        this.regexLiterals = b.regexLiterals;
        this.multilineStrings = b.multilineStrings;
        this.shellDollarVars = b.shellDollarVars;
        this.annotations = b.annotations;
        this.decoratorAt = b.decoratorAt;
        this.dollarIdent = b.dollarIdent;
        this.hyphenIdent = b.hyphenIdent;
        this.highlightFuncCalls = b.highlightFuncCalls;
        this.rustLifetimes = b.rustLifetimes;
        this.luaLongBrackets = b.luaLongBrackets;
        this.braceIndent = b.braceIndent;
        this.colonIndent = b.colonIndent;
        this.lineComments = b.lineComments;
        this.blockComments = b.blockComments;
        this.numberSuffixes = b.numberSuffixes;
        this.keywords = b.keywords;
        this.keywords2 = b.keywords2;
        this.constants = b.constants;
        this.types = b.types;
        this.builtins = b.builtins;
        this.wordOperators = b.wordOperators;
        this.styleOverrides = b.styleOverrides;
    }

    public boolean containsWord(Set<String> set, String word) {
        return !set.isEmpty() && set.contains(word);
    }

    static final class Builder {
        String name = "";
        String scopeName = "";
        String mode = "generic";
        boolean caseInsensitive;
        boolean hashPreprocessor;
        boolean doubleQuoteString = true;
        boolean singleQuoteString;
        boolean singleQuoteChar;
        boolean backtickStrings;
        boolean tripleStrings;
        boolean rawStrings;
        boolean regexLiterals;
        boolean multilineStrings;
        boolean shellDollarVars;
        boolean annotations;
        boolean decoratorAt;
        boolean dollarIdent;
        boolean hyphenIdent;
        boolean highlightFuncCalls = true;
        boolean rustLifetimes;
        boolean luaLongBrackets;
        boolean braceIndent = true;
        boolean colonIndent;
        String[] lineComments = new String[0];
        BlockComment[] blockComments = new BlockComment[0];
        String numberSuffixes = "";
        Set<String> keywords = Collections.emptySet();
        Set<String> keywords2 = Collections.emptySet();
        Set<String> constants = Collections.emptySet();
        Set<String> types = Collections.emptySet();
        Set<String> builtins = Collections.emptySet();
        Set<String> wordOperators = Collections.emptySet();
        StyleOverride[] styleOverrides = new StyleOverride[0];
    }
}
