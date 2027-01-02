package io.github.abdu.ui.files;

import androidx.appcompat.app.AlertDialog;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.domain.files.FileTypes;
import io.github.abdu.feature.files.FileEncryptionTool;
import io.github.abdu.feature.files.FileToolsActions;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.main.FilePropertiesDialog;
import io.github.abdu.util.Exceptions;
import io.github.abdu.util.archive.ArchiveBrowseUtil;
import io.github.abdu.util.archive.ArchiveUtil;
import io.github.abdu.util.archive.SplitArchiveUtil;
import io.github.abdu.util.misc.AppExecutors;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

// MainFilesArrayAdapter file-tools sheet building and dispatch. Bodies move verbatim from MainFilesArrayAdapter.
public final class MainFilesToolsOps {
    private MainFilesToolsOps() {}

    /** MT Tools sheet for the current row/multi-selection. */
    public static void showFileTools(MainFilesArrayAdapter host, MainFilesArrayAdapter.RowMenuState s) {
        if (host.isInZip) return;
        List<File> files = s.pluginFiles;
        File one = files.size() == 1 ? files.get(0) : null;
        boolean allRegular = !files.isEmpty();
        for (File candidate : files) {
            if (!candidate.isFile() || !FileTypes.isPlainLocal(candidate)) {
                allRegular = false;
                break;
            }
        }
        boolean splittable = one != null && FileTypes.isPlainLocal(one)
                && ((one.isFile() && one.length() > 0) || one.isDirectory());
        // Merge streams two or more same-type split archive parts from the same series.
        boolean mergeable = allRegular && files.size() >= 2 && SplitArchiveUtil.areMergeableParts(files);
        boolean allEncrypted = allRegular;
        if (allEncrypted) {
            for (File candidate : files) {
                if (!FileEncryptionTool.looksEncrypted(candidate)) {
                    allEncrypted = false;
                    break;
                }
            }
        }
        boolean twoSiblings = files.size() == 2 && allRegular && sameParent(host, files.get(0), files.get(1));
        File folder = host.context.paneFolder(host.pane1);
        boolean archiveExportable = (host.isInZip && host.currentZipPath != null && new File(host.currentZipPath).isFile())
                || (one != null && one.isFile() && FileTypes.isPlainLocal(one)
                    && (ArchiveUtil.isSupportedArchive(one.getName()) || ArchiveBrowseUtil.isBrowsable(one)));
        boolean exportable = archiveExportable
                || (folder != null && folder.isDirectory()
                    && FileTypes.isPlainLocal(folder) && host.values.length > 1);
        boolean extractable = one != null && !one.isDirectory()
                && (ArchiveUtil.isSupportedArchive(one.getName())
                    || ArchiveBrowseUtil.isBrowsable(one)
                    || ArchiveUtil.isMiuiOrAndroidBackup(one));
        boolean symlinkable = one != null
                && FilePropertiesDialog.canCreateSymlinkForTarget(host.context, one, host.pane1, s.multi, false);

        List<FileToolsDialog.Tool> tools = new ArrayList<>();
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.SPLIT,
                host.context.getString(R.string.split_file), R.drawable.call_split_24px, splittable));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.MERGE,
                host.context.getString(R.string.merge_split_files), R.drawable.baseline_compress_24, mergeable));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.ENCRYPT,
                host.context.getString(R.string.encrypt_file), R.drawable.lock_24px, allRegular));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.DECRYPT,
                host.context.getString(R.string.decrypt_file), R.drawable.lock_open_24px, allEncrypted));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.SWAP_NAMES,
                host.context.getString(R.string.swap_file_names), R.drawable.baseline_swap_horiz_24, twoSiblings));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.SYMLINK,
                host.context.getString(R.string.symlink), R.drawable.ic_link_24, symlinkable));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.SHORTCUT,
                host.context.getString(R.string.create_file_shortcut), R.drawable.add_24px, one != null));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.EXPORT_LIST,
                host.context.getString(R.string.export_file_list), R.drawable.baseline_insert_drive_file_24, exportable));

        tools.add(FileToolsDialog.Tool.section(host.context.getString(R.string.file_tools_more)));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.CHECKSUMS,
                host.context.getString(R.string.file_tools_checksums), R.drawable.tag_24px, allRegular));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.COMPARE_TEXT,
                host.context.getString(R.string.file_tools_compare), R.drawable.baseline_swap_horiz_24, twoSiblings));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.EXTRACT,
                host.context.getString(R.string.file_tools_extract), R.drawable.baseline_compress_24, extractable));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.PROPERTIES,
                host.context.getString(R.string.properties), R.drawable.baseline_info_24, true));
        tools.add(FileToolsDialog.Tool.item(FileToolsDialog.BOOKMARK,
                host.context.getString(R.string.bookmark), R.drawable.baseline_bookmark_24, one != null));

        FileToolsDialog.show(host.context, tools, toolId -> dispatchToolAction(host, s, toolId));
    }

    public static void dispatchToolAction(MainFilesArrayAdapter host, MainFilesArrayAdapter.RowMenuState s, String toolId) {
        List<File> files = s.pluginFiles;
        if (toolId == null || files.isEmpty()) return;
        switch (toolId) {
            case FileToolsDialog.SPLIT:
                if (files.size() == 1) SplitDialog.showSplit(host.context, files.get(0));
                break;
            case FileToolsDialog.MERGE:
                if (files.size() >= 2) SplitDialog.showMerge(host.context, files);
                break;
            case FileToolsDialog.ENCRYPT:
                FileEncryptionDialog.showEncrypt(host.context, files, () -> reloadAfterToolChange(host));
                break;
            case FileToolsDialog.DECRYPT:
                FileEncryptionDialog.showDecrypt(host.context, files, () -> reloadAfterToolChange(host));
                break;
            case FileToolsDialog.SWAP_NAMES: {
                if (files.size() != 2) return;
                File first = files.get(0);
                File second = files.get(1);
                AppExecutors.io().execute(() -> {
                    try {
                        FileToolsActions.swapFileNames(first, second);
                        AppExecutors.runOnUiIfAlive(host.context, () -> {
                            MainFilesMultiSelectOps.clearSelection(host);
                            reloadAfterToolChange(host);
                            MainFilesAdapterFeedbackOps.feedback(host,  R.string.swap_names_done);
                        });
                    } catch (Exception e) {
                        AppExecutors.runOnUiIfAlive(host.context, () -> MainFilesAdapterFeedbackOps.feedback(host, 
                                host.context.getString(R.string.swap_names_failed,
                                        Exceptions.briefMessage(e))));
                    }
                });
                break;
            }
            case FileToolsDialog.SYMLINK:
                if (files.size() == 1) host.propertiesDialog.showCreateSymlinkDialog(files.get(0), host.pane1);
                break;
            case FileToolsDialog.SHORTCUT:
                if (files.size() == 1) {
                    new BookmarkShortcutDialog(host.context, files.get(0), files.get(0).getName()).show();
                }
                break;
            case FileToolsDialog.EXPORT_LIST: {
                final File archiveTarget;
                if (host.isInZip && host.currentZipPath != null && new File(host.currentZipPath).isFile()) {
                    archiveTarget = new File(host.currentZipPath);
                } else if (files.size() == 1 && files.get(0).isFile()
                        && FileTypes.isPlainLocal(files.get(0))
                        && (ArchiveUtil.isSupportedArchive(files.get(0).getName())
                            || ArchiveBrowseUtil.isBrowsable(files.get(0)))) {
                    archiveTarget = files.get(0);
                } else {
                    archiveTarget = null;
                }
                final File folder = host.context.paneFolder(host.pane1);
                final List<File> entries = new ArrayList<>();
                for (int i = 1; i < host.values.length; i++) {
                    if (host.values[i] instanceof File entry) entries.add(entry);
                }
                String[] formats = new String[]{
                        host.context.getString(R.string.export_list_format_table),
                        host.context.getString(R.string.export_list_format_tree)
                };
                AlertDialog formatDialog = DialogUtil.showHorizontal(BaseDialog.builder(host.context)
                        .setTitle(R.string.export_list_format_title)
                        .setItems(formats, (d, which) -> {
                            FileToolsActions.ExportFormat fmt = which == 1
                                    ? FileToolsActions.ExportFormat.TREE
                                    : FileToolsActions.ExportFormat.TABLE;
                            AppExecutors.io().execute(() -> {
                                try {
                                    File written = archiveTarget != null
                                            ? FileToolsActions.exportArchiveFileList(archiveTarget, archiveTarget.getParentFile(), fmt)
                                            : FileToolsActions.exportFileList(folder, entries, fmt);
                                    AppExecutors.runOnUiIfAlive(host.context, () -> {
                                        reloadAfterToolChange(host);
                                        MainFilesAdapterFeedbackOps.feedback(host, host.context.getString(R.string.export_list_done, written.getName()));
                                    });
                                } catch (Exception e) {
                                    AppExecutors.runOnUiIfAlive(host.context, () -> MainFilesAdapterFeedbackOps.feedback(host, 
                                            host.context.getString(R.string.export_list_failed,
                                                    Exceptions.briefMessage(e))));
                                }
                            });
                        })
                        .setNegativeButton(android.R.string.cancel, null));
                host.context.dialogUtil.styleAlertDialog(formatDialog);
                break;
            }
            case FileToolsDialog.CHECKSUMS:
                MainFilesDispatchOps.dispatchRowMenuAction(host, s, FileMenuOrder.CHECK);
                break;
            case FileToolsDialog.COMPARE_TEXT:
                MainFilesDispatchOps.dispatchRowMenuAction(host, s, FileMenuOrder.CMP_TEXT);
                break;
            case FileToolsDialog.EXTRACT:
                // The Tools sheet can open with one archive selected while the
                // adapter is still in multi-select mode; the generic row
                // dispatcher returns early on multi, so call the operation
                // directly instead of losing the tap.
                if (files.size() == 1) host.fileOps.extractArchive(files.get(0));
                break;
            case FileToolsDialog.PROPERTIES:
                MainFilesDispatchOps.dispatchRowMenuAction(host, s, FileMenuOrder.PROPERTIES);
                break;
            case FileToolsDialog.BOOKMARK:
                // s.file is the row the menu was opened on, which is not
                // necessarily the only selected row in multi-select mode.
                if (files.size() == 1) host.context.addBookmark(files.get(0));
                break;
            default:
                break;
        }
    }

    public static void reloadAfterToolChange(MainFilesArrayAdapter host) {
        AppExecutors.runOnUiIfAlive(host.context, () -> host.context.reloadCurrentFolder());
    }

    public static boolean sameParent(MainFilesArrayAdapter host, File first, File second) {
        try {
            File a = first.getAbsoluteFile().getParentFile();
            File b = second.getAbsoluteFile().getParentFile();
            return a != null && b != null && a.getCanonicalFile().equals(b.getCanonicalFile());
        } catch (Exception e) {
            return false;
        }
    }
}
