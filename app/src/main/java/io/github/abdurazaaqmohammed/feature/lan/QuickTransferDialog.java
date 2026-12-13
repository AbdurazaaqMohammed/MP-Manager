package io.github.abdurazaaqmohammed.feature.lan;

import android.content.Intent;
import android.graphics.Typeface;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * MT's Quick transfer: send the selected files to another phone on the same
 * LAN. Discovery reuses the LAN transfer mDNS service; every peer needs the
 * PIN the receiving screen shows. Manual host entry covers networks where
 * mDNS is filtered.
 */
public final class QuickTransferDialog {

    private final MainActivity activity;
    private final List<File> files;
    private final Set<String> seen = new HashSet<>();
    private final LinearLayout peerList;
    private final TextView status;
    private final AlertDialog dialog;
    private LanTransferNsd.Registration discovery;

    private QuickTransferDialog(MainActivity activity, List<File> files) {
        this.activity = activity;
        this.files = files;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity)
                .setTitle(R.string.quick_transfer_title)
                .setIcon(R.drawable.ic_share_mt)
                .setNegativeButton(R.string.quick_transfer_cancel, null);

        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        int h = dp(20);
        int v = dp(6);
        column.setPadding(h, v, h, v);

        TextView count = new TextView(activity);
        count.setText(activity.getString(R.string.quick_transfer_items, files.size()));
        count.setTextSize(16);
        count.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        count.setTextColor(MaterialColors.getColor(count, com.google.android.material.R.attr.colorOnSurface));
        AppFont.applyTo(count);
        column.addView(count);

