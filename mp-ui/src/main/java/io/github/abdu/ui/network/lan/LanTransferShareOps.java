package io.github.abdu.ui.network.lan;

import android.net.Uri;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.domain.network.lan.LanSharedFile;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdu.util.Exceptions;
import io.github.abdu.util.misc.AppExecutors;

// LanTransferActivity Shared-file list: add, refresh rows, remove with unshare and delete. Bodies move verbatim from LanTransferActivity.
public final class LanTransferShareOps {
    private LanTransferShareOps() {
    }

    static void addShare(LanTransferActivity host, Uri uri) {
        AppExecutors.io().execute(() -> {
            String target = null;
            Exception failure = null;
            try {
                target = host.transferPort.stageSharedUri(uri.toString());
            } catch (Exception e) {
                failure = e;
            }
            final String copiedPath = target;
            final Exception error = failure;
            AppExecutors.runOnUiIfAlive(host, () -> {
                if (error != null) {
                    MpFeedback.show(host, host.getString(R.string.lan_error, Exceptions.briefMessage(error)), null);
                    return;
                }
                File copied = new File(copiedPath);
                host.sharedFiles.add(copied);
                if (host.server != null) {
                    try {
                        host.server.share(copied.getAbsolutePath());
                    } catch (Exception ignored) {
                    }
                }
                refreshShares(host);
            });
        });
    }

    static void refreshShares(LanTransferActivity host) {
        host.sharesContainer.removeAllViews();
        if (host.sharedFiles.isEmpty()) {
            TextView empty = new TextView(host);
            empty.setText(R.string.lan_shares_empty);
            empty.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
            empty.setAlpha(0.7f);
            host.sharesContainer.addView(empty);
            return;
        }
        for (File file : host.sharedFiles) {
            LinearLayout row = new LinearLayout(host);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = new TextView(host);
            label.setText(file.getName() + "\n" + LanTransferActivity.formatBytes(file.length()));
            label.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium);
            row.addView(label, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            MaterialButton remove = UiButtons.create(host, R.string.lan_remove_share, UiButtons.Variant.OUTLINED);
            remove.setOnClickListener(v -> removeShare(host, file));
            row.addView(remove, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            host.sharesContainer.addView(row);
        }
    }

    static void removeShare(LanTransferActivity host, File file) {
        host.sharedFiles.remove(file);
        if (host.server != null) {
            for (LanSharedFile share : host.server.shares()) {
                if (share.path().equals(file.getAbsolutePath())) {
                    host.server.unshare(share.token());
                    break;
                }
            }
        }
        host.transferPort.deleteFile(file.getAbsolutePath());
        refreshShares(host);
    }
}