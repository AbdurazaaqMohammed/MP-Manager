package io.github.abdurazaaqmohammed.ui.editor.core;

import android.app.Activity;
import android.content.Context;
import android.content.res.AssetManager;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import io.github.abdurazaaqmohammed.domain.editor.EditorModeRules;
import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxSpec;
import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxSpecParser;
import io.github.abdurazaaqmohammed.feature.editor.ColorPreviewLanguageWrapper;
import io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager;
import io.github.abdurazaaqmohammed.feature.editor.StructuredCodeFormatter;
import io.github.abdurazaaqmohammed.feature.editor.SyntaxApplyPolicy;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.CustomAutoComplete;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.rosemoe.sora.lang.Language;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

/**
 * Lazy asset loader and cache for compact built-in syntax specifications under
 * {@code assets/fast_syntaxes/}. Thread-safe and keyed by TextMate scope name.
 */
public final class FastSyntaxRegistry {

    private static final String ASSET_DIR = "fast_syntaxes/";
    private static final Map<String, String> SCOPE_TO_ASSET;
    private static final Map<String, FastSyntaxSpec> CACHE = new ConcurrentHashMap<>();
    private static final List<Runnable> PRELOAD_LISTENERS = new ArrayList<>();
    private static boolean preloadInFlight;

    static {
        Map<String, String> map = new HashMap<>();
        map.put("source.json", "json.json");
        map.put("text.xml", "xml.json");
        map.put("source.smali", "smali.json");
        map.put("source.java", "java.json");
        map.put("source.c", "c.json");
        map.put("source.cpp", "cpp.json");
        map.put("source.python", "python.json");
        map.put("source.lua", "lua.json");
        map.put("source.js", "js.json");
        map.put("source.rust", "rust.json");
        map.put("source.shell", "shell.json");
        map.put("source.prop", "prop.json");
        map.put("source.ini", "prop.json");
        map.put("text.html.basic", "html.json");
        map.put("source.css", "css.json");
        map.put("text.html.markdown", "markdown.json");
        SCOPE_TO_ASSET = Collections.unmodifiableMap(map);
    }

    private FastSyntaxRegistry() {
    }

    /** Returns true when a built-in scope is served by the fast single-pass engine. */
    public static boolean supportsScope(@Nullable String scope) {
        return scope != null && SCOPE_TO_ASSET.containsKey(scope);
    }

    /** Loads and caches the spec for {@code scope}, or returns null if unsupported/missing. */
    @Nullable
    public static FastSyntaxSpec getSpec(@NonNull Context context, @Nullable String scope) {
        if (scope == null) return null;
        String file = SCOPE_TO_ASSET.get(scope);
        if (file == null) return null;
        FastSyntaxSpec cached = CACHE.get(scope);
        if (cached != null) return cached;
        AssetManager assets = context.getApplicationContext().getAssets();
        try (InputStream is = assets.open(ASSET_DIR + file)) {
            FastSyntaxSpec parsed = FastSyntaxSpecParser.parse(readUtf8(is));
            CACHE.put(scope, parsed);
            return parsed;
        } catch (IOException | IllegalArgumentException ignored) {
            return null;
        }
    }

    /** Returns true when a user-installed custom syntax overrides {@code scope}. */
    public static boolean hasCustomSyntax(@NonNull Context context, @NonNull String scope) {
        return hasCustomSyntax(context, scope, null);
    }

    /**
     * Checks whether a user-installed custom syntax overrides {@code scope} without
     * doing disk I/O on the main thread. If the cache is still cold on the main thread,
     * starts an async preload and invokes {@code onLoadedNonEmpty} on the UI thread when
     * at least one custom syntax is found.
     */
    public static boolean hasCustomSyntax(@NonNull Context context,
                                          @NonNull String scope,
                                          @Nullable Runnable onLoadedNonEmpty) {
        List<CustomSyntaxManager.CustomSyntaxInfo> list = getSyntaxesNonBlocking(context, onLoadedNonEmpty);
        if (list == null) return false;
        for (CustomSyntaxManager.CustomSyntaxInfo info : list) {
            if (scope.equals(info.scopeName)) return true;
        }
        return false;
    }

