package io.github.abdurazaaqmohammed.feature.editor;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.eclipse.tm4e.core.registry.IGrammarSource;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage;
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.model.DefaultGrammarDefinition;
import io.github.abdurazaaqmohammed.domain.editor.text.CustomSyntaxInfo;
import io.github.abdurazaaqmohammed.domain.editor.text.CustomSyntaxMatchers;
import io.github.abdurazaaqmohammed.domain.editor.text.MtColorsParser;
import io.github.abdurazaaqmohammed.domain.editor.text.MtsxGrammarConverter;
import io.github.abdurazaaqmohammed.domain.editor.text.SyntaxFileNames;

/**
 * Manages user-imported syntax definitions (.tmLanguage.json, .json, and MT Manager .mtsx).
 * Converts .mtsx grammars into TextMate JSON grammars and exposes them to UnifiedEditorFragment.
 */
public final class CustomSyntaxManager {

    private static final String TAG = "CustomSyntaxManager";
    private static final String SYNTAX_DIR_NAME = "syntaxes";
    private static final String PREFS_NAME = "custom_syntax_prefs";
    private static final String KEY_HIDDEN_BUILTINS = "hidden_builtin_syntaxes";
    private static final int MAX_SYNTAX_BYTES = 2 * 1024 * 1024;

    private static final Object CACHE_LOCK = new Object();
    private static volatile List<CustomSyntaxInfo> cachedSyntaxes;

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
        boolean fromMtsx = lowerName.endsWith(".mtsx") || MtsxGrammarConverter.looksLikeMtsx(content);
        JSONObject tmGrammar;
        JSONObject mtColors = null;
        String baseSlug;

        if (fromMtsx) {
            tmGrammar = MtsxGrammarConverter.convertMtsxToTextMate(content, rawName);
            baseSlug = MtsxGrammarConverter.sanitizeSlug(tmGrammar.optString("name", MtsxGrammarConverter.stripExtension(rawName)));
            mtColors = MtsxGrammarConverter.extractMtsxThemeColors(content, baseSlug, tmGrammar.getString("scopeName"));
        } else if (lowerName.endsWith(".json") || content.trim().startsWith("{")) {
            tmGrammar = new JSONObject(content);
            if (!tmGrammar.has("scopeName") || (!tmGrammar.has("patterns") && !tmGrammar.has("repository"))) {
                throw new IllegalArgumentException("Invalid TextMate JSON: missing 'scopeName' or 'patterns'");
            }
            baseSlug = MtsxGrammarConverter.sanitizeSlug(tmGrammar.optString("name", MtsxGrammarConverter.stripExtension(rawName)));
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
        List<String> exts = MtsxGrammarConverter.extractExtensions(tmGrammar);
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
                    String name = obj.optString("name", MtsxGrammarConverter.stripExtension(f.getName()));
                    result.add(new CustomSyntaxInfo(name, scopeName, MtsxGrammarConverter.extractExtensions(obj), f));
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
        return CustomSyntaxMatchers.findScopeForFileName(listCustomSyntaxes(context), fileName);
    }

    @NonNull
    public static Map<String, String> loadThemeColors(
            @NonNull Context context,
            @Nullable String scopeName,
            boolean dark) {
        if (scopeName == null || scopeName.isEmpty()) return Collections.emptyMap();
        for (CustomSyntaxInfo info : listCustomSyntaxes(context)) {
            if (scopeName.equals(info.scopeName) && info.file.isFile()) {
                File colorFile = new File(info.file.getParentFile(), MtsxGrammarConverter.baseNameFor(info.file) + ".mtcolors");
                if (!colorFile.isFile()) return Collections.emptyMap();
                try {
                    JSONObject root = new JSONObject(readTextFromFile(colorFile));
                    JSONObject modeObj = root.optJSONObject(dark ? "dark" : "light");
                    if (modeObj == null) return Collections.emptyMap();
                    return MtColorsParser.parseThemeColors(modeObj);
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

    public static boolean isBuiltInHidden(@NonNull Context context, @NonNull String label) {
        UiStorePort.Store prefs = FeaturePortsHolder.get().uiStore().open(PREFS_NAME);
        Set<String> hidden = prefs.getStringSet(KEY_HIDDEN_BUILTINS, null);
        return hidden != null && hidden.contains(label);
    }

    public static void hideBuiltInSyntax(@NonNull Context context, @NonNull String label) {
        UiStorePort.Store prefs = FeaturePortsHolder.get().uiStore().open(PREFS_NAME);
        Set<String> prev = prefs.getStringSet(KEY_HIDDEN_BUILTINS, null);
        Set<String> next = prev == null ? new HashSet<>() : new HashSet<>(prev);
        next.add(label);
        prefs.edit().putStringSet(KEY_HIDDEN_BUILTINS, next).apply();
    }

    public static boolean deleteCustomSyntax(@NonNull Context context, @NonNull String scopeName) {
        for (CustomSyntaxInfo info : listCustomSyntaxes(context)) {
            if (scopeName.equals(info.scopeName)) {
                String base = MtsxGrammarConverter.baseNameFor(info.file);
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
        return SyntaxFileNames.suggestedExportFileName(displayName, asMtsx);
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
            String base = MtsxGrammarConverter.baseNameFor(target.file);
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
                    outputContent = MtsxGrammarConverter.convertTextMateToMtsx(grammar, displayName, light, dark);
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
}
