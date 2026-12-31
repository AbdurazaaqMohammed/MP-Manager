package io.github.abdurazaaqmohammed.ui.editor;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.UnaryOperator;

import io.github.abdurazaaqmohammed.feature.editor.ScriptIndentFormatter;
import io.github.abdurazaaqmohammed.ui.editor.core.BraceFormatter;
import io.github.abdurazaaqmohammed.ui.editor.core.CodeFormatter;
import io.github.abdurazaaqmohammed.domain.editor.dex.SmaliIndentFormatter;

/**
 * TextMate scope to pure formatter mapping for the editor's format action.
 *
 * <p>Each entry is a {@code UnaryOperator<String>} so the same function can be
 * called from the Sora {@code AsyncFormatter} bridge, from tests, and from any
 * future batch tool without touching editor internals. Unknown scopes return
 * {@code null} and the caller keeps the document as-is.
 *
 * <p>Languages whose structure is not brace-delimited and that have a
 * dedicated structural formatter (Python, Lua) register it here; everything
 * else falls back to the brace/XML/JSON formatters or keeps the document as
 * is.
 */
public final class FormatterRegistry {

    private static final String INDENT_UNIT = SmaliIndentFormatter.INDENT_UNIT;

    private static final Map<String, UnaryOperator<String>> FORMATTERS = build();

    private FormatterRegistry() {
    }

    private static Map<String, UnaryOperator<String>> build() {
        Map<String, UnaryOperator<String>> map = new LinkedHashMap<>();
        map.put("source.smali", SmaliIndentFormatter::format);
        map.put("source.python", ScriptIndentFormatter::formatPython);
        map.put("source.lua", ScriptIndentFormatter::formatLua);
        map.put("source.json", raw -> CodeFormatter.formatJson(raw, INDENT_UNIT));
        map.put("source.java", raw -> BraceFormatter.format(raw, INDENT_UNIT));
        map.put("source.js", raw -> BraceFormatter.format(raw, INDENT_UNIT));
        map.put("source.jsx", raw -> BraceFormatter.format(raw, INDENT_UNIT));
        map.put("source.ts", raw -> BraceFormatter.format(raw, INDENT_UNIT));
        map.put("source.tsx", raw -> BraceFormatter.format(raw, INDENT_UNIT));
        map.put("source.c", raw -> BraceFormatter.format(raw, INDENT_UNIT));
        map.put("source.cpp", raw -> BraceFormatter.format(raw, INDENT_UNIT));
        map.put("source.kotlin", raw -> BraceFormatter.format(raw, INDENT_UNIT));
        map.put("source.go", raw -> BraceFormatter.format(raw, INDENT_UNIT));
        map.put("source.rust", raw -> BraceFormatter.format(raw, INDENT_UNIT));
        map.put("source.swift", raw -> BraceFormatter.format(raw, INDENT_UNIT));
        map.put("source.css", raw -> BraceFormatter.format(raw, INDENT_UNIT));
        map.put("source.scss", raw -> BraceFormatter.format(raw, INDENT_UNIT));
        map.put("source.less", raw -> BraceFormatter.format(raw, INDENT_UNIT));
        map.put("text.xml", raw -> CodeFormatter.formatXml(raw, INDENT_UNIT));
        map.put("text.html.basic", raw -> CodeFormatter.formatXml(raw, INDENT_UNIT));
        return map;
    }

    /**
     * Returns the formatter for a TextMate scope, or {@code null} when the
     * language has no structural formatter.
     */
    public static UnaryOperator<String> forScope(String scope) {
        if (scope == null) return null;
        return FORMATTERS.get(scope);
    }

    /** True when a formatter is registered for the scope. */
    public static boolean supports(String scope) {
        return forScope(scope) != null;
    }
}
