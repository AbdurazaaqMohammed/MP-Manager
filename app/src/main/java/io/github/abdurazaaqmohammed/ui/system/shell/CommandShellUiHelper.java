package io.github.abdurazaaqmohammed.ui.system.shell;

import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;

import com.google.android.material.button.MaterialButton;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.tools.shell.TerminalKey;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * UI wiring helpers extracted from {@link CommandShellActivity}.
 * Keeps shell action listeners and the extended terminal toolbar setup
 * out of the activity body. Behavior is unchanged.
 */
final class CommandShellUiHelper {

    private CommandShellUiHelper() {}

    static void setupShellActions(final CommandShellActivity host) {
        host.historyBtn.setOnClickListener(v -> host.showHistoryDialog());
        host.bookmarksBtn.setOnClickListener(v -> host.showBookmarksDialog());
        host.clearBtn.setOnClickListener(v -> DialogUtil.showHorizontal(BaseDialog.builder(host)
                .setTitle(R.string.clear_all)
                .setMessage(R.string.clear_all_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.yes, (d, w) -> host.clearOutput())));
        host.copyAllBtn.setOnClickListener(v -> host.copyAllOutput());
        host.searchBtn.setOnClickListener(v -> {
            host.searchCard.setVisibility(View.VISIBLE);
            host.searchWordEdit.requestFocus();
        });

        host.searchWordEdit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                host.filterOutput(s != null ? s.toString().trim() : "");
            }
        });

        host.clearCommandBtn.setOnClickListener(v -> {
            host.commandEdit.setText("");
            host.commandEdit.requestFocus();
        });

        host.commandEdit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!host.suppressingTextWatch && host.isProcessRunning && (host.ctrlSticky || host.altSticky) && count == 1 && before == 0) {
                    host.modInsertStart = start;
                    host.modInsertChar = s.charAt(start);
                } else {
                    host.modInsertStart = -1;
                }
            }
            @Override
            public void afterTextChanged(Editable s) {
                if (host.suppressingTextWatch) return;
                String cmd = s != null ? s.toString() : "";
                if (host.modInsertStart >= 0 && host.isProcessRunning && (host.ctrlSticky || host.altSticky)) {
                    int idx = host.modInsertStart;
                    char ch = host.modInsertChar;
                    host.modInsertStart = -1;
                    String seq = host.shellCommandPort.applyModifiers(ch, host.ctrlSticky, host.altSticky);
                    host.ctrlSticky = false;
                    host.altSticky = false;
                    host.refreshModifierButtons();
                    if (s != null && idx >= 0 && idx < s.length()) {
                        host.suppressingTextWatch = true;
                        s.delete(idx, idx + 1);
                        host.suppressingTextWatch = false;
                    }
                    if (seq != null) {
                        if ("\u0003".equals(seq) && host.isProcessRunning) {
                            host.stopActiveProcess();
                        } else if ("\u0004".equals(seq) && host.isProcessRunning) {
                            host.sendEofToStdin();
                        } else {
                            host.sendRawSequence(seq);
                        }
                    }
                    return;
                }
                if (cmd.contains("\n") || cmd.contains("\r")) {
                    String clean = cmd.replace("\r", "").replace("\n", "").trim();
                    if (host.isProcessRunning) {
                        host.suppressingTextWatch = true;
                        host.commandEdit.setText("");
                        host.suppressingTextWatch = false;
                        host.sendInteractiveInput(clean);
                    } else {
                        host.suppressingTextWatch = true;
                        host.commandEdit.setText(clean);
                        host.commandEdit.setSelection(clean.length());
                        host.suppressingTextWatch = false;
                        if (!clean.isEmpty()) host.executeCommand(clean);
                    }
                    return;
                }
                host.updateCommandBoxState(cmd);
            }
        });

        host.bookmarkStarBtn.setOnClickListener(v -> {
            String cmd = host.getEnteredCommand();
            if (!cmd.isEmpty()) {
                host.toggleBookmark(cmd);
            }
        });

        host.commandEdit.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                String cmd = host.getEnteredCommand();
                if (host.isProcessRunning) {
                    host.commandEdit.setText("");
                    host.sendInteractiveInput(cmd);
                    return true;
                }
                if (!cmd.isEmpty()) {
                    host.executeCommand(cmd);
                    return true;
                }
            }
            return false;
        });

        host.sendBtn.setOnClickListener(v -> {
            String cmd = host.getEnteredCommand();
            if (host.isProcessRunning) {
                host.commandEdit.setText("");
                host.sendInteractiveInput(cmd);
                return;
            }
            if (cmd.isEmpty()) {
                host.showExamplesDialog();
            } else {
                host.executeCommand(cmd);
            }
        });

        host.stopBtn.setOnClickListener(v -> host.stopActiveProcess());
    }

    static void setupExtendedTerminalToolbar(final CommandShellActivity host) {
        host.exitBadgeView = host.findViewById(R.id.shell_exit_badge);
        host.terminalFontSp = host.shellCommandPort.clampFontSizeSp(
                host.prefs.getFloat("terminal_font_sp", host.shellCommandPort.defaultTerminalFontSp()));
        if (host.terminalOutputTv != null) {
            host.terminalOutputTv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, host.terminalFontSp);
        }

        View fontDown = host.findViewById(R.id.shell_font_down);
        if (fontDown != null) {
            fontDown.setOnClickListener(v -> host.adjustTerminalFont(-1f));
        }
        View fontUp = host.findViewById(R.id.shell_font_up);
        if (fontUp != null) {
            fontUp.setOnClickListener(v -> host.adjustTerminalFont(1f));
        }
        View tmpBtn = host.findViewById(R.id.shell_btn_tmp);
        if (tmpBtn != null) {
            tmpBtn.setOnClickListener(v -> {
                final String tmpDir = host.shellCommandPort.localTmpDirectory();
                if (tmpDir.equals(host.currentDirectoryPath)) {
                    host.currentDirectoryPath = "/sdcard";
                    if (host.isProcessRunning) {
                        host.sendInteractiveInput("cd /sdcard");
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
                            host.feedback(R.string.shell_tmp_requires_privilege);
                            return;
                        }
                        host.currentDirectoryPath = tmpDir;
                        if (host.isProcessRunning) {
                            host.sendInteractiveInput("cd " + tmpDir);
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
            termuxBtn.setOnClickListener(v -> host.openTermuxWithCommand());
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
            MaterialButton btn = new MaterialButton(host, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btn.setText(label);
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
            btn.setOnClickListener(v -> host.handleExtendedKey(key));
            keyStrip.addView(btn);
        }
        host.refreshModifierButtons();
    }
}
