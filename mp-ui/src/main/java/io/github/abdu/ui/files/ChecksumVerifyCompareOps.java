// ChecksumDialogs Builds the hash-verify section and the compare-hashes dialog UI. Bodies move verbatim from ChecksumDialogs.
package io.github.abdu.ui.files;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Future;

import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdu.util.hash.HashUtil;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;

import io.github.abdurazaaqmohammed.MPManager.R;

public final class ChecksumVerifyCompareOps {

    private ChecksumVerifyCompareOps() {}

    static void addVerifySection(ChecksumDialogs host, LinearLayout container, ChecksumDialogs.HashProvider provider, Context fieldContext) {
        TextView title = new TextView(host.context);
        title.setText(R.string.verify);
        title.setTextAppearance(host.context, com.google.android.material.R.style.TextAppearance_Material3_TitleSmall);
        title.setTextColor(MaterialColors.getColor(host.context, android.R.attr.colorPrimary, Color.WHITE));
        title.setPadding(0, host.dp(10), 0, host.dp(4));
        container.addView(title);
        LinearLayout inputRow = new LinearLayout(host.context);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);

        TextInputLayout inputField = MpFields.outlinedText(fieldContext,
                host.context.getString(R.string.verify), host.context.getString(R.string.verify_hash_hint), true);
        EditText input = inputField.getEditText();
        input.setMinLines(1);
        input.setTypeface(Typeface.MONOSPACE);
        input.setTextSize(13);
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        inputRow.addView(inputField, inputParams);

        MaterialButton pasteBtn = UiButtons.create(fieldContext, android.R.string.paste, UiButtons.Variant.OUTLINED);
        UiButtons.configureCompactPill(pasteBtn);
        LinearLayout.LayoutParams pasteParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pasteParams.setMarginStart(host.dp(6));
        inputRow.addView(pasteBtn, pasteParams);

        pasteBtn.setOnClickListener(v -> {
            try {
                android.content.ClipboardManager cm = (android.content.ClipboardManager)
                        host.context.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                    CharSequence clipText = cm.getPrimaryClip().getItemAt(0).getText();
                    if (clipText != null) {
                        input.setText(clipText.toString().trim());
                        input.setSelection(input.getText().length());
                    }
                }
            } catch (Exception ignored) {}
        });

        container.addView(inputRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        MaterialButton verifyBtn = UiButtons.create(fieldContext, R.string.verify, UiButtons.Variant.TONAL);
        UiButtons.configureCompactPill(verifyBtn);
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnParams.topMargin = host.dp(4);
        container.addView(verifyBtn, btnParams);
        TextView result = new TextView(host.context);
        result.setTextSize(13);
        result.setTypeface(Typeface.MONOSPACE);
        container.addView(result);
        verifyBtn.setOnClickListener(v -> {
            String pasted = input.getText() == null ? "" : input.getText().toString();
            String norm = pasted.toLowerCase(Locale.US).replaceAll("[^0-9a-f]", "");
            Map<String, String> hashes = null;
            try {
                hashes = provider.getHashes();
            } catch (Exception ignored) {
            }
            String match = null;
            if (!norm.isEmpty() && hashes != null) {
                for (Map.Entry<String, String> e : hashes.entrySet()) {
                    if (e.getValue() == null) continue;
                    String h = e.getValue().toLowerCase(Locale.US).replaceAll("[^0-9a-f]", "");
                    if (!h.isEmpty() && h.equals(norm)) {
                        match = e.getKey();
                        break;
                    }
                }
            }
            if (match != null) {
                result.setText(host.context.getString(R.string.hash_match, match));
                result.setTextColor(Color.rgb(0x4C, 0xAF, 0x50));
            } else {
                result.setText(host.context.getString(R.string.hash_no_match));
                result.setTextColor(Color.rgb(0xF4, 0x43, 0x36));
            }
        });
    }

    public static void showCompareHashesDialog(ChecksumDialogs host, File file1, File file2) {
        ProgressManager pm = new ProgressManager(host.context, false)
                .setOperation(R.string.checksums)
                .setText(host.context.getString(R.string.computing_checksums))
                .setCancellable(true)
                .setHideable(false)
                .show();
        long f1Len = Math.max(0L, file1.length());
        long totalBytes = Math.max(1L, f1Len + Math.max(0L, file2.length()));
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.setItems(0, 2);
                pm.setText(host.context.getString(R.string.hashing, file1.getName()));
                Map<String, String> h1 = HashUtil.hashAll(file1, pm.control(),
                        (done, total) -> pm.setBytes(done, totalBytes));
                pm.setItems(1, 2);
                pm.setText(host.context.getString(R.string.hashing, file2.getName()));
                Map<String, String> h2 = HashUtil.hashAll(file2, pm.control(),
                        (done, total) -> pm.setBytes(f1Len + done, totalBytes));
                pm.setItems(2, 2);
                host.MAIN.post(() -> {
                    if (pm.isCancelling() || host.context.isFinishing() || host.context.isDestroyed()) return;
                    View view = LayoutInflater.from(host.context).inflate(R.layout.dialog_hash_verify, null);
                    LinearLayout container = view.findViewById(R.id.verifyContainer);
                    for (String algo : HashUtil.ALGORITHMS) {
                        String a = h1.get(algo);
                        String b = h2.get(algo);
                        boolean same = a != null && a.equals(b);
                        int color = same ? Color.rgb(0x4C, 0xAF, 0x50) : Color.rgb(0xF4, 0x43, 0x36);
                        LinearLayout row = new LinearLayout(host.context);
                        row.setOrientation(LinearLayout.HORIZONTAL);
                        row.setGravity(Gravity.TOP);
                        row.setPadding(0, host.dp(6), 0, host.dp(6));

                        ImageView icon = new ImageView(host.context);
                        icon.setImageResource(same ? R.drawable.baseline_check_circle_24 : R.drawable.baseline_remove_circle_24);
                        icon.setColorFilter(color);
                        icon.setLayoutParams(new LinearLayout.LayoutParams(host.dp(28), host.dp(28)));

                        LinearLayout info = new LinearLayout(host.context);
                        info.setOrientation(LinearLayout.VERTICAL);
                        info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                        TextView algoView = new TextView(host.context);
                        algoView.setText(algo + " · " + (same ? host.context.getString(R.string.hash_equal) : host.context.getString(R.string.hash_not_equal)));
                        algoView.setTextAppearance(host.context, com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
                        AppFont.bold(algoView);
                        algoView.setTextColor(color);
                        info.addView(algoView);

                        TextView hash1View = new TextView(host.context);
                        hash1View.setText(file1.getName() + "\n" + a);
                        hash1View.setTextAppearance(host.context, com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
                        hash1View.setTypeface(Typeface.MONOSPACE);
                        info.addView(hash1View);

                        TextView hash2View = new TextView(host.context);
                        hash2View.setText(file2.getName() + "\n" + b);
                        hash2View.setTextAppearance(host.context, com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
                        hash2View.setTypeface(Typeface.MONOSPACE);
                        info.addView(hash2View);

                        row.addView(icon);
                        row.addView(info);
                        container.addView(row);
                    }
                    host.dialogUtil.styleAlertDialog(host.dialogUtil.getDialogBuilder()
                            .setTitle(host.context.getString(R.string.compare_hashes))
                            .setView(view)
                            .setPositiveButton(android.R.string.ok, null)
                            .create());
                });
            } catch (Exception e) {
                if (!TransferCancelledException.isCancellation(e)) {
                    new ErrorUtil(host.context).showError(e);
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }
}