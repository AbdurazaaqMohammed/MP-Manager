package io.github.abdu.ui.database;

import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import io.github.abdu.ui.common.util.AppFont;

// SqliteViewerActivity info-tab row helpers. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerInfoOps {

    private SqliteViewerInfoOps() {
    }

    static void addInfoRow(SqliteViewerActivity host, String label, String value, int textColor, int muted) {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, SqliteViewerStyleOps.dp(host, 8), 0, SqliteViewerStyleOps.dp(host, 8));
        TextView name = new TextView(host);
        AppFont.applyTo(name);
        name.setText(label);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        name.setTextColor(muted);
        row.addView(name, SqliteViewerStyleOps.matchWrap(host));
        TextView content = new TextView(host);
        AppFont.applyTo(content);
        content.setText(value);
        content.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        content.setTextColor(textColor);
        content.setTextIsSelectable(true);
        row.addView(content, SqliteViewerStyleOps.matchWrap(host));
        host.infoBody.addView(row, SqliteViewerStyleOps.matchWrap(host));
        View divider = new View(host);
        divider.setBackgroundColor(ColorUtils.setAlphaComponent(textColor, 24));
        host.infoBody.addView(divider, new LinearLayout.LayoutParams(SqliteViewerStyleOps.match(host), SqliteViewerStyleOps.dp(host, 1)));
    }

    static String shortFingerprint(String encoded) {
        int bar = encoded.lastIndexOf('|');
        String digest = bar < 0 ? encoded : encoded.substring(bar + 1);
        return digest.length() > 16 ? digest.substring(0, 16) + "\u2026" : digest;
    }
}
