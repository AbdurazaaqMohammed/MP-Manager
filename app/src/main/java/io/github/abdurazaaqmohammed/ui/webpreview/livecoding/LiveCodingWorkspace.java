package io.github.abdurazaaqmohammed.ui.webpreview.livecoding;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.CodePreviewMapper;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.LivePreviewSyncEngine;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.LiveWebPreview;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.WorkspacePanelController;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.WorkspaceStateManager;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Handler;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.ImageButton;
import android.widget.ImageView;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.widget.ImageViewCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.HtmlEntryPointResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector;
import io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType;
import io.github.abdurazaaqmohammed.feature.webpreview.tools.ErudaDevToolsController;
import io.github.abdurazaaqmohammed.ui.webpreview.ui.WebPreviewUiHelper;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import androidx.appcompat.app.AlertDialog;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.ui.viewer.web.LiveReloadActivity;

/**
 * Top-level orchestrator combining {@link LiveWebPreview}, {@link LiveCodeEditor},
 * {@link ProjectFileExplorer}, {@link LivePreviewSyncEngine}, {@link CodePreviewMapper},
 * {@link PreviewElementHighlighter}, {@link WorkspacePanelController}, {@link WorkspaceStateManager},
 * and {@link ErudaDevToolsController} inside {@link LiveReloadActivity}.
 */
public final class LiveCodingWorkspace {

    private static final Pattern LINK_CSS_PATTERN = Pattern.compile("(?i)<link\\b[^>]*href\\s*=\\s*['\"]([^'\"]+\\.css(?:\\?[^'\"]*)?)['\"]");
    private static final Pattern SCRIPT_JS_PATTERN = Pattern.compile("(?i)<script\\b[^>]*src\\s*=\\s*['\"]([^'\"]+\\.m?js(?:\\?[^'\"]*)?)['\"]");

    private static final int MENU_PREVIOUS_PROJECTS = 1;
    private static final int MENU_SWITCH_PROJECT = 2;
    private static final int MENU_PROJECT_INFO = 3;
    private static final int MENU_SAVE_ALL = 4;
    private static final int MENU_STUDIO = 5;
    private static final int MENU_MINIMIZE = 6;
    private static final int MENU_HELP = 10;

    private final LiveReloadActivity activity;
    private final WorkspaceStateManager stateManager;
    private final WorkspacePanelController panelController;
    private final LiveWebPreview webPreview;
    private final LiveCodeEditor codeEditor;
    private final ProjectFileExplorer fileExplorer;
    private final LivePreviewSyncEngine syncEngine;
    private final ErudaDevToolsController erudaController;
    private final Handler mainHandler = AppExecutors.mainHandler();

    private final MaterialToolbar toolbar;
    private final ImageButton erudaBtn;
    private final View liveSyncBtn;
    private final ImageView liveSyncIcon;
    private final ImageView liveSyncDot;
    private final ImageButton trackCodeBtn;

    private Runnable pendingTrackTask;
    private WorkspaceStateManager.Snapshot pendingSnapshot;

    public LiveCodingWorkspace(LiveReloadActivity activity, View root) {
        this.activity = activity;
        this.stateManager = new WorkspaceStateManager();
        this.panelController = new WorkspacePanelController(root, stateManager);
        this.webPreview = new LiveWebPreview(root, stateManager);
        this.codeEditor = new LiveCodeEditor(root, stateManager);
        this.fileExplorer = new ProjectFileExplorer(activity, root, stateManager);
        this.syncEngine = new LivePreviewSyncEngine(stateManager, webPreview.getEngine(), webPreview.getHighlighter());
        this.erudaController = new ErudaDevToolsController(
                webPreview.getEngine(), ErudaDevToolsController.LayoutMode.EDITOR_REPLACEMENT);

        this.toolbar = root.findViewById(R.id.lr_toolbar);
        this.erudaBtn = root.findViewById(R.id.lr_btn_eruda);
        this.liveSyncBtn = root.findViewById(R.id.lr_live_sync_btn);
        this.liveSyncIcon = root.findViewById(R.id.lr_live_sync_icon);
        this.liveSyncDot = root.findViewById(R.id.lr_live_sync_dot);
        this.trackCodeBtn = root.findViewById(R.id.lr_track_code_btn);

        View erudaReturnBtn = root.findViewById(R.id.lr_eruda_return_btn);
        if (erudaReturnBtn != null) {
            erudaReturnBtn.setOnClickListener(v -> erudaController.setVisible(false));
        }

        setupToolbarAndHeader();
        wireCallbacks();
        syncToggleVisuals();
        updateErudaToolbarButton(false);
    }

    public void initializeFromIntent(@Nullable Intent intent) {
        initializeFromIntent(intent, null);
    }

