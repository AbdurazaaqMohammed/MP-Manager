package io.github.abdurazaaqmohammed.ui.webpreview.livecoding;

import android.annotation.SuppressLint;
import android.os.Handler;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import io.github.abdurazaaqmohammed.domain.viewer.web.CodePreviewMapping;
import io.github.abdurazaaqmohammed.ui.webpreview.engine.WebViewEngine;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Injects dashed purple DOM highlights with floating tag pills into the live WebView,
 * supports bidirectional Tap-to-Inspect element picking, and applies fast inline &lt;style&gt; hot swaps.
 */
public final class PreviewElementHighlighter {

    public interface InspectListener {
        void onPreviewElementTapped(CodePreviewMapping.HtmlElementTarget target);
    }

    public interface HighlightCallback {
        void onHighlightApplied(int matchedCount);
    }

    private static final String JS_BRIDGE_NAME = "__mpLiveInspect";

    private WebView webView;
    private final Handler mainHandler = AppExecutors.mainHandler();
    private final String sessionNonce = UUID.randomUUID().toString().replace("-", "");

    private InspectListener inspectListener;
    private boolean inspectTapEnabled = false;
    private boolean destroyed = false;
    private String lastSelector = "";
    private String lastLabel = "";
    private boolean lastMatchMultiple = false;

    @SuppressLint("AddJavascriptInterface")
    public PreviewElementHighlighter(WebView webView) {
        this.webView = webView;
        webView.addJavascriptInterface(new InspectBridge(), JS_BRIDGE_NAME);
    }

    @SuppressLint("AddJavascriptInterface")
    public void rebindWebView(WebView newWebView) {
        if (destroyed || newWebView == null) return;
        this.webView = newWebView;
        try {
            newWebView.addJavascriptInterface(new InspectBridge(), JS_BRIDGE_NAME);
        } catch (Exception ignored) {
        }
    }

    public void setInspectListener(InspectListener listener) {
        this.inspectListener = listener;
    }

    public void setInspectTapEnabled(boolean enabled) {
        this.inspectTapEnabled = enabled;
        if (destroyed) return;
        mainHandler.post(() -> {
            if (destroyed) return;
            ensureScriptInstalled();
            safeEval("window.__mpHighlighter && window.__mpHighlighter.setInspectMode(" + enabled + ");", null);
        });
    }

    public void onPageFinished(boolean restoreLastHighlight) {
        if (destroyed) return;
        mainHandler.post(() -> {
            if (destroyed) return;
            ensureScriptInstalled();
            if (inspectTapEnabled) {
                safeEval("window.__mpHighlighter && window.__mpHighlighter.setInspectMode(true);", null);
            }
            if (restoreLastHighlight && !lastSelector.isEmpty()) {
                highlightSelector(lastSelector, lastLabel, lastMatchMultiple, false, null);
            }
        });
    }

    public void highlightSelector(String cssSelector,
                                  String pillLabel,
                                  boolean matchMultiple,
                                  boolean scrollIntoView,
                                  HighlightCallback callback) {
        if (destroyed) return;
        if (cssSelector == null || cssSelector.trim().isEmpty()) {
            clearHighlight();
            if (callback != null) callback.onHighlightApplied(0);
            return;
        }
        this.lastSelector = cssSelector;
        this.lastLabel = pillLabel == null ? "" : pillLabel;
        this.lastMatchMultiple = matchMultiple;

        String js = "(function(){"
                + BOOTSTRAP_JS
                + "return window.__mpHighlighter.highlight("
                + JSONObject.quote(cssSelector) + ","
                + JSONObject.quote(this.lastLabel) + ","
                + matchMultiple + ","
                + scrollIntoView + ");"
                + "})();";
        mainHandler.post(() -> safeEval(js, value -> {
            int count = 0;
            if (value != null) {
                try {
                    count = Integer.parseInt(value.replace("\"", "").trim());
                } catch (NumberFormatException ignored) {
                }
            }
            if (callback != null) callback.onHighlightApplied(count);
        }));
    }

    public void clearHighlight() {
        this.lastSelector = "";
        this.lastLabel = "";
        if (destroyed) return;
        mainHandler.post(() -> safeEval(
                "if(window.__mpHighlighter){window.__mpHighlighter.clear();}", null));
    }

    public void applyInlineStyleBodies(List<String> styleBodies) {
        if (destroyed || styleBodies == null || styleBodies.isEmpty()) return;
        JSONArray arr = new JSONArray();
        for (String s : styleBodies) {
            arr.put(s == null ? "" : s);
        }
        String js = "(function(bodies){"
                + "var tags = document.querySelectorAll('style');"
                + "var count = Math.min(tags.length, bodies.length);"
                + "for (var i = 0; i < count; i++) { tags[i].textContent = bodies[i]; }"
                + "})(" + arr.toString() + ");";
        mainHandler.post(() -> safeEval(js, null));
    }

