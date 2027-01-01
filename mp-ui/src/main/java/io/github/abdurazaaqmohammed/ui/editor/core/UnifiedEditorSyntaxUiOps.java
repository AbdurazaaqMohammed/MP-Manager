package io.github.abdurazaaqmohammed.ui.editor.core;
import android.app.Activity;
import android.graphics.Typeface;
import android.util.Log;
import android.view.View;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.editor.EditorUiStateRules;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.feature.editor.ColorPreviewHelper;
import io.github.abdurazaaqmohammed.feature.editor.ColorPreviewLanguageWrapper;
import io.github.abdurazaaqmohammed.feature.editor.SyntaxApplyPolicy;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemePackEditorColors;
import io.github.abdurazaaqmohammed.ui.editor.arsc.ArscTextActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SettingsFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.CustomAutoComplete;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.EditorHelper;
import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.lang.Language;
import io.github.rosemoe.sora.langs.java.JavaLanguage;
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage;
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry;
import io.github.rosemoe.sora.widget.component.EditorTextActionWindow;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;
import io.github.rosemoe.sora.widget.schemes.SchemeDarcula;
import io.github.rosemoe.sora.widget.schemes.SchemeEclipse;
import io.github.rosemoe.sora.widget.schemes.SchemeGitHub;
import io.github.rosemoe.sora.widget.schemes.SchemeNotepadXX;
import io.github.rosemoe.sora.widget.schemes.SchemeVS2019;
/** Editor UI/scheme/theme/preferences ops extracted from UnifiedEditorFragment (W-13 UEF siege). */
final class UnifiedEditorSyntaxUiOps {
    private UnifiedEditorSyntaxUiOps() { }

    /**
     * Rebuilds the floating text-action menu when the customize screen changed
     * its persisted order. Reads the snapshot saved by the last build; a
     * changed value means the user edited the menu, so loadEditorSettings
     * constructs a fresh TextActionWindow from the new JSON.
     */
    static void reloadActionWindowIfMenuOrderChanged(UnifiedEditorFragment fragment) {
        if (fragment.editorPrefs == null || fragment.editor == null) return;
        String current = fragment.editorPrefs.getString("menu_order", null);
        if (java.util.Objects.equals(current, fragment.lastMenuOrderSnapshot)) return;
        fragment.lastMenuOrderSnapshot = current;
        if (fragment.currentActionWindow == null) return;
        loadEditorSettings(fragment, false);
    }

    static void loadEditorSettings(UnifiedEditorFragment fragment, boolean loadTypeface) {
        fragment.editor.setTextSize(SettingsFragment.getFontSize(fragment.requireContext()));
        fragment.editor.setLineNumberEnabled(UnifiedEditorFragment.resolveShowLineNumbers(fragment.editorPrefs));
        fragment.editor.setLineSpacing(2.0f, 1.1f);
        fragment.editor.setLineNumberMarginLeft(2f);
        UnifiedEditorLargeFileHelper.applyWordWrapPreference(fragment);
        String currentFont = SettingsFragment.getFontType(fragment.requireContext());
        if (loadTypeface || !fragment.savedFont.equals(currentFont)) {
            Typeface typeface = "normal".equals(currentFont) ? Typeface.DEFAULT : Typeface.MONOSPACE;
            fragment.editor.setTypefaceText(typeface);
            fragment.editor.setTypefaceLineNumber(typeface);
            fragment.savedFont = currentFont;
        }
        TextActionWindow actionWindow = new TextActionWindow(fragment.editor, fragment.new TextActionCallback(fragment.className));
        actionWindow.setExternalRunner(intent -> UnifiedEditorSessionOps.launchExternalEditor(fragment, intent));
        fragment.editor.replaceComponent(EditorTextActionWindow.class, actionWindow);
        fragment.currentActionWindow = actionWindow;
        fragment.lastMenuOrderSnapshot = fragment.editorPrefs != null
                ? fragment.editorPrefs.getString("menu_order", null) : null;
        try {
            Activity act = fragment.getActivity();
            if (act instanceof ArscTextActivity arscActivity) {
                Object comp = fragment.editor.getComponent(EditorTextActionWindow.class);
                if (comp instanceof TextActionWindow arscWindow) arscActivity.bindSelectionMenu(arscWindow);
            }
        } catch (Exception ignored) {
        }
    }