    /** Restores unsaved buffers/selection/panel state captured before a recreate. */
    public void initializeFromIntent(@Nullable Intent intent,
                                     @Nullable WorkspaceStateManager.Snapshot snapshot) {
        this.pendingSnapshot = snapshot;
        WebProject initial = WebPreviewManager.resolveProjectFromIntent(activity, intent);
        String explicitEntry = intent != null ? intent.getStringExtra(WebPreviewManager.EXTRA_ENTRY_PATH) : null;
        if (initial != null && explicitEntry != null && !explicitEntry.trim().isEmpty()) {
            initial.entryPointRelativePath = HtmlEntryPointResolver.normalizeRelativePath(explicitEntry);
        }
        loadProject(initial);
    }

    /** Captures dirty buffers plus selection/panel state for recreation survival. */
    public WorkspaceStateManager.Snapshot captureSnapshot() {
        codeEditor.saveActiveViewportState();
        return stateManager.captureSnapshot();
    }

    public void onConfigurationChanged(Configuration newConfig) {
        panelController.updateAdaptiveOrientation(newConfig);
        if (erudaController.isOpen()) {
            panelController.applyErudaSplitLayout();
        }
    }

    public void onResume() {
        webPreview.onResume();
        if (stateManager.isLiveSyncEnabled() && stateManager.getDiskRoot() != null) {
            syncEngine.startDiskMonitor(stateManager.getDiskRoot());
        }
    }

    public void onPause() {
        codeEditor.saveActiveViewportState();
        syncEngine.stopDiskMonitor();
        webPreview.onPause();
    }

    public void destroy() {
        if (pendingTrackTask != null) {
            mainHandler.removeCallbacks(pendingTrackTask);
            pendingTrackTask = null;
        }
        erudaController.destroy();
        syncEngine.destroy();
        codeEditor.release();
        webPreview.destroy();
    }

