package io.github.abdurazaaqmohammed.ui.editor.core;

import android.app.Activity;
import android.content.Intent;

import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.rosemoe.sora.text.Content;

/** Business-session binding and whole-buffer text ops extracted from UnifiedEditorFragment (W-13 UEF siege). */
final class UnifiedEditorSessionOps {
    private UnifiedEditorSessionOps() { }

    /**
     * Binds one business session to this view. Binding the same session
     * twice is a no-op. Binding a different session detaches the old one.
     */
    static void bindEditorSession(UnifiedEditorFragment fragment, EditorSession session) {
        if (session == fragment.businessSession && fragment.soraBinding != null) return;
        if (fragment.soraBinding != null) {
            fragment.soraBinding.detach();
            fragment.soraBinding = null;
        }
        fragment.businessSession = session;
        if (session != null) {
            session.setMaxUndoStackSize(fragment.largeFileMode ? 50 : Content.DEFAULT_MAX_UNDO_STACK_SIZE);
        }
        if (session != null && fragment.editor != null) {
            fragment.soraBinding = SoraEditorBinding.attach(fragment.editor, session);
        }
    }

    /**
     * Binds a business session for any text family and projects the given text
     * through SoraEditorBinding so the projection records no history. Pass the
     * initial text used to create the session so document and view stay aligned.
     */
    static void attachSessionAndProject(UnifiedEditorFragment fragment, EditorSession session, CharSequence text,
                                        boolean recordPosition) {
        bindEditorSession(fragment, session);
        if (fragment.businessSession == null || fragment.soraBinding == null || fragment.editor == null) return;
        Content target = text instanceof Content ? (Content) text : new Content(text);
        UnifiedEditorLargeFileHelper.applyWordWrapPreferenceFor(fragment, target);
        fragment.isInitializing = true;
        try {
            fragment.soraBinding.project(target, recordPosition);
        } finally {
            fragment.isInitializing = false;
        }
        refreshBusinessState(fragment);
    }

    /**
     * Obtains the DEX business session for this tab and binds it. DEX smali
     * source tabs (type 0) only; Java, read-only, and non-DEX editors keep
     * the legacy Sora undo path.
     */
    static void bindDexBusinessSession(UnifiedEditorFragment fragment, String text) {
        if (fragment.type != UnifiedEditorFragment.TYPE_SMALI || !fragment.isSmali || fragment.editor == null
                || !(fragment.getActivity() instanceof DexEditorActivity)) return;
        bindEditorSession(fragment, ((DexEditorActivity) fragment.getActivity())
                .obtainEditorSession(fragment.className, text != null ? text : ""));
        projectFromDocument(fragment);
    }

    /**
     * Undoes through the session, projects the result into the view, and
     * refreshes activity and callback state through the projection path.
     */
    static boolean undoFromBusiness(UnifiedEditorFragment fragment) {
        if (fragment.businessSession == null) return false;
        boolean result = fragment.businessSession.undo();
        if (result) projectFromDocument(fragment);
        return result;
    }

    /**
     * Redoes through the session, projects the result into the view, and
     * refreshes activity and callback state through the projection path.
     */
    static boolean redoFromBusiness(UnifiedEditorFragment fragment) {
        if (fragment.businessSession == null) return false;
        boolean result = fragment.businessSession.redo();
        if (result) projectFromDocument(fragment);
        return result;
    }

    static boolean canUndoFromBusiness(UnifiedEditorFragment fragment) {
        return fragment.businessSession != null && fragment.businessSession.canUndo();
    }

    static boolean canRedoFromBusiness(UnifiedEditorFragment fragment) {
        return fragment.businessSession != null && fragment.businessSession.canRedo();
    }

    static boolean isBusinessDirty(UnifiedEditorFragment fragment) {
        return fragment.businessSession != null && fragment.businessSession.document().isDirty();
    }

