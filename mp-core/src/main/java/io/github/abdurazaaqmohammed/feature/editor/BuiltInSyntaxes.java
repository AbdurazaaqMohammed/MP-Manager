package io.github.abdurazaaqmohammed.feature.editor;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxSpec;
import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxSpecParser;
import io.github.abdurazaaqmohammed.domain.editor.text.MtsxGrammarConverter;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

/**
 * Exports compact built-in syntax specs ({@code assets/fast_syntaxes/*.json}) as minimal
 * TextMate JSON grammars or {@code .mtsx} definitions without bundling legacy grammar blobs.
 */
public final class BuiltInSyntaxes {

    private static final String ASSET_DIR = "fast_syntaxes/";

    private static final ConcurrentHashMap<String, FastSyntaxSpec> CACHE = new ConcurrentHashMap<>();

    private BuiltInSyntaxes() {
    }

    public static boolean supportsScope(@Nullable String scope) {
        return assetFileForScope(scope) != null;
    }

    @Nullable
    public static FastSyntaxSpec getSpec(@NonNull Context context, @Nullable String scope) throws IOException {
        String file = assetFileForScope(scope);
        if (file == null) return null;
        FastSyntaxSpec cached = CACHE.get(file);
        if (cached != null) return cached;
        try (InputStream in = context.getAssets().open(ASSET_DIR + file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(2048);
            FileUtils.copyFile(in, out);
            FastSyntaxSpec parsed = FastSyntaxSpecParser.parse(out.toString(StandardCharsets.UTF_8.name()));
            CACHE.put(file, parsed);
            return parsed;
        }
    }

    @Nullable
    private static String assetFileForScope(@Nullable String scopeName) {
        if (scopeName == null) return null;
        switch (scopeName) {
            case "source.json": return "json.json";
            case "text.xml": return "xml.json";
            case "source.smali": return "smali.json";
            case "source.java": return "java.json";
            case "source.c": return "c.json";
            case "source.cpp": return "cpp.json";
            case "source.python": return "python.json";
            case "source.lua": return "lua.json";
            case "source.js": return "js.json";
            case "source.rust": return "rust.json";
            case "source.shell": return "shell.json";
            case "source.prop":
            case "source.ini": return "prop.json";
            case "text.html.basic": return "html.json";
            case "source.css": return "css.json";
            case "text.html.markdown": return "markdown.json";
            default: return null;
        }
    }

    @NonNull
    static String exportBuiltIn(
            @NonNull Context context,
            @NonNull String scopeName,
            @NonNull String displayName,
            boolean asMtsx) throws IOException, JSONException {
        FastSyntaxSpec spec = getSpec(context, scopeName);
        if (spec == null) {
            throw new IllegalStateException("Built-in syntax asset not found: " + scopeName);
        }
        JSONObject grammar = toTextMateJson(spec, scopeName, displayName);
        if (!asMtsx) {
            return grammar.toString(2);
        }
        return MtsxGrammarConverter.convertTextMateToMtsx(
                grammar, displayName, Collections.emptyMap(), Collections.emptyMap());
    }

    @NonNull
    private static JSONObject toTextMateJson(
            @NonNull FastSyntaxSpec spec,
            @NonNull String fallbackScope,
            @NonNull String fallbackName) throws JSONException {
        String scope = spec.scopeName.isEmpty() ? fallbackScope : spec.scopeName;
        String name = spec.name.isEmpty() ? fallbackName : spec.name;
        JSONObject root = new JSONObject();
        root.put("name", name);
        root.put("scopeName", scope);
        JSONArray patterns = new JSONArray();

        for (String lineComment : spec.lineComments) {
            addMatch(patterns, escapeRegex(lineComment) + ".*$", "comment.line." + spec.mode);
        }
        for (FastSyntaxSpec.BlockComment bc : spec.blockComments) {
            JSONObject block = new JSONObject();
            block.put("name", "comment.block." + spec.mode);
            block.put("begin", escapeRegex(bc.start));
            block.put("end", escapeRegex(bc.end));
            patterns.put(block);
        }
        if (spec.doubleQuoteString) {
            addMatch(patterns, "\"(?:\\\\.|[^\"\\\\])*\"", "string.quoted.double." + spec.mode);
        }
        if (spec.singleQuoteString || spec.singleQuoteChar) {
            String singlePattern = "shell".equals(spec.mode) ? "'[^']*'" : "'(?:\\\\.|[^'\\\\])*'";
            addMatch(patterns, singlePattern, "string.quoted.single." + spec.mode);
        }
        if (spec.backtickStrings) {
            addMatch(patterns, "`(?:\\\\.|[^`\\\\])*`", "string.quoted.other." + spec.mode);
        }
        addMatch(patterns, "\\b(?:0[xX][0-9a-fA-F_]+|\\d+(?:\\.\\d+)?)\\b", "constant.numeric." + spec.mode);

        addWordRule(patterns, spec.keywords, spec.caseInsensitive, "keyword.control." + spec.mode);
        addWordRule(patterns, spec.keywords2, spec.caseInsensitive, "keyword.other." + spec.mode);
        addWordRule(patterns, spec.constants, spec.caseInsensitive, "constant.language." + spec.mode);
        addWordRule(patterns, spec.types, spec.caseInsensitive, "storage.type." + spec.mode);
        addWordRule(patterns, spec.builtins, spec.caseInsensitive, "support.function." + spec.mode);
        addWordRule(patterns, spec.wordOperators, spec.caseInsensitive, "keyword.operator." + spec.mode);

        root.put("patterns", patterns);
        return root;
    }

    private static void addMatch(JSONArray patterns, String regex, String scope) throws JSONException {
        JSONObject rule = new JSONObject();
        rule.put("name", scope);
        rule.put("match", regex);
        patterns.put(rule);
    }

    private static void addWordRule(
            JSONArray patterns,
            Set<String> words,
            boolean caseInsensitive,
            String scope) throws JSONException {
        if (words.isEmpty()) return;
        List<String> sorted = new ArrayList<>(words);
        sorted.sort((a, b) -> {
            int cmp = Integer.compare(b.length(), a.length());
            return cmp != 0 ? cmp : a.compareTo(b);
        });
        StringBuilder sb = new StringBuilder();
        if (caseInsensitive) sb.append("(?i)");
        sb.append("\\b(?:");
        boolean first = true;
        for (String w : sorted) {
            if (!first) sb.append('|');
            first = false;
            sb.append(escapeRegex(w));
        }
        sb.append(")\\b");
        addMatch(patterns, sb.toString(), scope);
    }

    private static String escapeRegex(String literal) {
        StringBuilder sb = new StringBuilder(literal.length() + 4);
        for (int i = 0; i < literal.length(); i++) {
            char c = literal.charAt(i);
            if ("\\.^$|?*+()[]{}".indexOf(c) >= 0) sb.append('\\');
            sb.append(c);
        }
        return sb.toString();
    }

}
