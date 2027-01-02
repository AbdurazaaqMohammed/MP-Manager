package io.github.abdu.ui.database;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;

// SqliteViewerActivity clipboard copy helper. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerClipboardOps {

    private SqliteViewerClipboardOps() {
    }

    static void copyToClipboard(final SqliteViewerActivity host, String text, String message) {
        ClipboardManager manager = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager == null) return;
        manager.setPrimaryClip(ClipData.newPlainText("SQLite", text));
        SqliteViewerFeedbackOps.feedback(host, message);
    }
}
