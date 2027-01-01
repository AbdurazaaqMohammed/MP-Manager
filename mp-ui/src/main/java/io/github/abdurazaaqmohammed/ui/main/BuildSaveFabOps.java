package io.github.abdurazaaqmohammed.ui.main;

import android.view.View;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.apk.ApkBuildTypeDetector;
import io.github.abdurazaaqmohammed.domain.main.ArchiveSaveRules;
import io.github.abdurazaaqmohammed.feature.apk.FolderCompiler;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.io.SafFs;

import java.io.File;

/**
 * W-13 pass 2 (R29): build/save FAB state and archive save prompts extracted
 * from MainActivity. Bodies byte-identical; instance access via {@code main}.
 */
final class BuildSaveFabOps {
    private BuildSaveFabOps() {
    }

    static void setPaneBuildType(MainActivity main, boolean pane1, String buildType) {
        if (pane1) main.pane1BuildType = buildType;
        else main.pane2BuildType = buildType;
    }

    /**
     * Folder-type half of the plain-local guard (see isPlainLocalPaneShown).
     * Shizuku and root folders stay plain local here.
     */
    static boolean isPlainLocalBuildFolder(File folder) {
        return folder != null
                && !SafFs.isSaf(folder)
                && !(folder instanceof RemoteFile)
                && !(folder instanceof FTPFileWrapper);
    }

    /** Same exclusions as the former active-pane build check, per pane. */
    static boolean isPlainLocalPaneShown(MainActivity main, boolean pane1) {
        RecyclerView pane = main.paneView(pane1);
        File folder = main.paneFolder(pane1);
        return pane != null
                && pane.getAdapter() instanceof MainFilesArrayAdapter a
                && !a.isInZip
                && isPlainLocalBuildFolder(folder);
    }

    static void ensureBuildButtonViews(MainActivity main) {
        if (main.buildPane1Button == null) {
            main.buildPane1Button = main.findViewById(R.id.buildPane1);
            if (main.buildPane1Button != null) main.buildPane1Button.setOnClickListener(v -> onBuildButtonClicked(main, true));
        }
        if (main.buildPane2Button == null) {
            main.buildPane2Button = main.findViewById(R.id.buildPane2);
            if (main.buildPane2Button != null) main.buildPane2Button.setOnClickListener(v -> onBuildButtonClicked(main, false));
        }
    }

    static void updateBuildButtons(MainActivity main) {
        updateBuildButton(main, true);
        updateBuildButton(main, false);
        updateArchiveSaveButtons(main);
    }

    static void ensureArchiveSaveButtonViews(MainActivity main) {
        if (main.saveArchiveContainerPane1 == null) {
            main.saveArchiveContainerPane1 = main.findViewById(R.id.saveArchiveContainerPane1);
            main.saveArchivePane1Button = main.findViewById(R.id.saveArchivePane1);
            main.saveArchiveBadgePane1 = main.findViewById(R.id.saveArchiveBadgePane1);
            if (main.saveArchivePane1Button != null) {
                main.saveArchivePane1Button.setOnClickListener(v -> onSaveArchiveButtonClicked(main, true));
                main.saveArchivePane1Button.setOnLongClickListener(v -> {
                    onSaveArchiveButtonLongClicked(main, true);
                    return true;
                });
            }
        }
        if (main.saveArchiveContainerPane2 == null) {
            main.saveArchiveContainerPane2 = main.findViewById(R.id.saveArchiveContainerPane2);
            main.saveArchivePane2Button = main.findViewById(R.id.saveArchivePane2);
            main.saveArchiveBadgePane2 = main.findViewById(R.id.saveArchiveBadgePane2);
            if (main.saveArchivePane2Button != null) {
                main.saveArchivePane2Button.setOnClickListener(v -> onSaveArchiveButtonClicked(main, false));
                main.saveArchivePane2Button.setOnLongClickListener(v -> {
                    onSaveArchiveButtonLongClicked(main, false);
                    return true;
                });
            }
        }
    }

    public static void updateArchiveSaveButtons(MainActivity main) {
        ensureArchiveSaveButtonViews(main);
        updateArchiveSaveButton(main, true);
        updateArchiveSaveButton(main, false);
        ArchiveExitGuardOps.persistDirtyPaneState(main);
    }

    static void updateArchiveSaveButton(MainActivity main, boolean pane1) {
        View container = pane1 ? main.saveArchiveContainerPane1 : main.saveArchiveContainerPane2;
        TextView badge = pane1 ? main.saveArchiveBadgePane1 : main.saveArchiveBadgePane2;
        if (container == null) return;
        if (ArchiveSaveRules.defaultInstance.shouldSkipPrompt(main.uiPrefs().deferredArchiveSave(), ArchiveStagingStore.hasAnyDirtySession())) {
            container.setVisibility(View.GONE);
            return;
        }
        MainFilesArrayAdapter adapter = main.paneFilesAdapter(pane1);
        File zipFile = main.paneFolder(pane1);
        boolean inZip = adapter != null && adapter.isInZip;
        int count = (inZip && !main.samePanePaste.isActiveForPane(pane1))
                ? ArchiveStagingStore.pendingCount(zipFile) : 0;
        if (count <= 0) {
            container.setVisibility(View.GONE);
            return;
        }
        container.setVisibility(View.VISIBLE);
        if (badge != null) {
            badge.setText(count > 99 ? "99+" : String.valueOf(count));
        }
    }

