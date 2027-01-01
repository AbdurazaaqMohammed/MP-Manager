package io.github.abdurazaaqmohammed.ui.main;

import android.content.Context;
import android.os.Environment;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.HashSet;
import java.util.Set;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.apk.ApkManifestEditor;
import io.github.abdurazaaqmohammed.ui.apk.ApkToolsHandler;
import io.github.abdurazaaqmohammed.ui.files.ChecksumDialogs;
import io.github.abdurazaaqmohammed.ui.files.EntryDialogConfirmHelper;
import io.github.abdurazaaqmohammed.ui.main.FileIconLoader;
import io.github.abdurazaaqmohammed.ui.files.FileMenuOrder;
import io.github.abdurazaaqmohammed.ui.main.FileRowStyle;
import io.github.abdurazaaqmohammed.ui.files.FileOpener;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.domain.network.common.RemotePath;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.views.FileNameTextView;
import io.github.abdurazaaqmohammed.util.text.FileSize;

public final class RemoteFilesArrayAdapter extends RecyclerView.Adapter<RemoteFilesArrayAdapter.Holder> {
    private static final int VIEW_TYPE = 0x4e4554;
    private final MainActivity activity;
    private final boolean pane1;
    public final RemoteFile folder;
    public final RemoteFile[] files;
    private final FileRowStyle rowStyle;
    private final FileIconLoader icons;

    public RemoteFilesArrayAdapter(MainActivity activity, RemoteFile folder, RemoteFile[] files, boolean pane1) {
        this.activity = activity;
        this.folder = folder;
        this.files = files;
        this.pane1 = pane1;
        rowStyle = new FileRowStyle(activity);
        icons = new FileIconLoader(activity, false, true);
    }

    public void reloadDisplayPrefs() {
        rowStyle.reload();
        icons.reloadDisplayPrefs();
        notifyDataSetChanged();
    }

    public void goUp() {
        RemoteFile parent = folder.getParentFile();
        if (parent != null) activity.loadFolderInPane(parent, pane1, true);
        else activity.loadFolderInPane(Environment.getExternalStorageDirectory(), pane1, true);
    }

    /**
     * Binds one remote-pane file row. Both pane adapters inflate the same
     * list_file layout. The shared icon, name, metadata and badge bind lives
     * here once. Callers pass primitives. This keeps FTPFileWrapper and
     * RemoteFile decoupled from each other.
     */
    public static void bindRemoteFileRow(FileRowStyle rowStyle, FileIconLoader icons,
            View row, TextView nameView, ImageView iconView, TextView dateView, ImageView badge,
            String name, boolean directory, long length, long modified, boolean up) {
        rowStyle.apply(row, nameView, iconView);
        badge.setVisibility(View.GONE);
        badge.setImageDrawable(null);
        badge.setTag(null);
        FileNameTextView.setFileName(nameView, name, up || directory);
        icons.setupMetadataView(name, directory, length, modified, up, iconView, dateView);
        float alpha = !up && name.startsWith(".") ? 0.55f : 1f;
        nameView.setAlpha(alpha);
        iconView.setAlpha(alpha);
    }

    @Override public int getItemCount() { return files.length + 1; }
    @Override public int getItemViewType(int position) { return VIEW_TYPE; }
    public static final class Holder extends RecyclerView.ViewHolder {
        final TextView name, detail;
        final ImageView icon, badge;
        Holder(View view) {
            super(view);
            name = view.findViewById(R.id.fileName);
            detail = view.findViewById(R.id.fileDate);
            icon = view.findViewById(R.id.fileIcon);
            badge = view.findViewById(R.id.appBadge);
        }
    }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        return new Holder(LayoutInflater.from(activity).inflate(R.layout.list_file, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        if (position == 0) {
            bindRemoteFileRow(rowStyle, icons, holder.itemView, holder.name, holder.icon,
                    holder.detail, holder.badge, "..", true, 0, 0, true);
            holder.itemView.setOnClickListener(v -> { activity.paneStateOps.setCurrentPane(pane1 ? 1 : 2); goUp(); });
            holder.itemView.setOnLongClickListener(null);
            return;
        }
        RemoteFile file = files[position - 1];
        bindRemoteFileRow(rowStyle, icons, holder.itemView, holder.name, holder.icon,
                holder.detail, holder.badge, file.getName(), file.isDirectory(),
                file.length(), file.lastModified(), false);
        holder.itemView.setOnClickListener(v -> {
            activity.paneStateOps.setCurrentPane(pane1 ? 1 : 2);
            if (file.isDirectory()) activity.loadFolderInPane(file, pane1, true);
            else activity.getNetwork().open(file, opened -> openLocal(opened, file.getName()));
        });
        holder.itemView.setOnLongClickListener(v -> {
            activity.paneStateOps.setCurrentPane(pane1 ? 1 : 2);
            Set<String> disabled = new HashSet<>();
            if (!activity.getNetwork().canCopyOut(file, pane1)) {
                disabled.add(FileMenuOrder.COPY);
                disabled.add(FileMenuOrder.MOVE);
            }
            NetworkFileMenu.show(activity, file.getName(), pane1, disabled, action -> {
                switch (action) {
                    case FileMenuOrder.COPY -> activity.getNetwork().copyOut(file, pane1, false);
                    case FileMenuOrder.MOVE -> activity.getNetwork().copyOut(file, pane1, true);
                    case FileMenuOrder.RENAME -> rename(file);
                    case FileMenuOrder.DELETE -> EntryDialogConfirmHelper.confirmDelete(activity.dialogUtil.getDialogBuilder(),
                            activity.getString(R.string.delete_confirm, file.getName()),
                            activity.getString(R.string.network_recursive_delete),
                            android.R.string.ok, () -> activity.getNetwork().runOperation(
                                    activity.getString(R.string.delete), () -> file.connection.client.delete(file.entry.path, file.isDirectory()),
                                    activity::refreshAllPanes));
                    case FileMenuOrder.PROPERTIES -> activity.dialogUtil.getDialogBuilder().setTitle(R.string.properties)
                            .setMessage(file.displayPath() + "\n" + (file.isDirectory() ? activity.getString(R.string.folder)
                                    : FileSize.getHumanReadableFileSize(file.length())))
                            .setPositiveButton(android.R.string.ok, null).show();
                }
            });
            return true;
        });
    }

    private void rename(RemoteFile file) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        TextInputLayout nameField = MpFields.outlinedText(
                dialogContext, dialogContext.getString(R.string.name), null, false);
        EditText name = nameField.getEditText();
        name.setSingleLine(true);
        name.setText(file.getName());
        DialogUtil.showStyled(builder.setTitle(R.string.rename)
                .setView(nameField).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> activity.getNetwork().runOperation(activity.getString(R.string.rename),
                        () -> file.connection.client.rename(file.entry.path, RemotePath.child(folder.entry.path, name.getText().toString())),
                        activity::refreshAllPanes)));
    }

    private void openLocal(File file, String name) {
        ApkManifestEditor manifest = new ApkManifestEditor(activity, activity.dialogUtil, activity.uiHelper);
        ApkToolsHandler tools = new ApkToolsHandler(activity, activity.dialogUtil, activity.uiHelper, pane1, manifest);
        new FileOpener(activity, activity.dialogUtil, pane1, tools,
                new ChecksumDialogs(activity, activity.dialogUtil), null).handleFileClick(file, name);
    }
}
