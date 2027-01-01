package io.github.abdurazaaqmohammed.ui.editor.core;

final class TextLocation {
        final int lineNumber;
        final int startColumn;
        final int endColumn;
        TextLocation(int lineNumber, int startColumn, int endColumn) {
            this.lineNumber = lineNumber; this.startColumn = startColumn; this.endColumn = endColumn;
        }
    }