    public boolean handleBackPressed() {
        if (erudaController.isOpen()) {
            erudaController.setVisible(false);
            return true;
        }
        if (stateManager.isImmersivePreview()) {
            panelController.setImmersivePreview(false);
            return true;
        }
        if (stateManager.getPanelMode() != WorkspaceStateManager.PanelMode.SPLIT) {
            panelController.setPanelMode(WorkspaceStateManager.PanelMode.SPLIT);
            return true;
        }
        if (stateManager.hasUnsavedChanges() && !stateManager.isReadOnlyProject()) {
            int dirtyCount = stateManager.getUnsavedCount();
            AlertDialog unsavedDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                    .setTitle(R.string.wp_lc_unsaved_dialog_title)
                    .setMessage(activity.getString(R.string.wp_lc_unsaved_dialog_msg, dirtyCount))
                    .setPositiveButton(R.string.wp_lc_save_all, (d, w) -> {
                        saveAllBuffers();
                        activity.finish();
                    })
                    .setNegativeButton(R.string.wp_lc_discard, (d, w) -> activity.finish())
                    .setNeutralButton(android.R.string.cancel, null));
            applyChrome(unsavedDialog);
            return true;
        }
        return false;
    }

    private void setupToolbarAndHeader() {
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> {
            if (!handleBackPressed()) activity.finish();
        });
        if (erudaBtn != null) {
            erudaBtn.setOnClickListener(v -> toggleEruda());
        }
        toolbar.getMenu().add(0, MENU_HELP, 0, R.string.wp_lc_workspace_help)
                .setIcon(R.drawable.ic_help)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        toolbar.getMenu().add(0, MENU_PREVIOUS_PROJECTS, 1, R.string.wp_lc_previous_projects)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, MENU_SWITCH_PROJECT, 2, R.string.wp_switch_project)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, MENU_PROJECT_INFO, 3, R.string.wp_lc_project_info)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, MENU_SAVE_ALL, 4, R.string.wp_lc_save_all)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, MENU_STUDIO, 5, R.string.web_preview_studio_title)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, MENU_MINIMIZE, 6, R.string.minimize)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);

        toolbar.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case MENU_HELP -> { showWorkspaceHelp(); return true; }
                case MENU_PREVIOUS_PROJECTS -> { requestPreviousProjects(); return true; }
                case MENU_SWITCH_PROJECT -> { requestProjectSwitch(); return true; }
                case MENU_PROJECT_INFO -> { showActiveProjectInfo(); return true; }
                case MENU_SAVE_ALL -> { saveAllBuffers(); return true; }
                case MENU_STUDIO -> {
                    WebPreviewManager.launchTool(activity, WebPreviewManager.ToolTarget.STUDIO, stateManager.getProject());
                    return true;
                }
                case MENU_MINIMIZE -> {
                    activity.minimizeFromWorkspace();
                    return true;
                }
                default -> { return false; }
            }
        });
        PopupMenus.installOverflowButtonLongClick(toolbar, activity::minimizeFromWorkspace);

        liveSyncBtn.setOnClickListener(v -> {
            boolean next = !stateManager.isLiveSyncEnabled();
            syncEngine.setLiveSyncEnabled(next);
            syncToggleVisuals();
            feedback(next ? R.string.wp_lc_live_sync_on : R.string.wp_lc_live_sync_off);
        });

        trackCodeBtn.setOnClickListener(v -> {
            boolean next = !stateManager.isCodeTrackingEnabled();
            stateManager.setCodeTrackingEnabled(next);
            syncToggleVisuals();
            if (next) {
                scheduleCursorTrack();
            } else {
                webPreview.getHighlighter().clearHighlight();
                webPreview.updateTrackingBadge("");
            }
            feedback(next ? R.string.wp_lc_track_code_on : R.string.wp_lc_track_code_off);
        });
    }

    private void wireCallbacks() {
        erudaController.setStateListener(this::applyErudaPanelState);
        panelController.setErudaLayoutListener(erudaController::updateInlineBounds);

        panelController.setModeChangeListener((mode, immersive) -> {
            codeEditor.updateHeaderMode(mode);
            webPreview.getHighlighter().onPageFinished(stateManager.isCodeTrackingEnabled());
        });

        panelController.setViewportResizeListener(codeEditor::onViewportResized);

        webPreview.setActionsListener(new LiveWebPreview.ActionsListener() {
            @Override
            public void onManualRefreshRequested() {
                webPreview.clearErrorBanner();
                syncEngine.forceRefreshPreview();
            }

            @Override
            public void onExpandToggleRequested() {
                panelController.togglePanelMode(WorkspaceStateManager.PanelMode.PREVIEW_EXPANDED);
            }

            @Override
            public void onImmersiveToggleRequested(boolean immersive) {
                panelController.setImmersivePreview(immersive);
            }

            @Override
            public void onInspectTapToggled(boolean enabled) {
                if (enabled) {
                    feedback(R.string.wp_lc_inspect_tap);
                }
            }

            @Override
            public void onPreviewLoaded(String relativePath) {
                erudaController.onPageLoaded();
                if (stateManager.isCodeTrackingEnabled()) {
                    scheduleCursorTrack();
                }
            }

            @Override
            public void onWebViewRecreated() {
                erudaController.onWebViewRecreated();
            }

            @Override
            public void onIssueBannerClicked(LivePreviewSyncEngine.PreviewIssue issue) {
                if (issue == null) return;
                String rel = HtmlEntryPointResolver.normalizeRelativePath(issue.sourceRelPath);
                if (!rel.isEmpty() && WorkspaceStateManager.isEditableCodeFile(rel)) {
                    openFileInEditor(rel, () -> {
                        if (issue.lineNumber > 0) {
                            codeEditor.jumpToLocation(issue.lineNumber, 0);
                        }
                    });
                } else if (issue.lineNumber > 0) {
                    codeEditor.jumpToLocation(issue.lineNumber, 0);
                }
            }

            @Override
            public void onExternalNavigationRequested(Uri uri) {
                WebPreviewUiHelper.confirmExternalNavigation(activity, uri);
            }
        });

        webPreview.getHighlighter().setInspectListener(target -> {
            if (target == null) return;
            handlePreviewElementTapped(target);
        });

        codeEditor.setListener(new LiveCodeEditor.EditorEventsListener() {
            @Override
            public void onTabSelected(String relPath) {
                stateManager.setActiveFilePath(relPath);
                codeEditor.displayBuffer(stateManager.getBuffer(relPath));
                fileExplorer.notifyBufferDirtyChanged();
                if (stateManager.isCodeTrackingEnabled()) scheduleCursorTrack();
            }

            @Override
            public void onTabCloseRequested(String relPath) {
                WorkspaceStateManager.FileBufferState buf = stateManager.getBuffer(relPath);
                if (buf != null && buf.dirty && !stateManager.isReadOnlyProject()) {
                    AlertDialog tabDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                            .setTitle(R.string.wp_lc_unsaved_dialog_title)
                            .setMessage(activity.getString(R.string.wp_lc_close_tab_unsaved, buf.displayName))
                            .setPositiveButton(R.string.wp_lc_save_file, (d, w) -> {
                                saveBuffer(relPath);
                                closeTabNow(relPath);
                            })
                            .setNegativeButton(R.string.wp_lc_discard, (d, w) -> {
                                stateManager.discardBuffer(relPath);
                                closeTabNow(relPath);
                            })
                            .setNeutralButton(android.R.string.cancel, null));
                    applyChrome(tabDialog);
                } else {
                    closeTabNow(relPath);
                }
            }

            @Override
            public void onNewFileRequested() {
                fileExplorer.promptNewFileDialog();
            }

            @Override
            public void onContentEdited(String relPath, String newContent) {
                webPreview.clearErrorBanner();
                syncEngine.onEditorContentChanged(relPath);
                fileExplorer.notifyBufferDirtyChanged();
                if (stateManager.isCodeTrackingEnabled()) scheduleCursorTrack();
            }

            @Override
            public void onCursorMoved(String relPath, int line1Based, int column0Based) {
                if (stateManager.isCodeTrackingEnabled()) scheduleCursorTrack();
            }

            @Override
            public void onSaveActiveRequested() {
                String active = stateManager.getActiveFilePath();
                if (active != null) saveBuffer(active);
            }

            @Override
            public void onSaveAllRequested() {
                saveAllBuffers();
            }

            @Override
            public void onExpandToggleRequested() {
                panelController.togglePanelMode(WorkspaceStateManager.PanelMode.EDITOR_EXPANDED);
            }

            @Override
            public void onExplorerToggleRequested() {
                panelController.togglePanelMode(WorkspaceStateManager.PanelMode.EXPLORER_EXPANDED);
            }

            @Override
            public void onSearchVisibilityChanged(boolean visible) {
                panelController.refreshKeyboardLayout();
            }
        });

        fileExplorer.setListener(new ProjectFileExplorer.ExplorerListener() {
            @Override
            public void onCodeFileSelected(String relativePath) {
                openFileInEditor(relativePath, null);
                if (stateManager.getPanelMode() == WorkspaceStateManager.PanelMode.EXPLORER_EXPANDED) {
                    panelController.setPanelMode(WorkspaceStateManager.PanelMode.SPLIT);
                }
            }

            @Override
            public void onCreateFileRequested(String relativePath) {
                createProjectFileAndOpen(relativePath);
            }

            @Override
            public void onCloseExplorerRequested() {
                panelController.setPanelMode(WorkspaceStateManager.PanelMode.SPLIT);
            }
        });

        syncEngine.setSyncListener(new LivePreviewSyncEngine.SyncListener() {
            @Override
            public void onSyncStatusChanged(String statusLabel, boolean hasPendingSync) {
                syncToggleVisuals();
            }

            @Override
            public void onPreviewIssueDetected(LivePreviewSyncEngine.PreviewIssue issue) {
                webPreview.showErrorBanner(issue);
            }

            @Override
            public void onExternalDiskFileUpdated(String relPath, String diskText) {
                if (relPath.equals(stateManager.getActiveFilePath())) {
                    codeEditor.displayBuffer(stateManager.getBuffer(relPath));
                } else {
                    codeEditor.refreshTabs();
                }
                fileExplorer.notifyBufferDirtyChanged();
            }
        });
    }

    private void loadProject(@Nullable WebProject project) {
        erudaController.onProjectChanged();
        syncEngine.stopDiskMonitor();
        webPreview.clearErrorBanner();
        webPreview.getHighlighter().clearHighlight();
        webPreview.updateTrackingBadge("");

        if (project == null) {
            stateManager.resetForProject(null, null);
            toolbar.setSubtitle(R.string.wp_no_project_selected);
            webPreview.showEmptyState(true);
            codeEditor.displayBuffer(null);
            fileExplorer.refreshTreeAsync();
            return;
        }

        webPreview.showEmptyState(false);
        String subtitle = project.displayName != null && !project.displayName.isEmpty()
                ? project.displayName
                : project.safeEntryPath();
        toolbar.setSubtitle(subtitle);
        WebPreviewManager.library(activity).markPreviewed(project.id);

        AppExecutors.io().execute(() -> {
            try {
                File diskRoot = WebPreviewManager.prepareWorkspaceRoot(activity, project);
                String entryRel = HtmlEntryPointResolver.normalizeRelativePath(project.safeEntryPath());
                String entryHtml = readProjectFileText(project, diskRoot, entryRel);
                if (entryHtml == null) entryHtml = "";

                // Preload entry HTML + up to 2 referenced CSS / JS tabs if available in the project
                List<String> linkedFiles = discoverInitialLinkedTabs(entryRel, entryHtml);
                List<String> tabPaths = new ArrayList<>();
                List<String> tabContents = new ArrayList<>();
                tabPaths.add(entryRel);
                tabContents.add(entryHtml);

                for (String linked : linkedFiles) {
                    if (tabPaths.size() >= 3) break;
                    if (tabPaths.contains(linked)) continue;
                    String content = readProjectFileText(project, diskRoot, linked);
                    if (content != null) {
                        tabPaths.add(linked);
                        tabContents.add(content);
                    }
                }

                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    stateManager.resetForProject(project, diskRoot);
                    for (int i = 0; i < tabPaths.size(); i++) {
                        stateManager.openTab(tabPaths.get(i), tabContents.get(i), i == 0);
                    }
                    final boolean restoredFromSnapshot = pendingSnapshot != null;
                    if (restoredFromSnapshot) {
                        stateManager.applySnapshot(pendingSnapshot);
                        String liveRel = stateManager.getActiveFilePath() != null
                                ? stateManager.getActiveFilePath() : entryRel;
                        syncEngine.snapshotInitialHtml(liveRel,
                                stateManager.getBuffer(liveRel) != null
                                        ? stateManager.getBuffer(liveRel).content : "");
                        pendingSnapshot = null;
                    } else {
                        syncEngine.snapshotInitialHtml(tabPaths.get(0), tabContents.get(0));
                    }

                    webPreview.getEngine().bindProject(project, diskRoot);
                    webPreview.getEngine().loadEntry(entryRel);
                    codeEditor.displayBuffer(stateManager.getActiveBuffer());
                    fileExplorer.refreshTreeAsync();

                    if (diskRoot != null) {
                        syncEngine.startDiskMonitor(diskRoot);
                    }
                    syncToggleVisuals();
                    if (restoredFromSnapshot) {
                        panelController.setPanelMode(stateManager.getPanelMode());
                        if (stateManager.isImmersivePreview()) {
                            panelController.setImmersivePreview(true);
                        }
                        codeEditor.restoreActiveViewportAfterShow();
                        fileExplorer.notifyBufferDirtyChanged();
                    }
                    if (stateManager.isCodeTrackingEnabled()) {
                        scheduleCursorTrack();
                    }
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> {
                    feedback(e.getMessage());
                });
            }
        });
    }

    private void openFileInEditor(String rawRelPath, @Nullable Runnable afterOpened) {
        String relPath = HtmlEntryPointResolver.normalizeRelativePath(rawRelPath);
        WorkspaceStateManager.FileBufferState existing = stateManager.getBuffer(relPath);
        if (existing != null) {
            stateManager.openTab(relPath, existing.content, true);
            codeEditor.displayBuffer(existing);
            fileExplorer.notifyBufferDirtyChanged();
            if (afterOpened != null) afterOpened.run();
            if (stateManager.isCodeTrackingEnabled()) scheduleCursorTrack();
            return;
        }
        WebProject project = stateManager.getProject();
        File diskRoot = stateManager.getDiskRoot();
        AppExecutors.io().execute(() -> {
            String text = readProjectFileText(project, diskRoot, relPath);
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (text == null) {
                    feedback(R.string.shared_entry_web_preview_permission_error);
                    return;
                }
                WorkspaceStateManager.FileBufferState opened = stateManager.openTab(relPath, text, true);
                if (WorkspaceStateManager.detectLanguage(relPath) == WorkspaceStateManager.LangType.HTML) {
                    syncEngine.snapshotInitialHtml(relPath, text);
                }
                codeEditor.displayBuffer(opened);
                fileExplorer.notifyBufferDirtyChanged();
                if (afterOpened != null) afterOpened.run();
                if (stateManager.isCodeTrackingEnabled()) scheduleCursorTrack();
            });
        });
    }

    private void closeTabNow(String relPath) {
        String nextActive = stateManager.closeTab(relPath);
        if (nextActive != null) {
            codeEditor.displayBuffer(stateManager.getBuffer(nextActive));
        } else {
            codeEditor.displayBuffer(null);
        }
        fileExplorer.notifyBufferDirtyChanged();
        if (stateManager.isCodeTrackingEnabled()) scheduleCursorTrack();
    }

    private void createProjectFileAndOpen(String relPath) {
        String template = defaultTemplateForPath(relPath);
        AppExecutors.io().execute(() -> {
            try {
                syncEngine.createNewProjectFile(relPath, template);
                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    stateManager.openTab(relPath, template, true);
                    codeEditor.displayBuffer(stateManager.getBuffer(relPath));
                    fileExplorer.refreshTreeAsync();
                    if (stateManager.getPanelMode() == WorkspaceStateManager.PanelMode.EXPLORER_EXPANDED) {
                        panelController.setPanelMode(WorkspaceStateManager.PanelMode.SPLIT);
                    }
                    syncEngine.forceRefreshPreview();
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> feedback(R.string.wp_lc_new_file_error));
            }
        });
    }

    private void saveBuffer(String relPath) {
        if (stateManager.isReadOnlyProject()) {
            feedback(R.string.wp_lc_readonly_notice);
            return;
        }
        try {
            syncEngine.saveBufferToDisk(relPath);
            WorkspaceStateManager.FileBufferState buf = stateManager.getBuffer(relPath);
            codeEditor.refreshTabs();
            codeEditor.refreshSaveIconTint();
            fileExplorer.notifyBufferDirtyChanged();
            feedback(activity.getString(R.string.wp_lc_saved_toast,
                    buf != null ? buf.displayName : relPath));
        } catch (Exception e) {
            feedback(activity.getString(R.string.wp_lc_save_failed, relPath, e.getMessage()));
        }
    }

    private void saveAllBuffers() {
        if (stateManager.isReadOnlyProject()) {
            feedback(R.string.wp_lc_readonly_notice);
            return;
        }
        try {
            int count = syncEngine.saveAllDirtyBuffers();
            codeEditor.refreshTabs();
            codeEditor.refreshSaveIconTint();
            fileExplorer.notifyBufferDirtyChanged();
            feedback(activity.getString(R.string.wp_lc_saved_all_toast, count));
        } catch (Exception e) {
            feedback(e.getMessage());
        }
    }

    private void scheduleCursorTrack() {
        if (pendingTrackTask != null) {
            mainHandler.removeCallbacks(pendingTrackTask);
        }
        pendingTrackTask = this::applyCursorTrackNow;
        mainHandler.postDelayed(pendingTrackTask, 120L);
    }

    private void applyCursorTrackNow() {
        if (!stateManager.isCodeTrackingEnabled()) {
            webPreview.getHighlighter().clearHighlight();
            webPreview.updateTrackingBadge("");
            return;
        }
        WorkspaceStateManager.FileBufferState active = stateManager.getActiveBuffer();
        if (active == null) return;

        int line1 = codeEditor.getCodeEditor().getCursor().getLeftLine() + 1;
        int col0 = codeEditor.getCodeEditor().getCursor().getLeftColumn();
        CodePreviewMapper.MappingResult mapping =
                CodePreviewMapper.mapCursorToPreview(active.relativePath, active.content, line1, col0);

        if (mapping.visualMappable) {
            webPreview.getHighlighter().highlightSelector(
                    mapping.cssSelector,
                    mapping.displayLabel,
                    mapping.matchMultiple,
                    true,
                    matchedCount -> {
                        if (matchedCount > 0) {
                            String label = mapping.matchMultiple && matchedCount > 1
                                    ? mapping.displayLabel + " (" + matchedCount + ")"
                                    : mapping.displayLabel;
                            webPreview.updateTrackingBadge(label);
                        } else {
                            webPreview.updateTrackingBadge(activity.getString(R.string.wp_lc_tracking_no_match));
                        }
                    });
        } else {
            webPreview.getHighlighter().clearHighlight();
            if (mapping.sourceKind == CodePreviewMapper.SourceKind.JS) {
                String label = activity.getString(R.string.wp_lc_tracking_fallback_js, mapping.sourceLine1Based);
                if (!mapping.displayLabel.isEmpty()) {
                    label = mapping.displayLabel + " · " + label;
                }
                webPreview.updateTrackingBadge(label);
            } else {
                webPreview.updateTrackingBadge("");
            }
        }
    }

    private void handlePreviewElementTapped(CodePreviewMapper.HtmlElementTarget target) {
        String currentRel = HtmlEntryPointResolver.normalizeRelativePath(webPreview.getEngine().getCurrentRelativePath());
        if (currentRel.isEmpty() && stateManager.getProject() != null) {
            currentRel = HtmlEntryPointResolver.normalizeRelativePath(stateManager.getProject().safeEntryPath());
        }
        String htmlTabRel = currentRel;
        WorkspaceStateManager.FileBufferState active = stateManager.getActiveBuffer();
        if (active != null && WorkspaceStateManager.detectLanguage(active.relativePath) == WorkspaceStateManager.LangType.HTML) {
            WorkspaceStateManager.FileBufferState currentPreviewBuf = stateManager.getBuffer(currentRel);
            if (currentPreviewBuf == null) {
                htmlTabRel = active.relativePath;
            }
        }
        final String targetHtmlRel = htmlTabRel;
        openFileInEditor(targetHtmlRel, () -> {
            WorkspaceStateManager.FileBufferState buf = stateManager.getBuffer(targetHtmlRel);
            if (buf == null) return;
            CodePreviewMapper.SourceLocation loc = CodePreviewMapper.findHtmlSourceLocation(buf.content, target);
            if (loc != null) {
                codeEditor.jumpToLocation(loc.line1Based, loc.column0Based);
                String pill = "<" + loc.tagName + ">";
                webPreview.updateTrackingBadge(pill);
                feedback(activity.getString(R.string.wp_lc_tracking_source_jumped,
                        buf.displayName, loc.line1Based));
            }
        });
    }

    private void requestPreviousProjects() {
        WebProject active = stateManager.getProject();
        String activeId = active != null ? active.id : null;
        runWithUnsavedGuard(() ->
                WebPreviewUiHelper.showRecentProjectsDialog(activity, activeId, selected -> {
                    if (selected != null && (active == null || !selected.id.equals(active.id))) {
                        loadProject(selected);
                    }
                }));
    }

    private void requestProjectSwitch() {
        runWithUnsavedGuard(() -> WebPreviewUiHelper.showProjectSwitcher(activity, this::loadProject));
    }

    private void runWithUnsavedGuard(Runnable proceedAction) {
        if (stateManager.hasUnsavedChanges() && !stateManager.isReadOnlyProject()) {
            AlertDialog guardDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                    .setTitle(R.string.wp_lc_unsaved_dialog_title)
                    .setMessage(activity.getString(R.string.wp_lc_unsaved_dialog_msg, stateManager.getUnsavedCount()))
                    .setPositiveButton(R.string.wp_lc_save_all, (d, w) -> {
                        saveAllBuffers();
                        proceedAction.run();
                    })
                    .setNegativeButton(R.string.wp_lc_discard, (d, w) -> proceedAction.run())
                    .setNeutralButton(android.R.string.cancel, null));
            applyChrome(guardDialog);
        } else {
            proceedAction.run();
        }
    }

    private void showActiveProjectInfo() {
        WebProject project = stateManager.getProject();
        if (project == null) {
            feedback(R.string.wp_no_project_selected);
            return;
        }
        File diskRoot = stateManager.getDiskRoot();
        AppExecutors.io().execute(() -> {
            ProjectStructureReport report = WebPreviewManager.rescanProject(activity, project);
            if ((report == null || report.allFiles == null || report.allFiles.isEmpty())
                    && diskRoot != null && diskRoot.isDirectory()) {
                report = WebProjectDetector.detectSync(diskRoot);
                report.displayTitle = project.displayName;
            }
            final ProjectStructureReport finalReport = report;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (finalReport != null) {
                    WebPreviewUiHelper.showProjectStructureDialog(activity, finalReport, entryRel -> {
                        if (entryRel != null && !entryRel.isEmpty()) {
                            webPreview.getEngine().loadEntry(entryRel);
                            openFileInEditor(entryRel, null);
                        }
                    });
                } else {
                    String info = project.displayName + "\n"
                            + (project.originalPath != null ? project.originalPath : project.safeEntryPath());
                    AlertDialog infoDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                            .setTitle(R.string.wp_lc_project_info)
                            .setMessage(info)
                            .setPositiveButton(android.R.string.ok, null));
                    applyChrome(infoDialog);
                }
            });
        });
    }

    private void showWorkspaceHelp() {
        AlertDialog helpDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.wp_lc_workspace_help)
                .setMessage(R.string.wp_lc_workspace_help_msg)
                .setPositiveButton(android.R.string.ok, null));
        applyChrome(helpDialog);
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    // This layout has no bottom bar, so feedback is unanchored. A null
    // message (exception without one) shows nothing, matching the former
    // blank-Toast outcome without a null-text Snackbar.
    private void feedback(@Nullable CharSequence message) {
        if (message == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, null);
    }

    private void feedback(@StringRes int messageRes) {
        feedback(activity.getString(messageRes));
    }

    private void syncToggleVisuals() {
        boolean syncOn = stateManager.isLiveSyncEnabled();
        liveSyncBtn.setSelected(syncOn);
        int syncTint = resolveThemeColor(syncOn
                ? com.google.android.material.R.attr.colorPrimary
                : com.google.android.material.R.attr.colorOnSurfaceVariant);
        ImageViewCompat.setImageTintList(liveSyncIcon, ColorStateList.valueOf(syncTint));
        ImageViewCompat.setImageTintList(liveSyncDot,
                ColorStateList.valueOf(syncOn ? 0xFF2E7D32 : 0xFF9E9E9E));
        String syncDesc = activity.getString(syncOn ? R.string.wp_lc_live_sync_on : R.string.wp_lc_live_sync_off);
        liveSyncBtn.setContentDescription(syncDesc);
        TooltipCompat.setTooltipText(liveSyncBtn, syncDesc);

        boolean trackOn = stateManager.isCodeTrackingEnabled();
        trackCodeBtn.setSelected(trackOn);
        int trackTint = resolveThemeColor(trackOn
                ? com.google.android.material.R.attr.colorPrimary
                : com.google.android.material.R.attr.colorOnSurfaceVariant);
        ImageViewCompat.setImageTintList(trackCodeBtn, ColorStateList.valueOf(trackTint));
        String trackDesc = activity.getString(trackOn ? R.string.wp_lc_track_code_on : R.string.wp_lc_track_code_off);
        trackCodeBtn.setContentDescription(trackDesc);
        TooltipCompat.setTooltipText(trackCodeBtn, trackDesc);
    }

    private int resolveThemeColor(int attr) {
        return MaterialColors.getColor(activity, attr, 0xFFBB86FC);
    }

    private void toggleEruda() {
        if (stateManager.getProject() == null) {
            feedback(R.string.wp_no_project_selected);
            return;
        }
        if (!erudaController.isOpen()) {
            codeEditor.saveActiveViewportState();
            dismissSoftKeyboard();
        }
        erudaController.toggle();
    }

    private void applyErudaPanelState(boolean visible) {
        if (visible) {
            codeEditor.saveActiveViewportState();
            dismissSoftKeyboard();
            panelController.setErudaOpen(true);
            panelController.applyErudaSplitLayout();
        } else {
            panelController.setErudaOpen(false);
            codeEditor.restoreActiveViewportAfterShow();
        }
        updateErudaToolbarButton(visible);
    }

    private void updateErudaToolbarButton(boolean active) {
        if (erudaBtn == null) return;
        erudaBtn.setVisibility(View.VISIBLE);
        erudaBtn.setImageResource(active ? R.drawable.code_24px : R.drawable.ic_eruda_devtools_24);
        int attr = active
                ? com.google.android.material.R.attr.colorPrimary
                : com.google.android.material.R.attr.colorOnSurface;
        int tint = MaterialColors.getColor(erudaBtn, attr, 0xFFFFFFFF);
        ImageViewCompat.setImageTintList(erudaBtn, ColorStateList.valueOf(tint));
        String desc = activity.getString(active
                ? R.string.wp_eruda_back_to_editor
                : R.string.wp_eruda_dev_tools);
        erudaBtn.setContentDescription(desc);
        TooltipCompat.setTooltipText(erudaBtn, desc);
    }

    private void dismissSoftKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && activity.getWindow() != null) {
                imm.hideSoftInputFromWindow(activity.getWindow().getDecorView().getWindowToken(), 0);
            }
        } catch (Exception ignored) {
        }
    }

    private List<String> discoverInitialLinkedTabs(String entryRel, String html) {
        List<String> out = new ArrayList<>();
        if (html == null) return out;
        String baseDir = "";
        int slash = entryRel.lastIndexOf('/');
        if (slash >= 0) baseDir = entryRel.substring(0, slash + 1);

        Matcher cssM = LINK_CSS_PATTERN.matcher(html);
        while (cssM.find()) {
            String resolved = resolveLocalRelative(baseDir, cssM.group(1));
            if (resolved != null && !out.contains(resolved)) {
                out.add(resolved);
                break;
            }
        }
        Matcher jsM = SCRIPT_JS_PATTERN.matcher(html);
        while (jsM.find()) {
            String resolved = resolveLocalRelative(baseDir, jsM.group(1));
            if (resolved != null && !out.contains(resolved)) {
                out.add(resolved);
                break;
            }
        }
        return out;
    }

    private static String resolveLocalRelative(String baseDir, String rawHref) {
        if (rawHref == null) return null;
        String clean = rawHref.split("\\?")[0].split("#")[0].trim();
        if (clean.isEmpty() || clean.contains("://") || clean.startsWith("//") || clean.startsWith("data:")) {
            return null;
        }
        if (clean.startsWith("/")) clean = clean.substring(1);
        else clean = baseDir + clean;
        String norm = HtmlEntryPointResolver.normalizeRelativePath(clean);
        return norm.contains("..") ? null : norm;
    }

    @Nullable
    private String readProjectFileText(@Nullable WebProject project, @Nullable File diskRoot, String relPath) {
        if (diskRoot != null) {
            String text = LivePreviewSyncEngine.readDiskText(diskRoot, relPath);
            if (text != null) return text;
        }
        if (project != null && project.type == WebProjectType.SAF_TREE) {
            try {
                if (project.originalPath != null && SafFs.isSafPath(project.originalPath)) {
                    SafFs.init(activity.getApplicationContext());
                    File wrapped = SafFs.wrap(new File(project.originalPath));
                    if (wrapped instanceof SafFile sf) {
                        SafFile target = WebProjectDetector.findSafByRelPath(sf, relPath);
                        if (target != null && !target.isDirectory()) {
                            return LivePreviewSyncEngine.readStreamUtf8(SafFs.openInput(target));
                        }
                    }
                }
                if (project.safTreeUri != null && !project.safTreeUri.isEmpty()) {
                    Uri treeUri = Uri.parse(project.safTreeUri);
                    String docId = android.provider.DocumentsContract.getTreeDocumentId(treeUri);
                    for (String seg : relPath.split("/")) {
                        if (seg.isEmpty()) continue;
                        Uri kids = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId);
                        String nextId = null;
                        try (android.database.Cursor c = activity.getContentResolver().query(
                                kids,
                                new String[]{android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                                        android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                                null, null, null)) {
                            if (c != null) {
                                while (c.moveToNext()) {
                                    if (seg.equals(c.getString(1))) {
                                        nextId = c.getString(0);
                                        break;
                                    }
                                }
                            }
                        }
                        if (nextId == null) return null;
                        docId = nextId;
                    }
                    Uri docUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri, docId);
                    InputStream is = activity.getContentResolver().openInputStream(docUri);
                    if (is != null) return LivePreviewSyncEngine.readStreamUtf8(is);
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static String defaultTemplateForPath(String relPath) {
        return switch (WorkspaceStateManager.detectLanguage(relPath)) {
            case HTML -> "<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"UTF-8\">\n  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n  <title>Page</title>\n</head>\n<body>\n  <h1>New Page</h1>\n</body>\n</html>\n";
            case CSS -> "/* Stylesheet */\nbody {\n  margin: 0;\n  font-family: sans-serif;\n}\n";
            case JS -> "// JavaScript\ndocument.addEventListener('DOMContentLoaded', () => {\n  console.log('Ready');\n});\n";
            case JSON -> "{\n  \"name\": \"project\"\n}\n";
            case SVG -> "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 100 100\">\n  <circle cx=\"50\" cy=\"50\" r=\"40\" fill=\"#7C3AED\" />\n</svg>\n";
            default -> "";
        };
    }

    @Nullable
    public String getActiveProjectName() {
        WebProject project = stateManager.getProject();
        return project != null ? project.displayName : null;
    }
}
