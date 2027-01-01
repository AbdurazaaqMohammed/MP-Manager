package io.github.abdurazaaqmohammed.ui.editor.core;

import android.os.Handler;

import java.lang.ref.WeakReference;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.rosemoe.sora.text.Content;

/** Smali method/field locator extracted from UnifiedEditorFragment (W-13 pass 2). */
final class ExtractMethodFieldInfoTask {
        private final WeakReference<UnifiedEditorFragment> fragmentRef;
        private final String target;
        private final Content text;
        private final Handler mainHandler = AppExecutors.mainHandler();

        ExtractMethodFieldInfoTask(UnifiedEditorFragment fragment, String target) {
            this.fragmentRef = new WeakReference<>(fragment);
            this.target = target;
            this.text = fragment.editor.getText();
        }

        void execute() {
            AppExecutors.io().execute(() -> {
                final TextLocation location = doInBackground();
                mainHandler.post(() -> onPostExecute(location));
            });
        }

        protected TextLocation doInBackground() {
            try {
                if (target.contains(":")) return findFieldLocation(text, target);
                else return findMethodLocation(text, target);
            } catch (Exception e) { return null; }
        }

        protected void onPostExecute(TextLocation location) {
            UnifiedEditorFragment fragment = fragmentRef.get();
            if (fragment != null && fragment.isAdded() && location != null) {
                int lineNumber = location.lineNumber - 1;
                fragment.editor.jumpToLine(lineNumber);
                mainHandler.postDelayed(() -> {
                    try {
                        fragment.editor.setSelectionRegion(lineNumber, location.startColumn, lineNumber, location.endColumn);
                        EditorTextMateOps.dismissEditorWindow(fragment.editor);
                    } catch (Exception ignored) {}
                }, 100);
            }
        }

        private TextLocation findMethodLocation(Content text, String methodName) {
            for (int i = 0; i < text.getLineCount(); i++) {
                String line = text.getLineString(i);
                String trimmedLine = line.trim();
                if (!trimmedLine.isEmpty()) {
                    String[] parts = trimmedLine.split(" ");
                    if (parts.length > 0 && ".method".equals(parts[0]) && parts[parts.length - 1].equals(methodName)) {
                        int startIndex = line.indexOf(methodName);
                        int endIndex = (methodName.contains("(") ? methodName.indexOf("(") : methodName.length()) + startIndex;
                        return new TextLocation(i + 1, startIndex, endIndex);
                    }
                }
            }
            return null;
        }

        private TextLocation findFieldLocation(Content text, String fieldName) {
            for (int i = 0; i < text.getLineCount(); i++) {
                String line = text.getLineString(i);
                if (line.trim().startsWith(".field") && line.contains(fieldName)) {
                    int startIndex = line.indexOf(fieldName);
                    int endIndex = (fieldName.contains(":") ? fieldName.indexOf(":") : fieldName.length()) + startIndex;
                    return new TextLocation(i + 1, startIndex, endIndex);
                }
            }
            return null;
        }
    }
