package io.github.abdurazaaqmohammed.feature.editor;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.eclipse.tm4e.core.registry.IGrammarSource;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage;
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.model.DefaultGrammarDefinition;
import io.github.abdurazaaqmohammed.domain.editor.mtsx.MtsxEngine;
import io.github.abdurazaaqmohammed.domain.editor.text.CustomSyntaxRules;

/**
 * Manages user-imported syntax definitions (.tmLanguage.json, .json, and MT Manager .mtsx).
 * Parses .mtsx grammars natively via {@link MtsxEngine} and exposes them to UnifiedEditorFragment.
 */
public final class CustomSyntaxManager {

    private static final String TAG = "CustomSyntaxManager";
    private static final String SYNTAX_DIR_NAME = "syntaxes";
    private static final String PREFS_NAME = "custom_syntax_prefs";
    private static final String KEY_HIDDEN_BUILTINS = "hidden_builtin_syntaxes";
    private static final int MAX_SYNTAX_BYTES = 2 * 1024 * 1024;

    private static final Object CACHE_LOCK = new Object();
    private static volatile List<CustomSyntaxInfo> cachedSyntaxes;

    public static final class CustomSyntaxInfo {
        public final String displayName;
        public final String scopeName;
        public final List<String> extensions;
        public final File file;
        CustomSyntaxInfo(String displayName, String scopeName, List<String> extensions, File file) {
            this.displayName = displayName; this.scopeName = scopeName;
            this.extensions = extensions; this.file = file;
        }
    }

    private CustomSyntaxManager() {}
    public static void invalidateCache() { synchronized (CACHE_LOCK) { cachedSyntaxes = null; } }
    /** Returns the cached custom syntaxes without touching disk, or null if not yet loaded. */
    @Nullable public static List<CustomSyntaxInfo> getCachedSyntaxes() { return cachedSyntaxes; }

