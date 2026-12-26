package io.github.abdurazaaqmohammed.feature.webpreview.tools;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AppCompatDelegate;

import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.webpreview.engine.WebViewEngine;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Shared controller managing a single lazy-loaded, locally bundled official Eruda instance
 * inside an existing {@link WebViewEngine}. Supports both docked overlay mode (Project Preview)
 * and editor-replacement inline split mode (Live Reload) without reloading the active page.
 */
public final class ErudaDevToolsController {

    public enum LayoutMode {
        /** Docked bottom panel inside the WebView with Eruda's native resize handle and hidden floating entry button. */
        DOCKED_PANEL,
        /** Inline container occupying the Live Reload code-editor region while keeping the live preview visible and interactive. */
        EDITOR_REPLACEMENT
    }

    public interface StateListener {
        void onErudaVisibilityChanged(boolean visible);
    }

    public static final String HOST_ELEMENT_ID = "__mp_eruda_host";
    public static final String OVERRIDE_STYLE_ID = "__mp_eruda_override";
    public static final String BRIDGE_NAME = "__mpErudaBridge";
    public static final String ERUDA_SCRIPT_URL =
            WebViewEngine.VIRTUAL_ORIGIN + "/" + WebViewEngine.INTERNAL_ERUDA_PATH;

    private final WebViewEngine engine;
    private final LayoutMode layoutMode;
    private final Handler mainHandler = AppExecutors.mainHandler();

    private StateListener stateListener;
    private boolean open = false;
    private boolean injectingInProgress = false;
    private boolean horizontalSplit = false;
    private float inlineLeftPercent = 0f;
    private float inlineTopPercent = 48f;
    private int panelSizePercent = 56;
    private int pageGeneration = 0;
    private boolean destroyed = false;

    @SuppressLint("AddJavascriptInterface")
    public ErudaDevToolsController(@NonNull WebViewEngine engine, @NonNull LayoutMode layoutMode) {
        this.engine = engine;
        this.layoutMode = layoutMode;
        engine.getWebView().addJavascriptInterface(new ErudaJsBridge(), BRIDGE_NAME);
    }

    public void setStateListener(@Nullable StateListener listener) {
        this.stateListener = listener;
    }

    public boolean isOpen() {
        return open;
    }

    public void toggle() {
        setVisible(!open);
    }

    public void setVisible(boolean visible) {
        if (destroyed || engine.isDestroyed()) return;
        if (!visible) {
            injectingInProgress = false;
            if (open) {
                open = false;
                notifyStateChanged(false);
            }
            hideInPage();
            return;
        }

        if (!isPreviewUrlActive()) {
            MpFeedback.show(engine.getAppContext(),
                    engine.getAppContext().getString(R.string.wp_no_project_selected), null);
            return;
        }

        if (!open) {
            open = true;
            notifyStateChanged(true);
        }
        ensureLoadedAndShow();
    }

    /**
     * Updates docked panel dimensions when Live Reload switches orientation or divider ratio.
     * Takes effect immediately in-place without reloading the page.
     */
    public void updateInlinePlacement(boolean horizontalSplit, int panelSizePercent) {
        int clamped = clampPanelPercent(panelSizePercent);
        this.panelSizePercent = clamped;
        float left = horizontalSplit ? Math.max(25f, Math.min(60f, 100f - clamped)) : 0f;
        float top = horizontalSplit ? 0f : Math.max(25f, Math.min(60f, 100f - clamped));
        updateInlineBounds(horizontalSplit, left, top);
    }

    /**
     * Updates exact inline bounds in viewport percentages so Eruda stays strictly aligned below
     * (or beside) the native separator header and never overlaps the Live Preview region.
     */
    public void updateInlineBounds(boolean horizontalSplit, float leftPercent, float topPercent) {
        this.horizontalSplit = horizontalSplit;
        this.inlineLeftPercent = clampPercent(leftPercent, 0f, 75f);
        this.inlineTopPercent = clampPercent(topPercent, 4f, 82f);
        if (destroyed || engine.isDestroyed() || layoutMode != LayoutMode.EDITOR_REPLACEMENT) return;
        if (!open) return;

        String js = buildUpdatePlacementJs(this.horizontalSplit, this.inlineLeftPercent, this.inlineTopPercent);
        mainHandler.post(() -> {
            if (!destroyed && !engine.isDestroyed()) {
                engine.getWebView().evaluateJavascript(js, null);
            }
        });
    }

