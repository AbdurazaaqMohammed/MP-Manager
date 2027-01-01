package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmFunction;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DisasmLine;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DecompileRequest;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DecompileResult;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/**
 * Decompile tab for FunctionDetailActivity.
 * Extracted from FunctionDetailActivity. W-13 pass 3.
 */
final class FunctionDetailDecompileTab {

    void renderDecompileTab(FunctionDetailActivity activity, int onSurface, int onSurfaceVariant) {
        final long targetVa = activity.functionVa;
        DecompileResult cached = activity.decompileCache.get(targetVa);
        if (cached != null) {
            displayDecompiledResult(activity, cached, onSurface, onSurfaceVariant);
            return;
        }
        // Show loading indicator while decompiling asynchronously.
        LinearLayout loadingBox = new LinearLayout(activity);
        loadingBox.setOrientation(LinearLayout.VERTICAL);
        loadingBox.setGravity(Gravity.CENTER);
        loadingBox.setPadding(activity.dp(24), activity.dp(64), activity.dp(24), activity.dp(64));
        ProgressBar pb = new ProgressBar(activity);
        loadingBox.addView(pb);
        TextView label = new TextView(activity);
        label.setText("Decompiling...");
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        label.setTextColor(onSurfaceVariant);
        label.setPadding(0, activity.dp(12), 0, 0);
        AppFont.applyTo(label);
        loadingBox.addView(label);
        activity.contentContainer.addView(loadingBox);

        final List<DisasmLine> snapshot = new ArrayList<>(activity.insnModel);
        final Map<Long, String> symMap = new HashMap<>();
        for (ArmFunction f : activity.allFunctions) {
            if (f != null && f.name != null && !f.name.isEmpty()) {
                symMap.put(f.vaddr, f.name);
            }
        }
        if (activity.functionIsDart && activity.dartFuncNames != null && !activity.dartFuncNames.isEmpty()) {
            symMap.putAll(activity.dartFuncNames);
        }
        final String name = activity.getDisplayName();
        final String raw = activity.functionRawName != null ? activity.functionRawName : "";
        final String lib = activity.functionLibrary != null ? activity.functionLibrary : "";
        final long size = activity.functionSize;
        final String arch = activity.isArm64 ? "AArch64" : (activity.functionThumb ? "Thumb" : "ARM32");
        final boolean isDartFn = activity.functionIsDart;

        AppExecutors.io().execute(() -> {
            Map<Long, String> poolNotes = (isDartFn && activity.dartPoolNotes != null) ? activity.dartPoolNotes : Collections.emptyMap();
            DecompileResult res = FunctionDetailActivity.port().decompileFunction(
                    new DecompileRequest(name, raw, lib, targetVa, size,
                            arch, isDartFn, snapshot, symMap, Collections.emptyMap(), poolNotes));
            AppExecutors.runOnUiIfAlive(activity, () -> {
                activity.decompileCache.put(targetVa, res);
                if (activity.currentTab == FunctionDetailActivity.TAB_DECOMPILE && activity.functionVa == targetVa) {
                    activity.contentContainer.removeAllViews();
                    displayDecompiledResult(activity, res, onSurface, onSurfaceVariant);
                }
            });
        });
    }

    void displayDecompiledResult(FunctionDetailActivity activity, DecompileResult res, int onSurface, int onSurfaceVariant) {
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, activity.dp(8));

        TextView meta = new TextView(activity);
        meta.setText(res.language + " · " + res.instructionCount + " insns · "
                + res.blockCount + " blocks · " + res.elapsedMs + " ms");
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        meta.setTextColor(onSurfaceVariant);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        meta.setLayoutParams(mlp);
        AppFont.applyTo(meta);
        header.addView(meta);

        com.google.android.material.button.MaterialButton copyBtn =
                UiButtons.create(activity, R.string.copy, UiButtons.Variant.TEXT);
        copyBtn.setOnClickListener(v -> {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Decompiled code", res.code));
                MpFeedback.show(activity, "Copied", null);
            }
        });
        header.addView(copyBtn);
        activity.contentContainer.addView(header);

        TextView codeView = new TextView(activity);
        codeView.setText(res.fallback && res.instructionCount == 0
                ? activity.getString(R.string.so_editor_decompile_placeholder)
                : highlightCode(activity, res.code));
        codeView.setTextIsSelectable(true);
        codeView.setTypeface(android.graphics.Typeface.MONOSPACE);
        codeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        codeView.setTextColor(onSurface);
        codeView.setLineSpacing(activity.dp(2), 1.1f);
        codeView.setPadding(activity.dp(8), activity.dp(8), activity.dp(8), activity.dp(24));
        activity.contentContainer.addView(codeView);
    }

    private static CharSequence highlightCode(Context ctx, String code) {
        SpannableStringBuilder ssb = new SpannableStringBuilder(code);
        int colorComment = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF7C8B99);
        int colorKeyword = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorSecondary, 0xFF66B2FF);
        int colorAbi = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorSecondary, 0xFF4DD0E1);
        int colorNumber = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorTertiary, 0xFFFFB74D);
        int colorString = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorPrimary, 0xFF81C784);
        int colorLabel = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorTertiary, 0xFFCE93D8);

        // Strings.
        FunctionDetailActivity.applySpan(ssb, Pattern.compile("\"[^\"\\n]*\""), colorString);
        // Numbers and hex literals.
        FunctionDetailActivity.applySpan(ssb, Pattern.compile("\\b0x[0-9a-fA-F]+\\b|\\b\\d+\\b"), colorNumber);
        // Basic block labels.
        FunctionDetailActivity.applySpan(ssb, Pattern.compile("(?m)^L_[0-9A-Fa-f]+:"), colorLabel);
        // Keywords.
        FunctionDetailActivity.applySpan(ssb, Pattern.compile("\\b(dynamic|void|int64_t|int32_t|uint64_t|uint16_t|uint8_t|if|else|while|return|goto|null)\\b"), colorKeyword);
        // Dart ABI symbols.
        FunctionDetailActivity.applySpan(ssb, Pattern.compile("\\b(PP|THR|DISPATCH_TABLE|HEAP_BASE|SP|decompress)\\b"), colorAbi);
        // Comments last so they override inner tokens.
        FunctionDetailActivity.applySpan(ssb, Pattern.compile("(?m)//.*$"), colorComment);
        return ssb;
    }
}
