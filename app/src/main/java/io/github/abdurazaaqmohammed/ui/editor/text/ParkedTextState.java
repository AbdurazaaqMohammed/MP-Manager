package io.github.abdurazaaqmohammed.ui.editor.text;

import java.io.File;
import java.util.List;
import java.util.Map;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity.EditorTab;

final class ParkedTextState implements MinimizedEditors.ParkedState {
    final List<EditorTab> tabs;
    final int currentIndex;
    final File sessionFile;
    private final Map<Long, EditorSession> sessions;

    ParkedTextState(List<EditorTab> tabs, int currentIndex, File sessionFile, Map<Long, EditorSession> sessions) {
        this.tabs = tabs;
        this.currentIndex = currentIndex;
        this.sessionFile = sessionFile;
        this.sessions = sessions;
    }

    void adoptSessions(Map<Long, EditorSession> destination) {
        for (EditorSession session : destination.values()) session.close();
        destination.clear();
        destination.putAll(sessions);
        sessions.clear();
    }

    @Override
    public void discard() {
        for (EditorSession session : sessions.values()) session.close();
        sessions.clear();
        tabs.clear();
        if (sessionFile != null && sessionFile.isFile()) {
            //noinspection ResultOfMethodCallIgnored
            sessionFile.delete();
        }
    }
}

