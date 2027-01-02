package io.github.abdu.ui.database;

import io.github.abdu.domain.database.SqlQueryRules;

// SqliteViewerActivity safe file name helper. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerPathOps {

    private SqliteViewerPathOps() {
    }

    static String safeFileName(String name) {
        return SqlQueryRules.defaultInstance.safeFileName(name);
    }
}
