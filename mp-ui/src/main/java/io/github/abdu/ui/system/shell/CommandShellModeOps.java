package io.github.abdu.ui.system.shell;

// CommandShellActivity feedback, mode label, mode dialog, density and word wrap. Bodies move verbatim from CommandShellActivity.

import android.content.Context;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.MPManager.R;

public final class CommandShellModeOps {

    private CommandShellModeOps() {}

    static void feedback(CommandShellActivity host, CharSequence message) {
        if (host.isFinishing() || host.isDestroyed()) return;
        MpFeedback.show(host, message, host.findViewById(R.id.bottomBar));
    }

    static void feedback(CommandShellActivity host, @androidx.annotation.StringRes int resId) {
        feedback(host, host.getString(resId));
    }

    static boolean isDhizukuChannelEnabled(CommandShellActivity host) {
        return UiPortsPrefs.appSettingsPrefs().isDhizukuChannelEnabled();
    }

    static String currentModeLabel(CommandShellActivity host) {
        boolean dhizukuGranted = isDhizukuChannelEnabled(host)
                && Boolean.TRUE.equals(PrivilegeManager.Dhizuku.peekGranted());
        if (Boolean.TRUE.equals(host.intentRunAsRoot)) {
            return "Root (su) [Run as root]";
        }
        if (Boolean.FALSE.equals(host.intentRunAsRoot)) {
            return dhizukuGranted ? "Dhizuku [Non-root]"
                    : (PrivilegeManager.Root.isShizukuMode(host)
                            && Boolean.TRUE.equals(PrivilegeManager.Shizuku.peekRunningCached())
                            ? "Shizuku (rish) [Non-root]" : "Standard (sh) [Non-root]");
        }
        if (Boolean.TRUE.equals(host.runAsRootOverride)) {
            return "Root (su) [Shell toggle]";
        }
        if (host.runAsRootOverride == null && PrivilegeManager.Root.isRootMode(host)) {
            return "Root (su)";
        }
        return dhizukuGranted ? "Dhizuku"
                : (PrivilegeManager.Root.isShizukuMode(host)
                        && Boolean.TRUE.equals(PrivilegeManager.Shizuku.peekRunningCached())
                        ? "Shizuku (rish)" : "Standard (sh)");
    }

    static String buildStatusMessage(CommandShellActivity host) {
        return host.getString(R.string.shell_mode_status, currentModeLabel(host)) + "\n\n" +
                "Root Available: " + PrivilegeManager.Root.peekRootAvailable(host) + "\n" +
                "Dhizuku Granted: " + PrivilegeManager.Dhizuku.peekGranted() + "\n" +
                "Shizuku Available: " + PrivilegeManager.Shizuku.peekRunningCached();
    }

    static void showModeDialog(CommandShellActivity host) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dialogContext = builder.getContext();

        int padH = dp(host, 24);
        int padTop = dp(host, 16);
        int padBottom = dp(host, 4);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padH, padTop, padH, padBottom);

        TextView statusTv = new TextView(dialogContext);
        statusTv.setText(buildStatusMessage(host));
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        container.addView(statusTv);

        MaterialSwitch rootSwitch = new MaterialSwitch(dialogContext);
        rootSwitch.setText(R.string.shell_run_as_root);
        rootSwitch.setChecked(Boolean.TRUE.equals(host.runAsRootOverride)
                || (host.runAsRootOverride == null && PrivilegeManager.Root.isRootMode(host)));
        LinearLayout.LayoutParams rootLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rootLp.topMargin = dp(host, 12);
        rootSwitch.setLayoutParams(rootLp);
        rootSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            host.runAsRootOverride = isChecked;
            host.prefs.edit().putBoolean(host.KEY_RUN_AS_ROOT, isChecked).apply();
            statusTv.setText(buildStatusMessage(host));
        });
        container.addView(rootSwitch);

        MaterialSwitch wrapSwitch = new MaterialSwitch(dialogContext);
        wrapSwitch.setText(R.string.word_wrap);
        wrapSwitch.setChecked(host.wordWrap);
        LinearLayout.LayoutParams switchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        switchLp.topMargin = dp(host, 12);
        wrapSwitch.setLayoutParams(switchLp);
        wrapSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            host.wordWrap = isChecked;
            host.prefs.edit().putBoolean(host.KEY_WORD_WRAP, host.wordWrap).apply();
            applyWordWrap(host);
        });
        container.addView(wrapSwitch);

        DialogUtil.showHorizontal(builder
                .setTitle(R.string.command_shell)
                .setView(container)
                .setPositiveButton(android.R.string.ok, null));
    }

    static int dp(CommandShellActivity host, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, host.getResources().getDisplayMetrics()));
    }

    static void applyWordWrap(CommandShellActivity host) {
        if (host.terminalOutputTv == null || host.outputHorizontalScroll == null) return;
        ViewGroup.LayoutParams lp = host.terminalOutputTv.getLayoutParams();
        if (host.wordWrap) {
            int viewportWidth = host.outputHorizontalScroll.getWidth()
                    - host.outputHorizontalScroll.getPaddingLeft()
                    - host.outputHorizontalScroll.getPaddingRight();
            if (viewportWidth > 0) {
                if (lp.width != viewportWidth) {
                    lp.width = viewportWidth;
                    host.terminalOutputTv.setLayoutParams(lp);
                }
                host.terminalOutputTv.setMaxWidth(viewportWidth);
            }
            host.terminalOutputTv.setHorizontallyScrolling(false);
            host.outputHorizontalScroll.setHorizontalScrollBarEnabled(false);
            host.outputHorizontalScroll.scrollTo(0, 0);
        } else {
            if (lp.width != ViewGroup.LayoutParams.WRAP_CONTENT) {
                lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                host.terminalOutputTv.setLayoutParams(lp);
            }
            host.terminalOutputTv.setMaxWidth(Integer.MAX_VALUE);
            host.terminalOutputTv.setHorizontallyScrolling(false);
            host.outputHorizontalScroll.setHorizontalScrollBarEnabled(true);
        }
        host.terminalOutputTv.requestLayout();
    }
}