    /**
     * Non-blocking lookup of a custom syntax scope matching {@code fileName}. When called
     * on the main thread with a cold cache, triggers an async preload and returns null.
     */
    @Nullable
    public static String findCustomScope(@NonNull Context context,
                                         @Nullable String fileName,
                                         @Nullable Runnable onLoadedNonEmpty) {
        if (fileName == null || fileName.isEmpty()) return null;
        String lower = fileName.toLowerCase(Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        if (dot < 0 || dot == lower.length() - 1) return null;
        String ext = lower.substring(dot + 1);
        List<CustomSyntaxManager.CustomSyntaxInfo> list = getSyntaxesNonBlocking(context, onLoadedNonEmpty);
        if (list == null) return null;
        for (CustomSyntaxManager.CustomSyntaxInfo info : list) {
            for (String supported : info.extensions) {
                if (ext.equalsIgnoreCase(supported)) return info.scopeName;
            }
        }
        return null;
    }

    @Nullable
    private static List<CustomSyntaxManager.CustomSyntaxInfo> getSyntaxesNonBlocking(
            @NonNull Context context,
            @Nullable Runnable onLoadedNonEmpty) {
        List<CustomSyntaxManager.CustomSyntaxInfo> cached = CustomSyntaxManager.getCachedSyntaxes();
        if (cached != null) return cached;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            preloadCustomSyntaxesAsync(context.getApplicationContext(), onLoadedNonEmpty);
            return null;
        }
        try {
            return CustomSyntaxManager.listCustomSyntaxes(context);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static void preloadCustomSyntaxesAsync(@NonNull Context appContext,
                                                   @Nullable Runnable onLoadedNonEmpty) {
        boolean start;
        synchronized (PRELOAD_LISTENERS) {
            if (onLoadedNonEmpty != null && !PRELOAD_LISTENERS.contains(onLoadedNonEmpty)) {
                PRELOAD_LISTENERS.add(onLoadedNonEmpty);
            }
            start = !preloadInFlight;
            if (start) preloadInFlight = true;
        }
        if (!start) return;
        AppExecutors.io().execute(() -> {
            List<CustomSyntaxManager.CustomSyntaxInfo> loaded = Collections.emptyList();
            try {
                loaded = CustomSyntaxManager.listCustomSyntaxes(appContext);
            } catch (RuntimeException ignored) {
            } finally {
                List<Runnable> callbacks;
                synchronized (PRELOAD_LISTENERS) {
                    preloadInFlight = false;
                    callbacks = new ArrayList<>(PRELOAD_LISTENERS);
                    PRELOAD_LISTENERS.clear();
                }
                if (!loaded.isEmpty() && !callbacks.isEmpty()) {
                    AppExecutors.mainHandler().post(() -> {
                        for (Runnable cb : callbacks) cb.run();
                    });
                }
            }
        });
    }

    /**
     * Synchronously attaches the fast single-pass language when {@code scope} is
     * supported and not overridden by a user custom syntax. Returns true if handled.
     */
    public static boolean tryApply(@NonNull Context context,
                                   @NonNull CodeEditor editor,
                                   @NonNull SyntaxApplyPolicy policy,
                                   @Nullable String scope,
                                   @Nullable String[] smaliInstr,
                                   @NonNull Runnable applyScheme,
                                   @NonNull Runnable recordThemeSignature) {
        return tryApply(context, editor, policy, scope, smaliInstr,
                applyScheme, recordThemeSignature, null);
    }

    /** Overload that notifies {@code onCustomLoaded} if a cold custom syntax cache loads non-empty. */
    public static boolean tryApply(@NonNull Context context,
                                   @NonNull CodeEditor editor,
                                   @NonNull SyntaxApplyPolicy policy,
                                   @Nullable String scope,
                                   @Nullable String[] smaliInstr,
                                   @NonNull Runnable applyScheme,
                                   @NonNull Runnable recordThemeSignature,
                                   @Nullable Runnable onCustomLoaded) {
        if (scope == null || !supportsScope(scope) || hasCustomSyntax(context, scope, onCustomLoaded)) {
            return false;
        }
        if (Objects.equals(scope, policy.requestedScope())
                && policy.isAppliedToEditor(editor.getEditorLanguage())) {
            applyScheme.run();
            applyActiveSpecColors(editor);
            return true;
        }
        FastSyntaxSpec spec = getSpec(context, scope);
        if (spec == null) return false;
        boolean smaliScope = scope.contains("smali");
        FastSyntaxLanguage fastLang = new FastSyntaxLanguage(spec);
        Language inner = smaliScope && smaliInstr != null
                ? new CustomAutoComplete(editor, smaliInstr, fastLang) : fastLang;
        ColorPreviewLanguageWrapper wrapper = new ColorPreviewLanguageWrapper(
                inner, editor, StructuredCodeFormatter.forScope(scope));
        if (smaliScope) {
            wrapper.setHighlightSmaliMethods(true);
        }
        applyScheme.run();
        fastLang.applySpecColors(editor.getColorScheme(), isSchemeDark(editor.getColorScheme()));
        boolean wasEditable = editor.getEditable();
        editor.setEditorLanguage(wrapper);
        editor.setEditable(wasEditable);
        recordThemeSignature.run();
        policy.recordExternalApplied(scope, wrapper);
        return true;
    }

    /** Re-applies syntax after async custom-syntax warm-up when a loaded rule affects this tab. */
    public static void reapplyIfCustomLoaded(@Nullable Activity activity,
                                             @Nullable CodeEditor editor,
                                             boolean isSmali,
                                             @Nullable String targetName,
                                             @NonNull SyntaxApplyPolicy policy,
                                             @NonNull java.util.function.BooleanSupplier active,
                                             @NonNull Runnable reloadSmali,
                                             @NonNull Runnable reloadAuto) {
        if (activity == null) return;
        AppExecutors.runOnUiIfAlive(activity, () -> {
            if (!active.getAsBoolean()) return;
            String cur = policy.requestedScope();
            boolean fastActive = isFastLanguageActive(editor);
            if (isSmali) {
                if (cur != null && fastActive && hasCustomSyntax(activity, cur)) reloadSmali.run();
                return;
            }
            String custom = findCustomScope(activity, targetName, null);
            boolean overridden = cur != null && fastActive && hasCustomSyntax(activity, cur);
            boolean autoMatches = cur == null || cur.equals(EditorModeRules.defaultInstance.detectScope(targetName));
            if (overridden || (custom != null && !custom.equals(cur) && autoMatches)) {
                policy.onViewDestroyed();
                reloadAuto.run();
            }
        });
    }

    /** Returns true when a {@link FastSyntaxLanguage} instance is currently attached to {@code editor}. */
    public static boolean isFastLanguageActive(@Nullable CodeEditor editor) {
        return unwrapFastLanguage(editor) != null;
    }

    /**
     * Re-applies spec-level colors for an active fast syntax language after a
     * light/dark scheme swap without restarting background tokenization.
     */
    public static void refreshColors(@NonNull CodeEditor editor) {
        applyActiveSpecColors(editor);
    }

    private static void applyActiveSpecColors(@NonNull CodeEditor editor) {
        FastSyntaxLanguage fl = unwrapFastLanguage(editor);
        if (fl != null) {
            fl.applySpecColors(editor.getColorScheme(), isSchemeDark(editor.getColorScheme()));
        }
    }

    @Nullable
    private static FastSyntaxLanguage unwrapFastLanguage(@Nullable CodeEditor editor) {
        if (editor == null) return null;
        Language cur = editor.getEditorLanguage();
        if (cur instanceof ColorPreviewLanguageWrapper w) cur = w.getDelegate();
        if (cur instanceof CustomAutoComplete c) cur = c.getWrappedLanguage();
        return cur instanceof FastSyntaxLanguage fl ? fl : null;
    }

    private static boolean isSchemeDark(@Nullable EditorColorScheme scheme) {
        return scheme != null && scheme.isDark();
    }

    private static String readUtf8(InputStream is) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(2048);
        byte[] buf = new byte[2048];
        int n;
        while ((n = is.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return out.toString(StandardCharsets.UTF_8.name());
    }
}
