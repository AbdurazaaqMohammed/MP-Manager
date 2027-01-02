package io.github.abdu.ui.database;

import android.view.View;

// SqliteViewerActivity data/structure/info tab switch. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerTabOps {

    private SqliteViewerTabOps() {
    }

    /** Data / Structure / Info switch; only one page is attached at a time. */
    static void showTab(SqliteViewerActivity host, int index) {
        if (host.dataPage == null) return;
        host.activeTab = index;
        host.dataPage.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        host.structurePage.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        host.infoPage.setVisibility(index == 2 ? View.VISIBLE : View.GONE);
        if (index == 1) SqliteViewerStructureOps.renderStructure(host);
        else if (index == 2) SqliteViewerInfoTab.renderInfo(host);
    }
}
