// CommandShellActivity extended terminal toolbar, font and key handling. Bodies move verbatim from CommandShellActivity.
package io.github.abdu.ui.system.shell;

import android.text.Editable;
import android.view.View;
import android.view.ViewGroup;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;

import java.io.File;

import io.github.abdu.domain.tools.shell.TerminalKey;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.MPManager.R;

public final class CommandShellExtToolbarOps {
    private CommandShellExtToolbarOps() {}

    public static void setupExtendedTerminalToolbar(CommandShellActivity host) {
        host.exitBadgeView = host.findViewById(R.id.shell_exit_badge);
        host.terminalFontSp = host.shellCommandPort.clampFontSizeSp(
                host.prefs.getFloat("terminal_font_sp", host.shellCommandPort.defaultTerminalFontSp()));
        if (host.terminalOutputTv != null) {
            host.terminalOutputTv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, host.terminalFontSp);
        }

        View fontDown = host.findViewById(R.id.shell_font_down);
        if (fontDown != null) {
            fontDown.setOnClickListener(v -> adjustTerminalFont(host, -1f));
        }
        View fontUp = host.findViewById(R.id.shell_font_up);
        if (fontUp != null) {
            fontUp.setOnClickListener(v -> adjustTerminalFont(host, 1f));
        }
        View tmpBtn = host.findViewById(R.id.shell_btn_tmp);
        if (tmpBtn != null) {
            tmpBtn.setOnClickListener(v -> {
                final String tmpDir = host.shellCommandPort.localTmpDirectory();
                if (tmpDir.equals(host.currentDirectoryPath)) {
                    host.currentDirectoryPath = "/sdcard";
                    if (host.isProcessRunning) {
                        CommandShellStdinOps.sendInteractiveInput(host, "cd /sdcard");
                    } else {
                        host.commandEdit.setText("cd /sdcard && ls -la");
                        host.commandEdit.setSelection(host.commandEdit.getText().length());
                    }
                    return;
                }
                AppExecutors.io().execute(() -> {
                    boolean privileged = PrivilegeManager.active(host) != PrivilegeManager.Backend.NONE;
                    boolean readable = new File(tmpDir).canRead();
                    AppExecutors.runOnUiIfAlive(host, () -> {
                        if (!privileged && !readable) {
                            CommandShellModeOps.feedback(host, R.string.shell_tmp_requires_privilege);
                            return;
                        }
                        host.currentDirectoryPath = tmpDir;
                        if (host.isProcessRunning) {
                            CommandShellStdinOps.sendInteractiveInput(host, "cd " + tmpDir);
                        } else {
                            host.commandEdit.setText("cd " + tmpDir + " && ls -la");
                            host.commandEdit.setSelection(host.commandEdit.getText().length());
                        }
                    });
                });
            });
        }
        View termuxBtn = host.findViewById(R.id.shell_btn_termux);
        if (termuxBtn != null) {
            termuxBtn.setOnClickListener(v -> CommandShellTermuxOps.openTermuxWithCommand(host));
        }