    public void destroy() {
        destroyed = true;
        mainHandler.removeCallbacksAndMessages(null);
        try {
            webView.removeJavascriptInterface(JS_BRIDGE_NAME);
        } catch (Exception ignored) {
        }
    }

    private void ensureScriptInstalled() {
        String js = "(function(){"
                + BOOTSTRAP_JS
                + "window.__mpHighlighter.setNonce(" + JSONObject.quote(sessionNonce) + ");"
                + "})();";
        safeEval(js, null);
    }

    private void safeEval(String js, android.webkit.ValueCallback<String> callback) {
        if (destroyed || webView == null) return;
        try {
            webView.evaluateJavascript(js, callback);
        } catch (Exception ignored) {
        }
    }

    private final class InspectBridge {
        @JavascriptInterface
        public void onElementTapped(String nonce, String jsonPayload) {
            if (!sessionNonce.equals(nonce) || jsonPayload == null) return;
            try {
                JSONObject obj = new JSONObject(jsonPayload);
                String tag = obj.optString("tag", "");
                String id = obj.optString("id", "");
                String cls = obj.optString("className", "");
                String text = obj.optString("text", "");
                JSONArray pathArr = obj.optJSONArray("path");
                List<String> structuralPath = new ArrayList<>();
                if (pathArr != null) {
                    for (int i = 0; i < pathArr.length(); i++) {
                        structuralPath.add(pathArr.optString(i, ""));
                    }
                }
                CodePreviewMapping.HtmlElementTarget target =
                        new CodePreviewMapping.HtmlElementTarget(tag, id, cls, text, structuralPath);
                mainHandler.post(() -> {
                    if (inspectListener != null) {
                        inspectListener.onPreviewElementTapped(target);
                    }
                });
            } catch (Exception ignored) {
            }
        }
    }