    @NonNull
    public static File getSyntaxDir(@NonNull Context context) {
        File dir = new File(context.getFilesDir(), SYNTAX_DIR_NAME);
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    @NonNull
    public static CustomSyntaxInfo importSyntax(@NonNull Context context, @NonNull Uri uri) throws Exception {
        String rawName = resolveDisplayName(context, uri);
        String content = readTextFromUri(context, uri);
        if (content.trim().isEmpty()) {
            throw new IllegalArgumentException("Syntax file is empty");
        }

        String lowerName = rawName.toLowerCase(Locale.ROOT);
        boolean fromMtsx = lowerName.endsWith(".mtsx") || looksLikeMtsx(content);
        JSONObject tmGrammar;
        JSONObject mtColors = null;
        String baseSlug;

        if (fromMtsx) {
            MtsxEngine.Grammar parsed = MtsxEngine.parse(content, rawName);
            baseSlug = sanitizeSlug(parsed.name);
            tmGrammar = buildMtsxMetadataGrammar(parsed);
            mtColors = buildMtsxThemeColors(parsed, baseSlug);
        } else if (lowerName.endsWith(".json") || content.trim().startsWith("{")) {
            tmGrammar = new JSONObject(content);
            if (!tmGrammar.has("scopeName") || (!tmGrammar.has("patterns") && !tmGrammar.has("repository"))) {
                throw new IllegalArgumentException("Invalid TextMate JSON: missing 'scopeName' or 'patterns'");
            }
            baseSlug = sanitizeSlug(tmGrammar.optString("name", stripExtension(rawName)));
        } else {
            throw new IllegalArgumentException("Unsupported syntax format. Use .tmLanguage.json or .mtsx");
        }

        File syntaxDir = getSyntaxDir(context);
        File outFile = new File(syntaxDir, baseSlug + ".tmLanguage.json");
        try (FileOutputStream out = new FileOutputStream(outFile)) {
            out.write(tmGrammar.toString(2).getBytes(StandardCharsets.UTF_8));
        }
        File colorFile = new File(syntaxDir, baseSlug + ".mtcolors");
        if (mtColors != null) {
            try (FileOutputStream out = new FileOutputStream(colorFile)) {
                out.write(mtColors.toString(2).getBytes(StandardCharsets.UTF_8));
            }
        } else if (colorFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            colorFile.delete();
        }
        File mtsxFile = new File(syntaxDir, baseSlug + ".mtsx");
        if (fromMtsx) {
            try (FileOutputStream out = new FileOutputStream(mtsxFile)) {
                out.write(content.getBytes(StandardCharsets.UTF_8));
            }
        } else if (mtsxFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            mtsxFile.delete();
        }

        invalidateCache();
        List<String> exts = extractExtensions(tmGrammar);
        return new CustomSyntaxInfo(
                tmGrammar.optString("name", baseSlug),
                tmGrammar.getString("scopeName"),
                exts,
                outFile
        );
    }

    @NonNull
    public static List<CustomSyntaxInfo> listCustomSyntaxes(@NonNull Context context) {
        List<CustomSyntaxInfo> cached = cachedSyntaxes;
        if (cached != null) return cached;
        synchronized (CACHE_LOCK) {
            cached = cachedSyntaxes;
            if (cached != null) return cached;
            File dir = new File(context.getFilesDir(), SYNTAX_DIR_NAME);
            File[] files = dir.isDirectory()
                    ? dir.listFiles((d, name) -> name.toLowerCase(java.util.Locale.ROOT).endsWith(".json"))
                    : null;
            if (files == null || files.length == 0) {
                cachedSyntaxes = Collections.emptyList();
                return cachedSyntaxes;
            }
            List<CustomSyntaxInfo> result = new ArrayList<>();
            for (File f : files) {
                try {
                    JSONObject obj = new JSONObject(readTextFromFile(f));
                    String scopeName = obj.optString("scopeName", "");
                    if (scopeName.isEmpty()) continue;
                    String name = obj.optString("name", stripExtension(f.getName()));
                    result.add(new CustomSyntaxInfo(name, scopeName, extractExtensions(obj), f));
                } catch (Exception ignored) {
                }
            }
            cachedSyntaxes = Collections.unmodifiableList(result);
            return cachedSyntaxes;
        }
    }

    @Nullable
    public static String findScopeForFileName(@NonNull Context context, @Nullable String fileName) {
        if (fileName == null || fileName.isEmpty()) return null;
        String lower = fileName.toLowerCase(Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        if (dot < 0 || dot == lower.length() - 1) return null;
        String ext = lower.substring(dot + 1);
        for (CustomSyntaxInfo info : listCustomSyntaxes(context)) {
            for (String supported : info.extensions) {
                if (ext.equalsIgnoreCase(supported)) {
                    return info.scopeName;
                }
            }
        }
        return null;
    }

    @NonNull
    public static Map<String, String> loadThemeColors(
            @NonNull Context context,
            @Nullable String scopeName,
            boolean dark) {
        if (scopeName == null || scopeName.isEmpty()) return Collections.emptyMap();
        for (CustomSyntaxInfo info : listCustomSyntaxes(context)) {
            if (scopeName.equals(info.scopeName) && info.file.isFile()) {
                File colorFile = new File(info.file.getParentFile(), baseNameFor(info.file) + ".mtcolors");
                if (!colorFile.isFile()) return Collections.emptyMap();
                try {
                    JSONObject root = new JSONObject(readTextFromFile(colorFile));
                    JSONObject modeObj = root.optJSONObject(dark ? "dark" : "light");
                    if (modeObj == null) return Collections.emptyMap();
                    Map<String, String> map = new LinkedHashMap<>();
                    java.util.Iterator<String> keys = modeObj.keys();
                    while (keys.hasNext()) {
                        String k = keys.next();
                        String v = modeObj.optString(k, "");
                        if (!v.isEmpty()) map.put(k, v);
                    }
                    return map;
                } catch (Exception ignored) {
                    return Collections.emptyMap();
                }
            }
        }
        return Collections.emptyMap();
    }

    @Nullable
    public static TextMateLanguage loadLanguage(
            @NonNull Context context,
            @NonNull String scopeName,
            @Nullable ThemeRegistry registry) {
        for (CustomSyntaxInfo info : listCustomSyntaxes(context)) {
            if (scopeName.equals(info.scopeName) && info.file.isFile()) {
                try {
                    IGrammarSource source = IGrammarSource.fromFile(info.file);
                    DefaultGrammarDefinition def = DefaultGrammarDefinition.withGrammarSource(source, info.displayName, info.scopeName);
                    return registry == null
                            ? TextMateLanguage.create(def, true)
                            : TextMateLanguage.create(def, GrammarRegistry.getInstance(), registry, true);
                } catch (Exception e) {
                    Log.e(TAG, "Failed to load custom syntax: " + scopeName, e);
                    return null;
                }
            }
        }
        return null;
    }

    @Nullable
    public static File findMtsxFile(@NonNull Context context, @Nullable String scopeName) {
        if (scopeName == null || scopeName.isEmpty()) return null;
        for (CustomSyntaxInfo info : listCustomSyntaxes(context)) {
            if (scopeName.equals(info.scopeName) && info.file.isFile()) {
                File dir = info.file.getParentFile();
                if (dir == null) return null;
                File mtsx = new File(dir, baseNameFor(info.file) + ".mtsx");
                return mtsx.isFile() ? mtsx : null;
            }
        }
        return null;
    }

    private static boolean looksLikeMtsx(String content) {
        return content.contains("contains:") || content.contains("styles:")
                || content.contains("defines:") || content.contains("keywordsToRegex(")
                || content.contains("lineBackground:");
    }

    private static JSONObject buildMtsxMetadataGrammar(MtsxEngine.Grammar grammar) throws Exception {
        JSONObject root = new JSONObject();
        root.put("name", grammar.name);
        root.put("scopeName", grammar.scopeName);
        JSONArray ftArr = new JSONArray();
        for (String ft : grammar.fileTypes) ftArr.put(ft);
        root.put("fileTypes", ftArr);
        root.put("patterns", new JSONArray());
        return root;
    }

    private static JSONObject buildMtsxThemeColors(MtsxEngine.Grammar grammar, String slug) throws Exception {
        JSONObject lightObj = new JSONObject();
        JSONObject darkObj = new JSONObject();
        for (MtsxEngine.StyleDef s : grammar.styles) {
            String tmScope = mapMtsxColorToTextMateScope(s.name, slug);
            lightObj.put(tmScope, String.format(Locale.ROOT, "#%06X", s.dayColor & 0xFFFFFF));
            darkObj.put(tmScope, String.format(Locale.ROOT, "#%06X", s.nightColor & 0xFFFFFF));
        }
        JSONObject root = new JSONObject();
        root.put("scopeName", grammar.scopeName);
        root.put("light", lightObj);
        root.put("dark", darkObj);
        return root;
    }

    private static String mapMtsxColorToTextMateScope(String mtsxColor, String slug) {
        return CustomSyntaxRules.defaultInstance.mapMtsxColorToTextMateScope(mtsxColor, slug);
    }

    private static List<String> extractExtensions(JSONObject obj) {
        List<String> exts = new ArrayList<>();
        JSONArray arr = obj.optJSONArray("fileTypes");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                String ext = arr.optString(i, "").trim();
                if (ext.startsWith(".")) ext = ext.substring(1);
                if (!ext.isEmpty()) exts.add(ext);
            }
        }
        return exts;
    }

