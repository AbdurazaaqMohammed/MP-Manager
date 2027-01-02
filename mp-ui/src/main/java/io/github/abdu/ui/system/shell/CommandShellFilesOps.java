package io.github.abdu.ui.system.shell;

// CommandShellActivity files tab setup and directory listing. Bodies move verbatim from CommandShellActivity.

import androidx.recyclerview.widget.LinearLayoutManager;

import io.github.abdurazaaqmohammed.MPManager.R;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class CommandShellFilesOps {

    private CommandShellFilesOps() {}

    static void setupFilesTab(CommandShellActivity host) {
        host.filesBackBtn = host.findViewById(R.id.files_back_btn);
        host.filesPickExternalBtn = host.findViewById(R.id.files_pick_external);
        host.breadcrumbsRv = host.findViewById(R.id.recycler_view_title);
        host.foldersRv = host.findViewById(R.id.recycler_view_folders);
        host.filesRv = host.findViewById(R.id.recycler_view_files);

        host.breadcrumbsRv.setLayoutManager(new LinearLayoutManager(host, LinearLayoutManager.HORIZONTAL, false));
        host.breadcrumbAdapter = new BreadcrumbAdapter(index -> CommandShellFilesNavOps.onBreadcrumbClicked(host, index));
        host.breadcrumbsRv.setAdapter(host.breadcrumbAdapter);

        host.foldersRv.setLayoutManager(new LinearLayoutManager(host));
        host.folderAdapter = new FolderAdapter(folder -> CommandShellFilesNavOps.onFolderClicked(host, folder));
        host.foldersRv.setAdapter(host.folderAdapter);

        host.filesRv.setLayoutManager(new LinearLayoutManager(host));
        host.fileAdapter = new FileAdapter(file -> CommandShellFilesNavOps.onFileClicked(host, file));
        host.filesRv.setAdapter(host.fileAdapter);

        host.filesBackBtn.setOnClickListener(v -> CommandShellFilesNavOps.navigateUpFolder(host));
        host.filesPickExternalBtn.setOnClickListener(v -> CommandShellFilesNavOps.pickExternalScriptFile(host));
    }

    static void loadDirectory(CommandShellActivity host, String path) {
        host.currentDirectoryPath = path;
        CommandShellFilesNavOps.updateBreadcrumbs(host, path);

        host.executor.execute(() -> {
            File dir = new File(path);
            File[] all = dir.listFiles();
            List<File> folders = new ArrayList<>();
            List<File> files = new ArrayList<>();

            if (all != null) {
                for (File f : all) {
                    if (f.isDirectory()) {
                        folders.add(f);
                    } else {
                        files.add(f);
                    }
                }
            }
            Collections.sort(folders, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            Collections.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));

            host.mainHandler.post(() -> {
                host.folderAdapter.setItems(folders);
                host.fileAdapter.setItems(files);
            });
        });
    }
}