    /**
     * Projects the business snapshot into the view. After binding, the
     * projection goes through {@link SoraEditorBinding#project}; a raw
     * {@code editor.setText} would leave the binding on a dead Content.
     * The projection suppresses the legacy ContentChangeEvent path, then
     * this method refreshes undo, redo, and save state explicitly.
     */
    static void projectFromDocument(UnifiedEditorFragment fragment) {
        if (fragment.businessSession == null || fragment.editor == null) return;
        DocumentSnapshot snapshot = fragment.businessSession.document().snapshot();
        CharSequence text = snapshot.region(0, snapshot.length());
        if (fragment.soraBinding == null) {
            fragment.editor.setText(text);
            return;
        }
        fragment.isInitializing = true;
        try {
            fragment.soraBinding.project(text instanceof Content ? (Content) text : new Content(text), true);
        } finally {
            fragment.isInitializing = false;
        }
        refreshBusinessState(fragment);
    }

    /** Refreshes undo, redo, and save state after a business projection. */
    private static void refreshBusinessState(UnifiedEditorFragment fragment) {
        fragment.updateInteractiveStatusStrip();
        Activity act = fragment.getActivity();
        if (act instanceof DexEditorActivity) {
            ((DexEditorActivity) act).handleUndoRedo();
        }
        if (fragment.callback != null) {
            fragment.callback.onUndoRedoChanged(fragment.canUndoFromBusiness(), fragment.canRedoFromBusiness());
        }
    }

    /** Result-launcher bridge for external editor plugins (see TextActionWindow). */
    static void launchExternalEditor(UnifiedEditorFragment fragment, Intent intent) {
        try {
            fragment.externalEditorLauncher.launch(intent);
        } catch (Exception ignored) {
        }
    }

    static void setText(UnifiedEditorFragment fragment, CharSequence text) {
        if (fragment.editor != null) {
            // Keep initialContentText updated only for small String buffers (e.g. Dex Smali/Java tabs),
            // never materializing multi-MB Content documents from TextEditorActivity into a duplicate String.
            fragment.initialContentText = (text instanceof Content) ? null : (text != null ? text.toString() : null);
            fragment.isInitializing = true;
            fragment.contentApplied = true;
            fragment.sessionWordWrapOverride = null;
            try {
                // The vendored Sora overload's boolean means reuse Content, not copy.
                fragment.editor.setText(text, text instanceof Content, null);
                UnifiedEditorLargeFileHelper.applyWordWrapPreference(fragment);
                fragment.updateInteractiveStatusStrip();
            } finally {
                fragment.isInitializing = false;
            }
            bindDexBusinessSession(fragment, text != null ? text.toString() : null);
        } else {
            fragment.contentApplied = false;
            fragment.initialContentText = text != null ? text.toString() : null;
        }
    }

    /**
     * Replaces the whole buffer as one undoable batch edit. Unlike setText this
     * preserves undo/redo stacks and marks the tab modified instead of saved.
     */
    static boolean replaceTextUndoable(UnifiedEditorFragment fragment, CharSequence text) {
        if (fragment.editor == null || text == null) return false;
        Content content = fragment.editor.getText();
        String next = text.toString();
        if (next.contentEquals(content)) return false;
        int lastLine = content.getLineCount() - 1;
        int lastColumn = content.getColumnCount(lastLine);
        if (fragment.soraBinding != null) {
            // Bound DEX tab: fold the full-document replace into one batch.
            fragment.soraBinding.suppressWhile(() ->
                    content.replace(0, 0, lastLine, lastColumn, next));
        } else {
            content.beginBatchEdit();
            try {
                content.replace(0, 0, lastLine, lastColumn, next);
            } finally {
                content.endBatchEdit();
            }
        }
        fragment.updateInteractiveStatusStrip();
        Activity act = fragment.getActivity();
        if (act instanceof DexEditorActivity dexActivity) {
            dexActivity.onContentModified(fragment.className);
            dexActivity.handleUndoRedo();
        }
        updateUndoRedoButtons(fragment);
        return true;
    }

    static void updateUndoRedoButtons(UnifiedEditorFragment fragment) {
        Activity act = fragment.getActivity();
        if (act == null) return;
        if (act instanceof TextEditorActivity) {
            ((TextEditorActivity) act).updateUndoRedo(fragment.editor.canUndo(), fragment.editor.canRedo());
        } else if (act instanceof DexEditorActivity) {
            ((DexEditorActivity) act).handleUndoRedo();
        }
    }
}