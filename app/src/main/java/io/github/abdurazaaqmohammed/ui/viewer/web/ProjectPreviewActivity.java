package io.github.abdurazaaqmohammed.ui.viewer.web;

import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.view.GravityCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.viewer.web.ProjectStructureReport;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewPort;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import androidx.core.widget.TextViewCompat;
import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.feature.webpreview.engine.WebViewEngine;
import io.github.abdurazaaqmohammed.feature.webpreview.tools.ErudaDevToolsController;
import io.github.abdurazaaqmohammed.feature.webpreview.ui.icons.AnimatedBadgeViewHelper;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.ui.webpreview.ui.WebPreviewUiHelper;

/**
 * Tool D: Project Preview - dedicated multi-page project previewer with an integrated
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
    private ProgressBar progressBar;
    private ImageButton erudaBtn;
    private TextView emptyState;
    private TextView explorerEmpty;
    private MaterialCardView erudaCloseChip;
    private boolean pendingRestoreEruda;
    private TextView currentPageLabel;
    private WebView webView;
    private MaterialButton btnEx;
    private MaterialButton btnSwitchEntry;
    private MaterialButton btnInspect;
    private ProjectPreviewExplorerAdapter explorerAdapter;
    private MenuItem erudaOverflowItem;

    private ListPageScaffold scaffold;

    private final WebPreviewPort webPreviewPort = ServiceLocator.get().webPreviewPort();
    private WebViewEngine engine;
    private ErudaDevToolsController erudaController;
    private WebProject currentProject;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        scaffold = ListPageScaffold.bind(this, getString(R.string.tool_web_project_preview_title));
        scaffold.setOnUp(this::handleBack);

        // ---- toolbar ----
        toolbar = scaffold.toolbar();
        toolbar.setId(R.id.pp_toolbar);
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
                    WebPreviewUiHelper.showProjectSwitcher(this, p -> loadProject(p));
                    return true;
                }
                case MENU_LIVE_RELOAD -> {
                    WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.LIVE_RELOAD, currentProject);
                    return true;
                }
                case MENU_RESPONSIVE -> {
                    WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.RESPONSIVE_INSPECTOR, currentProject);
                    return true;
                }
                case MENU_CONSOLE -> {
                    WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.JS_CONSOLE, currentProject);
                    return true;
                }
            }
            return false;
        });
        PopupMenus.installOverflowButtonLongClick(toolbar,
                () -> MinimizedEditors.minimize(this, getMinimizeTitle()));

        // ---- eruda toolbar button ----
        erudaBtn = new ImageButton(this);
        erudaBtn.setId(R.id.pp_btn_eruda);
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        erudaBtn.setBackgroundResource(tv.resourceId);
        int touchTarget = getResources().getDimensionPixelSize(R.dimen.mp_touch_target);
        erudaBtn.setLayoutParams(new ViewGroup.LayoutParams(touchTarget, touchTarget));
        erudaBtn.setVisibility(View.GONE);
        toolbar.addView(erudaBtn, new MaterialToolbar.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END));

        // ---- header ----
        scaffold.header().setVisibility(View.VISIBLE);
        int headerPad = UiButtons.dimen(this, R.dimen.mp_space_md);
        scaffold.header().setPaddingRelative(headerPad, headerPad, headerPad, UiButtons.dimen(this, R.dimen.mp_space_sm));

        // progress bar
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setId(R.id.pp_progress);
        progressBar.setMax(100);
        progressBar.setProgressTintList(ColorStateList.valueOf(
                MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, 0)));
        int barH = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 3, getResources().getDisplayMetrics());
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, barH);
        barLp.topMargin = UiButtons.dimen(this, R.dimen.mp_space_xxs);
        barLp.bottomMargin = UiButtons.dimen(this, R.dimen.mp_space_xxs);
        progressBar.setVisibility(View.GONE);
        scaffold.header().addView(progressBar, barLp);

        // button row
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        btnRow.setGravity(Gravity.CENTER_VERTICAL);
        int btnPad = UiButtons.dimen(this, R.dimen.mp_space_sm);
        btnRow.setPadding(btnPad, UiButtons.dimen(this, R.dimen.mp_space_xs),
                btnPad, UiButtons.dimen(this, R.dimen.mp_space_xs));
        int btnRowBg = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorSurfaceContainerLow, 0);
        btnRow.setBackgroundColor(btnRowBg);
        LinearLayout.LayoutParams btnRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnRowLp.topMargin = UiButtons.dimen(this, R.dimen.mp_space_sm);
        btnRowLp.bottomMargin = UiButtons.dimen(this, R.dimen.mp_space_sm);
        scaffold.header().addView(btnRow, btnRowLp);

        // explorer toggle button
        btnEx = UiButtons.create(this, R.string.wp_pp_explorer, R.drawable.ic_web_layers_24, UiButtons.Variant.TONAL);
        btnEx.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        btnRow.addView(btnEx);

        // current page label
        currentPageLabel = new TextView(this);
        currentPageLabel.setId(R.id.pp_current_page);
        currentPageLabel.setSingleLine(true);
        currentPageLabel.setEllipsize(TextUtils.TruncateAt.START);
        currentPageLabel.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        currentPageLabel.setPadding(btnPad, 0, btnPad, 0);
        btnRow.addView(currentPageLabel);

        // switch entry button
        btnSwitchEntry = UiButtons.create(this, R.string.wp_pp_switch_entry, UiButtons.Variant.TONAL);
        btnSwitchEntry.setId(R.id.pp_btn_switch_entry);
        btnSwitchEntry.setText(R.string.wp_pp_switch_entry);
        btnSwitchEntry.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        btnRow.addView(btnSwitchEntry);

        // inspect button
        btnInspect = UiButtons.create(this, R.string.wp_pp_inspect, R.drawable.ic_inspect, UiButtons.Variant.TONAL);
        btnInspect.setId(R.id.pp_btn_inspect);
        btnInspect.setText(R.string.wp_pp_inspect);
        btnInspect.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        btnRow.addView(btnInspect);

        // ---- body chrome (drawer) ----
        ViewGroup host = (ViewGroup) scaffold.list().getParent();
        host.removeAllViews();

        drawer = new DrawerLayout(this);
        drawer.setId(R.id.pp_drawer);

        // main frame
        FrameLayout mainFrame = new FrameLayout(this);

        // webview
        webView = new WebView(this);
        webView.setId(R.id.pp_webview);
        mainFrame.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // eruda close chip
        erudaCloseChip = new MaterialCardView(this);
        erudaCloseChip.setId(R.id.pp_eruda_close_chip);
        int chipRadius = getResources().getDimensionPixelSize(R.dimen.mp_space_sm);
        erudaCloseChip.setRadius(chipRadius);
        erudaCloseChip.setCardBackgroundColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorSurfaceContainerHigh, 0));
        erudaCloseChip.setElevation(0);
        TextView closeText = new TextView(this);
        closeText.setText(R.string.wp_eruda_close);
        int chipPad = UiButtons.dimen(this, R.dimen.mp_space_sm);
        closeText.setPadding(chipPad, chipPad, chipPad, chipPad);
        erudaCloseChip.addView(closeText, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams chipLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipLp.gravity = Gravity.BOTTOM | Gravity.END;
        chipLp.bottomMargin = UiButtons.dimen(this, R.dimen.mp_space_xl);
        chipLp.rightMargin = UiButtons.dimen(this, R.dimen.mp_space_xl);
        erudaCloseChip.setLayoutParams(chipLp);
        erudaCloseChip.setVisibility(View.GONE);
        mainFrame.addView(erudaCloseChip);

        // empty state (for main webview area)
        emptyState = new TextView(this);
        emptyState.setId(R.id.pp_empty_state);
        emptyState.setGravity(Gravity.CENTER);
        TextViewCompat.setTextAppearance(emptyState, R.style.TextAppearance_MPManager_BodyMedium);
        emptyState.setTextColor(MaterialColors.getColor(emptyState,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF666666));
        int emptyPad = UiButtons.dimen(this, R.dimen.mp_space_lg);
        emptyState.setPaddingRelative(emptyPad, emptyPad, emptyPad, emptyPad);
        emptyState.setText(R.string.no_items_to_display);
        AppFont.applyTo(emptyState);
        mainFrame.addView(emptyState, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        drawer.addView(mainFrame, new DrawerLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // start panel
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setLayoutParams(new DrawerLayout.LayoutParams(
                UiButtons.dimen(this, R.dimen.mp_drawer_width), ViewGroup.LayoutParams.MATCH_PARENT, GravityCompat.START));
        panel.setBackgroundColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorSurfaceContainerLow, 0));
        TextView panelTitle = new TextView(this);
        panelTitle.setText(R.string.wp_pp_explorer);
        panelTitle.setTextSize(16f);
        panelTitle.setPadding(UiButtons.dimen(this, R.dimen.mp_space_md),
                UiButtons.dimen(this, R.dimen.mp_space_md),
                UiButtons.dimen(this, R.dimen.mp_space_md),
                UiButtons.dimen(this, R.dimen.mp_space_xs));
        panel.addView(panelTitle);

        // divider
        View divider = new View(this);
        divider.setBackgroundColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOutlineVariant, 0));
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1);
        divLp.leftMargin = UiButtons.dimen(this, R.dimen.mp_space_md);
        divLp.rightMargin = UiButtons.dimen(this, R.dimen.mp_space_md);
        panel.addView(divider, divLp);

        // reparent scaffold list into panel
        RecyclerView list = scaffold.list();
        list.setId(R.id.pp_explorer_list);
        list.setPadding(UiButtons.dimen(this, R.dimen.mp_space_md),
                UiButtons.dimen(this, R.dimen.mp_space_xs),
                UiButtons.dimen(this, R.dimen.mp_space_md),
                UiButtons.dimen(this, R.dimen.mp_space_xs));
        ((ViewGroup) list.getParent()).removeView(list);
        panel.addView(list, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // explorer empty
        explorerEmpty = new TextView(this);
        explorerEmpty.setId(R.id.pp_explorer_empty);
        explorerEmpty.setGravity(Gravity.CENTER);
        TextViewCompat.setTextAppearance(explorerEmpty, R.style.TextAppearance_MPManager_BodyMedium);
        explorerEmpty.setTextColor(MaterialColors.getColor(explorerEmpty,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF666666));
        int emptyPad2 = UiButtons.dimen(this, R.dimen.mp_space_lg);
        explorerEmpty.setPaddingRelative(emptyPad2, emptyPad2, emptyPad2, emptyPad2);
        explorerEmpty.setText(R.string.no_items_to_display);
        AppFont.applyTo(explorerEmpty);
        explorerEmpty.setVisibility(View.GONE);
        panel.addView(explorerEmpty);

        drawer.addView(panel);
        host.addView(drawer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ---- wire engine ----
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

        explorerAdapter = new ProjectPreviewExplorerAdapter(this::feedback, drawer, engine);
        list.setAdapter(explorerAdapter);

        btnEx.setOnClickListener(v -> {
            if (drawer.isDrawerOpen(GravityCompat.START)) drawer.closeDrawer(GravityCompat.START);
            else drawer.openDrawer(GravityCompat.START);
        });

        btnSwitchEntry.setOnClickListener(v -> {
            if (currentProject == null) return;
            WebPreviewUiHelper.showEntryPointChooser(this, currentProject.availableEntries,
                    engine.getCurrentRelativePath(), chosen -> {
                        webPreviewPort.setProjectEntryPoint(currentProject.id, chosen);
                        currentProject.entryPointRelativePath = chosen;
                        engine.loadEntry(chosen);
                    });
        });

        btnInspect.setOnClickListener(v -> {
            if (currentProject == null) return;
            AppExecutors.io().execute(() -> {
                ProjectStructureReport report = webPreviewPort.rescanProject(currentProject);
                runOnUiThread(() -> WebPreviewUiHelper.showProjectStructureDialog(this, report, entry -> {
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
                    engine.bindProject(project, root);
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
}
