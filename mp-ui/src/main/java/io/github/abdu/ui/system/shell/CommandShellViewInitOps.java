package io.github.abdu.ui.system.shell;

import android.view.View;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.tabs.TabLayout;

import io.github.abdurazaaqmohammed.MPManager.R;

// CommandShellActivity view lookup, wiring and tab switching. Bodies move verbatim from CommandShellActivity.
public final class CommandShellViewInitOps {

    private CommandShellViewInitOps() {
    }

    static void initViews(CommandShellActivity host) {
        host.findViewById(R.id.shell_back_btn).setOnClickListener(v -> host.finish());
        host.findViewById(R.id.settings_button).setOnClickListener(v -> CommandShellModeOps.showModeDialog(host));

        host.tabLayout = host.findViewById(R.id.tab_layout);
        host.shellTabView = host.findViewById(R.id.shell_tab_view);
        host.filesTabView = host.findViewById(R.id.files_tab_view);

        host.historyBtn = host.findViewById(R.id.history);
        host.bookmarksBtn = host.findViewById(R.id.bookmarks);
        host.clearBtn = host.findViewById(R.id.clear);
        host.copyAllBtn = host.findViewById(R.id.copy_all);
        host.searchBtn = host.findViewById(R.id.search);

        host.searchCard = host.findViewById(R.id.search_card);
        host.searchWordEdit = host.findViewById(R.id.search_word);

        host.commandLayout = host.findViewById(R.id.shell_command_layout);
        host.commandEdit = host.findViewById(R.id.shell_command);
        host.clearCommandBtn = host.findViewById(R.id.clear_command);
        host.bookmarkStarBtn = host.findViewById(R.id.bookmark);
        host.sendBtn = host.findViewById(R.id.send);
        host.stopBtn = host.findViewById(R.id.stop_process);

        host.commandsRv = host.findViewById(R.id.recycler_view_commands);
        host.commandsRv.setLayoutManager(new LinearLayoutManager(host));
        host.suggestionAdapter = new CommandSuggestionAdapter(cmd -> CommandShellInputOps.applySuggestedCommand(host, cmd));
        host.commandsRv.setAdapter(host.suggestionAdapter);

        host.outputVerticalScroll = host.findViewById(R.id.output_vertical_scroll);
        host.outputHorizontalScroll = host.findViewById(R.id.output_horizontal_scroll);
        host.terminalOutputTv = host.findViewById(R.id.terminal_output_tv);
        host.outputVerticalScroll.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener)
                (v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
                    if (host.programmaticScroll) return;
                    if (CommandShellScrollOps.isOutputNearBottom(host)) {
                        host.autoFollowOutput = true;
                    } else if (scrollY < oldScrollY) {
                        host.autoFollowOutput = false;
                    }
                });
        host.outputHorizontalScroll.addOnLayoutChangeListener((v, left, top, right, bottom,
                                                        oldLeft, oldTop, oldRight, oldBottom) -> {
            if (host.wordWrap && (right - left) != (oldRight - oldLeft)) {
                host.outputHorizontalScroll.post(() -> CommandShellModeOps.applyWordWrap(host));
            }
        });
        host.terminalOutputTv.addOnLayoutChangeListener((v, left, top, right, bottom,
                                                    oldLeft, oldTop, oldRight, oldBottom) -> {
            if (host.autoFollowOutput && bottom != oldBottom) {
                CommandShellScrollOps.scrollOutputToBottomImmediate(host);
            }
        });
        host.outputVerticalScroll.addOnLayoutChangeListener((v, left, top, right, bottom,
                                                        oldLeft, oldTop, oldRight, oldBottom) -> {
            if (host.autoFollowOutput && (bottom - top) != (oldBottom - oldTop)) {
                CommandShellScrollOps.scrollOutputToBottomImmediate(host);
            }
        });
        CommandShellModeOps.applyWordWrap(host);

        host.topBtn = host.findViewById(R.id.top);
        host.bottomBtn = host.findViewById(R.id.bottom);
        host.saveBtn = host.findViewById(R.id.save_button);

        host.topBtn.setOnClickListener(v -> {
            host.autoFollowOutput = false;
            CommandShellScrollOps.scrollOutputToTop(host);
        });
        host.bottomBtn.setOnClickListener(v -> {
            host.autoFollowOutput = true;
            CommandShellScrollOps.scrollOutputToBottomImmediate(host);
        });
        host.saveBtn.setOnClickListener(v -> CommandShellOutputOps.saveOutputLog(host));

        CommandShellInputOps.updateQuickButtonsState(host);
    }

    static void setupTabs(CommandShellActivity host) {
        TabLayout.Tab shellTab = host.tabLayout.newTab().setText(R.string.tab_shell);
        TabLayout.Tab filesTab = host.tabLayout.newTab().setText(R.string.tab_files);
        host.tabLayout.addTab(shellTab);
        host.tabLayout.addTab(filesTab);

        host.tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                if (tab.getPosition() == 0) {
                    host.shellTabView.setVisibility(View.VISIBLE);
                    host.filesTabView.setVisibility(View.GONE);
                } else {
                    host.shellTabView.setVisibility(View.GONE);
                    host.filesTabView.setVisibility(View.VISIBLE);
                    CommandShellFilesOps.loadDirectory(host, host.currentDirectoryPath);
                }
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
    }
}