    /**
     * Resets Eruda state when switching projects so stale debugging sessions never leak across projects
     * and the new project never initializes Eruda automatically.
     */
    public void onProjectChanged() {
        pageGeneration++;
        injectingInProgress = false;
        boolean wasOpen = open;
        open = false;
        if (wasOpen) {
            notifyStateChanged(false);
        }
        hideInPage();
    }

    /**
     * Called from {@link WebViewEngine.EngineCallbacks#onPageLoaded(String, String)}.
     * Only re-attaches Eruda if the user already has it toggled open for the active project
     * (e.g. after a live reload refresh or in-project page navigation).
     */
    public void onPageLoaded() {
        pageGeneration++;
        injectingInProgress = false;
        if (open && !destroyed && !engine.isDestroyed() && isPreviewUrlActive()) {
            ensureLoadedAndShow();
        }
    }

    @SuppressLint("AddJavascriptInterface")
    public void onWebViewRecreated() {
        if (destroyed || engine.isDestroyed()) return;
        pageGeneration++;
        injectingInProgress = false;
        if (open) {
            open = false;
            notifyStateChanged(false);
        }
        try {
            engine.getWebView().addJavascriptInterface(new ErudaJsBridge(), BRIDGE_NAME);
        } catch (Exception ignored) {
        }
    }

