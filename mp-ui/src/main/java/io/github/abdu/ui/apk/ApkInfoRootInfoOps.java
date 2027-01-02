package io.github.abdu.ui.apk;

import android.graphics.Typeface;
import android.text.TextUtils;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.color.MaterialColors;

import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.io.File;

// ApkInfoDialogs root info rows and dp helper. Bodies move verbatim from ApkInfoDialogs.
public final class ApkInfoRootInfoOps {

    public static void addRootInfoRow(ApkInfoDialogs host, LinearLayout parent, String label, String value, String tapPath, AlertDialog ad) {
        LinearLayout row = new LinearLayout(host.context);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(host, 4), 0, dp(host, 4));

        TextView labelView = new TextView(host.context);
        labelView.setText(label);
        labelView.setTextSize(11);
        labelView.setTextColor(MaterialColors.getColor(labelView, com.google.android.material.R.attr.colorOnSurfaceVariant));
        row.addView(labelView);

        TextView valueView = new TextView(host.context);
        valueView.setText(value);
        valueView.setTextSize(12);
        valueView.setTypeface(Typeface.MONOSPACE);
        valueView.setMaxLines(2);
        valueView.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(valueView);

        if (tapPath != null) {
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                ad.dismiss();
                // Mirror root folder navigation from the main file manager:
                // plain File.exists() is false for /data/data on Android even
                // with root, so check via AccessManager (root/Shizuku) first.
                boolean exists = false;
                boolean isFile = false;
                try {
                    exists = PrivilegeManager.Files.exists(host.context, tapPath)
                            || new File(tapPath).exists();
                } catch (Exception ignored) {}
                if (!exists) {
                    host.feedback(host.context.getString(R.string.apk_path_not_accessible, tapPath));
                    return;
                }
                try {
                    // PrivilegeManager.Files routes through the active backend
                    // (Shizuku or root) and falls back to plain File checks.
                    isFile = PrivilegeManager.Files.isFile(host.context, tapPath);
                } catch (Exception ignored) {
                    isFile = new File(tapPath).isFile();
                }
                File target = isFile ? new File(tapPath).getParentFile() : new File(tapPath);
                if (target != null) {
                    host.context.loadFolderInPane(target, host.pane1);

                }
            });
        }

        parent.addView(row);
    }

    public static int dp(ApkInfoDialogs host, int dp) {
        return (int) (dp * host.context.getResources().getDisplayMetrics().density + 0.5f);
    }
}
