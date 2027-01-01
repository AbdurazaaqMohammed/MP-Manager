package io.github.abdurazaaqmohammed.ui.editor.text;

import java.io.File;
import java.util.List;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity.EditorTab;

final class ParkedTextState implements MinimizedEditors.ParkedState {
    final List<EditorTab> tabs;
    final int currentIndex;
    final File sessionFile;

    ParkedTextState(List<EditorTab> tabs, int currentIndex, File sessionFile) {
        this.tabs = tabs;
        this.currentIndex = currentIndex;
        this.sessionFile = sessionFile;
    }

    @Override
    public void discard() {
        tabs.clear();
        if (sessionFile != null && sessionFile.isFile()) {
            //noinspection ResultOfMethodCallIgnored
            sessionFile.delete();
        }
    }
}

