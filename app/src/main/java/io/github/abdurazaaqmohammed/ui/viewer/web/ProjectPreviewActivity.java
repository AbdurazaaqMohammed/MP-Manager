package io.github.abdurazaaqmohammed.ui.viewer.web;

import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.view.GravityCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.viewer.web.ProjectStructureReport;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewPort;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.feature.webpreview.engine.WebViewEngine;
import io.github.abdurazaaqmohammed.feature.webpreview.tools.ErudaDevToolsController;
import io.github.abdurazaaqmohammed.feature.webpreview.ui.icons.AnimatedBadgeViewHelper;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.feature.webpreview.ui.WebPreviewUiHelper;

/**
 * Tool D: Project Preview — dedicated multi-page project previewer with an integrated
 * Project File Explorer drawer, HTML entry switcher, structure inspection, and relative path navigation.
 */
public class ProjectPreviewActivity extends BaseActivity {

    @Override
    protected boolean shouldAutoMinimize() {
        return false;
    }

    private static final int MENU_REFRESH = 1;
    private static final int MENU_SWITCH_PROJECT = 2;
    private static final int MENU_LIVE_RELOAD = 3;
    private static final int MENU_RESPONSIVE = 4;
    private static final int MENU_CONSOLE = 5;
    private static final int MENU_ERUDA_OVERFLOW = 6;
    private static final int MENU_MINIMIZE = 7;

    private DrawerLayout drawer;
    private MaterialToolbar toolbar;
    private ImageButton erudaBtn;
    private ProgressBar progressBar;
    private TextView currentPageLabel;
    private View emptyState;
    private View explorerEmpty;
    private View erudaCloseChip;
    private ExplorerAdapter explorerAdapter;
    private MenuItem erudaOverflowItem;