    public void destroy() {
        if (destroyed) return;
        destroyed = true;
        open = false;
        injectingInProgress = false;
        mainHandler.removeCallbacksAndMessages(null);
        if (!engine.isDestroyed()) {
            try {
                WebView wv = engine.getWebView();
                if (wv != null) {
                    wv.removeJavascriptInterface(BRIDGE_NAME);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private boolean isPreviewUrlActive() {
        String url = engine.getWebView().getUrl();
        return url != null && url.startsWith(WebViewEngine.VIRTUAL_ORIGIN);
    }

    private void ensureLoadedAndShow() {
        if (destroyed || engine.isDestroyed() || injectingInProgress) return;
        final int gen = pageGeneration;
        final boolean dark = isAppDarkTheme(engine.getAppContext());
        final String js = buildEnsureAndShowJs(
                ERUDA_SCRIPT_URL,
                layoutMode == LayoutMode.EDITOR_REPLACEMENT,
                horizontalSplit,
                inlineLeftPercent,
                inlineTopPercent,
                panelSizePercent,
                dark,
                gen);

        injectingInProgress = true;
        mainHandler.post(() -> {
            if (destroyed || engine.isDestroyed() || gen != pageGeneration) {
                injectingInProgress = false;
                return;
            }
            engine.getWebView().evaluateJavascript(js, value -> {
                if (value != null && (value.contains("READY") || value.contains("FAILED"))) {
                    injectingInProgress = false;
                }
            });
        });
    }

    private void hideInPage() {
        final String js = buildHideJs(layoutMode == LayoutMode.EDITOR_REPLACEMENT);
        mainHandler.post(() -> {
            if (!destroyed && !engine.isDestroyed()) {
                engine.getWebView().evaluateJavascript(js, null);
            }
        });
    }

    private void notifyStateChanged(boolean visible) {
        StateListener l = this.stateListener;
        if (l != null) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                l.onErudaVisibilityChanged(visible);
            } else {
                mainHandler.post(() -> {
                    if (!destroyed && stateListener != null) {
                        stateListener.onErudaVisibilityChanged(visible);
                    }
                });
            }
        }
    }

    private final class ErudaJsBridge {
        @JavascriptInterface
        public void onInjectComplete(int generation, boolean success, String errorMessage) {
            mainHandler.post(() -> {
                if (destroyed || generation != pageGeneration) return;
                injectingInProgress = false;
                if (!success) {
                    open = false;
                    notifyStateChanged(false);
                    MpFeedback.show(engine.getAppContext(),
                            engine.getAppContext().getString(R.string.wp_eruda_load_failed), null);
                } else if (!open) {
                    hideInPage();
                }
            });
        }

        @JavascriptInterface
        public void onPanelVisibilityChanged(int generation, boolean visible) {
            mainHandler.post(() -> {
                if (destroyed || generation != pageGeneration) return;
                if (open != visible) {
                    open = visible;
                    notifyStateChanged(visible);
                }
            });
        }
    }

    public static int clampPanelPercent(int rawPercent) {
        return Math.max(40, Math.min(75, rawPercent));
    }

    public static float clampPercent(float raw, float min, float max) {
        return Math.max(min, Math.min(max, raw));
    }

    public static boolean isAppDarkTheme(@NonNull Context ctx) {
        try {
            String pluginId = ThemeRegistry.appliedBaseId(ctx);
            if (pluginId != null) {
                int nightMode = ThemeRegistry.modeFor(ctx, pluginId);
                if (nightMode == AppCompatDelegate.MODE_NIGHT_YES) return true;
                if (nightMode == AppCompatDelegate.MODE_NIGHT_NO) return false;
            }
        } catch (Exception ignored) {
        }
        return (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    @VisibleForTesting
    public static String buildHostPlacementCss(boolean inlineEditorMode,
                                               boolean horizontalSplit,
                                               int panelSizePercent) {
        int clamped = clampPanelPercent(panelSizePercent);
        float left = horizontalSplit ? Math.max(25f, Math.min(60f, 100f - clamped)) : 0f;
        float top = horizontalSplit ? 0f : Math.max(25f, Math.min(60f, 100f - clamped));
        return buildHostPlacementCss(inlineEditorMode, horizontalSplit, left, top);
    }

    @VisibleForTesting
    public static String buildHostPlacementCss(boolean inlineEditorMode,
                                               boolean horizontalSplit,
                                               float leftPercent,
                                               float topPercent) {
        if (!inlineEditorMode) {
            return "position:fixed;inset:0;width:100%;height:100%;margin:0;padding:0;"
                    + "pointer-events:none;z-index:2147483647;background:transparent;";
        }
        float left = clampPercent(leftPercent, 0f, 75f);
        float top = clampPercent(topPercent, 4f, 82f);
        if (horizontalSplit) {
            return String.format(Locale.US,
                    "position:fixed;left:%.2f%%;right:0;top:%.2f%%;bottom:0;width:auto;height:auto;"
                            + "margin:0;padding:0;pointer-events:auto;z-index:2147483647;"
                            + "box-sizing:border-box;border-left:1px solid rgba(128,128,128,0.28);",
                    left, top);
        }
        return String.format(Locale.US,
                "position:fixed;left:0;right:0;top:%.2f%%;bottom:0;width:100%%;height:auto;"
                        + "margin:0;padding:0;pointer-events:auto;z-index:2147483647;"
                        + "box-sizing:border-box;",
                top);
    }

    @VisibleForTesting
    public static String buildUpdatePlacementJs(boolean horizontalSplit, float leftPercent, float topPercent) {
        String css = buildHostPlacementCss(true, horizontalSplit, leftPercent, topPercent);
        return "(function(){"
                + "var h=document.getElementById('" + HOST_ELEMENT_ID + "');"
                + "if(h){var vis=h.style.display;h.style.cssText='" + css + "';if(vis)h.style.display=vis;}"
                + "if(window.eruda&&window.eruda._isInit){try{var dt=window.eruda.get();if(dt&&dt._tab&&dt._tab.updateSlider)dt._tab.updateSlider();}catch(e){}}"
                + "})();";
    }

    @VisibleForTesting
    public static String buildUpdatePlacementJs(boolean horizontalSplit, int panelSizePercent) {
        int clamped = clampPanelPercent(panelSizePercent);
        float left = horizontalSplit ? Math.max(25f, Math.min(60f, 100f - clamped)) : 0f;
        float top = horizontalSplit ? 0f : Math.max(25f, Math.min(60f, 100f - clamped));
        return buildUpdatePlacementJs(horizontalSplit, left, top);
    }

    @VisibleForTesting
    public static String buildEnsureAndShowJs(@NonNull String scriptUrl,
                                              boolean inlineEditorMode,
                                              boolean horizontalSplit,
                                              int panelSizePercent,
                                              boolean darkTheme,
                                              int generation) {
        int clamped = clampPanelPercent(panelSizePercent);
        float left = horizontalSplit ? Math.max(25f, Math.min(60f, 100f - clamped)) : 0f;
        float top = horizontalSplit ? 0f : Math.max(25f, Math.min(60f, 100f - clamped));
        return buildEnsureAndShowJs(
                scriptUrl, inlineEditorMode, horizontalSplit, left, top, clamped, darkTheme, generation);
    }

    @VisibleForTesting
    public static String buildEnsureAndShowJs(@NonNull String scriptUrl,
                                              boolean inlineEditorMode,
                                              boolean horizontalSplit,
                                              float leftPercent,
                                              float topPercent,
                                              int panelSizePercent,
                                              boolean darkTheme,
                                              int generation) {
        int clamped = clampPanelPercent(panelSizePercent);
        String themeName = darkTheme ? "Dark" : "Light";
        String placementCss = buildHostPlacementCss(inlineEditorMode, horizontalSplit, leftPercent, topPercent);
        String safeUrl = scriptUrl.replace("'", "\\'");
        String inlineMountCss = "all:initial;display:block;position:relative;width:100%;height:100%;overflow:hidden;";
        String dockedMountCss = "all:initial;display:block;position:fixed;inset:0;width:100%;height:100%;pointer-events:none;";
        String inlineShadowOverrideCss =
                ":host{all:initial;display:block!important;position:relative!important;width:100%!important;height:100%!important;overflow:hidden!important;}"
                        + ".eruda-container{position:absolute!important;left:0!important;top:0!important;right:0!important;bottom:0!important;width:100%!important;height:100%!important;min-width:0!important;pointer-events:auto!important;}"
                        + ".eruda-entry-btn,.eruda-dev-tools .eruda-resizer{display:none!important;pointer-events:none!important;}";
        String dockedShadowOverrideCss =
                ".eruda-entry-btn{display:none!important;pointer-events:none!important;}";

        return "(function(){"
                + "var GEN=" + generation + ";"
                + "var INLINE=" + inlineEditorMode + ";"
                + "var THEME='" + themeName + "';"
                + "var DSIZE=" + clamped + ";"
                + "function bridgeVis(v){try{if(window." + BRIDGE_NAME + ")window." + BRIDGE_NAME + ".onPanelVisibilityChanged(GEN,!!v);}catch(e){}}"
                + "function bridgeDone(ok,err){try{if(window." + BRIDGE_NAME + ")window." + BRIDGE_NAME + ".onInjectComplete(GEN,!!ok,String(err||''));}catch(e){}}"
                + "function ensureHost(){"
                + "  var h=document.getElementById('" + HOST_ELEMENT_ID + "');"
                + "  if(!h){"
                + "    h=document.createElement('div');"
                + "    h.id='" + HOST_ELEMENT_ID + "';"
                + "    (document.documentElement||document.body).appendChild(h);"
                + "  }"
                + "  h.className='__chobitsu-hide__';"
                + "  h.style.cssText='" + placementCss + "';"
                + "  var m=h.firstElementChild;"
                + "  if(!m){"
                + "    m=document.createElement('div');"
                + "    h.appendChild(m);"
                + "  }"
                + "  m.className='__chobitsu-hide__';"
                + "  return {h:h,m:m};"
                + "}"
                + "function ensureOverrideStyles(m){"
                + "  m.className='__chobitsu-hide__';"
                + "  m.style.cssText=INLINE?'" + inlineMountCss + "':'" + dockedMountCss + "';"
                + "  var sr=(window.eruda&&window.eruda._shadowRoot)||m.shadowRoot;"
                + "  var root=sr||document.head;"
                + "  if(!root)return;"
                + "  var st=root.getElementById?root.getElementById('" + OVERRIDE_STYLE_ID + "'):root.querySelector('#" + OVERRIDE_STYLE_ID + "');"
                + "  if(!st){st=document.createElement('style');st.id='" + OVERRIDE_STYLE_ID + "';root.appendChild(st);}"
                + "  st.textContent=INLINE?'" + inlineShadowOverrideCss + "':'" + dockedShadowOverrideCss + "';"
                + "}"
                + "function applyThemeAndShow(){"
                + "  var hm=ensureHost();"
                + "  if(INLINE){hm.h.style.display='block';}"
                + "  if(!window.eruda)return false;"
                + "  if(!window.eruda._isInit){"
                + "    window.eruda.init({"
                + "      container:hm.m,"
                + "      useShadowDom:true,"
                + "      autoScale:true,"
                + "      inline:INLINE,"
                + "      tool:['console','elements','network','resources','sources','info','snippets'],"
                + "      defaults:{displaySize:DSIZE,transparency:1,theme:THEME}"
                + "    });"
                + "    try{var eb=window.eruda.get('entryBtn');if(eb&&eb.hide)eb.hide();}catch(e){}"
                + "    if(!INLINE){"
                + "      try{var dt=window.eruda.get();if(dt&&dt.on&&!dt.__mpBound){dt.__mpBound=true;"
                + "        dt.on('show',function(){bridgeVis(true);});"
                + "        dt.on('hide',function(){bridgeVis(false);});"
                + "      }}catch(e){}"
                + "    }"
                + "  }"
                + "  ensureOverrideStyles(hm.m);"
                + "  try{if(window.eruda.util&&window.eruda.util.evalCss&&window.eruda.util.evalCss.setTheme){"
                + "    window.eruda.util.evalCss.setTheme(THEME);"
                + "  }}catch(e){}"
                + "  try{var dt2=window.eruda.get();if(dt2&&dt2.config&&dt2.config.set){"
                + "    dt2.config.set('theme',THEME);"
                + "    if(!INLINE)dt2.config.set('displaySize',DSIZE);"
                + "  }}catch(e){}"
                + "  window.eruda.show();"
                + "  try{var dt3=window.eruda.get();if(dt3&&dt3._tab&&dt3._tab.updateSlider)dt3._tab.updateSlider();}catch(e){}"
                + "  return true;"
                + "}"
                + "if(window.eruda){"
                + "  try{applyThemeAndShow();bridgeDone(true,'');return 'READY';}catch(e){bridgeDone(false,e&&e.message);return 'FAILED';}"
                + "}"
                + "if(window.__mpErudaLoading){return 'LOADING';}"
                + "window.__mpErudaLoading=true;"
                + "var s=document.createElement('script');"
                + "s.src='" + safeUrl + "';"
                + "s.async=true;"
                + "s.onload=function(){"
                + "  window.__mpErudaLoading=false;"
                + "  try{applyThemeAndShow();bridgeDone(true,'');}catch(e){bridgeDone(false,e&&e.message);}"
                + "};"
                + "s.onerror=function(){"
                + "  window.__mpErudaLoading=false;"
                + "  bridgeDone(false,'Script load error');"
                + "};"
                + "(document.head||document.documentElement||document.body).appendChild(s);"
                + "return 'LOADING';"
                + "})();";
    }

    @VisibleForTesting
    public static String buildHideJs(boolean inlineEditorMode) {
        return "(function(){"
                + "var h=document.getElementById('" + HOST_ELEMENT_ID + "');"
                + "if(" + inlineEditorMode + "){if(h)h.style.display='none';}"
                + "if(window.eruda&&window.eruda._isInit){try{window.eruda.hide();}catch(e){}}"
                + "})();";
    }
}
