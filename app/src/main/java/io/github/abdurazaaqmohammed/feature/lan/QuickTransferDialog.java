package io.github.abdurazaaqmohammed.feature.lan;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * MT's Quick transfer: send the selected files to another phone on the same
 * LAN. Discovery reuses the LAN transfer mDNS service; every peer needs the
 * PIN the receiving screen shows. Manual host entry covers networks where
 * mDNS is filtered.
 */
public final class QuickTransferDialog {

    private final MainActivity activity;
    private final Context dialogContext;
    private final MaterialAlertDialogBuilder builder;
    private final List<File> files;
    private final Set<String> seen = new HashSet<>();
    private final LinearLayout peerList;
    private final TextView status;
    private AlertDialog dialog;
    private LanTransferNsd.Registration discovery;

    private static void feedback(MainActivity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(MainActivity activity, @androidx.annotation.StringRes int resId) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        feedback(activity, activity.getString(resId));
    }

    private QuickTransferDialog(MainActivity activity, List<File> files) {
        this.activity = activity;
        this.files = files;
        builder = BaseDialog.builder(activity)
                .setTitle(R.string.quick_transfer_title)
                .setIcon(R.drawable.ic_share_mt)
                .setNegativeButton(R.string.quick_transfer_cancel, null);
        dialogContext = builder.getContext();

        LinearLayout column = new LinearLayout(dialogContext);
        column.setOrientation(LinearLayout.VERTICAL);
        int h = dp(20);
        int v = dp(6);
        column.setPadding(h, v, h, v);

        TextView count = new TextView(dialogContext);
        count.setText(activity.getString(R.string.quick_transfer_items, files.size()));
        count.setTextSize(16);
        count.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        count.setTextColor(MaterialColors.getColor(count, com.google.android.material.R.attr.colorOnSurface));
        AppFont.applyTo(count);
        column.addView(count);

        TextView sameNetwork = new TextView(dialogContext);
        sameNetwork.setText(R.string.quick_transfer_same_network);
        sameNetwork.setTextSize(12);
        sameNetwork.setTextColor(MaterialColors.getColor(sameNetwork,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        sameNetwork.setPadding(0, dp(4), 0, dp(8));
        AppFont.applyTo(sameNetwork);
        column.addView(sameNetwork);

        status = new TextView(dialogContext);
        status.setText(R.string.quick_transfer_waiting);
        status.setTextSize(13);
        status.setTextColor(MaterialColors.getColor(status,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(status);
        column.addView(status);

        peerList = new LinearLayout(dialogContext);
        peerList.setOrientation(LinearLayout.VERTICAL);
        peerList.setPadding(0, dp(8), 0, dp(8));
        column.addView(peerList);

        MaterialButton manual = new MaterialButton(dialogContext);
        manual.setText(R.string.quick_transfer_connect_manually);
        manual.setGravity(Gravity.CENTER);
        manual.setMinimumHeight(dp(48));
        AppFont.applyTo(manual);
        manual.setOnClickListener(v2 -> showManualEntry());
        column.addView(manual, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView lanScreen = new TextView(dialogContext);
        lanScreen.setText(R.string.quick_transfer_lan_screen);
        lanScreen.setTextSize(13);
        lanScreen.setGravity(Gravity.CENTER);
        lanScreen.setPadding(dp(8), dp(14), dp(8), dp(10));
        lanScreen.setMinimumHeight(dp(48));
        lanScreen.setContentDescription(lanScreen.getText());
        lanScreen.setTextColor(MaterialColors.getColor(lanScreen,
                com.google.android.material.R.attr.colorPrimary));
        AppFont.applyTo(lanScreen);
        applyRipple(lanScreen);
        lanScreen.setOnClickListener(v2 -> {
            dismiss();
            activity.startActivity(new Intent(activity, LanTransferActivity.class));
        });
        column.addView(lanScreen, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int backgroundInset = dp(24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        builder.setView(boundedScroll(column));
    }

    public static void show(MainActivity activity, List<File> selected) {
        List<File> sendable = new ArrayList<>();
        if (selected != null) {
            for (File file : selected) {
                if (file != null && file.isFile() && file.canRead()) sendable.add(file);
            }
        }
        if (sendable.isEmpty()) {
            feedback(activity, R.string.quick_transfer_no_files);
            return;
        }
        new QuickTransferDialog(activity, sendable).open();
    }

    private void open() {
        dialog = DialogUtil.showHorizontal(builder);
        if (dialog != null) {
            applyDialogChrome(dialog);
            dialog.setOnDismissListener(d -> stopDiscovery());
        }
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

        LinearLayout row = new LinearLayout(dialogContext);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(52));
        applyRipple(row);
        row.setPadding(dp(4), dp(6), dp(4), dp(6));
        row.setContentDescription(name == null || name.isEmpty() ? host : name);

        TextView label = new TextView(dialogContext);
        label.setText(name == null || name.isEmpty() ? host : name);
        label.setTextSize(15);
        label.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        label.setTextColor(MaterialColors.getColor(label,
                com.google.android.material.R.attr.colorOnSurface));
        AppFont.applyTo(label);
        row.addView(label);

        TextView action = new TextView(dialogContext);
        action.setText(R.string.quick_transfer_send);
        action.setTextSize(13);
        action.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        action.setTextColor(MaterialColors.getColor(action,
                com.google.android.material.R.attr.colorPrimary));
        AppFont.applyTo(action);
        row.addView(action);

        row.setOnClickListener(v -> promptPin(name == null || name.isEmpty() ? host : name, host, port));
        peerList.addView(row);
    }

    private void promptPin(String peerName, String host, int port) {
        MaterialAlertDialogBuilder pinBuilder = BaseDialog.builder(activity)
                .setTitle(activity.getString(R.string.quick_transfer_pin_title, peerName))
                .setNegativeButton(android.R.string.cancel, null);
        Context pinContext = pinBuilder.getContext();
        TextInputLayout pinBox = MpFields.outlinedText(pinContext,
                activity.getString(R.string.quick_transfer_pin_hint), null, false);
        EditText pin = pinBox.getEditText();
        pin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        // Setting the password variation resets the typeface; restore the app font.
        AppFont.applyTo(pin);
        LinearLayout column = new LinearLayout(pinContext);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(pinContext, 20), dp(pinContext, 4), dp(pinContext, 20), 0);
        column.addView(pinBox);
        int backgroundInset = dp(pinContext, 24);
        pinBuilder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        pinBuilder.setView(boundedScroll(pinContext, column));
        AlertDialog pinDialog = DialogUtil.showHorizontal(
                pinBuilder.setPositiveButton(R.string.quick_transfer_send, null));
        if (pinDialog != null) {
            applyDialogChrome(pinDialog);
            // showHorizontal already showed the dialog, so install now; the
            // listener reinstalls on any re-show. This keeps validation open.
            Runnable installPositive = () -> {
                if (pinDialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
                    pinDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                        String value = pin.getText().toString().trim();
                        if (value.isEmpty()) {
                            pinBox.setError(activity.getString(R.string.quick_transfer_invalid_pin));
                            return;
                        }
                        pin.setText("");
                        pinDialog.dismiss();
                        dismiss();
                        send(host, port, value, peerName);
                    });
                }
            };
            pinDialog.setOnShowListener(ignored -> installPositive.run());
            installPositive.run();
        }
    }

    private void showManualEntry() {
        MaterialAlertDialogBuilder manualBuilder = BaseDialog.builder(activity)
                .setTitle(R.string.quick_transfer_manual_title)
                .setNegativeButton(android.R.string.cancel, null);
        Context manualContext = manualBuilder.getContext();
        TextInputLayout hostBox = MpFields.outlinedText(manualContext,
                activity.getString(R.string.quick_transfer_host_hint), null, false);
        EditText host = hostBox.getEditText();
        host.setSingleLine(true);
        host.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        // Setting the input type resets the typeface; restore the app font.
        AppFont.applyTo(host);
        TextInputLayout pinBox = MpFields.outlinedText(manualContext,
                activity.getString(R.string.quick_transfer_pin_hint), null, false);
        EditText pin = pinBox.getEditText();
        pin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        AppFont.applyTo(pin);

        LinearLayout column = new LinearLayout(manualContext);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(manualContext, 20), dp(manualContext, 4), dp(manualContext, 20), 0);
        column.addView(hostBox);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(manualContext, 10);
        pinBox.setLayoutParams(lp);
        column.addView(pinBox);
        int backgroundInset = dp(manualContext, 24);
        manualBuilder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        manualBuilder.setView(boundedScroll(manualContext, column));

        AlertDialog manual = DialogUtil.showHorizontal(
                manualBuilder.setPositiveButton(R.string.quick_transfer_send, null));
        if (manual != null) {
            applyDialogChrome(manual);
            // showHorizontal already showed the dialog, so install now; the
            // listener reinstalls on any re-show. This keeps validation open.
            Runnable installPositive = () -> {
                if (manual.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
                    manual.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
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
                    });
                }
            };
            manual.setOnShowListener(ignored -> installPositive.run());
            installPositive.run();
        }
    }