    static void updateEditorUI(UnifiedEditorFragment fragment) {
        if (fragment.isSmali) {
            try {
                String targetScope = fragment.syntaxPolicy.currentGeneration() > 0
                        ? fragment.syntaxPolicy.requestedScope()
                        : (fragment.requireContext() != null
                                && io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager
                                        .isBuiltInHidden(fragment.requireContext(), "Smali")
                                ? null
                                : "source.smali");
                if (targetScope == null) {
                    Language plain = new EmptyLanguage();
                    fragment.editor.setEditorLanguage(plain);
                    fragment.lastTextMateRegistry = null;
                    applySchemePreference(fragment);
                    recordAppliedThemeSignature(fragment);
                    fragment.syntaxPolicy.recordExternalApplied(null, plain);
                } else if (tryApplyFastSyntax(fragment, targetScope)) {
                    fragment.lastTextMateRegistry = null;
                } else {
                    EditorTextMateOps.ensureLanguageInitialized(fragment.requireContext().getApplicationContext());
                    ThemeRegistry editorRegistry = EditorTextMateOps.createEditorThemeRegistry(fragment.requireContext(), targetScope);
                    TextMateLanguage customLang = io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager.loadLanguage(
                            fragment.requireContext(), targetScope, editorRegistry);
                    Language language = customLang != null ? customLang : new EmptyLanguage();
                    String[] smaliInstr = targetScope.contains("smali") ? EditorTextMateOps.getSmaliInstructions() : null;
                    Language innerLang = smaliInstr != null
                            ? new CustomAutoComplete(fragment.editor, smaliInstr, language)
                            : language;
                    ColorPreviewLanguageWrapper wrapper = new ColorPreviewLanguageWrapper(
                            innerLang, fragment.editor, io.github.abdurazaaqmohammed.ui.editor.StructuredCodeFormatter.forScope(targetScope))
                            .setHighlightSmaliMethods(targetScope.contains("smali"));
                    fragment.editor.setEditorLanguage(wrapper);
                    fragment.lastTextMateRegistry = customLang != null ? editorRegistry : null;
                    fragment.editor.setColorScheme(EditorTextMateOps.createEditorColorScheme(fragment.requireContext(), editorRegistry));
                    applyPackEditorColors(fragment);
                    recordAppliedThemeSignature(fragment);
                    fragment.syntaxPolicy.recordExternalApplied(targetScope, wrapper);
                }
            } catch (Exception e) {
                Log.e("UnifiedEditor", "Error setting smali language", e);
                fragment.editor.setEditorLanguage(new ColorPreviewLanguageWrapper(new EmptyLanguage(), fragment.editor));
            }
            //if (symbolInputContainer != null) symbolInputContainer.setVisibility(View.VISIBLE);
            if (fragment.linearHeader != null) fragment.linearHeader.setVisibility(View.VISIBLE);
            fragment.editor.setEditable(true);
        } else if (EditorUiStateRules.defaultInstance.isJavaEditor(fragment.type)) {
            fragment.editor.setEditorLanguage(new ColorPreviewLanguageWrapper(new JavaLanguage(), fragment.editor));
            //if (symbolInputContainer != null) symbolInputContainer.setVisibility(View.GONE);
            if (fragment.linearHeader != null) fragment.linearHeader.setVisibility(View.GONE);
            fragment.editor.setEditable(false);
        } else {
            //if (symbolInputContainer != null) symbolInputContainer.setVisibility(View.GONE);
            if (fragment.linearHeader != null) fragment.linearHeader.setVisibility(View.GONE);
            UnifiedEditorSyntaxApplyOps.applyAutoSyntax(fragment);
        }
        applyPreferences(fragment);
    }

    static boolean tryApplyFastSyntax(UnifiedEditorFragment fragment, String scope) {
        return FastSyntaxRegistry.tryApply(fragment.requireContext(), fragment.editor, fragment.syntaxPolicy, scope, scope != null && scope.contains("smali") ? EditorTextMateOps.getSmaliInstructions() : null, () -> applySchemePreference(fragment), () -> recordAppliedThemeSignature(fragment), () -> onCustomSyntaxesLoaded(fragment));
    }