    private static final String BOOTSTRAP_JS =
            "if(!window.__mpHighlighter){"
                    + "window.__mpHighlighter=(function(){"
                    + "var nonce='';"
                    + "var inspectOn=false;"
                    + "var curSelector='';"
                    + "var curLabel='';"
                    + "var curMulti=false;"
                    + "var overlayRoot=null;"
                    + "var rafId=0;"
                    + "function ensureRoot(){"
                    + "  if(overlayRoot&&overlayRoot.parentNode)return overlayRoot;"
                    + "  overlayRoot=document.createElement('div');"
                    + "  overlayRoot.id='__mp-live-overlay-root';"
                    + "  overlayRoot.className='__chobitsu-hide__';"
                    + "  overlayRoot.style.cssText='position:fixed;left:0;top:0;width:100vw;height:100vh;pointer-events:none;z-index:2147483647;overflow:hidden;';"
                    + "  (document.documentElement||document.body).appendChild(overlayRoot);"
                    + "  return overlayRoot;"
                    + "}"
                    + "function clear(){"
                    + "  curSelector='';curLabel='';"
                    + "  if(overlayRoot){overlayRoot.innerHTML='';}"
                    + "}"
                    + "function drawBoxes(els, labelText){"
                    + "  var root=ensureRoot();"
                    + "  root.innerHTML='';"
                    + "  var max=Math.min(els.length, 24);"
                    + "  for(var i=0;i<max;i++){"
                    + "    var el=els[i];"
                    + "    if(!el||!el.getBoundingClientRect)continue;"
                    + "    var r=el.getBoundingClientRect();"
                    + "    if(r.width<=0&&r.height<=0)continue;"
                    + "    var box=document.createElement('div');"
                    + "    var primary=(i===0);"
                    + "    box.style.cssText='position:fixed;box-sizing:border-box;pointer-events:none;'+"
                    + "      'left:'+(r.left-2)+'px;top:'+(r.top-2)+'px;width:'+(r.width+4)+'px;height:'+(r.height+4)+'px;'+"
                    + "      'border:'+(primary?'2px dashed #B794F4':'1.5px dashed rgba(183,148,244,0.7)')+';'+"
                    + "      'background:'+(primary?'rgba(139,92,246,0.16)':'rgba(139,92,246,0.08)')+';border-radius:6px;';"
                    + "    if(primary){"
                    + "      var corners=[['-3px','-3px'],['calc(100% - 3px)','-3px'],['-3px','calc(100% - 3px)'],['calc(100% - 3px)','calc(100% - 3px)']];"
                    + "      for(var c=0;c<corners.length;c++){"
                    + "        var dot=document.createElement('span');"
                    + "        dot.style.cssText='position:absolute;width:6px;height:6px;border-radius:1px;background:#FFFFFF;border:1px solid #7C3AED;left:'+corners[c][0]+';top:'+corners[c][1]+';';"
                    + "        box.appendChild(dot);"
                    + "      }"
                    + "      if(labelText){"
                    + "        var pill=document.createElement('div');"
                    + "        pill.textContent=labelText;"
                    + "        var above=r.top>=28;"
                    + "        pill.style.cssText='position:fixed;pointer-events:none;font-family:monospace;font-size:11px;font-weight:700;'+"
                    + "          'padding:2px 8px;border-radius:999px;background:#7C3AED;color:#FFFFFF;border:1px solid #DDD6FE;'+"
                    + "          'box-shadow:0 2px 8px rgba(0,0,0,0.45);white-space:nowrap;max-width:75vw;overflow:hidden;text-overflow:ellipsis;'+"
                    + "          'left:'+Math.max(6,Math.min(window.innerWidth-140,r.left))+'px;'+"
                    + "          'top:'+(above?Math.max(4,r.top-26):Math.min(window.innerHeight-26,r.bottom+6))+'px;';"
                    + "        root.appendChild(pill);"
                    + "      }"
                    + "    }"
                    + "    root.appendChild(box);"
                    + "  }"
                    + "}"
                    + "function redraw(){"
                    + "  if(!curSelector){if(overlayRoot)overlayRoot.innerHTML='';return;}"
                    + "  try{"
                    + "    var list=curMulti?document.querySelectorAll(curSelector):[document.querySelector(curSelector)].filter(Boolean);"
                    + "    drawBoxes(list, curLabel);"
                    + "  }catch(e){}"
                    + "}"
                    + "function scheduleRedraw(){"
                    + "  if(rafId)cancelAnimationFrame(rafId);"
                    + "  rafId=requestAnimationFrame(redraw);"
                    + "}"
                    + "window.addEventListener('scroll', scheduleRedraw, true);"
                    + "window.addEventListener('resize', scheduleRedraw, true);"
                    + "function highlight(sel, lbl, multi, scrollIt){"
                    + "  curSelector=sel||'';curLabel=lbl||'';curMulti=!!multi;"
                    + "  try{"
                    + "    var list=curMulti?document.querySelectorAll(curSelector):[document.querySelector(curSelector)].filter(Boolean);"
                    + "    if(!list||list.length===0){if(overlayRoot)overlayRoot.innerHTML='';return 0;}"
                    + "    if(scrollIt&&list[0]){"
                    + "      var r=list[0].getBoundingClientRect();"
                    + "      if(r.top<12||r.bottom>window.innerHeight-12||r.left<0||r.right>window.innerWidth){"
                    + "        list[0].scrollIntoView({behavior:'smooth',block:'center',inline:'nearest'});"
                    + "      }"
                    + "    }"
                    + "    drawBoxes(list, curLabel);"
                    + "    setTimeout(redraw, 180);"
                    + "    return list.length;"
                    + "  }catch(e){clear();return 0;}"
                    + "}"
                    + "function buildStructuralPath(el){"
                    + "  var path=[];var cur=el;"
                    + "  while(cur&&cur.tagName){"
                    + "    var tag=cur.tagName.toLowerCase();"
                    + "    if(tag==='html')break;"
                    + "    var nth=1;var sib=cur.previousElementSibling;"
                    + "    while(sib){if(sib.tagName&&sib.tagName.toLowerCase()===tag)nth++;sib=sib.previousElementSibling;}"
                    + "    path.unshift(tag+':'+nth);"
                    + "    cur=cur.parentElement;"
                    + "  }"
                    + "  return path;"
                    + "}"
                    + "document.addEventListener('click', function(ev){"
                    + "  if(!inspectOn)return;"
                    + "  var t=ev.target;"
                    + "  if(!t||!t.tagName)return;"
                    + "  ev.preventDefault();ev.stopPropagation();"
                    + "  var tag=t.tagName.toLowerCase();"
                    + "  drawBoxes([t], '<'+tag+'>');"
                    + "  try{"
                    + "    if(window.location.origin===" + JSONObject.quote(WebViewEngine.VIRTUAL_ORIGIN) + "&&window." + JS_BRIDGE_NAME + "){"
                    + "      var payload=JSON.stringify({tag:tag,id:t.id||'',className:(typeof t.className==='string'?t.className:''),text:(t.innerText||'').trim().slice(0,80),path:buildStructuralPath(t)});"
                    + "      window." + JS_BRIDGE_NAME + ".onElementTapped(nonce, payload);"
                    + "    }"
                    + "  }catch(e){}"
                    + "}, true);"
                    + "return {setNonce:function(n){nonce=n;},setInspectMode:function(v){inspectOn=!!v;document.documentElement.style.cursor=v?'crosshair':'';},highlight:highlight,clear:clear,redraw:redraw};"
                    + "})();"
                    + "}";
}
