package io.github.abdurazaaqmohammed.ui.viewer.web;

import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.viewer.web.ViewportProfile;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewPort;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewViewportPort;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.feature.webpreview.engine.WebViewEngine;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;
import io.github.abdurazaaqmohammed.feature.webpreview.tools.JavaScriptConsole;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.feature.webpreview.ui.WebPreviewUiHelper;

/**
 * Tool B: Responsive Inspector — independent activity for testing viewport presets,
 * custom dimensions, orientation, zoom level, and DPR simulation.
 */
public class ResponsiveInspectorActivity extends BaseActivity {

    @Override
    protected boolean shouldAutoMinimize() {
        return false;
    }

    private final WebPreviewViewportPort inspector = ServiceLocator.get().webPreviewViewportPort();
    private final WebPreviewPort webPreviewPort = ServiceLocator.get().webPreviewPort();
    private WebViewEngine engine;
    private WebProject currentProject;

    private MaterialToolbar toolbar;
    private ProgressBar progressBar;
    private MaterialCardView deviceFrame;
    private View stageContainer;
    private View emptyState;
    private TextView readout;
    private TextInputEditText widthInput;
    private TextInputEditText heightInput;
    private MaterialButton dprBtn;
    private boolean updatingInputsProgrammatically = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_web_responsive_inspector);

        toolbar = findViewById(R.id.ri_toolbar);
        toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.getMenu().add(0, 1, 0, R.string.wp_switch_project).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, 2, 1, R.string.web_preview_studio_title).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, 3, 2, R.string.minimize).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                WebPreviewUiHelper.showProjectSwitcher(this, this::loadProject);
                return true;
            }
            if (item.getItemId() == 2) {
                WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.STUDIO, currentProject);
                return true;
            }
            if (item.getItemId() == 3) {
                MinimizedEditors.minimize(this, getMinimizeTitle());
                return true;
            }
            return false;
        });
        PopupMenus.installOverflowButtonLongClick(toolbar,
                () -> MinimizedEditors.minimize(this, getMinimizeTitle()));

        progressBar = findViewById(R.id.ri_progress);
        deviceFrame = findViewById(R.id.ri_device_frame);
        stageContainer = findViewById(R.id.ri_stage_container);
        emptyState = findViewById(R.id.ri_empty_state);
        readout = findViewById(R.id.ri_dimensions_readout);
        widthInput = findViewById(R.id.ri_width_input);
        heightInput = findViewById(R.id.ri_height_input);
        dprBtn = findViewById(R.id.ri_dpr_btn);

        WebView webView = findViewById(R.id.ri_webview);
        engine = new WebViewEngine(this, webView, new JavaScriptConsole());
        engine.setCallbacks(new WebViewEngine.EngineCallbacks() {
            @Override
            public void onPageProgress(int progress) {
                progressBar.setProgress(progress);
                progressBar.setVisibility(progress < 100 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onPageLoaded(String relativePath, String title) {
                engine.applyViewportMetaOverride(inspector.getWidthPx(), inspector.getDpr());
            }

            @Override
            public void onExternalNavigationBlocked(Uri uri) {
                WebPreviewUiHelper.confirmExternalNavigation(ResponsiveInspectorActivity.this, uri);
            }
        });

        ChipGroup presets = findViewById(R.id.ri_preset_chips);
        final List<ViewportProfile> viewportPresets = inspector.getPresets();
        presets.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            ViewportProfile chosen = null;
            if (id == R.id.chip_mobile_s) chosen = viewportPresets.get(0);
            else if (id == R.id.chip_mobile_m) chosen = viewportPresets.get(1);
            else if (id == R.id.chip_mobile_l) chosen = viewportPresets.get(2);
            else if (id == R.id.chip_tablet) chosen = viewportPresets.get(3);
            else if (id == R.id.chip_desktop) chosen = viewportPresets.get(4);
            if (chosen != null) {
                inspector.selectPreset(chosen);
                syncInputsFromInspector();
                fitAndApplyFrame();
            }
        });

        TextWatcher dimWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (updatingInputsProgrammatically) return;
                Integer w = parsePositiveInt(widthInput.getText());
                Integer h = parsePositiveInt(heightInput.getText());
                if (w != null && h != null && w >= 200 && h >= 240) {
                    inspector.setCustomDimensions(w, h);
                    applyViewportFrame();
                }
            }
        };
        widthInput.addTextChangedListener(dimWatcher);
        heightInput.addTextChangedListener(dimWatcher);

        findViewById(R.id.ri_rotate_btn).setOnClickListener(v -> {
            inspector.toggleOrientation();
            syncInputsFromInspector();
            fitAndApplyFrame();
        });

        dprBtn.setOnClickListener(v -> {
            float cur = inspector.getDpr();
            float next = cur < 1.5f ? 2.0f : (cur < 2.5f ? 3.0f : 1.0f);
            inspector.setDpr(next);
            applyViewportFrame();
        });

        findViewById(R.id.ri_zoom_out).setOnClickListener(v -> {
            inspector.setZoomPercent(inspector.getZoomPercent() - 15);
            applyViewportFrame();
        });
        findViewById(R.id.ri_zoom_in).setOnClickListener(v -> {
            inspector.setZoomPercent(inspector.getZoomPercent() + 15);
            applyViewportFrame();
        });
        findViewById(R.id.ri_zoom_fit).setOnClickListener(v -> fitAndApplyFrame());

        emptyState.setOnClickListener(v ->
                WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.STUDIO, null));

        EditorLongPressHints.showMinimizeOnlyHint(
                this, "responsive_inspector", R.string.tool_web_responsive_title);
        ParkedResponsiveState parked = takeParkedState(ParkedResponsiveState.class);
        if (parked != null) {
            inspector.setCustomDimensions(parked.widthPx, parked.heightPx);
            inspector.setDpr(parked.dpr);
            inspector.setZoomPercent(parked.zoomPercent);
            syncInputsFromInspector();
            applyViewportFrame();
            loadProject(parked.project != null
                    ? parked.project : WebPreviewManager.resolveProjectFromIntent(this, getIntent()));
            return;
        }
        applyViewportFrame();
        loadProject(WebPreviewManager.resolveProjectFromIntent(this, getIntent()));
    }

    @Override
    protected String getMinimizeTitle() {
        return MinimizedEditors.composeLabel(this, R.string.tool_web_responsive_title,
                currentProject != null ? currentProject.displayName : null);
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        return new ParkedResponsiveState(
                currentProject,
                inspector.getWidthPx(),
                inspector.getHeightPx(),
                inspector.getDpr(),
                inspector.getZoomPercent());
    }

    private static final class ParkedResponsiveState implements MinimizedEditors.ParkedState {
        final WebProject project;
        final int widthPx;
        final int heightPx;
        final float dpr;
        final int zoomPercent;

        ParkedResponsiveState(WebProject project, int widthPx, int heightPx,
                              float dpr, int zoomPercent) {
            this.project = project;
            this.widthPx = widthPx;
            this.heightPx = heightPx;
            this.dpr = dpr;
            this.zoomPercent = zoomPercent;
        }

        @Override
        public void discard() {
        }
    }

    private void loadProject(@Nullable WebProject project) {
        currentProject = project;
        if (project == null) {
            emptyState.setVisibility(View.VISIBLE);
            return;
        }
        emptyState.setVisibility(View.GONE);
        toolbar.setSubtitle(project.displayName + " · " + project.safeEntryPath());
        webPreviewPort.markProjectPreviewed(project.id);

        AppExecutors.io().execute(() -> {
            try {
                File root = WebPreviewManager.prepareWorkspaceRoot(this, project);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    engine.bindProject(project, root);
                    engine.loadEntry(project.safeEntryPath());
                    stageContainer.post(this::fitAndApplyFrame);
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

    private void syncInputsFromInspector() {
        updatingInputsProgrammatically = true;
        widthInput.setText(String.valueOf(inspector.getWidthPx()));
        heightInput.setText(String.valueOf(inspector.getHeightPx()));
        updatingInputsProgrammatically = false;
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // Manifest suppresses rotation recreation, so the frame must be refitted here.
        if (stageContainer != null) {
            stageContainer.post(this::fitAndApplyFrame);
        }
    }

    private void fitAndApplyFrame() {
        int availW = stageContainer.getWidth();
        int availH = stageContainer.getHeight();
        if (availW > 0 && availH > 0) {
            float density = getResources().getDisplayMetrics().density;
            inspector.setZoomPercent(inspector.computeFitZoom(availW, availH, density));
        }
        applyViewportFrame();
    }

    private void applyViewportFrame() {
        float density = getResources().getDisplayMetrics().density;
        float scale = inspector.getZoomPercent() / 100f;
        int frameW = Math.max(120, Math.round(inspector.getWidthPx() * density * scale));
        int frameH = Math.max(140, Math.round(inspector.getHeightPx() * density * scale));

        ViewGroup.LayoutParams lp = deviceFrame.getLayoutParams();
        lp.width = frameW;
        lp.height = frameH;
        deviceFrame.setLayoutParams(lp);

        String orient = getString(inspector.isLandscape() ? R.string.wp_ri_landscape : R.string.wp_ri_portrait);
        String dprStr = String.valueOf(inspector.getDpr());
        dprBtn.setText(dprStr + "x");
        readout.setText(getString(R.string.wp_ri_dimensions_readout,
                inspector.getWidthPx(), inspector.getHeightPx(), orient, dprStr, inspector.getZoomPercent()));

        engine.applyViewportMetaOverride(inspector.getWidthPx(), inspector.getDpr());
    }

    private static Integer parsePositiveInt(Editable text) {
        if (text == null) return null;
        try {
            int val = Integer.parseInt(text.toString().trim());
            return val > 0 ? val : null;
        } catch (Exception e) {
            return null;
        }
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
        if (engine != null) engine.destroy();
        super.onDestroy();
    }
}
