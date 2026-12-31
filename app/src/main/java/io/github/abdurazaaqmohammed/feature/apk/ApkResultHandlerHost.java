package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;
import android.content.res.Resources;
import android.view.View;

import java.io.File;

/** UI surface the APK result handler needs from the host screen. */
public interface ApkResultHandlerHost {
    Context hostContext();
    androidx.appcompat.app.AppCompatActivity hostActivity();
    android.os.Handler mainHandler();
    boolean uiAlive();
    Resources rss();
    <T extends View> T findViewById(int id);
    int lastPaneSelected();
    View.OnClickListener signSettingsDialogListener();
    File paneFolder(boolean pane1);
    androidx.recyclerview.widget.RecyclerView getCurrentPane();
    void loadZipFolderInPane(File zipFile, String path, boolean pane1, boolean addToHistory);
    void flashPaneItem(boolean pane1, String name);
    void refreshPanesViewingArchive(File zipFile);
    void updateArchiveSaveButtons();
    ArchiveParent archiveParentOf(String stagedPath);
    void noteArchiveParent(File staged, File outer, String entryPath);
}