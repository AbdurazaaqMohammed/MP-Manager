package io.github.abdurazaaqmohammed.ui.editor.core;

import android.app.Activity;
import android.content.Context;
import android.util.Log;
import androidx.annotation.Nullable;
import io.github.abdurazaaqmohammed.feature.editor.JsonEditorModePolicy;
import io.github.abdurazaaqmohammed.feature.editor.SyntaxApplyPolicy;
import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.lang.Language;
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage;
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.text.Content;
import io.github.abdurazaaqmohammed.feature.editor.ColorPreviewLanguageWrapper;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.CustomAutoComplete;
import java.util.function.Consumer;

/** Syntax detection and TextMate application extracted from UnifiedEditorFragment (W-13 UEF siege). */
final class UnifiedEditorSyntaxApplyOps {
    private UnifiedEditorSyntaxApplyOps() { }

    /** Sets the real file name used to auto-detect the syntax, then re-applies it. */
    static void setFileName(UnifiedEditorFragment fragment, String name) {
        fragment.fileName = name;
        if (fragment.editor != null) applyAutoSyntax(fragment);
    }

    /**
     * Enables the dedicated highlighting for the ARSC resource editor. Only
     * ArscTextActivity calls this; ordinary XML files keep their normal syntax.
     */
    static void setArscResourceSyntax(UnifiedEditorFragment fragment, boolean enabled) {
        fragment.arscResourceSyntax = enabled;
        if (fragment.editor != null) applyAutoSyntax(fragment);
    }

    /** Re-detects and applies highlighting from the current file name / axml flag. */
    static void applyAutoSyntax(UnifiedEditorFragment fragment) {
        if (fragment.isSmali) return;
        if (fragment.arscResourceSyntax) { applyArscResourceSyntax(fragment); return; }
        String autoScope = resolveAutoScope(fragment);
        if (fragment.largeFileMode) {
            UnifiedEditorLargeFileHelper.applyLargeFileSyntax(
                    fragment.editor, autoScope, fragment.hasUltraLongLine, scope -> applySyntax(fragment, scope));
            return;
        }
        applySyntax(fragment, autoScope);
    }

    private static void applyArscResourceSyntax(UnifiedEditorFragment fragment) {
        if (fragment.editor == null) return;
        ArscResourceLanguage language = new ArscResourceLanguage(fragment.editor);
        fragment.editor.setEditorLanguage(language);
        fragment.syntaxPolicy.recordExternalApplied("arsc-resource", language);
        UnifiedEditorSyntaxUiOps.applySchemePreference(fragment);
    }

    @Nullable
    static String resolveAutoScope(UnifiedEditorFragment fragment) {
        Context ctx = fragment.getContext();
        String targetName = fragment.fileName != null ? fragment.fileName : fragment.title;
        if (fragment.axml) {
            return (ctx == null || UnifiedEditorSyntaxCatalog.isBuiltInScopeVisible(ctx, "text.xml")) ? "text.xml" : null;
        }
        String customScope = ctx != null ? FastSyntaxRegistry.findCustomScope(ctx, targetName, () -> UnifiedEditorSyntaxUiOps.onCustomSyntaxesLoaded(fragment)) : null;
        if (customScope != null) return customScope;
        String builtIn = EditorTextMateOps.detectScope(targetName);
        if (builtIn != null && (ctx == null || UnifiedEditorSyntaxCatalog.isBuiltInScopeVisible(ctx, builtIn))) return builtIn;
        // Name-based detection misses extensionless JSON (content-provider
        // ids, files renamed without extension): sniff the document head so
        // such files still get JSON highlighting instead of plain text.
        if (fragment.editor != null && fragment.editor.getText() != null
                && JsonEditorModePolicy.looksLikeJson(fragment.editor.getText())
                && (ctx == null || UnifiedEditorSyntaxCatalog.isBuiltInScopeVisible(ctx, "source.json"))) {
            return "source.json";
        }
        return null;
    }

