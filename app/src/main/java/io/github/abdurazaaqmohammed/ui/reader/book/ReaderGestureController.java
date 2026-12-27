package io.github.abdurazaaqmohammed.ui.reader.book;

import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.domain.reader.pack.ReaderPackPort;
import io.github.abdurazaaqmohammed.domain.reader.pack.WordHitInfo;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Touch tap zones, PDF long-press word selection and volume-key paging. */
public final class ReaderGestureController {
    private final UnifiedReaderActivity host;
    private final ReaderSessionCoordinator session;

    // Touch observation for tap zones and PDF long-press.
    private float downX;
    private float downY;
    private long downTime;
    private int downPointers;
    private boolean downInContentArea;
    private final int[] touchLoc = new int[2];

    ReaderGestureController(UnifiedReaderActivity host, ReaderSessionCoordinator session) {
        this.host = host;
        this.session = session;
    }

    void dispatchTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downX = ev.getX();
            downY = ev.getY();
            downTime = ev.getEventTime();
            downPointers = ev.getPointerCount();
            downInContentArea = isInContentArea(ev.getY());
        } else if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_MOVE) {
            downPointers = Math.max(downPointers, ev.getPointerCount());
        } else if (action == MotionEvent.ACTION_UP) {
            float dx = ev.getX() - downX;
            float dy = ev.getY() - downY;
            long dt = ev.getEventTime() - downTime;
            boolean tap = downPointers <= 1
                    && Math.abs(dx) < host.dp(14) && Math.abs(dy) < host.dp(14) && dt < 400;
            boolean longPress = downPointers <= 1
                    && Math.abs(dx) < host.dp(14) && Math.abs(dy) < host.dp(14) && dt >= 600;
            boolean wasInContentArea = downInContentArea;
            downInContentArea = false;
            if (longPress && wasInContentArea && session.engine != null
                    && session.engine.format() == ReaderFormat.PDF
                    && !host.selection.selectionActive
                    && isInContentArea(ev.getY()) && !isZoomedFixedPage()) {
                handlePdfLongPress(ev.getX(), ev.getY());
            } else if (tap && wasInContentArea && session.engine != null && !host.selection.selectionActive
                    && isInContentArea(ev.getY()) && !isZoomedFixedPage()) {
                handleTap(ev.getX(), ev.getY());
            }
        } else if (action == MotionEvent.ACTION_CANCEL) {
            downInContentArea = false;
        }
    }

    private boolean isInContentArea(float y) {
        if (host.chrome.rootView == null) return false;
        host.chrome.rootView.getLocationInWindow(touchLoc);
        int top = touchLoc[1];
        int bottom = touchLoc[1] + host.chrome.rootView.getHeight();
        if (host.chrome.chromeVisible) {
            if (host.chrome.toolbar != null && host.chrome.toolbar.getVisibility() == View.VISIBLE) {
                host.chrome.toolbar.getLocationInWindow(touchLoc);
                top = Math.max(top, touchLoc[1] + host.chrome.toolbar.getHeight());
            }
            if (host.chrome.loadingBar != null && host.chrome.loadingBar.getVisibility() == View.VISIBLE) {
                host.chrome.loadingBar.getLocationInWindow(touchLoc);
                top = Math.max(top, touchLoc[1] + host.chrome.loadingBar.getHeight());
            }
            if (host.chrome.bottomBar != null && host.chrome.bottomBar.getVisibility() == View.VISIBLE) {
                host.chrome.bottomBar.getLocationInWindow(touchLoc);
                bottom = Math.min(bottom, touchLoc[1]);
            }
        }
        return y >= top && y < bottom;
    }

    static boolean isZoomedPageUnder(RecyclerView rv, float x, float y) {
        if (rv == null) return false;
        View child = rv.findChildViewUnder(x, y);
        if (child == null) return false;
        RecyclerView.ViewHolder holder = rv.getChildViewHolder(child);
        return holder instanceof FixedPageAdapter.PageAdapter.Holder
                && ((FixedPageAdapter.PageAdapter.Holder) holder).image.getCurrentScale() > 1.05f;
    }

    boolean isZoomedFixedPage() {
        ReaderEngine engine = session.engine;
        if (engine == null || !engine.isFixedPage()) return false;
        if (session.settings.pageMode() == io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.PageMode.PAGED && host.pages.viewPager != null) {
            RecyclerView rv = (RecyclerView) host.pages.viewPager.getChildAt(0);
            if (rv != null) {
                RecyclerView.ViewHolder holder = rv.findViewHolderForAdapterPosition(
                        host.pages.viewPager.getCurrentItem());
                if (holder instanceof FixedPageAdapter.PageAdapter.Holder) {
                    return ((FixedPageAdapter.PageAdapter.Holder) holder).image.getCurrentScale() > 1.05f;
                }
            }
        } else if (host.pages.pageList != null) {
            for (int i = 0; i < host.pages.pageList.getChildCount(); i++) {
                RecyclerView.ViewHolder holder = host.pages.pageList.getChildViewHolder(
                        host.pages.pageList.getChildAt(i));
                if (holder instanceof FixedPageAdapter.PageAdapter.Holder
                        && ((FixedPageAdapter.PageAdapter.Holder) holder).image.getCurrentScale() > 1.05f) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * PDF word selection: a long-press hit-tests a word via MuPDF char
     * quads, then offers it as a quote whose stored rect re-renders through
     * the highlight overlay. Needs the MuPDF pack (texts gate it in search).
     */
    private void handlePdfLongPress(float windowX, float windowY) {
        ReaderEngine pdf = session.engine;
        if (pdf == null || pdf.format() != ReaderFormat.PDF || session.bookFile == null) return;
        ReaderPackPort pack = ServiceLocator.get().readerPack();
        if (!pack.isMupdfInstalled()) return;
        FixedPageAdapter.PageAdapter.Holder holder = findPageHolderAt(windowX, windowY);
        if (holder == null || holder.image.getDrawable() == null) return;
        int position = holder.getBindingAdapterPosition();
        if (position < 0) return;
        int[] aspect = pdf.pageAspect(position);
        if (aspect == null) return;
        float[] pagePoint = viewPointToPagePoints(holder, windowX, windowY, aspect);
        if (pagePoint == null) return;
        AppExecutors.io().execute(() -> {
            WordHitInfo hit;
            try {
                hit = pack.wordAtPdfPoint(session.bookFile, position, pagePoint[0], pagePoint[1]);
            } catch (Exception e) {
                hit = null;
            }
            WordHitInfo result = hit;
            AppExecutors.mainHandler().post(() -> {
                if (session.destroyed || session.engine != pdf || result == null || result.text.isEmpty()) return;
                host.marks.showAddQuoteDialog(result.text, result.rect, position);
            });
        });
    }

    private FixedPageAdapter.PageAdapter.Holder findPageHolderAt(float windowX, float windowY) {
        if (session.settings.pageMode() == io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.PageMode.PAGED && host.pages.viewPager != null) {
            RecyclerView rv = (RecyclerView) host.pages.viewPager.getChildAt(0);
            if (rv == null) return null;
            RecyclerView.ViewHolder vh = rv.findViewHolderForAdapterPosition(
                    host.pages.viewPager.getCurrentItem());
            return vh instanceof FixedPageAdapter.PageAdapter.Holder
                    ? (FixedPageAdapter.PageAdapter.Holder) vh : null;
        }
        if (host.pages.pageList == null) return null;
        int[] listLoc = new int[2];
        host.pages.pageList.getLocationOnScreen(listLoc);
        int[] decorLoc = new int[2];
        host.chrome.rootView.getLocationOnScreen(decorLoc);
        float localX = windowX + decorLoc[0] - listLoc[0];
        float localY = windowY + decorLoc[1] - listLoc[1];
        View child = host.pages.pageList.findChildViewUnder(localX, localY);
        if (child == null) return null;
        RecyclerView.ViewHolder vh = host.pages.pageList.getChildViewHolder(child);
        return vh instanceof FixedPageAdapter.PageAdapter.Holder
                ? (FixedPageAdapter.PageAdapter.Holder) vh : null;
    }

    private float[] viewPointToPagePoints(FixedPageAdapter.PageAdapter.Holder holder, float windowX,
                                          float windowY, int[] aspect) {
        int[] decorLoc = new int[2];
        host.chrome.rootView.getLocationOnScreen(decorLoc);
        int[] imageLoc = new int[2];
        holder.image.getLocationOnScreen(imageLoc);
        float[] points = {windowX + decorLoc[0] - imageLoc[0],
                windowY + decorLoc[1] - imageLoc[1]};
        android.graphics.Matrix inverse = new android.graphics.Matrix();
        if (!holder.image.getImageMatrix().invert(inverse)) return null;
        inverse.mapPoints(points);
        android.graphics.drawable.Drawable drawable = holder.image.getDrawable();
        if (drawable == null || drawable.getIntrinsicWidth() <= 0
                || drawable.getIntrinsicHeight() <= 0) {
            return null;
        }
        float scaleX = (float) aspect[0] / drawable.getIntrinsicWidth();
        float scaleY = (float) aspect[1] / drawable.getIntrinsicHeight();
        return new float[]{points[0] * scaleX, points[1] * scaleY};
    }

    Map<Integer, List<float[]>> collectQuoteRects() {
        Map<Integer, List<float[]>> rects = new HashMap<>();
        if (session.bookState != null) {
            for (io.github.abdurazaaqmohammed.domain.reader.library.Quote quote : session.bookState.quotes) {
                if (quote.hasRect()) {
                    rects.computeIfAbsent(quote.unit, key -> new ArrayList<>())
                            .add(quote.rect());
                }
            }
        }
        return rects;
    }

    private void handleTap(float x, float y) {
        ReaderEngine engine = session.engine;
        if (engine == null) return;
        float width = Math.max(1, host.chrome.rootView.getWidth());
        float left = width * 0.22f;
        float right = width * 0.78f;
        if (!session.settings.tapZones()) {
            host.chrome.toggleChrome();
            return;
        }
        if (x < left) {
            pageByTap(-1);
        } else if (x > right) {
            pageByTap(1);
        } else {
            host.chrome.toggleChrome();
        }
    }

    private void pageByTap(int direction) {
        ReaderEngine engine = session.engine;
        if (engine == null) return;
        if (engine.isFixedPage()) {
            if (session.settings.pageMode() == io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.PageMode.PAGED) {
                session.goRelative(direction);
            } else if (host.pages.pageList != null) {
                host.pages.pageList.smoothScrollBy(0, direction * Math.max(1, host.pages.pageList.getHeight() - host.dp(48)));
            }
            return;
        }
        if (host.web.webView == null) return;
        int maxScroll = Math.max(0, host.web.webView.getContentHeight() - host.web.webView.getHeight());
        int step = Math.max(1, host.web.webView.getHeight() - host.dp(48));
        if (direction > 0) {
            if (host.web.webView.getScrollY() < maxScroll) {
                host.web.webView.scrollBy(0, Math.min(step, maxScroll - host.web.webView.getScrollY()));
            } else {
                session.goRelative(1);
            }
        } else {
            if (host.web.webView.getScrollY() > 0) {
                host.web.webView.scrollBy(0, -Math.min(step, host.web.webView.getScrollY()));
            } else {
                session.goRelative(-1);
            }
        }
    }

    boolean onKeyUp(int keyCode, KeyEvent event) {
        if (session.settings != null && session.settings.volumeKeys() && session.engine != null
                && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            session.goRelative(keyCode == KeyEvent.KEYCODE_VOLUME_DOWN ? 1 : -1);
            return true;
        }
        return false;
    }
}
