package io.github.abdurazaaqmohammed.ui.editor.core;

import androidx.annotation.Nullable;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.domain.editor.EditorSafetyRules;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.widget.CodeEditor;

/**
 * Large-file word-wrap and syntax helpers for {@link UnifiedEditorFragment}.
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
                                     @Nullable String autoScope,
                                     boolean hasUltraLongLine,
                                     Consumer<String> applySyntax) {
        int docLength = editor != null && editor.getText() != null ? editor.getText().length() : 0;
        if (FastSyntaxRegistry.supportsScope(autoScope) && docLength <= AUTO_WORD_WRAP_MAX_CHARS) {
            applySyntax.accept(autoScope);
        } else if (EditorSafetyRules.defaultInstance.shouldApplyScopeInLargeFile(
                autoScope, docLength, hasUltraLongLine)) {
            applySyntax.accept(autoScope);
        } else {
            applySyntax.accept(null);
        }
    }

    /** Reads the unified word-wrap toggle with legacy key fallback. */
    static boolean resolveWordWrapEnabled(UiStorePort.Store editorPrefs) {
        return editorPrefs != null
                && editorPrefs.getBoolean("wrap_text", editorPrefs.getBoolean("pref_word_wrap", false));
    }

    static void applyWordWrapPreference(UnifiedEditorFragment fragment) {
        applyWordWrapPreferenceFor(fragment, fragment.editor != null ? fragment.editor.getText() : null);
    }

    static void applyWordWrapPreferenceFor(UnifiedEditorFragment fragment, @Nullable Content content) {
        applyWordWrapFor(
                fragment.editor, content, fragment.sessionWordWrapOverride, fragment.largeFileMode, fragment.hasUltraLongLine,
                fragment.editorPrefs, () -> resolveWordWrapEnabled(fragment.editorPrefs));
    }

    /** Keep expensive grammars, whole-document wrapping and IME extraction off large buffers. */
    static void setLargeFileMode(UnifiedEditorFragment fragment, boolean large) {
        setLargeFileMode(fragment, large, false);
    }

    /** Variant that tracks ultra-long single lines so fast chunked word-wrap can keep scrolling smooth. */
    static void setLargeFileMode(UnifiedEditorFragment fragment, boolean large, boolean longLine) {
        if (fragment.businessSession != null) {
            fragment.businessSession.setMaxUndoStackSize(large ? 50 : Content.DEFAULT_MAX_UNDO_STACK_SIZE);
        }
        if (fragment.editor == null) {
            fragment.largeFileMode = large;
            fragment.hasUltraLongLine = longLine;
            return;
        }
        boolean changed = fragment.largeFileMode != large || fragment.hasUltraLongLine != longLine;
        fragment.largeFileMode = large;
        fragment.hasUltraLongLine = longLine;
        fragment.editor.getProps().disableTextExtracting = large;
        fragment.editor.getProps().maxIPCTextLength = large ? 4096 : 32768;
        fragment.editor.getProps().maxAccessibilityTextLength = large ? 4096 : 100000;
        fragment.editor.getProps().cacheRenderNodeForLongLines = !longLine;
        fragment.editor.setHardwareAcceleratedDrawAllowed(true);
        fragment.editor.getText().setMaxUndoStackSize(large ? 50 : Content.DEFAULT_MAX_UNDO_STACK_SIZE);
        if (fragment.businessSession != null) {
            fragment.businessSession.setMaxUndoStackSize(large ? 50 : Content.DEFAULT_MAX_UNDO_STACK_SIZE);
        }
        applyWordWrapPreference(fragment);
        if (changed) UnifiedEditorSyntaxApplyOps.applyAutoSyntax(fragment);
    }
}