    private static String resolveDisplayName(Context ctx, Uri uri) {
        String name = "syntax_" + System.currentTimeMillis() + ".tmLanguage.json";
        try (Cursor c = ctx.getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String n = c.getString(idx);
                    if (n != null && !n.trim().isEmpty()) name = n.trim();
                }
            }
        } catch (Exception ignored) {
        }
        return name;
    }

    private static String readTextFromUri(Context ctx, Uri uri) throws Exception {
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IllegalStateException("Cannot open input stream");
            return readAll(in);
        }
    }

    private static String readTextFromFile(File f) throws Exception {
        try (InputStream in = new FileInputStream(f)) {
            return readAll(in);
        }
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int total = 0;
        int len;
        while ((len = in.read(buf)) > 0) {
            total += len;
            if (total > MAX_SYNTAX_BYTES) {
                throw new IllegalArgumentException("Syntax file exceeds 2MB limit");
            }
            out.write(buf, 0, len);
        }
        return out.toString(StandardCharsets.UTF_8.name());
    }

    private static String baseNameFor(File file) {
        String fileName = file.getName();
        return fileName.endsWith(".tmLanguage.json")
                ? fileName.substring(0, fileName.length() - ".tmLanguage.json".length())
                : stripExtension(fileName);
    }

    public static boolean isBuiltInHidden(@NonNull Context context, @NonNull String label) {
        UiStorePort.Store prefs = ServiceLocator.get().uiStore().open(PREFS_NAME);
        Set<String> hidden = prefs.getStringSet(KEY_HIDDEN_BUILTINS, null);
        return hidden != null && hidden.contains(label);
    }

    public static void hideBuiltInSyntax(@NonNull Context context, @NonNull String label) {
        UiStorePort.Store prefs = ServiceLocator.get().uiStore().open(PREFS_NAME);
        Set<String> prev = prefs.getStringSet(KEY_HIDDEN_BUILTINS, null);
        Set<String> next = prev == null ? new HashSet<>() : new HashSet<>(prev);
        next.add(label);
        prefs.edit().putStringSet(KEY_HIDDEN_BUILTINS, next).apply();
    }

    public static boolean deleteCustomSyntax(@NonNull Context context, @NonNull String scopeName) {
        for (CustomSyntaxInfo info : listCustomSyntaxes(context)) {
            if (scopeName.equals(info.scopeName)) {
                String base = baseNameFor(info.file);
                File dir = info.file.getParentFile();
                boolean deleted = info.file.delete();
                if (dir != null) {
                    File colors = new File(dir, base + ".mtcolors");
                    if (colors.exists()) colors.delete();
                    File rawMtsx = new File(dir, base + ".mtsx");
                    if (rawMtsx.exists()) rawMtsx.delete();
                }
                invalidateCache();
                return deleted;
            }
        }
        return false;
    }

    @NonNull
    public static String suggestedExportFileName(@Nullable String displayName, boolean asMtsx) {
        String safe = (displayName == null ? "syntax" : displayName.trim())
                .replaceAll("[^A-Za-z0-9._-]+", "_")
                .replaceAll("^_+|_+$", "");
        if (safe.isEmpty()) safe = "syntax";
        return safe + (asMtsx ? ".mtsx" : ".tmLanguage.json");
    }

    public static void exportSyntaxToUri(
            @NonNull Context context,
            @NonNull String scopeName,
            @NonNull String displayName,
            boolean isCustom,
            boolean asMtsx,
            @NonNull Uri destUri) throws Exception {
        String outputContent;
        if (isCustom) {
            CustomSyntaxInfo target = null;
            for (CustomSyntaxInfo info : listCustomSyntaxes(context)) {
                if (scopeName.equals(info.scopeName)) {
                    target = info;
                    break;
                }
            }
            if (target == null || !target.file.isFile()) {
                throw new IllegalStateException("Custom syntax file not found: " + scopeName);
            }
            File parent = target.file.getParentFile();
            String base = baseNameFor(target.file);
            File rawMtsx = parent == null ? null : new File(parent, base + ".mtsx");
            if (asMtsx && rawMtsx != null && rawMtsx.isFile()) {
                outputContent = readTextFromFile(rawMtsx);
            } else {
                String jsonStr = readTextFromFile(target.file);
                if (!asMtsx) {
                    outputContent = jsonStr;
                } else {
                    JSONObject grammar = new JSONObject(jsonStr);
                    Map<String, String> light = loadThemeColors(context, scopeName, false);
                    Map<String, String> dark = loadThemeColors(context, scopeName, true);
                    outputContent = convertTextMateToMtsx(grammar, displayName, light, dark);
                }
            }
        } else {
            outputContent = BuiltInSyntaxes.exportBuiltIn(context, scopeName, displayName, asMtsx);
        }

        try (OutputStream out = context.getContentResolver().openOutputStream(destUri)) {
            if (out == null) throw new IllegalStateException("Cannot open output stream");
            out.write(outputContent.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
    }

    @NonNull
    static String convertTextMateToMtsx(
            JSONObject grammar,
            String displayName,
            Map<String, String> lightColors,
            Map<String, String> darkColors) {
        String name = displayName != null && !displayName.trim().isEmpty()
                ? displayName.trim()
                : grammar.optString("name", "Syntax");
        List<String> exts = extractExtensions(grammar);
        if (exts.isEmpty()) {
            String scope = grammar.optString("scopeName", "");
            int dot = scope.lastIndexOf('.');
            if (dot >= 0 && dot + 1 < scope.length()) {
                exts.add(scope.substring(dot + 1));
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append("{\n    name: [\"").append(escapeJavaString(name)).append('"');
        for (String ext : exts) {
            sb.append(", \".").append(escapeJavaString(ext)).append('"');
        }
        sb.append("]\n");

        Map<String, String[]> colorPairs = new LinkedHashMap<>();
        if (lightColors != null) {
            for (Map.Entry<String, String> e : lightColors.entrySet()) {
                String mt = reverseMapTextMateScopeToMtColor(e.getKey());
                colorPairs.put(mt, new String[]{e.getValue(), darkColors != null ? darkColors.getOrDefault(e.getKey(), e.getValue()) : e.getValue()});
            }
        }
        if (darkColors != null) {
            for (Map.Entry<String, String> e : darkColors.entrySet()) {
                String mt = reverseMapTextMateScopeToMtColor(e.getKey());
                if (!colorPairs.containsKey(mt)) {
                    colorPairs.put(mt, new String[]{e.getValue(), e.getValue()});
                }
            }
        }
        if (!colorPairs.isEmpty()) {
            sb.append("    colors: [\n");
            for (Map.Entry<String, String[]> e : colorPairs.entrySet()) {
                sb.append("        \"").append(escapeJavaString(e.getKey())).append("\", ")
                        .append(e.getValue()[0]).append(", ").append(e.getValue()[1]).append('\n');
            }
            sb.append("    ]\n");
        }

        JSONObject repo = grammar.optJSONObject("repository");
        List<String> ruleLines = new ArrayList<>();
        String[] lineCommentPrefix = new String[1];
        collectMtsxRules(grammar.optJSONArray("patterns"), repo, new HashSet<>(), ruleLines, lineCommentPrefix);

        if (lineCommentPrefix[0] != null && !lineCommentPrefix[0].isEmpty()) {
            sb.append("    comment: {startsWith: \"")
                    .append(escapeJavaString(lineCommentPrefix[0])).append("\"}\n");
        }
        sb.append("    contains: [\n");
        for (String rule : ruleLines) {
            sb.append("        ").append(rule).append('\n');
        }
        sb.append("    ]\n}\n");
        return sb.toString();
    }

    private static void collectMtsxRules(
            @Nullable JSONArray patterns,
            @Nullable JSONObject repo,
            Set<String> visitedIncludes,
            List<String> out,
            String[] lineCommentPrefix) {
        if (patterns == null) return;
        for (int i = 0; i < patterns.length(); i++) {
            JSONObject obj = patterns.optJSONObject(i);
            if (obj == null) continue;
            String include = obj.optString("include", "");
            if (include.startsWith("#")) {
                String key = include.substring(1);
                if (repo != null && visitedIncludes.add(key)) {
                    JSONObject ref = repo.optJSONObject(key);
                    if (ref != null) {
                        JSONArray sub = new JSONArray();
                        sub.put(ref);
                        collectMtsxRules(sub, repo, visitedIncludes, out, lineCommentPrefix);
                    }
                }
                continue;
            }
            JSONArray nested = obj.optJSONArray("patterns");
            if (nested != null && !obj.has("match") && !obj.has("begin")) {
                collectMtsxRules(nested, repo, visitedIncludes, out, lineCommentPrefix);
                continue;
            }
            String match = obj.optString("match", "");
            String scopeName = obj.optString("name", "");
            if (!match.isEmpty()) {
                if (lineCommentPrefix[0] == null && scopeName.contains("comment.line")) {
                    String prefix = inferLineCommentPrefix(match);
                    if (prefix != null) lineCommentPrefix[0] = prefix;
                }
                StringBuilder rule = new StringBuilder("{match: ");
                rule.append(formatMtsxRegex(match));
                JSONObject captures = obj.optJSONObject("captures");
                if (captures != null && captures.length() > 0) {
                    java.util.Iterator<String> capKeys = captures.keys();
                    while (capKeys.hasNext()) {
                        String group = capKeys.next();
                        JSONObject cap = captures.optJSONObject(group);
                        String capScope = cap != null ? cap.optString("name", scopeName) : scopeName;
                        rule.append(", ").append(group).append(": \"")
                                .append(reverseMapTextMateScopeToMtColor(capScope)).append('"');
                    }
                } else {
                    rule.append(", 0: \"").append(reverseMapTextMateScopeToMtColor(scopeName)).append('"');
                }
                rule.append('}');
                out.add(rule.toString());
            } else {
                String begin = obj.optString("begin", "");
                String end = obj.optString("end", "");
                if (!begin.isEmpty() && !end.isEmpty()) {
                    out.add("{start: {match: " + formatMtsxRegex(begin)
                            + "}, end: {match: " + formatMtsxRegex(end)
                            + "}, color: \"" + reverseMapTextMateScopeToMtColor(scopeName) + "\"}");
                }
            }
        }
    }

    private static String formatMtsxRegex(String regex) {
        if (!regex.contains("\n") && !regex.contains("\r")) {
            return "/" + regex.replace("/", "\\/") + "/";
        }
        return "\"" + escapeJavaString(regex) + "\"";
    }

    @Nullable
    private static String inferLineCommentPrefix(String match) {
        return CustomSyntaxRules.defaultInstance.inferLineCommentPrefix(match);
    }

    private static String reverseMapTextMateScopeToMtColor(@Nullable String scope) {
        if (scope == null || scope.isEmpty()) return "default";
        String s = scope.toLowerCase(Locale.ROOT);
        if (s.contains("comment")) return "comment";
        if (s.contains("string")) return "string";
        if (s.contains("numeric")) return "number";
        if (s.contains("operator")) return "operator";
        if (s.contains("label")) return "label";
        if (s.contains("variable")) return "variable";
        if (s.contains("type") || s.contains("tag")) return "type";
        if (s.contains("keyword.control")) return "keyword2";
        if (s.contains("keyword") || s.contains("storage")) return "keyword";
        return "default";
    }

    private static String escapeJavaString(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }
    private static String stripExtension(String name) {
        int idx = name.indexOf('.');
        return idx > 0 ? name.substring(0, idx) : name;
    }
    private static String sanitizeSlug(String s) {
        String slug = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_").replaceAll("^_+|_+$", "");
        return slug.isEmpty() ? "custom_syntax" : slug;
    }
}