        android.widget.LinearLayout keyStrip = host.findViewById(R.id.shell_extended_keys);
        if (keyStrip == null) return;
        Object[][] keySpecs = {
                {"Esc", TerminalKey.ESC},
                {"Tab", TerminalKey.TAB},
                {"Ctrl", TerminalKey.CTRL},
                {"Alt", TerminalKey.ALT},
                {"↑", TerminalKey.UP},
                {"↓", TerminalKey.DOWN},
                {"←", TerminalKey.LEFT},
                {"→", TerminalKey.RIGHT},
                {"PgUp", TerminalKey.PGUP},
                {"PgDn", TerminalKey.PGDN},
                {"Home", TerminalKey.HOME},
                {"End", TerminalKey.END}
        };
        for (Object[] spec : keySpecs) {
            String label = (String) spec[0];
            TerminalKey key = (TerminalKey) spec[1];
            MaterialButton btn = UiButtons.create(host, label, UiButtons.Variant.OUTLINED);
            btn.setTextSize(11f);
            btn.setAllCaps(false);
            btn.setMinWidth(0);
            btn.setMinimumWidth(0);
            int padH = (int) android.util.TypedValue.applyDimension(
                    android.util.TypedValue.COMPLEX_UNIT_DIP, 10, host.getResources().getDisplayMetrics());
            btn.setPadding(padH, 0, padH, 0);
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    (int) android.util.TypedValue.applyDimension(
                            android.util.TypedValue.COMPLEX_UNIT_DIP, 34, host.getResources().getDisplayMetrics()));
            lp.setMarginEnd((int) android.util.TypedValue.applyDimension(
                    android.util.TypedValue.COMPLEX_UNIT_DIP, 4, host.getResources().getDisplayMetrics()));
            btn.setLayoutParams(lp);
            if (key == TerminalKey.CTRL) host.ctrlKeyBtn = btn;
            if (key == TerminalKey.ALT) host.altKeyBtn = btn;
            btn.setOnClickListener(v -> handleExtendedKey(host, key));
            keyStrip.addView(btn);
        }
        refreshModifierButtons(host);
    }

    public static void adjustTerminalFont(CommandShellActivity host, float deltaSp) {
        host.terminalFontSp = host.shellCommandPort.clampFontSizeSp(host.terminalFontSp + deltaSp);
        host.prefs.edit().putFloat("terminal_font_sp", host.terminalFontSp).apply();
        if (host.terminalOutputTv != null) {
            host.terminalOutputTv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, host.terminalFontSp);
        }
    }

    public static void refreshModifierButtons(CommandShellActivity host) {
        int activeBg = MaterialColors.getColor(host, com.google.android.material.R.attr.colorPrimaryContainer, 0xFF335588);
        int normalBg = MaterialColors.getColor(host, com.google.android.material.R.attr.colorSurface, 0x00000000);
        if (host.ctrlKeyBtn != null) {
            host.ctrlKeyBtn.setBackgroundColor(host.ctrlSticky ? activeBg : normalBg);
        }
        if (host.altKeyBtn != null) {
            host.altKeyBtn.setBackgroundColor(host.altSticky ? activeBg : normalBg);
        }
    }

    public static void handleExtendedKey(CommandShellActivity host, TerminalKey key) {
        if (key == TerminalKey.CTRL) {
            host.ctrlSticky = !host.ctrlSticky;
            refreshModifierButtons(host);
            return;
        }
        if (key == TerminalKey.ALT) {
            host.altSticky = !host.altSticky;
            refreshModifierButtons(host);
            return;
        }
        if (host.isProcessRunning) {
            String seq = host.shellCommandPort.escapeSequenceFor(key, host.ctrlSticky, host.altSticky);
            host.ctrlSticky = false;
            host.altSticky = false;
            refreshModifierButtons(host);
            if ("\u0003".equals(seq)) {
                CommandShellStdinOps.stopActiveProcess(host);
            } else if ("\u0004".equals(seq)) {
                CommandShellTermStdinOps.sendEofToStdin(host);
            } else {
                CommandShellTermStdinOps.sendRawSequence(host, seq);
            }
            return;
        }
        Editable editable = host.commandEdit.getText();
        int pos = Math.max(0, host.commandEdit.getSelectionStart());
        switch (key) {
            case ESC:
                host.ctrlSticky = false;
                host.altSticky = false;
                refreshModifierButtons(host);
                break;
            case TAB:
                if (editable != null) editable.insert(pos, "\t");
                break;
            case UP:
                if (!host.historyList.isEmpty()) {
                    if (host.historyBrowseIdx < 0 || host.historyBrowseIdx >= host.historyList.size()) {
                        host.historyBrowseIdx = host.historyList.size() - 1;
                    } else if (host.historyBrowseIdx > 0) {
                        host.historyBrowseIdx--;
                    }
                    String h = host.historyList.get(host.historyBrowseIdx);
                    host.commandEdit.setText(h);
                    host.commandEdit.setSelection(h.length());
                }
                break;
            case DOWN:
                if (!host.historyList.isEmpty() && host.historyBrowseIdx >= 0 && host.historyBrowseIdx < host.historyList.size() - 1) {
                    host.historyBrowseIdx++;
                    String h = host.historyList.get(host.historyBrowseIdx);
                    host.commandEdit.setText(h);
                    host.commandEdit.setSelection(h.length());
                } else {
                    host.historyBrowseIdx = -1;
                    host.commandEdit.setText("");
                }
                break;
            case LEFT:
                if (pos > 0) host.commandEdit.setSelection(pos - 1);
                break;
            case RIGHT:
                if (editable != null && pos < editable.length()) host.commandEdit.setSelection(pos + 1);
                break;
            case HOME:
                host.commandEdit.setSelection(0);
                break;
            case END:
                if (editable != null) host.commandEdit.setSelection(editable.length());
                break;
            case PGUP:
                CommandShellScrollOps.scrollOutputByPage(host, -1);
                break;
            case PGDN:
                CommandShellScrollOps.scrollOutputByPage(host, 1);
                break;
            default:
                break;
        }
    }
}