    private void send(String host, int port, String pin, String peerName) {
        ProgressManager progress = new ProgressManager(activity, false)
                .setOperation(R.string.quick_transfer_title)
                .setText(activity.getString(R.string.quick_transfer_connecting))
                .setCancellable(true)
                .setHideable(false)
                .show();
        long totalBytes = 0;
        for (File file : files) totalBytes += Math.max(0, file.length());
        final long overall = Math.max(1, totalBytes);
        Future<?> future = AppExecutors.io().submit(() -> {
            LanTransferClient client = new LanTransferClient();
            int sent = 0;
            long bytesBefore = 0;
            String failure = null;
            boolean cancelled = false;
            try {
                progress.setItems(0, files.size());
                client.info(host, port, progress.control());
                for (int i = 0; i < files.size(); i++) {
                    progress.control().checkpoint();
                    File file = files.get(i);
                    final int index = i;
                    final long offset = bytesBefore;
                    progress.setText(activity.getString(R.string.quick_transfer_sending,
                            index + 1, files.size()));
                    client.upload(host, port, pin, file,
                            (done, total) -> progress.setBytes(offset + done, overall),
                            progress.control());
                    bytesBefore += Math.max(0, file.length());
                    sent++;
                    progress.setItems(sent, files.size());
                }
            } catch (TransferCancelledException ignored) {
                cancelled = true;
            } catch (Exception e) {
                failure = Exceptions.briefMessage(e);
            } finally {
                progress.onFinished();
                progress.dismiss();
            }
            final boolean wasCancelled = cancelled;
            final String error = failure;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (wasCancelled) {
                    feedback(activity, activity.getString(R.string.op_cancelled));
                } else if (error != null) {
                    feedback(activity,
                            activity.getString(R.string.quick_transfer_send_failed, error));
                } else {
                    feedback(activity, activity.getString(
                            R.string.quick_transfer_sent, peerName));
                }
            });
        });
        progress.bindFuture(future);
    }

    private int dp(int value) {
        Context context = dialogContext != null ? dialogContext : activity;
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /**
     * Wraps a dialog body in the bounded-scroll precedent (48dp minimum
     * viewport, 55% cap): AppCompat replaces custom-view LayoutParams
     * during attachment, so measurement is bounded instead, respecting
     * the space left by the title/actions.
     */
    private NestedScrollView boundedScroll(View body) {
        // The peer list grows with discoveries; the main dialog body uses
        // this dialog's own builder context.
        return boundedScroll(dialogContext, body);
    }

    private static NestedScrollView boundedScroll(Context context, View body) {
        NestedScrollView scroll = new NestedScrollView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        // AlertDialogLayout reserves only the footer minimum
                        // before measuring us. Leave room for its full height,
                        // including the shared action bar's stacked fallback.
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                // Never let panel/inset accounting collapse the viewport to
                // nothing: keep a 48dp minimum, still within the 55% cap.
                int minViewport = Math.min(dp(getContext(), 48), Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(body, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    // The inflated alert title/buttons bypass the activity inflater Factory2
    // (they inflate through the dialog context), so apply the app font
    // explicitly. No-op without a custom font.
    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    /** Resolves the theme ripple attribute to a real drawable resource id. */
    private static void applyRipple(View view) {
        TypedValue out = new TypedValue();
        Context context = view.getContext();
        if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, out, true)
                && out.resourceId != 0) {
            view.setBackgroundResource(out.resourceId);
        }
    }
}