    static void onSaveArchiveButtonClicked(MainActivity main, boolean pane1) {
        main.paneStateOps.setSelectedPane(pane1 ? 1 : 2);
        MainFilesArrayAdapter adapter = main.paneFilesAdapter(pane1);
        File zipFile = main.paneFolder(pane1);
        if (adapter == null || !adapter.isInZip || !ArchiveStagingStore.hasPendingChanges(zipFile)) {
            updateArchiveSaveButtons(main);
            return;
        }
        main.apkResults.commitStagedArchive(zipFile, pane1, null);
    }

    static void onSaveArchiveButtonLongClicked(MainActivity main, boolean pane1) {
        main.paneStateOps.setSelectedPane(pane1 ? 1 : 2);
        MainFilesArrayAdapter adapter = main.paneFilesAdapter(pane1);
        File zipFile = main.paneFolder(pane1);
        if (adapter == null || !adapter.isInZip) return;
        ArchiveStagingSession session = ArchiveStagingStore.getSession(zipFile);
        if (session == null || session.isEmpty()) {
            updateArchiveSaveButtons(main);
            return;
        }
        showPendingArchiveChangesDialog(main, session, pane1);
    }

    static void showPendingArchiveChangesDialog(MainActivity main, ArchiveStagingSession session, boolean pane1) {
        MainArchiveDialogsHelper.showPendingArchiveChangesDialog(main, session, pane1);
    }

    static String formatStagedOpLabel(MainActivity main, ArchiveStagingSession.StagedOp op) {
        String p = op.path() == null ? "" : op.path();
        return switch (op.type()) {
            case UPSERT_FILE -> main.getString(op.existedInBase() ? R.string.archive_op_modify : R.string.archive_op_add, p);
            case MKDIR -> main.getString(R.string.archive_op_mkdir, p);
            case DELETE -> main.getString(R.string.archive_op_delete, p);
            case RENAME -> main.getString(R.string.archive_op_rename, p, op.targetPath() == null ? "" : op.targetPath());
        };
    }
    static void updateBuildButton(MainActivity main, boolean pane1) {
        ensureBuildButtonViews(main);
        View buildButton = pane1 ? main.buildPane1Button : main.buildPane2Button;
        if (buildButton == null) return;
        // The same-pane paste bar slides over this same bottom-end corner, so
        // hide this pane's compile FAB while paste mode is active in it.
        // Limitation: startSamePanePaste()/onBackPressed() refresh here, but
        // cancelling via the paste bar's own Cancel FAB runs inside
        // SamePanePasteController.cancel() with no MainActivity hook, so this
        // pane's FAB reappears on the next refresh/bind instead of at once.
        boolean pasteActiveForPane = main.samePanePaste.isActiveForPane(pane1);
        String buildType = pane1 ? main.pane1BuildType : main.pane2BuildType;
        File paneFolder = main.paneFolder(pane1);
        boolean show = (buildType != null || FolderCompiler.kindOf(paneFolder) != null)
                && !pasteActiveForPane
                && isPlainLocalPaneShown(main, pane1);
        buildButton.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    static void onBuildButtonClicked(MainActivity main, boolean pane1) {
        File folder = main.paneFolder(pane1);
        // Inside a res/resources/smali folder the same FAB compiles that
        // folder alone instead of opening the whole-APK build dialog.
        FolderCompiler.Kind folderKind = FolderCompiler.kindOf(folder);
        if (folderKind != null && isPlainLocalPaneShown(main, pane1)) {
            if (folderKind == FolderCompiler.Kind.RESOURCES) main.setupOps.compileResourceFolder(folder);
            else main.setupOps.compileSmaliFolder(folder);
            return;
        }
        File[] files = pane1 ? main.currentPane1Files : main.currentPane2Files;
        String cachedBuildType = pane1 ? main.pane1BuildType : main.pane2BuildType;
        String currentBuildType = isPlainLocalPaneShown(main, pane1)
                ? ApkBuildTypeDetector.detectDecompiledApkBuildType(files) : null;
        if (currentBuildType == null || cachedBuildType == null
                || !currentBuildType.equals(cachedBuildType)) {
            // Stale cache: sync to what the pane actually shows, refresh, bail
            // instead of opening the dialog for a wrong folder/build type.
            setPaneBuildType(main, pane1, currentBuildType);
            updateBuildButtons(main);
            return;
        }
        main.setupOps.showBuildApkDialog(folder, currentBuildType, false);
    }
}