        TextView sameNetwork = new TextView(activity);
        sameNetwork.setText(R.string.quick_transfer_same_network);
        sameNetwork.setTextSize(12);
        sameNetwork.setTextColor(MaterialColors.getColor(sameNetwork,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        sameNetwork.setPadding(0, dp(4), 0, dp(8));
        column.addView(sameNetwork);

        status = new TextView(activity);
        status.setText(R.string.quick_transfer_waiting);
        status.setTextSize(13);
        status.setTextColor(MaterialColors.getColor(status,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        column.addView(status);

        peerList = new LinearLayout(activity);
        peerList.setOrientation(LinearLayout.VERTICAL);
        peerList.setPadding(0, dp(8), 0, dp(8));
        column.addView(peerList);

        MaterialButton manual = new MaterialButton(activity);
        manual.setText(R.string.quick_transfer_connect_manually);
        manual.setGravity(Gravity.CENTER);
        manual.setOnClickListener(v2 -> showManualEntry());
        column.addView(manual, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView lanScreen = new TextView(activity);
        lanScreen.setText(R.string.quick_transfer_lan_screen);
        lanScreen.setTextSize(13);
        lanScreen.setGravity(Gravity.CENTER);
        lanScreen.setPadding(dp(8), dp(14), dp(8), dp(10));
        lanScreen.setTextColor(MaterialColors.getColor(lanScreen, android.R.attr.colorPrimary));
        applyRipple(lanScreen);
        lanScreen.setOnClickListener(v2 -> {
            dismiss();
            activity.startActivity(new Intent(activity, LanTransferActivity.class));
        });
        column.addView(lanScreen, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(column);
        builder.setView(scroll);
        dialog = builder.create();
        dialog.setOnDismissListener(d -> stopDiscovery());
    }

    public static void show(MainActivity activity, List<File> selected) {
        List<File> sendable = new ArrayList<>();
        if (selected != null) {
            for (File file : selected) {
                if (file != null && file.isFile() && file.canRead()) sendable.add(file);
            }
        }
        if (sendable.isEmpty()) {
            Extensions.showMessage(activity, R.string.quick_transfer_no_files);
            return;
        }
        new QuickTransferDialog(activity, sendable).open();
    }

    private void open() {
        dialog.show();
        startDiscovery();
    }

    private void dismiss() {
        try {
            dialog.dismiss();
        } catch (Exception ignored) {
        }
        stopDiscovery();
    }

    private void startDiscovery() {
        discovery = LanTransferNsd.discover(activity, new LanTransferNsd.DiscoveryListener() {
            @Override public void onPeer(String name, String host, int port) {
                AppExecutors.runOnUiIfAlive(activity, () -> addPeer(name, host, port));
            }

            @Override public void onError(String message) {
                AppExecutors.runOnUiIfAlive(activity,
                        () -> status.setText(R.string.quick_transfer_no_peers));
            }
        });
    }

    private void stopDiscovery() {
        if (discovery != null) {
            try {
                discovery.stop();
            } catch (Exception ignored) {
            }
            discovery = null;
        }
    }

    private void addPeer(String name, String host, int port) {
        if (dialog == null || !dialog.isShowing()) return;
        String key = host + ":" + port;
        if (!seen.add(key)) return;
        status.setText(R.string.quick_transfer_allow_receiving);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(52));
        applyRipple(row);
        row.setPadding(dp(4), dp(6), dp(4), dp(6));

        TextView label = new TextView(activity);
        label.setText(name == null || name.isEmpty() ? host : name);
        label.setTextSize(15);
        label.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        label.setTextColor(MaterialColors.getColor(label,
                com.google.android.material.R.attr.colorOnSurface));
        AppFont.applyTo(label);
        row.addView(label);

        TextView action = new TextView(activity);
        action.setText(R.string.quick_transfer_send);
        action.setTextSize(13);
        action.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        action.setTextColor(MaterialColors.getColor(action, android.R.attr.colorPrimary));
        row.addView(action);

        row.setOnClickListener(v -> promptPin(name == null || name.isEmpty() ? host : name, host, port));
        peerList.addView(row);
    }

    private void promptPin(String peerName, String host, int port) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity)
                .setTitle(activity.getString(R.string.quick_transfer_pin_title, peerName))
                .setNegativeButton(android.R.string.cancel, null);
        TextInputLayout pinBox = MpFields.outlinedText(builder.getContext(),
                activity.getString(R.string.quick_transfer_pin_hint), null, false);
        EditText pin = pinBox.getEditText();
        pin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(20), dp(4), dp(20), 0);
        column.addView(pinBox);
        builder.setView(column);
        AlertDialog pinDialog = builder.setPositiveButton(R.string.quick_transfer_send, null).create();
        pinDialog.setOnShowListener(ignored -> pinDialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String value = pin.getText().toString().trim();
                    if (value.isEmpty()) {
                        pinBox.setError(activity.getString(R.string.quick_transfer_invalid_pin));
                        return;
                    }
                    pin.setText("");
                    pinDialog.dismiss();
                    dismiss();
                    send(host, port, value, peerName);
                }));
        pinDialog.show();
    }

    private void showManualEntry() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity)
                .setTitle(R.string.quick_transfer_manual_title)
                .setNegativeButton(android.R.string.cancel, null);
        TextInputLayout hostBox = MpFields.outlinedText(builder.getContext(),
                activity.getString(R.string.quick_transfer_host_hint), null, false);
        EditText host = hostBox.getEditText();
        host.setSingleLine(true);
        host.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        TextInputLayout pinBox = MpFields.outlinedText(builder.getContext(),
                activity.getString(R.string.quick_transfer_pin_hint), null, false);
        EditText pin = pinBox.getEditText();
        pin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);

        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(20), dp(4), dp(20), 0);
        column.addView(hostBox);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        pinBox.setLayoutParams(lp);
        column.addView(pinBox);
        builder.setView(column);

        AlertDialog manual = builder.setPositiveButton(R.string.quick_transfer_send, null).create();
        manual.setOnShowListener(ignored -> manual.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String address = host.getText().toString().trim();
                    String value = pin.getText().toString().trim();
                    if (address.isEmpty()) {
                        hostBox.setError(activity.getString(R.string.quick_transfer_invalid_host));
                        return;
                    }
                    if (value.isEmpty()) {
                        pinBox.setError(activity.getString(R.string.quick_transfer_invalid_pin));
                        return;
                    }
                    host.setText("");
                    pin.setText("");
                    manual.dismiss();
                    dismiss();
                    String name = address;
                    int port = LanTransferProtocol.DEFAULT_PORT;
                    int colon = address.lastIndexOf(':');
                    if (colon > 0 && address.indexOf(':') == colon) {
                        try {
                            port = Integer.parseInt(address.substring(colon + 1));
                            name = address.substring(0, colon);
                        } catch (NumberFormatException ignored2) {
                        }
                    }
                    send(name, port, value, address);
                }));
        manual.show();
    }

    private void send(String host, int port, String pin, String peerName) {
        ProgressManager progress = new ProgressManager(activity, false).show();
        progress.setText(activity.getString(R.string.quick_transfer_connecting));
        long totalBytes = 0;
        for (File file : files) totalBytes += Math.max(0, file.length());
        final long overall = Math.max(1, totalBytes);
        AppExecutors.io().execute(() -> {
            LanTransferClient client = new LanTransferClient();
            int sent = 0;
            long bytesBefore = 0;
            String failure = null;
            try {
                client.info(host, port);
                for (int i = 0; i < files.size(); i++) {
                    File file = files.get(i);
                    final int index = i;
                    final long offset = bytesBefore;
                    AppExecutors.runOnUiIfAlive(activity, () -> progress.setText(
                            activity.getString(R.string.quick_transfer_sending,
                                    index + 1, files.size())));
                    client.upload(host, port, pin, file,
                            (done, total) -> progress.setBytes(offset + done, overall));
                    bytesBefore += Math.max(0, file.length());
                    sent++;
                }
            } catch (Exception e) {
                failure = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            final int completed = sent;
            final String error = failure;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                progress.dismiss();
                if (error != null) {
                    Extensions.showMessage(activity,
                            activity.getString(R.string.quick_transfer_send_failed, error));
                } else {
                    Extensions.showMessage(activity, activity.getString(
                            R.string.quick_transfer_sent, peerName));
                }
            });
        });
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    /** Resolves the theme ripple attribute to a real drawable resource id. */
    private void applyRipple(View view) {
        TypedValue out = new TypedValue();
        if (activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, out, true)
                && out.resourceId != 0) {
            view.setBackgroundResource(out.resourceId);
        }
    }
}
