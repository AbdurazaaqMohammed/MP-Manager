package io.github.abdu.ui.files;

import io.github.abdu.app.UiPortsFiles;
import io.github.abdu.domain.files.FolderPinsPort;
import io.github.abdu.ui.main.FileOperationsHelper;

// MainFilesArrayAdapter accessors and port handles. Bodies move verbatim from MainFilesArrayAdapter.
public final class MainFilesAdapterAccessOps {
    private MainFilesAdapterAccessOps() {}

    /** Pane folder pins through the domain port. */
    public static FolderPinsPort folderPins() {
        return UiPortsFiles.folderPins();
    }

    public static FileOperationsHelper getFileOperations(MainFilesArrayAdapter host) {
        return host.fileOps;
    }

    public static FileOpener getFileOpener(MainFilesArrayAdapter host) {
        return host.fileOpener;
    }

    public static Object getItem(MainFilesArrayAdapter host, int position) {
        return host.values[position];
    }
}
