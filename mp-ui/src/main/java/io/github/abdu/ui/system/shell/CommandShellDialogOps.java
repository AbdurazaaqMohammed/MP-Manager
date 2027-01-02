package io.github.abdu.ui.system.shell;

// CommandShellActivity bookmarks, history, examples and list dialogs. Bodies move verbatim from CommandShellActivity.

import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class CommandShellDialogOps {

    private CommandShellDialogOps() {}

    static void showBookmarksDialog(CommandShellActivity host) {
        List<String> list = new ArrayList<>(host.bookmarkSet);
        Collections.sort(list);
        showListDialog(host, host.getString(R.string.bookmarks), R.drawable.ic_bookmarks, list, (cmd, delete) -> {
            if (delete) {
                host.bookmarkSet.remove(cmd);
                CommandShellStoreOps.saveBookmarks(host);
                CommandShellInputOps.updateQuickButtonsState(host);
                CommandShellInputOps.updateCommandBoxState(host, CommandShellInputOps.getEnteredCommand(host));
            } else {
                host.commandEdit.setText(cmd);
                host.commandEdit.setSelection(cmd.length());
            }
        });
    }

    static void showHistoryDialog(CommandShellActivity host) {
        List<String> list = new ArrayList<>(host.historyList);
        Collections.reverse(list);
        showListDialog(host, host.getString(R.string.history), R.drawable.ic_history, list, (cmd, delete) -> {
            if (delete) {
                host.historyList.remove(cmd);
                host.historyBrowseIdx = -1;
                CommandShellStoreOps.saveHistory(host);
                CommandShellInputOps.updateQuickButtonsState(host);
            } else {
                host.commandEdit.setText(cmd);
                host.commandEdit.setSelection(cmd.length());
            }
        });
    }


    static void showExamplesDialog(CommandShellActivity host) {
        List<CommandEntry> examples = ShellCommandsDb.getPopularExamples();
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        android.content.Context dialogContext = builder.getContext();
        View view = LayoutInflater.from(dialogContext).inflate(R.layout.layout_shell_list_dialog, null);
        TextView titleTv = view.findViewById(R.id.title);
        AppCompatImageButton iconIv = view.findViewById(R.id.icon);
        RecyclerView rv = view.findViewById(R.id.recycler_view);
        MaterialButton cancelBtn = view.findViewById(R.id.cancel);

        AppFont.applyTo(titleTv);
        titleTv.setText(R.string.examples);
        iconIv.setImageResource(R.drawable.ic_help);

        AlertDialog dialog = DialogUtil.showStyled(builder.setView(view));

        cancelBtn.setOnClickListener(v -> dialog.dismiss());
        rv.setLayoutManager(new LinearLayoutManager(dialogContext));
        CommandSuggestionAdapter adapter = new CommandSuggestionAdapter(cmd -> {
            CommandShellInputOps.applySuggestedCommand(host, cmd);
            dialog.dismiss();
        });
        adapter.setItems(examples);
        rv.setAdapter(adapter);

    }

    static void showListDialog(CommandShellActivity host, String title, int iconRes, List<String> items, CommandShellActivity.DialogItemCallback callback) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        android.content.Context dialogContext = builder.getContext();
        View view = LayoutInflater.from(dialogContext).inflate(R.layout.layout_shell_list_dialog, null);
        TextView titleTv = view.findViewById(R.id.title);
        AppCompatImageButton iconIv = view.findViewById(R.id.icon);
        RecyclerView rv = view.findViewById(R.id.recycler_view);
        MaterialButton cancelBtn = view.findViewById(R.id.cancel);

        AppFont.applyTo(titleTv);
        titleTv.setText(title);
        iconIv.setImageResource(iconRes);

        AlertDialog dialog = DialogUtil.showStyled(builder.setView(view));

        cancelBtn.setOnClickListener(v -> dialog.dismiss());
        rv.setLayoutManager(new LinearLayoutManager(dialogContext));

        ListDialogAdapter adapter = new ListDialogAdapter(items, new ListDialogAdapter.Listener() {
            @Override
            public void onSelect(String item) {
                callback.onAction(item, false);
                dialog.dismiss();
            }

            @Override
            public void onDelete(String item) {
                callback.onAction(item, true);
                dialog.dismiss();
            }
        });
        rv.setAdapter(adapter);
    }
}