    static void onCustomSyntaxesLoaded(UnifiedEditorFragment fragment) {
        FastSyntaxRegistry.reapplyIfCustomLoaded(fragment.getActivity(), fragment.editor, fragment.isSmali, fragment.fileName != null ? fragment.fileName : fragment.title, fragment.syntaxPolicy, () -> fragment.isAdded() && fragment.editor != null && !fragment.arscResourceSyntax, () -> updateEditorUI(fragment), () -> UnifiedEditorSyntaxApplyOps.applyAutoSyntax(fragment));
    }

    /** Applies the non-TextMate color scheme chosen in editor settings. */
    static void applySchemePreference(UnifiedEditorFragment fragment) {
        if (fragment.editor == null) return;
        UiStorePort.Store prefs = UiPortsPrefs.uiStore().open("editor_prefs");
        String colorScheme = prefs.getString("pref_theme", "drac");
        EditorColorScheme ecs = switch (colorScheme) {
            case "drac" -> new SchemeDarcula();
            case "ecl" -> new SchemeEclipse();
            case "vs" -> new SchemeVS2019();
            case "gh" -> new SchemeGitHub();
            case "np" -> new SchemeNotepadXX();
            default -> null;
        };
        if (ecs != null) {
            // Hard-coded match highlight only when the pack does not supply
            // its own, so pack tokens are never overridden by the constant.
            if (!ThemePackEditorColors.hasEditorToken(fragment.requireContext(),
                    ThemePackEditorColors.TOKEN_EDITOR_MATCH_HIGHLIGHT)) {
                ecs.setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND,
                        ThemePackEditorColors.DEFAULT_MATCH_HIGHLIGHT);
            }
            ColorPreviewHelper.syncScheme(ecs);
            ThemePackEditorColors.applyIndentGuideColors(ecs, false);
            fragment.editor.setColorScheme(ecs); // fresh per-call instance: safe to theme
        }
        applyPackEditorColors(fragment);
        if (fragment.arscResourceSyntax) ArscResourceLanguage.applyColors(fragment.editor.getColorScheme());
        FastSyntaxRegistry.refreshColors(fragment.editor);
        recordAppliedThemeSignature(fragment);
    }

    static void applyPackEditorColors(UnifiedEditorFragment fragment) {
        if (fragment.editor == null) return;
        // Per-editor scheme only: never mutate shared/cached schemes.
        ThemePackEditorColors.applyToScheme(fragment.requireContext(), fragment.editor.getColorScheme());
    }

    // ---------- in-place theme refresh (theme pack v2) ----------

    /**
     * Rebuilds ONLY the editor color scheme (and the TextMate theme when the
     * pack ships syntax categories) from the current theme state. Never
     * touches text content, selection, scroll, search state or editor
     * preferences - safe for editors holding unsaved edits, minimized parked
     * editors and direct calls from {@code onThemeChanged()} overrides. No-op
     * when the view is not created yet; the next onResume picks the change up
     * through the epoch-diff fallback in {@link #maybeApplyThemeInPlace()}.
     */
    static void applyThemeInPlace(UnifiedEditorFragment fragment) {
        if (fragment.editor == null || !fragment.isAdded() || fragment.isClosing) return;
        try {
            // The update path is idempotent and only replaces the language /
            // scheme; the Content, cursor and scroll position stay intact.
            updateEditorUI(fragment);
            // Restore the read-only state that onResume would otherwise
            // re-apply, so a mid-session refresh never unlocks a tab.
            Activity activity = fragment.getActivity();
            if ((fragment.isSmali || fragment.type == UnifiedEditorFragment.TYPE_JAVA) && activity instanceof DexEditorActivity) {
                DexEditorActivity.EditorTab tab =
                        ((DexEditorActivity) activity).getTabForClassName(fragment.className, fragment.type == UnifiedEditorFragment.TYPE_JAVA ? 1 : 0);
                if (tab != null) {
                    if (fragment.type == UnifiedEditorFragment.TYPE_JAVA) fragment.editor.setEditable(false);
                    else fragment.editor.setEditable(!tab.isReadOnly);
                }
            }
            ThemePackEditorColors.refreshActivityChrome(activity);
            if (fragment.currentActionWindow != null) {
                fragment.currentActionWindow.applyTheme();
            }
        } catch (Exception e) {
            Log.e("UnifiedEditor", "In-place theme refresh failed", e);
            // Keep at least the surface colors correct on the live scheme.
            try {
                applyPackEditorColors(fragment);
            } catch (Exception ignored) {
            }
        }
        recordAppliedThemeSignature(fragment);
    }

    /**
     * True when the theme/pack state changed since this fragment last applied
     * it (epoch/theme/pack-colors signature diff).
     */
    static boolean themeChangedSinceLastApply(UnifiedEditorFragment fragment) {
        try {
            return !ThemePackEditorColors.themeSignature(fragment.requireContext())
                    .equals(fragment.appliedThemeSignature);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * onResume fallback: applies the theme in place when the epoch/theme
     * signature changed since this fragment last applied it (covers changes
     * made while the editor was backgrounded or minimized).
     */
    static void maybeApplyThemeInPlace(UnifiedEditorFragment fragment) {
        if (fragment.editor == null) return;
        try {
            if (themeChangedSinceLastApply(fragment)) applyThemeInPlace(fragment);
        } catch (Exception ignored) {
        }
    }

    /** Records the signature now applied, so onResume diffs start from here. */
    static void recordAppliedThemeSignature(UnifiedEditorFragment fragment) {
        try {
            if (!fragment.isAdded()) return;
            fragment.appliedThemeSignature = ThemePackEditorColors.themeSignature(fragment.requireContext());
        } catch (Exception ignored) {
        }
    }

    static void applyPreferences(UnifiedEditorFragment fragment) {
        UiStorePort.Store editorPrefs = UiPortsPrefs.uiStore().open("editor_prefs");
        if (!fragment.isSmali && (fragment.syntaxPolicy.requestedScope() == null
                || FastSyntaxRegistry.isFastLanguageActive(fragment.editor))) {
            applySchemePreference(fragment);
        } else if (fragment.editor != null && fragment.editor.getColorScheme() != null) {
            // Pack supplies its own match highlight: never bury it under the
            // hard-coded constant.
            fragment.editor.getColorScheme().setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND,
                    ThemePackEditorColors.hasEditorToken(fragment.requireContext(),
                            ThemePackEditorColors.TOKEN_EDITOR_MATCH_HIGHLIGHT)
                            ? fragment.editor.getColorScheme().getColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND)
                            : ThemePackEditorColors.DEFAULT_MATCH_HIGHLIGHT);
        }
        String fontType = editorPrefs.getString("font_type", "normal");
        Typeface typeface = fontType.equals("normal") ? Typeface.DEFAULT : Typeface.MONOSPACE;
        fragment.editor.setTypefaceText(typeface);
        fragment.editor.setTypefaceLineNumber(typeface);
        fragment.savedFont = fontType;
        String fontSizeStr = editorPrefs.getString("font_size", editorPrefs.getString("pref_font_size", "14"));
        try { fragment.editor.setTextSize(Float.parseFloat(fontSizeStr)); } catch (Exception ignored) {}
        int tabSize = 4;
        try {
            tabSize = Integer.parseInt(editorPrefs.getString("pref_tab_size", "4"));
        } catch (Exception ignored) {}
        fragment.editor.setTabWidth(tabSize);
        UnifiedEditorFragment.syncLanguageTabSize(fragment.editor.getEditorLanguage(), tabSize);
        fragment.editor.setLineNumberEnabled(UnifiedEditorFragment.resolveShowLineNumbers(editorPrefs));

        // Apply unified editor preferences (line spacing, indent guides, current line highlight,
        // pinned line numbers, blank symbols, invisible chars, auto-indent/brackets);
        // handle word wrap once via applyWordWrapPreference() so large buffers never churn layouts.
        boolean currentPrefWrap = UnifiedEditorLargeFileHelper.resolveWordWrapEnabled(editorPrefs);
        if (fragment.lastObservedPrefWordWrap != null && fragment.lastObservedPrefWordWrap != currentPrefWrap) {
            fragment.sessionWordWrapOverride = null;
        }
        fragment.lastObservedPrefWordWrap = currentPrefWrap;
        EditorHelper.applyCommonEditorPreferences(fragment.editor, editorPrefs, false);
        UnifiedEditorLargeFileHelper.applyWordWrapPreference(fragment);
        // updateEditorUI() applies auto syntax and then preferences; the scheme
        // can be replaced again by theme/pack code, so re-register ARSC colors last.
        if (fragment.arscResourceSyntax) ArscResourceLanguage.applyColors(fragment.editor.getColorScheme());
    }
}