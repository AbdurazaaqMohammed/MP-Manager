package io.github.abdurazaaqmohammed.ui.webpreview.livecoding;

import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.LivePreviewSyncEngine;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.PreviewElementHighlighter;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.util.TypedValue;
import android.view.View;
import android.webkit.WebView;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.core.widget.ImageViewCompat;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.webpreview.engine.WebViewEngine;
import io.github.abdurazaaqmohammed.domain.viewer.web.JavaScriptConsole;
import io.github.abdurazaaqmohammed.domain.viewer.web.WorkspaceStateManager;

/**
 * Manages the Live Web Preview panel inside Live Reload: WebView engine lifecycle,
 * expand/immersive controls, manual refresh, runtime issue banner, and highlight overlay hooks.
 */
public final class LiveWebPreview {

    public interface ActionsListener {
        void onManualRefreshRequested();
        void onExpandToggleRequested();
        void onImmersiveToggleRequested(boolean immersive);
        void onInspectTapToggled(boolean enabled);
        void onPreviewLoaded(String relativePath);
        void onWebViewRecreated();
        void onIssueBannerClicked(LivePreviewSyncEngine.PreviewIssue issue);
        void onExternalNavigationRequested(Uri uri);
    }

    private final View rootView;
    private final WebView webView;
    private final WebViewEngine engine;
    private final PreviewElementHighlighter highlighter;
    private final WorkspaceStateManager stateManager;

    private final ProgressBar progressBar;
    private final TextView trackingPill;
    private final ImageButton inspectBtn;
    private final View emptyState;
    private final View errorBanner;
    private final TextView errorText;

    private ActionsListener actionsListener;
    private LivePreviewSyncEngine.PreviewIssue currentIssue;

    public LiveWebPreview(View root, WorkspaceStateManager stateManager) {
        this.rootView = root;
        this.stateManager = stateManager;
        this.webView = root.findViewById(R.id.lr_webview);
        this.progressBar = root.findViewById(R.id.lr_progress);
        this.trackingPill = root.findViewById(R.id.lr_tracking_pill);
        this.inspectBtn = root.findViewById(R.id.lr_preview_inspect_btn);
        this.emptyState = root.findViewById(R.id.lr_empty_state);
        this.errorBanner = root.findViewById(R.id.lr_preview_error_banner);
        this.errorText = root.findViewById(R.id.lr_preview_error_text);

        this.engine = new WebViewEngine(root.getContext(), webView, new JavaScriptConsole());
        this.highlighter = new PreviewElementHighlighter(webView);

        this.engine.setCallbacks(new WebViewEngine.EngineCallbacks() {
            @Override
            public void onPageProgress(int progress) {
                progressBar.setProgress(progress);
                progressBar.setVisibility(progress < 100 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onPageLoaded(String relativePath, String title) {
                highlighter.onPageFinished(stateManager.isCodeTrackingEnabled());
                if (actionsListener != null) {
                    actionsListener.onPreviewLoaded(relativePath);
                }
            }

            @Override
            public void onExternalNavigationBlocked(Uri uri) {
                if (actionsListener != null) {
                    actionsListener.onExternalNavigationRequested(uri);
                }
            }

            @Override
            public void onWebViewRecreated(WebView newWebView) {
                highlighter.rebindWebView(newWebView);
                if (actionsListener != null) {
                    actionsListener.onWebViewRecreated();
                }
            }
        });

        root.findViewById(R.id.lr_preview_refresh_btn).setOnClickListener(v -> {
            if (actionsListener != null) actionsListener.onManualRefreshRequested();
        });
        root.findViewById(R.id.lr_preview_expand_btn).setOnClickListener(v -> {
            if (actionsListener != null) actionsListener.onExpandToggleRequested();
        });
        root.findViewById(R.id.lr_preview_fs_back).setOnClickListener(v -> {
            if (actionsListener != null) actionsListener.onExpandToggleRequested();
        });
        root.findViewById(R.id.lr_preview_immersive_btn).setOnClickListener(v -> {
            boolean next = !stateManager.isImmersivePreview();
            if (actionsListener != null) actionsListener.onImmersiveToggleRequested(next);
        });
        root.findViewById(R.id.lr_immersive_exit_chip).setOnClickListener(v -> {
            if (actionsListener != null) actionsListener.onImmersiveToggleRequested(false);
        });
        inspectBtn.setOnClickListener(v -> {
            boolean next = !stateManager.isInspectTapActive();
            setInspectTapActive(next);
            if (actionsListener != null) actionsListener.onInspectTapToggled(next);
        });
        errorBanner.setOnClickListener(v -> {
            if (currentIssue != null && actionsListener != null) {
                actionsListener.onIssueBannerClicked(currentIssue);
            }
        });
        root.findViewById(R.id.lr_preview_error_close).setOnClickListener(v -> clearErrorBanner());
    }

    public void setActionsListener(ActionsListener listener) {
        this.actionsListener = listener;
    }

    public WebViewEngine getEngine() {
        return engine;
    }

    public PreviewElementHighlighter getHighlighter() {
        return highlighter;
    }

    public void showEmptyState(boolean empty) {
        emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    public void setInspectTapActive(boolean active) {
        stateManager.setInspectTapActive(active);
        highlighter.setInspectTapEnabled(active);
        inspectBtn.setSelected(active);
        int color = resolveThemeColor(active
                ? com.google.android.material.R.attr.colorPrimary
                : com.google.android.material.R.attr.colorOnSurfaceVariant);
        ImageViewCompat.setImageTintList(inspectBtn, ColorStateList.valueOf(color));
    }

    public void updateTrackingBadge(String label) {
        if (label == null || label.isEmpty()) {
            trackingPill.setVisibility(View.INVISIBLE);
            trackingPill.setText("");
        } else {
            trackingPill.setVisibility(View.VISIBLE);
            trackingPill.setText(label);
        }
    }

    public void showErrorBanner(LivePreviewSyncEngine.PreviewIssue issue) {
        this.currentIssue = issue;
        if (issue == null || issue.message == null || issue.message.isEmpty()) {
            clearErrorBanner();
            return;
        }
        errorText.setText(issue.message);
        errorBanner.setVisibility(View.VISIBLE);
    }

    public void clearErrorBanner() {
        this.currentIssue = null;
        errorBanner.setVisibility(View.GONE);
    }

    public void onResume() {
        engine.onResume();
    }

    public void onPause() {
        engine.onPause();
    }

    public void destroy() {
        highlighter.destroy();
        engine.destroy();
    }

    private int resolveThemeColor(int attr) {
        TypedValue tv = new TypedValue();
        if (rootView.getContext().getTheme().resolveAttribute(attr, tv, true)) {
            return tv.data;
        }
        return 0xFFBB86FC;
    }
}
