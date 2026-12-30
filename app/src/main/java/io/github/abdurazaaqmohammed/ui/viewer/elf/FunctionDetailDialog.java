package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.re.api.ReNativeDetail;
import io.github.abdurazaaqmohammed.re.api.ReNativeDetailHolder;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgSnapshot;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeFunctionInfo;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.File;

/**
 * Function inspector dialog: disassembly with basic-block labels plus the
 * structural pseudocode view derived from those instructions. Honest labeling:
 * the second tab is never presented as decompiler output.
 */
public final class FunctionDetailDialog {

    private FunctionDetailDialog() {
    }

    /**
     * @param cfg decoded block snapshot, or null when decoding failed; the
     *            dialog then shows the function metadata only.
     * @param elf source ELF file, or null when only the in-memory analysis is
     *            available; the native decompiler tab is offered only when the
     *            file is an AArch64 ELF and the native core loaded.
     */
    public static void show(Activity activity, NativeFunctionInfo function,
                            CfgSnapshot cfg, File elf,
                            Runnable openDisassembler, Runnable openHex) {
        if (activity == null || function == null) return;
        ReNativeDetail detail = ReNativeDetailHolder.detail();
        float density = activity.getResources().getDisplayMetrics().density;
        int pad = dp(density, 18);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(density, 8), pad, 0);

        TextView title = new TextView(dialogContext);
        title.setText(function.displayName);
        title.setTextSize(16);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        int titleColor = MaterialColors.getColor(title, android.R.attr.textColorPrimary, 0xFFFFFFFF);
        title.setTextColor(titleColor);
        root.addView(title);

        TextView meta = new TextView(dialogContext);
        meta.setText(activity.getString(R.string.native_re_function_meta,
                function.address, function.size, cfg == null ? 0 : cfg.nodes.size(),
                function.instructionCount,
                function.jni ? activity.getString(R.string.native_re_jni_suffix) : ""));
        meta.setTextSize(11);
        AppFont.applyTo(meta);
        meta.setTextColor(MaterialColors.getColor(meta, android.R.attr.textColorSecondary, 0xFF9E9E9E));
        root.addView(meta);

        String disassembly = detail.renderDisassembly(function, cfg);
        String pseudocode = detail.renderPseudocode(function, cfg);
        final boolean canDecompile = detail.canDecompile(elf);

        LinearLayout tabs = new LinearLayout(dialogContext);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(0, dp(density, 10), 0, dp(density, 4));
        MaterialButton disasmTab = tab(dialogContext, activity.getString(R.string.native_re_disassembly));
        MaterialButton pseudoTab = tab(dialogContext, activity.getString(R.string.native_re_pseudocode));
        tabs.addView(disasmTab);
        tabs.addView(pseudoTab);
        MaterialButton decompileTab = null;
        if (canDecompile) {
            decompileTab = tab(dialogContext, activity.getString(R.string.native_re_decompile));
            tabs.addView(decompileTab);
        }
        root.addView(tabs);

        TextView note = new TextView(dialogContext);
        AppFont.applyTo(note);
        note.setText(R.string.native_re_pseudocode_note);
        note.setTextSize(10);
        note.setTextColor(MaterialColors.getColor(note, android.R.attr.textColorSecondary, 0xFF9E9E9E));
        note.setVisibility(View.GONE);
        root.addView(note);

