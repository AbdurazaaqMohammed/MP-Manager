package io.github.abdu.ui.main;

import android.view.View;
import android.widget.TextView;

import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdu.domain.files.ZipEntryInfo;

/** State of one file pane. Pure data. Index 0 is the left pane and index 1 is the right pane. */
public final class PaneState {
    final int index;

    File homeDir;
    public File folder;
    File[] currentFiles;
    List<ZipEntryInfo> currentZipEntries;
    String passwordNoticeArchive;
    volatile long loadGen;
    volatile String buildType;
    View buildButton;
    View saveArchiveContainer;
    View saveArchivePaneButton;
    TextView saveArchiveBadge;
    boolean initialLoaded = false;
    long refreshGen = -1;
    boolean refreshFade;
    String shownLocation;
    Set<String> shownEntries;
    final Map<String, int[]> folderScrollPositions = new HashMap<>();
    final Set<String> greenNames = new HashSet<>();

    PaneState(int index) {
        this.index = index;
    }
}