    /** Applies a TextMate scope (null = plain text), loading the grammar lazily off-thread. */
    static void applySyntax(UnifiedEditorFragment fragment, String scope) {
        if (fragment.editor == null) return;
        // Theme/pack changed: clear bookkeeping so stale pack colors never stick.
        if (scope != null && UnifiedEditorSyntaxUiOps.themeChangedSinceLastApply(fragment)) fragment.syntaxPolicy.onViewDestroyed();
        if (UnifiedEditorSyntaxUiOps.tryApplyFastSyntax(fragment, scope)) { fragment.lastTextMateRegistry = null; return; }
        SyntaxApplyPolicy.Decision decision = fragment.syntaxPolicy.onRequest(scope, fragment.syntaxPolicy.isAppliedToEditor(fragment.editor.getEditorLanguage()));
        switch (decision) {
            case SKIP_APPLIED:
                // Requested scope is live on the editor; only refresh colors so a
                // theme/night-mode change made since the last application shows up.
                if (scope == null) UnifiedEditorSyntaxUiOps.applySchemePreference(fragment);
                else ensureTextMateScheme(fragment);
                return;
            case AWAIT_IN_FLIGHT:
                // A worker for exactly this request is still running; its completion
                // will apply the language. Do not spawn a duplicate load.
                return;
            case APPLY_PLAIN: {
                Language plain = new EmptyLanguage();
                boolean wasEditable = fragment.editor.getEditable();
                fragment.editor.setEditorLanguage(plain);
                // Swapping the language must never change whether the user
                // can tap into the text; plain mode is still an editor.
                fragment.editor.setEditable(wasEditable);
                fragment.syntaxPolicy.onLanguageApplied(plain, fragment.syntaxPolicy.currentGeneration());
                UnifiedEditorSyntaxUiOps.applySchemePreference(fragment);
                return;
            }
            case LOAD_ASYNC:
            default:
                break;
        }
        final int generation = fragment.syntaxPolicy.currentGeneration();
        final Context appContext = fragment.requireContext().getApplicationContext();
        final String finalScope = scope;
        AppExecutors.io().execute(() -> {
            EditorTextMateOps.LoadedSyntax loaded = EditorTextMateOps.loadSyntaxLanguage(appContext, finalScope);
            TextMateLanguage language = loaded == null ? null : loaded.language;
            ThemeRegistry languageRegistry = loaded == null ? null : loaded.registry;
            Activity activity = fragment.getActivity();
            if (activity == null) {
                // Fragment detached mid-load: invalidate the request so the next
                // applyAutoSyntax retries instead of the dedup skipping it forever,
                // and release the loaded language since no editor will use it.
                EditorTextMateOps.destroyUnused(language);
                fragment.syntaxPolicy.onResultDropped(generation);
                return;
            }
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (!fragment.isAdded() || fragment.editor == null) {
                    EditorTextMateOps.destroyUnused(language);
                    fragment.syntaxPolicy.onResultDropped(generation);
                    return;
                }
                if (fragment.syntaxPolicy.isCurrent(generation)) {
                    if (language != null) {
                        setTextMateLanguage(fragment, language, languageRegistry, generation);
                    } else {
                        // Syntax loading failed - fall back to plain text and log error.
                        // The failure is not recorded as an applied request, so the
                        // next trigger retries the (possibly transient) load.
                        Log.e("UnifiedEditor", "Failed to load syntax for scope: " + finalScope);
                        boolean wasEditable = fragment.editor.getEditable();
                        fragment.editor.setEditorLanguage(new ColorPreviewLanguageWrapper(new EmptyLanguage(), fragment.editor));
                        fragment.editor.setEditable(wasEditable);
                        fragment.syntaxPolicy.onLoadFailed(generation);
                        UnifiedEditorSyntaxUiOps.applySchemePreference(fragment);
                    }
                } else {
                    // Superseded or switched to large-file mode: never attached to
                    // an editor, so release it.
                    EditorTextMateOps.destroyUnused(language);
                    fragment.syntaxPolicy.onResultSuperseded(generation);
                }
            });
        });
    }

    /** Language + the TextMate registry it was built against (null registry = global). */
    private static void setTextMateLanguage(UnifiedEditorFragment fragment, TextMateLanguage language, ThemeRegistry sourceRegistry, int generation) {
        if (fragment.editor == null || language == null) return;
        String reqScope = fragment.syntaxPolicy.requestedScope();
        String[] smaliInstr = fragment.isSmali ? EditorTextMateOps.getSmaliInstructions() : null;
        Language langToWrap = smaliInstr != null
                ? new CustomAutoComplete(fragment.editor, smaliInstr, language)
                : language;
        ColorPreviewLanguageWrapper wrapper = new ColorPreviewLanguageWrapper(
                langToWrap, fragment.editor, io.github.abdurazaaqmohammed.ui.editor.StructuredCodeFormatter.forScope(reqScope));
        if (fragment.isSmali || (reqScope != null && reqScope.contains("smali"))) {
            wrapper.setHighlightSmaliMethods(true);
        }
        UnifiedEditorFragment.syncLanguageTabSize(wrapper, fragment.editor.getTabWidth());
        boolean wasEditable = fragment.editor.getEditable();
        fragment.editor.setEditorLanguage(wrapper);
        fragment.editor.setEditable(wasEditable);
        // Record what is actually live on the editor so the next applySyntax call
        // can verify it instead of trusting a previously requested scope.
        fragment.syntaxPolicy.onLanguageApplied(wrapper, generation);
        fragment.lastTextMateRegistry = sourceRegistry;
        ensureTextMateScheme(fragment, sourceRegistry);
    }

    /** Scheme refresh against the registry backing the currently live language. */
    private static void ensureTextMateScheme(UnifiedEditorFragment fragment) {
        ensureTextMateScheme(fragment, fragment.lastTextMateRegistry);
    }

    /** (Re)applies the TextMate color scheme to the editor, rebuilding it after a theme change.
     *  The scheme instance is always fresh and per-editor; pack colors are
     *  applied after creation so they win over everything else. */
    private static void ensureTextMateScheme(UnifiedEditorFragment fragment, ThemeRegistry sourceRegistry) {
        if (fragment.editor == null) return;
        try {
            fragment.editor.setColorScheme(EditorTextMateOps.createEditorColorScheme(fragment.requireContext(), sourceRegistry));
            UnifiedEditorSyntaxUiOps.applyPackEditorColors(fragment);
            UnifiedEditorSyntaxUiOps.recordAppliedThemeSignature(fragment);
        } catch (Exception e) {
            Log.e("UnifiedEditor", "Color scheme error", e);
        }
    }
}