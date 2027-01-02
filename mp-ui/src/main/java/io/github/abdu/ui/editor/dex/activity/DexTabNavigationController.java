package io.github.abdu.ui.editor.dex.activity;

class DexTabNavigationController {
    /** One class and cursor position to restore after a search. */
    static final class SearchOrigin {
        final String className;
        final int type;
        final int line;
        final int column;

        SearchOrigin(String className, int type, int line, int column) {
            this.className = className;
            this.type = type;
            this.line = line;
            this.column = column;
        }
    }
}
