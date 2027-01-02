package io.github.abdu.ui.files;

import io.github.abdu.domain.files.ZipEntryInfo;
import io.github.abdu.ui.common.util.Haptics;
import io.github.abdu.util.io.FileUtils;
import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

// MainFilesArrayAdapter multi-select state transitions and selection queries. Bodies move verbatim from MainFilesArrayAdapter.
public final class MainFilesMultiSelectOps {
    private MainFilesMultiSelectOps() {}

    // The sign dialog handles the APK family only.
    // It renames output with an APK extension pattern.
    // Plain zip and jar signing through apksig is not verified.
    public static boolean isSignableFile(MainFilesArrayAdapter host, String fileName) {
        if (fileName == null) return false;
        String lower = fileName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".apk")
                || lower.endsWith(".xapk")
                || lower.endsWith(".apks")
                || lower.endsWith(".apkm")
                || lower.endsWith(".aspk");
    }

    public static void handleSwipe(MainFilesArrayAdapter host, int position) {
        if (position <= 0 || position >= host.values.length) return;
        Haptics.perform(host.context.getWindow().getDecorView(), Haptics.Event.SELECTION);
        host.context.setCurrentPane(host.pane1 ? 1 : 2);
        if (host.mfaMultiSelectMode()) {
            if (host.mfaRangeStartPosition() != null) {
                int start = Math.min(host.mfaRangeStartPosition(), position);
                int end = Math.max(host.mfaRangeStartPosition(), position);
                for (int i = start; i <= end; i++) {
                    host.selectedPositions.add(i);
                }
                updateFolderCountOnMainScreen(host, position);
                host.mfaRangeStartPosition(null);
            } else {
                host.selectedPositions.add(position);
                host.mfaRangeStartPosition(position);
                updateFolderCountOnMainScreen(host, position);
            }
        } else {
            host.mfaMultiSelectMode(true);
            host.mfaRangeStartPosition(position);
            host.selectedPositions.add(position);
            updateFolderCountOnMainScreen(host, position);
            host.context.multiSelect.setMultiSelectModeUI(true);
        }
        host.notifyDataSetChanged();
    }

    public static void handleMultiSelect(MainFilesArrayAdapter host, int position) {
        if (position <= 0 || position >= host.values.length) return;
        Haptics.perform(host.context.getWindow().getDecorView(), Haptics.Event.SELECTION);
        if (host.selectedPositions.contains(position)) {
            host.selectedPositions.remove(position);
            if (host.selectedPositions.isEmpty()) {
                host.mfaMultiSelectMode(false);
                host.mfaRangeStartPosition(null);
                host.context.multiSelect.setMultiSelectModeUI(false);
                if (host.isInZip) {
                    List<Object> zipEntryInfos = Arrays.asList(host.values);
                    host.context.setCurrentArchiveFolder(host.pane1, host.currentZipPath, zipEntryInfos);
                } else
                    host.context.setCurrentFolder(host.context.paneFolder(host.pane1), (File[]) host.values);
            } else
                updateFolderCountOnMainScreen(host, position);
        } else {
            host.selectedPositions.add(position);
            updateFolderCountOnMainScreen(host, position);
            if (!host.mfaMultiSelectMode()) {
                // Cold toggle (e.g. icon tap): enter selection mode like handleSwipe does.
                host.mfaMultiSelectMode(true);
                host.mfaRangeStartPosition(position);
                host.context.multiSelect.setMultiSelectModeUI(true);
            }
        }
        host.notifyDataSetChanged();
    }

    /**
     * Opens every selected text file in the built-in text editor as its own
     * tab. Returns false (and does nothing) when fewer than two selected
     * entries are text files, so single-file Open With keeps its chooser.
     */

    public static boolean openSelectedTextEditors(MainFilesArrayAdapter host) {
        List<File> textFiles = selectedTextFiles(host);
        if (textFiles.size() < 2) return false;
        host.fileOpener.openTextEditors(textFiles);
        return true;
    }
    /** Selected plain text files, in position order; used for menu enable state too. */
    public static List<File> selectedTextFiles(MainFilesArrayAdapter host) {
        return selectedTextFiles(host, host.selectedPositions);
    }
    public static List<File> selectedTextFiles(MainFilesArrayAdapter host, Set<Integer> positions) {
        List<Integer> sorted = new ArrayList<>(positions);
        Collections.sort(sorted);
        List<File> textFiles = new ArrayList<>();
        for (int bp : sorted) {
            if (bp <= 0 || bp >= host.values.length) continue;
            if (host.values[bp] instanceof File f && f.isFile() && isTextLikeName(host, f.getName())) {
                textFiles.add(f);
            }
        }
        return textFiles;
    }

    public static boolean isTextLikeName(MainFilesArrayAdapter host, String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        return dot >= 0 && FileUtils.matchExt(lower.substring(dot), FileUtils.TEXT_EXTS);
    }

    public static List<Object> getSelectedFiles(MainFilesArrayAdapter host) {
        List<Object> selectedFiles = new ArrayList<>();
        for (Integer position : host.selectedPositions) {
            if (position == null || position < 0 || position >= host.values.length) {
                continue;
            }
            selectedFiles.add(host.values[position]);
        }
        return selectedFiles;
    }

    public static void clearSelection(MainFilesArrayAdapter host) {
        host.selectedPositions.clear();
        host.mfaMultiSelectMode(false);
        host.mfaRangeStartPosition(null);
        host.context.multiSelect.setMultiSelectModeUI(false);
        host.notifyDataSetChanged();
    }

    public static void exitMultiSelectMode(MainFilesArrayAdapter host) {
        clearSelection(host);
        if (host.isInZip) {
            host.context.setCurrentArchiveFolder(host.pane1, host.currentZipPath, Arrays.asList(host.values));
        } else {
            host.context.setCurrentFolder(host.context.paneFolder(host.pane1), (File[]) host.values);
        }
    }

    public static void invertSelection(MainFilesArrayAdapter host) {
        Haptics.perform(host.context.getWindow().getDecorView(), Haptics.Event.SELECTION);
        host.mfaMultiSelectMode(true);
        for (int i = (host.isInZip ? 0 : 1); i < host.values.length; i++) {
            if (host.selectedPositions.contains(i)) host.selectedPositions.remove(i);
            else host.selectedPositions.add(i);
        }
        host.notifyDataSetChanged();
    }

    public static void selectSameType(MainFilesArrayAdapter host) {
        if (host.selectedPositions.isEmpty() || host.values.length == 0) return;
        int refPos = -1;
        for (int pos : host.selectedPositions) {
            if (pos >= 0 && pos < host.values.length) {
                refPos = pos;
                break;
            }
        }
        if (refPos < 0 || host.values[refPos] == null) return;
        Haptics.perform(host.context.getWindow().getDecorView(), Haptics.Event.SELECTION);
        Object ref = host.values[refPos];
        boolean refIsFolder = host.isInZip ? ((ZipEntryInfo) ref).isDirectory() : ((File) ref).isDirectory();
        String refName = ref instanceof File ? ((File) ref).getName() : ((ZipEntryInfo) ref).getName();
        String refExt = FilenameUtils.getExtension(refName).toLowerCase(Locale.ROOT);

        host.mfaMultiSelectMode(true);
        host.selectedPositions.clear();
        for (int i = (host.isInZip ? 0 : 1); i < host.values.length; i++) {
            Object o = host.values[i];
            if (!(o instanceof File) && !(o instanceof ZipEntryInfo)) continue;
            boolean isFolder = host.isInZip ? ((ZipEntryInfo) o).isDirectory() : ((File) o).isDirectory();
            if (refIsFolder) {
                if (isFolder) host.selectedPositions.add(i);
            } else if (!isFolder) {
                String n = o instanceof File ? ((File) o).getName() : ((ZipEntryInfo) o).getName();
                if (FilenameUtils.getExtension(n).toLowerCase(Locale.ROOT).equals(refExt))
                    host.selectedPositions.add(i);
            }
        }
        host.notifyDataSetChanged();
    }

    public static void selectAll(MainFilesArrayAdapter host) {
        Haptics.perform(host.context.getWindow().getDecorView(), Haptics.Event.SELECTION);
        host.mfaMultiSelectMode(true);
        for (int i = (host.isInZip ? 0 : 1); i < host.values.length; i++) host.selectedPositions.add(i);
        host.notifyDataSetChanged();
    }

    public static void updateFolderCountOnMainScreen(MainFilesArrayAdapter host, int position) {
    }
}
