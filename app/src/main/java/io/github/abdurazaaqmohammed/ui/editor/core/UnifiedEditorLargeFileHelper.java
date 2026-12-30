package io.github.abdurazaaqmohammed.ui.editor.core;

import androidx.annotation.Nullable;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.domain.editor.EditorSafetyRules;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.feature.editor.SyntaxApplyPolicy;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.widget.CodeEditor;

/**
 * Large-file word-wrap and Python syntax helpers for {@link UnifiedEditorFragment}.
 */
final class UnifiedEditorLargeFileHelper {

    static final int AUTO_WORD_WRAP_MAX_CHARS = EditorSafetyRules.AUTO_WORD_WRAP_MAX_CHARS;
    static final int AUTO_WORD_WRAP_ULTRA_LONG_MAX_LINES = 256;

    private UnifiedEditorLargeFileHelper() {
    }

    static boolean resolveEffectiveWordWrap(@Nullable Content content,
                                            @Nullable Boolean sessionOverride,
                                            boolean largeFileMode,
                                            boolean hasUltraLongLine,
                                            @Nullable UiStorePort.Store prefs,
                                            BooleanSupplier defaultWrapSupplier) {
        if (sessionOverride != null) return sessionOverride;
        int docLen = content != null ? content.length() : 0;
        int lineCount = content != null ? content.getLineCount() : 0;
        // Auto-wrap minified ultra-long buffers; keep normal multi-line source files unwrapped.
        if (hasUltraLongLine && docLen <= AUTO_WORD_WRAP_MAX_CHARS
                && lineCount <= AUTO_WORD_WRAP_ULTRA_LONG_MAX_LINES) {
            return true;
        }
        if (largeFileMode && docLen > AUTO_WORD_WRAP_MAX_CHARS) return false;
        return defaultWrapSupplier.getAsBoolean();
    }

    static void applyWordWrapFor(@Nullable CodeEditor editor,
                                 @Nullable Content content,
                                 @Nullable Boolean sessionOverride,
                                 boolean largeFileMode,
                                 boolean hasUltraLongLine,
                                 @Nullable UiStorePort.Store prefs,
                                 BooleanSupplier defaultWrapSupplier) {
        if (editor == null) return;
        boolean antiWordBreak = prefs == null
                || prefs.getBoolean("pref_wrap_without_splitting_words", true);
        boolean wrap = resolveEffectiveWordWrap(
                content, sessionOverride, largeFileMode, hasUltraLongLine, prefs, defaultWrapSupplier);
        if (editor.isWordwrap() != wrap || (wrap && editor.isAntiWordBreaking() != antiWordBreak)) {
            editor.setWordwrap(wrap, antiWordBreak, true);
        }
    }

    static void applyLargeFileSyntax(@Nullable CodeEditor editor,
                                     SyntaxApplyPolicy syntaxPolicy,
                                     @Nullable String autoScope,
                                     boolean hasUltraLongLine,
                                     Consumer<String> applySyntax,
                                     Runnable applyScheme) {
        int docLength = editor != null && editor.getText() != null ? editor.getText().length() : 0;
        if ("source.python".equals(autoScope) && docLength <= AUTO_WORD_WRAP_MAX_CHARS) {
            applyLargePythonSyntax(editor, syntaxPolicy, applyScheme);
        } else if ("source.json".equals(autoScope) && hasUltraLongLine && docLength <= AUTO_WORD_WRAP_MAX_CHARS) {
            applyLargeJsonSyntax(editor, syntaxPolicy, applyScheme);
        } else if (EditorSafetyRules.defaultInstance.shouldApplyScopeInLargeFile(
                autoScope, docLength, hasUltraLongLine)) {
            applySyntax.accept(autoScope);
        } else {
            applySyntax.accept(null);
        }
    }

    static void applyLargeJsonSyntax(@Nullable CodeEditor editor,
                                     SyntaxApplyPolicy syntaxPolicy,
                                     Runnable applyScheme) {
        if (editor == null) return;
        if ("source.json".equals(syntaxPolicy.requestedScope())
                && editor.getEditorLanguage() instanceof LargeJsonLanguage
                && syntaxPolicy.isAppliedToEditor(editor.getEditorLanguage())) {
            applyScheme.run();
            return;
        }
        LargeJsonLanguage language = new LargeJsonLanguage();
        boolean wasEditable = editor.getEditable();
        editor.setEditorLanguage(language);
        editor.setEditable(wasEditable);
        syntaxPolicy.recordExternalApplied("source.json", language);
        applyScheme.run();
    }

    static void applyLargePythonSyntax(@Nullable CodeEditor editor,
                                       SyntaxApplyPolicy syntaxPolicy,
                                       Runnable applyScheme) {
        if (editor == null) return;
        if ("source.python".equals(syntaxPolicy.requestedScope())
                && editor.getEditorLanguage() instanceof LargePythonLanguage
                && syntaxPolicy.isAppliedToEditor(editor.getEditorLanguage())) {
            applyScheme.run();
            return;
        }
        LargePythonLanguage language = new LargePythonLanguage();
        boolean wasEditable = editor.getEditable();
        editor.setEditorLanguage(language);
        editor.setEditable(wasEditable);
        syntaxPolicy.recordExternalApplied("source.python", language);
        applyScheme.run();
    }

    static void resetLargePythonIfSmall(@Nullable CodeEditor editor, SyntaxApplyPolicy syntaxPolicy) {
        if (editor != null && (editor.getEditorLanguage() instanceof LargePythonLanguage
                || editor.getEditorLanguage() instanceof LargeJsonLanguage)) {
            // Returning to a small tab must upgrade back to the full TextMate grammar.
            syntaxPolicy.onViewDestroyed();
        }
    }
}