    private final WebPreviewPort webPreviewPort = ServiceLocator.get().webPreviewPort();
    private WebViewEngine engine;
    private ErudaDevToolsController erudaController;
    private WebProject currentProject;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_web_project_preview);

        drawer = findViewById(R.id.pp_drawer);
        toolbar = findViewById(R.id.pp_toolbar);
        erudaBtn = findViewById(R.id.pp_btn_eruda);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> handleBack());
        if (erudaBtn != null) {
            erudaBtn.setOnClickListener(v -> toggleEruda());
        }
        toolbar.getMenu().add(0, MENU_REFRESH, 0, R.string.wp_lr_manual_refresh)
                .setIcon(R.drawable.ic_refresh).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        toolbar.getMenu().add(0, MENU_SWITCH_PROJECT, 1, R.string.wp_switch_project).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, MENU_LIVE_RELOAD, 2, R.string.tool_web_live_reload_title).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, MENU_RESPONSIVE, 3, R.string.tool_web_responsive_title).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, MENU_CONSOLE, 4, R.string.tool_web_console_title).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        erudaOverflowItem = toolbar.getMenu().add(0, MENU_ERUDA_OVERFLOW, 5, R.string.wp_eruda_dev_tools)
                .setCheckable(true);
        erudaOverflowItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, MENU_MINIMIZE, 6, R.string.minimize).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case MENU_MINIMIZE -> {
                    MinimizedEditors.minimize(this, getMinimizeTitle());
                    return true;
                }
                case MENU_ERUDA_OVERFLOW -> {
                    toggleEruda();
                    return true;
                }
                case MENU_REFRESH -> {
                    if (currentProject != null) engine.loadEntry(engine.getCurrentRelativePath());
                    return true;
                }
                case MENU_SWITCH_PROJECT -> {
                    WebPreviewUiHelper.showProjectSwitcher(this, p -> loadProject(toDomainProject(p)));
                    return true;
                }
                case MENU_LIVE_RELOAD -> {
                    WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.LIVE_RELOAD, toFeatureProject(currentProject));
                    return true;
                }
                case MENU_RESPONSIVE -> {
                    WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.RESPONSIVE_INSPECTOR, toFeatureProject(currentProject));
                    return true;
                }
                case MENU_CONSOLE -> {
                    WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.JS_CONSOLE, toFeatureProject(currentProject));
                    return true;
                }
            }
            return false;
        });
        PopupMenus.installOverflowButtonLongClick(toolbar,
                () -> MinimizedEditors.minimize(this, getMinimizeTitle()));

        progressBar = findViewById(R.id.pp_progress);
        currentPageLabel = findViewById(R.id.pp_current_page);
        emptyState = findViewById(R.id.pp_empty_state);
        explorerEmpty = findViewById(R.id.pp_explorer_empty);
        erudaCloseChip = findViewById(R.id.pp_eruda_close_chip);

        WebView webView = findViewById(R.id.pp_webview);
        engine = new WebViewEngine(this, webView, null);
        erudaController = new ErudaDevToolsController(engine, ErudaDevToolsController.LayoutMode.DOCKED_PANEL);
        erudaController.setStateListener(this::updateErudaUiState);
        updateErudaUiState(false);
        if (erudaCloseChip != null) {
            erudaCloseChip.setOnClickListener(v -> erudaController.setVisible(false));
        }

        engine.setCallbacks(new WebViewEngine.EngineCallbacks() {
            @Override
            public void onPageProgress(int progress) {
                progressBar.setProgress(progress);
                progressBar.setVisibility(progress < 100 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onPageLoaded(String relativePath, String title) {
                currentPageLabel.setText(getString(R.string.wp_pp_current_page, relativePath));
                explorerAdapter.setActivePath(relativePath);
                if (erudaController != null) erudaController.onPageLoaded();
            }

            @Override
            public void onExternalNavigationBlocked(Uri uri) {
                WebPreviewUiHelper.confirmExternalNavigation(ProjectPreviewActivity.this, uri);
            }

            @Override
            public void onWebViewRecreated(WebView newWebView) {
                if (erudaController != null) erudaController.onWebViewRecreated();
            }
        });

        RecyclerView explorerList = findViewById(R.id.pp_explorer_list);
        explorerList.setLayoutManager(new LinearLayoutManager(this));
        explorerAdapter = new ExplorerAdapter();
        explorerList.setAdapter(explorerAdapter);

        findViewById(R.id.pp_btn_explorer).setOnClickListener(v -> {
            if (drawer.isDrawerOpen(GravityCompat.START)) drawer.closeDrawer(GravityCompat.START);
            else drawer.openDrawer(GravityCompat.START);
        });

        findViewById(R.id.pp_btn_switch_entry).setOnClickListener(v -> {
            if (currentProject == null) return;
            WebPreviewUiHelper.showEntryPointChooser(this, currentProject.availableEntries,
                    engine.getCurrentRelativePath(), chosen -> {
                        webPreviewPort.setProjectEntryPoint(currentProject.id, chosen);
                        currentProject.entryPointRelativePath = chosen;
                        engine.loadEntry(chosen);
                    });
        });

        findViewById(R.id.pp_btn_inspect).setOnClickListener(v -> {
            if (currentProject == null) return;
            AppExecutors.io().execute(() -> {
                ProjectStructureReport report = webPreviewPort.rescanProject(currentProject);
                runOnUiThread(() -> WebPreviewUiHelper.showProjectStructureDialog(this, toFeatureReport(report), entry -> {
                    webPreviewPort.setProjectEntryPoint(currentProject.id, entry);
                    currentProject.entryPointRelativePath = entry;
                    engine.loadEntry(entry);
                }));
            });
        });

        emptyState.setOnClickListener(v ->
                WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.STUDIO, null));

        EditorLongPressHints.showMinimizeOnlyHint(
                this, "project_preview", R.string.tool_web_project_preview_title);
        ParkedProjectPreviewState parked = takeParkedState(ParkedProjectPreviewState.class);
        if (parked != null && parked.project != null) {
            pendingRestoreEruda = parked.erudaOpen;
            if (parked.relativePath != null && !parked.relativePath.isEmpty()) {
                parked.project.entryPointRelativePath = parked.relativePath;
            }
            loadProject(parked.project);
            return;
        }
        String projectId = getIntent() != null
                ? getIntent().getStringExtra(WebPreviewPort.EXTRA_PROJECT_ID) : null;
        WebProject initial = webPreviewPort.resolveInitialProject(projectId);
        String forcedEntry = getIntent() != null ? getIntent().getStringExtra(WebPreviewPort.EXTRA_ENTRY_PATH) : null;
        if (initial != null && forcedEntry != null && !forcedEntry.isEmpty()) {
            initial.entryPointRelativePath = forcedEntry;
        }
        loadProject(initial);
    }

    private boolean pendingRestoreEruda;

    @Override
    protected String getMinimizeTitle() {
        return MinimizedEditors.composeLabel(this, R.string.tool_web_project_preview_title,
                currentProject != null ? currentProject.displayName : null);
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        String relPath = engine != null ? engine.getCurrentRelativePath() : null;
        boolean erudaOpen = erudaController != null && erudaController.isOpen();
        return new ParkedProjectPreviewState(currentProject, relPath, erudaOpen);
    }

    private static final class ParkedProjectPreviewState implements MinimizedEditors.ParkedState {
        final WebProject project;
        final String relativePath;
        final boolean erudaOpen;

        ParkedProjectPreviewState(WebProject project, String relativePath, boolean erudaOpen) {
            this.project = project;
            this.relativePath = relativePath;
            this.erudaOpen = erudaOpen;
        }

        @Override
        public void discard() {
        }
    }

    private void loadProject(@Nullable WebProject project) {
        currentProject = project;
        if (erudaController != null) {
            erudaController.onProjectChanged();
        }
        if (project == null) {
            emptyState.setVisibility(View.VISIBLE);
            explorerAdapter.submit(new ArrayList<>());
            explorerEmpty.setVisibility(View.VISIBLE);
            return;
        }
        emptyState.setVisibility(View.GONE);
        toolbar.setSubtitle(project.displayName);
        webPreviewPort.markProjectPreviewed(project.id);

        AppExecutors.io().execute(() -> {
            try {
                File root = webPreviewPort.prepareWorkspaceRoot(project);
                List<String> files = webPreviewPort.listProjectFiles(project);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    engine.bindProject(toFeatureProject(project), root);
                    engine.loadEntry(project.safeEntryPath());
                    currentPageLabel.setText(getString(R.string.wp_pp_current_page, project.safeEntryPath()));
                    explorerAdapter.submit(files);
                    explorerAdapter.setActivePath(project.safeEntryPath());
                    explorerEmpty.setVisibility(files.isEmpty() ? View.VISIBLE : View.GONE);
                    if (pendingRestoreEruda && erudaController != null) {
                        pendingRestoreEruda = false;
                        erudaController.setVisible(true);
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> feedback(e.getMessage()));
            }
        });
    }

    // This layout has no bottom bar, so feedback is unanchored. A null
    // message (exception without one) shows nothing, matching the former
    // blank-Toast outcome without a null-text Snackbar.
    private void feedback(@Nullable CharSequence message) {
        if (message == null || isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, null);
    }

    private void feedback(@StringRes int messageRes) {
        feedback(getString(messageRes));
    }

    private static WebProject toDomainProject(io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject src) {
        if (src == null) return null;
        WebProject dst = new WebProject();
        dst.id = src.id;
        dst.displayName = src.displayName;
        dst.type = src.type == null ? null
                : io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectType.valueOf(src.type.name());
        dst.originalPath = src.originalPath;
        dst.safTreeUri = src.safTreeUri;
        dst.entryPointRelativePath = src.entryPointRelativePath;
        dst.workspaceCachePath = src.workspaceCachePath;
        dst.archiveProjectSubdir = src.archiveProjectSubdir;
        dst.importTimestamp = src.importTimestamp;
        dst.lastPreviewedTimestamp = src.lastPreviewedTimestamp;
        dst.detectionStatus = src.detectionStatus == null ? null
                : io.github.abdurazaaqmohammed.domain.viewer.web.DetectionStatus.valueOf(src.detectionStatus.name());
        dst.missingDepsCount = src.missingDepsCount;
        dst.availableEntries = src.availableEntries == null
                ? new ArrayList<>() : new ArrayList<>(src.availableEntries);
        return dst;
    }

    private static io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject toFeatureProject(WebProject src) {
        if (src == null) return null;
        io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject dst =
                new io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject();
        dst.id = src.id;
        dst.displayName = src.displayName;
        dst.type = src.type == null ? null
                : io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType.valueOf(src.type.name());
        dst.originalPath = src.originalPath;
        dst.safTreeUri = src.safTreeUri;
        dst.entryPointRelativePath = src.entryPointRelativePath;
        dst.workspaceCachePath = src.workspaceCachePath;
        dst.archiveProjectSubdir = src.archiveProjectSubdir;
        dst.importTimestamp = src.importTimestamp;
        dst.lastPreviewedTimestamp = src.lastPreviewedTimestamp;
        dst.detectionStatus = src.detectionStatus == null ? null
                : io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus.valueOf(src.detectionStatus.name());
        dst.missingDepsCount = src.missingDepsCount;
        dst.availableEntries = src.availableEntries == null
                ? new ArrayList<>() : new ArrayList<>(src.availableEntries);
        return dst;
    }

    private static io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport toFeatureReport(
            ProjectStructureReport src) {
        if (src == null) return null;
        io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport dst =
                new io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport();
        dst.status = src.status == null ? null
                : io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus.valueOf(src.status.name());
        dst.type = src.type == null ? null
                : io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType.valueOf(src.type.name());
        dst.rootPath = src.rootPath;
        dst.displayTitle = src.displayTitle;
        dst.entryPoints = new ArrayList<>();
        if (src.entryPoints != null) {
            for (io.github.abdurazaaqmohammed.domain.viewer.web.HtmlEntryPoint ep : src.entryPoints) {
                if (ep != null) {
                    dst.entryPoints.add(new io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint(
                            ep.relativePath, ep.displayName, ep.priorityScore, ep.isIndex));
                }
            }
        }
        dst.selectedEntry = src.selectedEntry;
        dst.htmlCount = src.htmlCount;
        dst.cssCount = src.cssCount;
        dst.jsCount = src.jsCount;
        dst.imageCount = src.imageCount;
        dst.fontCount = src.fontCount;
        dst.otherAssetCount = src.otherAssetCount;
        dst.missingDependencies = src.missingDependencies == null
                ? new ArrayList<>() : new ArrayList<>(src.missingDependencies);
        dst.allFiles = src.allFiles == null ? new ArrayList<>() : new ArrayList<>(src.allFiles);
        return dst;
    }

    private void toggleEruda() {
        if (currentProject == null) {
            feedback(R.string.wp_no_project_selected);
            return;
        }
        if (erudaController != null) {
            erudaController.toggle();
        }
    }

    private void updateErudaUiState(boolean open) {
        if (erudaCloseChip != null) {
            erudaCloseChip.setVisibility(open ? View.VISIBLE : View.GONE);
        }
        if (erudaOverflowItem != null) {
            erudaOverflowItem.setChecked(open);
            erudaOverflowItem.setTitle(open ? R.string.wp_eruda_close : R.string.wp_eruda_dev_tools);
        }
        if (erudaBtn != null) {
            erudaBtn.setVisibility(View.VISIBLE);
            erudaBtn.setImageResource(open ? R.drawable.ic_preview_monitor_24 : R.drawable.ic_eruda_devtools_24);
            int attr = open
                    ? com.google.android.material.R.attr.colorPrimary
                    : com.google.android.material.R.attr.colorOnSurface;
            int tint = MaterialColors.getColor(erudaBtn, attr, 0xFFFFFFFF);
            ImageViewCompat.setImageTintList(erudaBtn, ColorStateList.valueOf(tint));
            String desc = getString(open ? R.string.wp_eruda_close : R.string.wp_eruda_dev_tools);
            erudaBtn.setContentDescription(desc);
            TooltipCompat.setTooltipText(erudaBtn, desc);
        }
    }

    private void handleBack() {
        if (drawer.isDrawerOpen(GravityCompat.START)) {
            drawer.closeDrawer(GravityCompat.START);
            return;
        }
        if (erudaController != null && erudaController.isOpen()) {
            erudaController.setVisible(false);
            return;
        }
        if (engine != null && engine.canGoBack()) {
            engine.goBack();
            return;
        }
        finish();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        handleBack();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (engine != null) engine.onResume();
    }

    @Override
    protected void onPause() {
        if (engine != null) engine.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (erudaController != null) erudaController.destroy();
        if (engine != null) engine.destroy();
        super.onDestroy();
    }

    private final class ExplorerAdapter extends RecyclerView.Adapter<ExplorerAdapter.VH> {
        private final List<String> files = new ArrayList<>();
        private String activePath = "";

        void submit(List<String> list) {
            files.clear();
            files.addAll(list);
            notifyDataSetChanged();
        }

        void setActivePath(String path) {
            activePath = path == null ? "" : path;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_project_explorer, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            String rel = files.get(position);
            boolean isHtml = webPreviewPort.isHtmlFileName(rel);
            h.path.setText(rel);

            int primary = MaterialColors.getColor(h.itemView, com.google.android.material.R.attr.colorPrimary, 0xFF2E7D32);
            int normal = MaterialColors.getColor(h.itemView, com.google.android.material.R.attr.colorOnSurface, 0xFF000000);
            int muted = MaterialColors.getColor(h.itemView, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF666666);

            boolean isActive = rel.equals(activePath);
            h.path.setTextColor(isActive ? primary : (isHtml ? normal : muted));
            if (isHtml) {
                h.icon.setVisibility(View.GONE);
                AnimatedBadgeViewHelper.bindGlobeOnlyIcon(h.composeIcon, 20, null);
            } else {
                AnimatedBadgeViewHelper.clearIcon(h.composeIcon);
                h.icon.setVisibility(View.VISIBLE);
                h.icon.setImageResource(R.drawable.baseline_insert_drive_file_24);
                h.icon.setColorFilter(isActive ? primary : muted);
            }

            h.itemView.setOnClickListener(v -> {
                if (isHtml) {
                    engine.loadEntry(rel);
                    drawer.closeDrawer(GravityCompat.START);
                } else {
                    ProjectPreviewActivity.this.feedback(
                            rel + " (" + webPreviewPort.guessMimeType(rel) + ")");
                }
            });
        }

        @Override
        public int getItemCount() {
            return files.size();
        }

        static final class VH extends RecyclerView.ViewHolder {
            final ImageView icon;
            final ImageView composeIcon;
            final TextView path;

            VH(View v) {
                super(v);
                icon = v.findViewById(R.id.explorer_file_icon);
                composeIcon = v.findViewById(R.id.explorer_file_compose_icon);
                path = v.findViewById(R.id.explorer_file_path);
            }
        }
    }
}
