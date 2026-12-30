package io.github.abdurazaaqmohammed.ui.apk;


import io.github.abdurazaaqmohammed.domain.apk.ApkSignatureInfo;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.app.ServiceLocator;

import android.app.Activity;
import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.io.File;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.utils.CertUtil;
import io.github.abdurazaaqmohammed.util.io.CopyUtil;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Material "Signature information" sheet for an APK: scheme list, verification
 * status, and the full signer certificate. Replaces the plain
 * {@code setMessage(CharSequence)} certificate viewer, which could not colour the
 * failure state or lay the fields out.
 */
public final class SignatureInfoDialog {

    private SignatureInfoDialog() {
    }

    public static void show(AppCompatActivity context, File apk) {
        show(context, new DialogUtil(context), apk);
    }

    public static void show(AppCompatActivity context, DialogUtil dialogUtil, File apk) {
        ApkSignatureInfo cached = ApkSignatureInfo.getCached(apk);
        if (cached != null) {
            displayDialog(context, dialogUtil, cached);
            return;
        }
        ProgressManager pm = new ProgressManager(context, true)
                .setCancellable(true)
                .setOperation(context.getString(R.string.signature_info))
                .setFile(apk.getName())
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                final ApkSignatureInfo info = ApkSignatureInfo.analyze(apk);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                AppExecutors.runOnUiIfAlive(context, () -> {
                    if (!pm.isCancelling()) displayDialog(context, dialogUtil, info);
                });
            } catch (Throwable t) {
                if (TransferCancelledException.isCancellation(t)
                        || pm.isCancelling()
                        || Thread.currentThread().isInterrupted()) {
                    return;
                }
                AppExecutors.runOnUiIfAlive(context, () -> {
                    MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
                    View view = errorView(builder.getContext(),
                            context.getString(android.R.string.unknownName));
                    showDialog(builder
                            .setTitle(R.string.signature_info)
                            .setView(view)
                            .setPositiveButton(android.R.string.ok, null));
                });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static AlertDialog showDialog(com.google.android.material.dialog.MaterialAlertDialogBuilder builder) {
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
        return dialog;
    }

    private static void displayDialog(AppCompatActivity context, DialogUtil dialogUtil, ApkSignatureInfo info) {
        CharSequence all = flatten(context, info);
        // The sheet already lays out every certificate field inline, so the
        // separate "View certificate" copy is redundant; keep just Close/Copy.
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        showDialog(builder
                .setTitle(R.string.signature_info)
                .setView(build(builder.getContext(), info))
                .setPositiveButton(R.string.close, null)
                .setNegativeButton(android.R.string.copy, (d, w) -> CopyUtil.copyToClipboard(context, all)));
    }

    private static View errorView(Context context, String message) {
        TextView tv = new TextView(context);
        tv.setText(message);
        AppFont.applyTo(tv);
        int pad = dp(context, 16);
        tv.setPadding(pad, pad, pad, pad);
        return tv;
    }

    private static View build(Context context, ApkSignatureInfo info) {
        ScrollView scroll = new ScrollView(context);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(context, 16);
        root.setPadding(pad, pad / 2, pad, pad);

        addRow(root, context.getString(R.string.signature_file), displayName(info.getApk()), false);
        addRow(root, context.getString(R.string.signature_scheme),
                info.getSchemes().isEmpty() ? "—" : info.getSchemes(), false);
        addRow(root, context.getString(R.string.signature_status), statusText(context, info), true);

        List<X509Certificate> certs = info.getCertificates();
        if (certs.isEmpty()) {
            addRow(root, context.getString(R.string.cert_sha256),
                    context.getString(R.string.no_signature_found), false);
        } else {
            for (int i = 0; i < certs.size(); i++) {
                X509Certificate cert = certs.get(i);
                LinearLayout block = new LinearLayout(context);
                block.setOrientation(LinearLayout.VERTICAL);
                int groupPad = dp(context, 8);
                block.setPadding(0, groupPad, 0, groupPad);
                if (certs.size() > 1) {
                    TextView header = new TextView(context);
                    header.setText(context.getString(R.string.cert, i + 1));
                    header.setTypeface(Typeface.DEFAULT_BOLD);
                    AppFont.applyTo(header);
                    header.setTextSize(14f);
                    block.addView(header);
                }
                addRow(block, context.getString(R.string.sig_owner), CertUtil.formatPrincipal(cert.getSubjectX500Principal()), false);
                int certHash = cert.hashCode();
                addRow(block, context.getString(R.string.hash_label), String.format(Locale.US, "0x%08X (%d)", certHash, certHash), false);
                addRow(block, "CRC32", ApkSignatureInfo.crc32Of(cert), false);

                final String rawMd5 = ApkSignatureInfo.md5Of(cert);
                final String rawSha1 = ApkSignatureInfo.sha1Of(cert);
                final String rawSha256 = ApkSignatureInfo.sha256Of(cert);

                final TextView md5Val = addRowWithView(block, "MD5", formatHexCustom(rawMd5, true, true));
                final TextView sha1Val = addRowWithView(block, "SHA1", formatHexCustom(rawSha1, true, true));
                final TextView sha256Val = addRowWithView(block, "SHA256", formatHexCustom(rawSha256, true, true));

                // Format controls row (Add colon, Upper case)

                addRow(block, context.getString(R.string.sig_serial), cert.getSerialNumber().toString(16), false);
                addRow(block, context.getString(R.string.sig_created), formatDate(cert.getNotBefore().getTime()), false);
                addRow(block, context.getString(R.string.sig_expired), formatDate(cert.getNotAfter().getTime()), false);
                addRow(block, context.getString(R.string.sig_algorithm), cert.getSigAlgName(), false);

                // Format switches placed at the very bottom in a single horizontal row
                LinearLayout switchesRow = new LinearLayout(context);
                switchesRow.setOrientation(LinearLayout.HORIZONTAL);
                switchesRow.setGravity(Gravity.CENTER_VERTICAL);
                switchesRow.setPadding(0, dp(context, 8), 0, dp(context, 4));

                TextView colonLabel = new TextView(context);
                colonLabel.setText(context.getString(R.string.add_colon));
                colonLabel.setTextSize(13f);
                AppFont.applyTo(colonLabel);
                switchesRow.addView(colonLabel);

                MaterialSwitch colonSwitch = new MaterialSwitch(context);
                colonSwitch.setMinimumHeight(UiButtons.dp(context, 48));
                colonSwitch.setChecked(true);
                LinearLayout.LayoutParams colonParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                colonParams.setMarginStart(dp(context, 6));
                colonParams.setMarginEnd(dp(context, 16));
                switchesRow.addView(colonSwitch, colonParams);

                TextView caseLabel = new TextView(context);
                caseLabel.setText(context.getString(R.string.upper_case));
                caseLabel.setTextSize(13f);
                AppFont.applyTo(caseLabel);
                switchesRow.addView(caseLabel);

                MaterialSwitch caseSwitch = new MaterialSwitch(context);
                caseSwitch.setMinimumHeight(UiButtons.dp(context, 48));
                caseSwitch.setChecked(true);
                LinearLayout.LayoutParams caseParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                caseParams.setMarginStart(dp(context, 6));
                switchesRow.addView(caseSwitch, caseParams);

                CompoundButton.OnCheckedChangeListener switchListener = (buttonView, isChecked) -> {
                    boolean withColon = colonSwitch.isChecked();
                    boolean upper = caseSwitch.isChecked();
                    if (md5Val != null) md5Val.setText(formatHexCustom(rawMd5, withColon, upper));
                    if (sha1Val != null) sha1Val.setText(formatHexCustom(rawSha1, withColon, upper));
                    if (sha256Val != null) sha256Val.setText(formatHexCustom(rawSha256, withColon, upper));
                };
                colonSwitch.setOnCheckedChangeListener(switchListener);
                caseSwitch.setOnCheckedChangeListener(switchListener);

                block.addView(switchesRow, matchWrap());

                block.setFocusable(true);
                block.setOnClickListener(v -> CopyUtil.copyToClipboard(context, blockToText(block)));
                root.addView(block, matchWrap());
            }
        }

        if (!info.getErrors().isEmpty()) {
            TextView errors = new TextView(context);
            AppFont.applyTo(errors);
            errors.setTextSize(12f);
            errors.setPadding(0, dp(context, 8), 0, 0);
            errors.setTextColor(errorColor(context));
            StringBuilder sb = new StringBuilder();
            for (String error : info.getErrors()) sb.append(error).append('\n');
            errors.setText(sb.toString().trim());
            root.addView(errors, matchWrap());
        }

        scroll.addView(root);
        return scroll;
    }

    private static String statusText(Context context, ApkSignatureInfo info) {
        switch (info.getStatus()) {
            case ApkSignatureInfo.STATUS_VERIFIED:
                return context.getString(R.string.sig_status_verified);
            case ApkSignatureInfo.STATUS_INVALID:
                return context.getString(R.string.sig_status_failed);
            case ApkSignatureInfo.STATUS_NOT_SIGNED:
                return context.getString(R.string.sig_status_none);
            default:
                return context.getString(android.R.string.unknownName);
        }
    }

    private static CharSequence flatten(Context context, ApkSignatureInfo info) {
        StringBuilder sb = new StringBuilder();
        sb.append("File: ").append(displayName(info.getApk())).append('\n');
        sb.append("Scheme: ").append(info.getSchemes()).append('\n');
        sb.append("Status: ").append(statusText(context, info)).append('\n');
        for (X509Certificate cert : info.getCertificates()) {
            sb.append('\n').append(CertUtil.describe(cert));
        }
        if (!info.getErrors().isEmpty()) {
            sb.append("\n\nErrors:\n");
            for (String error : info.getErrors()) sb.append(error).append('\n');
        }
        return sb.toString();
    }

    private static TextView addRowWithView(LinearLayout parent, String label, String value) {
        Context context = parent.getContext();
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(context, 2), 0, dp(context, 2));
        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextSize(13f);
        AppFont.applyTo(labelView);
        int minWidth = dp(context, 92);
        labelView.setMinWidth(minWidth);
        row.addView(labelView, new LinearLayout.LayoutParams(minWidth, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView valueView = new TextView(context);
        valueView.setText(TextUtils.isEmpty(value) ? "—" : value);
        AppFont.applyTo(valueView);
        valueView.setTextSize(13f);
        valueView.setTextIsSelectable(false);
        row.addView(valueView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View.OnLongClickListener copyListener = v -> {
            CharSequence txt = valueView.getText();
            if (!TextUtils.isEmpty(txt) && !txt.equals("—")) {
                CopyUtil.copyToClipboard(context, txt);
                return true;
            }
            return false;
        };
        row.setOnLongClickListener(copyListener);
        valueView.setOnLongClickListener(copyListener);

        parent.addView(row, matchWrap());
        return valueView;
    }

    private static String formatHexCustom(String rawHex, boolean withColon, boolean upper) {
        if (rawHex == null || rawHex.isEmpty()) return "";
        String clean = rawHex.replace(":", "").replace(" ", "");
        if (upper) clean = clean.toUpperCase(Locale.US);
        else clean = clean.toLowerCase(Locale.US);
        if (!withColon) return clean;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < clean.length(); i++) {
            if (i > 0 && i % 2 == 0) sb.append(':');
            sb.append(clean.charAt(i));
        }
        return sb.toString();
    }

    private static void addRow(LinearLayout parent, String label, String value, boolean emphasize) {
        Context context = parent.getContext();
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(context, 2), 0, dp(context, 2));
        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextSize(13f);
        AppFont.applyTo(labelView);
        int minWidth = dp(context, 92);
        labelView.setMinWidth(minWidth);
        row.addView(labelView, new LinearLayout.LayoutParams(minWidth, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView valueView = new TextView(context);
        valueView.setText(TextUtils.isEmpty(value) ? "—" : value);
        AppFont.applyTo(valueView);
        valueView.setTextSize(13f);
        valueView.setTextIsSelectable(false);
        if (emphasize) {
            valueView.setTypeface(Typeface.DEFAULT_BOLD);
            AppFont.applyTo(valueView);
            valueView.setTextColor(errorColor(context));
        }
        row.addView(valueView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        
        View.OnLongClickListener copyListener = v -> {
            CharSequence txt = valueView.getText();
            if (!TextUtils.isEmpty(txt) && !txt.equals("—")) {
                CopyUtil.copyToClipboard(context, txt);
                return true;
            }
            return false;
        };
        row.setOnLongClickListener(copyListener);
        valueView.setOnLongClickListener(copyListener);
        
        parent.addView(row, matchWrap());
    }

    private static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static String blockToText(LinearLayout block) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < block.getChildCount(); i++) {
            View child = block.getChildAt(i);
            if (child instanceof TextView) {
                sb.append(((TextView) child).getText()).append('\n');
            } else if (child instanceof LinearLayout) {
                LinearLayout row = (LinearLayout) child;
                for (int j = 0; j < row.getChildCount(); j++) {
                    View cell = row.getChildAt(j);
                    if (cell instanceof TextView) sb.append(((TextView) cell).getText()).append(j == 0 ? ": " : "");
                }
                sb.append('\n');
            }
        }
        return sb.toString().trim();
    }

    private static String displayName(File apk) {
        return apk == null ? "—" : apk.getName();
    }

    private static String formatDate(long millis) {
        if (millis <= 0) return "—";
        String formatted = ServiceLocator.get().formatDate("yyyy-MM-dd HH:mm:ss", millis);
        return TextUtils.isEmpty(formatted) ? "—" : formatted;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /** Material colourError when the theme defines it, red otherwise. */
    private static int errorColor(Context context) {
        TypedValue value = new TypedValue();
        if (context.getTheme().resolveAttribute(android.R.attr.colorError, value, true)) {
            if (value.resourceId != 0) return ContextCompat.getColor(context, value.resourceId);
            if (value.data != 0) return value.data;
        }
        return 0xFFB3261E;
    }
}
