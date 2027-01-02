package io.github.abdu.ui.database;

import android.view.View;

// SqliteViewerActivity busy and save state refresh. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerBusyOps {

    private SqliteViewerBusyOps() {
    }

    static void updateSaveState(final SqliteViewerActivity host) {
        if (host.saveButton != null) {
            host.saveButton.setEnabled(host.dirty && !host.busy && host.editor != null);
        }
        if (host.toolbar != null) {
            host.toolbar.setTitle(SqliteViewerUiBuilder.safeName(host) + (host.dirty ? " •" : ""));
        }
    }

    static void setBusy(final SqliteViewerActivity host, boolean value) {
        host.busy = value;
        host.progress.setVisibility(value ? View.VISIBLE : View.GONE);
        if (host.tableButton != null) host.tableButton.setEnabled(!value && !host.tables.isEmpty());
        if (host.schemaButton != null) host.schemaButton.setEnabled(!value);
        if (host.consoleButton != null) host.consoleButton.setEnabled(!value);
        if (host.addButton != null) {
            host.addButton.setEnabled(!value && !host.readOnly && host.table != null && host.table.insertable());
        }
        if (host.previousButton != null) {
            host.previousButton.setEnabled(!value && host.page != null && host.pageIndex > 0);
        }
        if (host.nextButton != null) {
            host.nextButton.setEnabled(!value && host.page != null && host.pageIndex + 1 < host.page.pageCount);
        }
        if (host.saveButton != null) host.saveButton.setEnabled(host.dirty && !value && host.editor != null);
        if (host.toolbar != null) host.toolbar.setTitle(SqliteViewerUiBuilder.safeName(host) + (host.dirty ? " •" : ""));
    }
}