        // AppCompat replaces custom-view LayoutParams during attachment. Bound
        // measurement instead, respecting the space left by the actions.
        ScrollView scroll = new ScrollView(dialogContext) {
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
                int minViewport = Math.min(dp(getResources().getDisplayMetrics().density, 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        TextView code = new TextView(dialogContext);
        code.setTextSize(11);
        code.setTypeface(Typeface.MONOSPACE);
        code.setTextIsSelectable(true);
        code.setTextColor(titleColor);
        code.setHorizontallyScrolling(true);
        code.setPadding(0, dp(density, 8), 0, dp(density, 8));
        HorizontalScrollView horizontal = new HorizontalScrollView(dialogContext);
        horizontal.addView(code, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.addView(horizontal, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout actions = new LinearLayout(dialogContext);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        actions.setPadding(0, dp(density, 4), 0, 0);
        if (openHex != null) actions.addView(action(dialogContext, activity.getString(R.string.native_re_hex), openHex));
        actions.addView(action(dialogContext, activity.getString(R.string.native_re_cfg),
                () -> detail.showCfg(activity, function, cfg)));
        if (openDisassembler != null) {
            actions.addView(action(dialogContext, activity.getString(R.string.native_re_disassembler), openDisassembler));
        }
        actions.addView(action(dialogContext, activity.getString(R.string.native_re_copy), () -> copy(activity, code.getText().toString())));
        HorizontalScrollView actionsScroll = new HorizontalScrollView(dialogContext);
        actionsScroll.setHorizontalScrollBarEnabled(false);
        actionsScroll.addView(actions, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(actionsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final String[] decompiled = {null};
        final boolean[] decompiling = {false};
        final MaterialButton decompileButton = decompileTab;
        Runnable selectDisasm = () -> {
            code.setText(disassembly);
            note.setVisibility(View.GONE);
            styleTab(dialogContext, disasmTab, true);
            styleTab(dialogContext, pseudoTab, false);
            if (decompileButton != null) styleTab(dialogContext, decompileButton, false);
        };
        Runnable selectPseudo = () -> {
            code.setText(pseudocode);
            note.setText(R.string.native_re_pseudocode_note);
            note.setVisibility(View.VISIBLE);
            styleTab(dialogContext, disasmTab, false);
            styleTab(dialogContext, pseudoTab, true);
            if (decompileButton != null) styleTab(dialogContext, decompileButton, false);
        };
        disasmTab.setOnClickListener(v -> selectDisasm.run());
        pseudoTab.setOnClickListener(v -> selectPseudo.run());
        if (decompileButton != null) {
            Runnable startDecompile = () -> {
                code.setText(decompiled[0] != null ? decompiled[0]
                        : activity.getString(R.string.native_re_decompiling));
                note.setText(activity.getString(R.string.native_re_decompile_note,
                        detail.decompilerVersion()));
                note.setVisibility(View.VISIBLE);
                styleTab(dialogContext, disasmTab, false);
                styleTab(dialogContext, pseudoTab, false);
                styleTab(dialogContext, decompileButton, true);
                if (decompiled[0] != null || decompiling[0]) return;
                decompiling[0] = true;
                final String label = function.displayName;
                final long address = function.address;
                AppExecutors.io().execute(() -> {
                    String text;
                    try {
                        text = detail.decompile(activity, elf, label, address);
                    } catch (Throwable t) {
                        text = activity.getString(R.string.native_re_decompile_failed,
                                Exceptions.briefMessage(t));
                    }
                    final String output = text;
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        decompiling[0] = false;
                        decompiled[0] = output;
                        code.setText(output);
                    });
                });
            };
            decompileButton.setOnClickListener(v -> startDecompile.run());
        }
        selectDisasm.run();

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setView(root)
                .setPositiveButton(R.string.native_re_close, null));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
    }

    private static MaterialButton tab(Context context, String text) {
        MaterialButton b = UiButtons.create(context, text, UiButtons.Variant.TEXT);
        b.setAllCaps(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(context.getResources().getDisplayMetrics().density, 4));
        b.setLayoutParams(lp);
        styleTab(context, b, false);
        return b;
    }

    private static void styleTab(Context context, MaterialButton button, boolean selected) {
        int color = MaterialColors.getColor(button,
                selected ? com.google.android.material.R.attr.colorPrimary
                        : android.R.attr.textColorSecondary,
                selected ? 0xFF22C55E : 0xFF9E9E9E);
        button.setTextColor(color);
        button.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
        button.setSelected(selected);
        AppFont.applyTo(button);
    }

    private static MaterialButton action(Context context, String text, Runnable run) {
        MaterialButton b = UiButtons.create(context, text, UiButtons.Variant.TEXT);
        b.setAllCaps(false);
        b.setOnClickListener(v -> run.run());
        return b;
    }

    private static void copy(Context context, String text) {
        if (TextUtils.isEmpty(text)) return;
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("MP Manager", text));
            feedback(context, R.string.copied);
        }
    }

    // Copy callers pass the hosting activity; route through MpFeedback
    // anchored at its bottom bar when present, and through its Context
    // overload otherwise.
    private static void feedback(Context context, @androidx.annotation.StringRes int messageRes) {
        Activity activity = asActivity(context);
        if (activity != null && !activity.isFinishing() && !activity.isDestroyed()) {
            MpFeedback.show(activity, activity.getString(messageRes),
                    activity.findViewById(R.id.bottomBar));
        } else {
            MpFeedback.show(context, context.getString(messageRes), null);
        }
    }

    private static Activity asActivity(Context context) {
        Context current = context;
        while (current instanceof android.content.ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return current instanceof Activity activity ? activity : null;
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static int dp(float density, int value) {
        return Math.round(value * density);
    }
}
