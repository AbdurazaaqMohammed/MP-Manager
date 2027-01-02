package io.github.abdu.ui.system.shell;

import android.content.res.ColorStateList;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import androidx.core.widget.ImageViewCompat;

import com.google.android.material.color.MaterialColors;

import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.util.Collections;
import java.util.List;

// CommandShellActivity input wiring, command box state and bookmarks. Bodies move verbatim from CommandShellActivity.
public final class CommandShellInputOps {

    private CommandShellInputOps() {
    }

    static void setupShellActions(CommandShellActivity host) {
        host.historyBtn.setOnClickListener(v -> CommandShellDialogOps.showHistoryDialog(host));
        host.bookmarksBtn.setOnClickListener(v -> CommandShellDialogOps.showBookmarksDialog(host));
        host.clearBtn.setOnClickListener(v -> DialogUtil.showHorizontal(BaseDialog.builder(host)
                .setTitle(R.string.clear_all)
                .setMessage(R.string.clear_all_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.yes, (d, w) -> CommandShellFilterOps.clearOutput(host))));
        host.copyAllBtn.setOnClickListener(v -> CommandShellFilterOps.copyAllOutput(host));
        host.searchBtn.setOnClickListener(v -> {
            host.searchCard.setVisibility(View.VISIBLE);
            host.searchWordEdit.requestFocus();
        });

        host.searchWordEdit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                CommandShellFilterOps.filterOutput(host, s != null ? s.toString().trim() : "");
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
                    CommandShellExtToolbarOps.refreshModifierButtons(host);
                    if (s != null && idx >= 0 && idx < s.length()) {
                        host.suppressingTextWatch = true;
                        s.delete(idx, idx + 1);
                        host.suppressingTextWatch = false;
                    }
                    if (seq != null) {
                        if ("\u0003".equals(seq) && host.isProcessRunning) {
                            CommandShellStdinOps.stopActiveProcess(host);
                        } else if ("\u0004".equals(seq) && host.isProcessRunning) {
                            CommandShellTermStdinOps.sendEofToStdin(host);
                        } else {
                            CommandShellTermStdinOps.sendRawSequence(host, seq);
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
                        CommandShellStdinOps.sendInteractiveInput(host, clean);
                    } else {
                        host.suppressingTextWatch = true;
                        host.commandEdit.setText(clean);
                        host.commandEdit.setSelection(clean.length());
                        host.suppressingTextWatch = false;
                        if (!clean.isEmpty()) CommandShellLaunchOps.executeCommand(host, clean);
                    }
                    return;
                }
                updateCommandBoxState(host, cmd);
            }
        });

        host.bookmarkStarBtn.setOnClickListener(v -> {
            String cmd = getEnteredCommand(host);
            if (!cmd.isEmpty()) {
                toggleBookmark(host, cmd);
            }
        });

        host.commandEdit.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                String cmd = getEnteredCommand(host);
                if (host.isProcessRunning) {
                    host.commandEdit.setText("");
                    CommandShellStdinOps.sendInteractiveInput(host, cmd);
                    return true;
                }
                if (!cmd.isEmpty()) {
                    CommandShellLaunchOps.executeCommand(host, cmd);
                    return true;
                }
            }
            return false;
        });

        host.sendBtn.setOnClickListener(v -> {
            String cmd = getEnteredCommand(host);
            if (host.isProcessRunning) {
                host.commandEdit.setText("");
                CommandShellStdinOps.sendInteractiveInput(host, cmd);
                return;
            }
            if (cmd.isEmpty()) {
                CommandShellDialogOps.showExamplesDialog(host);
            } else {
                CommandShellLaunchOps.executeCommand(host, cmd);
            }
        });

        host.stopBtn.setOnClickListener(v -> CommandShellStdinOps.stopActiveProcess(host));
    }

    static String getEnteredCommand(CommandShellActivity host) {
        return host.commandEdit.getText() != null ? host.commandEdit.getText().toString().trim() : "";
    }

    static void applySuggestedCommand(CommandShellActivity host, String cmd) {
        String clean = cmd.contains("<") ? cmd.split("<")[0].trim() : cmd;
        host.commandsRv.setVisibility(View.GONE);
        host.suggestionAdapter.setItems(Collections.emptyList());
        host.commandEdit.setText(clean);
        host.commandEdit.setSelection(clean.length());
        host.commandsRv.setVisibility(View.GONE);
    }

    static void toggleBookmark(CommandShellActivity host, String cmd) {
        if (host.bookmarkSet.contains(cmd)) {
            host.bookmarkSet.remove(cmd);
            CommandShellModeOps.feedback(host,  host.getString(R.string.bookmark_removed_message, cmd));
        } else {
            host.bookmarkSet.add(cmd);
            CommandShellModeOps.feedback(host,  host.getString(R.string.bookmark_added_message, cmd));
        }
        CommandShellStoreOps.saveBookmarks(host);
        updateCommandBoxState(host, host.commandEdit.getText() != null ? host.commandEdit.getText().toString() : "");
        updateQuickButtonsState(host);
    }

    static void updateQuickButtonsState(CommandShellActivity host) {
        host.bookmarksBtn.setEnabled(!host.bookmarkSet.isEmpty());
        host.historyBtn.setEnabled(!host.historyList.isEmpty());
        host.clearBtn.setEnabled(!host.outputLines.isEmpty());
        host.copyAllBtn.setEnabled(!host.outputLines.isEmpty());
        host.searchBtn.setEnabled(!host.outputLines.isEmpty());
        host.saveBtn.setVisibility(host.outputLines.isEmpty() ? View.GONE : View.VISIBLE);
        boolean showArrows = host.outputLines.size() > 25;
        host.topBtn.setVisibility(showArrows ? View.VISIBLE : View.GONE);
        host.bottomBtn.setVisibility(showArrows ? View.VISIBLE : View.GONE);
    }

    static void updateCommandBoxState(CommandShellActivity host, String text) {
        String trimmed = text.trim();
        host.stopBtn.setVisibility(host.isProcessRunning ? View.VISIBLE : View.GONE);
        host.commandLayout.setHint(host.getString(
                host.isProcessRunning ? R.string.command_input_hint : R.string.command_hint));

        if (host.isProcessRunning) {
            host.sendBtn.setIconResource(R.drawable.ic_send);
            host.sendBtn.setContentDescription(host.getString(R.string.command_input_hint));
            host.bookmarkStarBtn.setVisibility(View.GONE);
            host.commandsRv.setVisibility(View.GONE);
            return;
        }

        if (trimmed.isEmpty()) {
            host.sendBtn.setIconResource(R.drawable.ic_help);
            host.sendBtn.setContentDescription(host.getString(R.string.examples));
            host.bookmarkStarBtn.setVisibility(View.GONE);
            host.commandsRv.setVisibility(View.GONE);
        } else {
            host.sendBtn.setIconResource(R.drawable.ic_send);
            host.sendBtn.setContentDescription(host.getString(R.string.command_title));
            host.bookmarkStarBtn.setVisibility(View.VISIBLE);
            boolean isBookmarked = host.bookmarkSet.contains(trimmed);
            host.bookmarkStarBtn.setImageResource(isBookmarked ? R.drawable.ic_starred : R.drawable.ic_star);
            int primaryColor = MaterialColors.getColor(host, android.R.attr.colorPrimary, 0xFF00ADB5);
            ImageViewCompat.setImageTintList(host.bookmarkStarBtn, ColorStateList.valueOf(primaryColor));

            // Suggestions: only show while user is actively entering text and suggestions are not hidden
            List<CommandEntry> matches = ShellCommandsDb.searchCommands(trimmed);
            if (!matches.isEmpty()) {
                host.suggestionAdapter.setItems(matches);
                host.commandsRv.setVisibility(View.VISIBLE);
            } else {
                host.commandsRv.setVisibility(View.GONE);
            }
        }
    }
}
