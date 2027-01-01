package io.github.abdurazaaqmohammed.ui.viewer.web;

import io.github.abdurazaaqmohammed.domain.viewer.web.ConsoleLogEntry;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;

/** State that the console screen carries across minimize and restore. */
class JavaScriptConsoleState {

    static final class ParkedConsoleState implements MinimizedEditors.ParkedState {
        final WebProject project;
        final ConsoleLogEntry.LogLevel levelFilter;
        final String searchQuery;
        final boolean previewVisible;

        ParkedConsoleState(WebProject project, ConsoleLogEntry.LogLevel levelFilter,
                           String searchQuery, boolean previewVisible) {
            this.project = project;
            this.levelFilter = levelFilter;
            this.searchQuery = searchQuery;
            this.previewVisible = previewVisible;
        }

        @Override
        public void discard() {
        }
    }
}