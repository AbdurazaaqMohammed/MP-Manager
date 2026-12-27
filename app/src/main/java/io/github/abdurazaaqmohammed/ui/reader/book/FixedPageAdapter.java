package io.github.abdurazaaqmohammed.ui.reader.book;

import android.graphics.Bitmap;
import android.util.LruCache;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.ui.reader.pdf.PdfHighlightOverlay;
import io.github.abdurazaaqmohammed.ui.reader.pdf.PdfZoomImageView;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Fixed-page ViewPager2 / RecyclerView content, page binding and bitmap cache. */
public final class FixedPageAdapter {
    private static final int BITMAP_CACHE_CAPACITY = 8;

    private final UnifiedReaderActivity host;
    private final ReaderSessionCoordinator session;

    ViewPager2 viewPager;
    RecyclerView pageList;
    LinearLayoutManager listManager;
    PageAdapter pagerAdapter;
    PageAdapter listAdapter;
    final LruCache<Integer, Bitmap> bitmapCache = new LruCache<>(BITMAP_CACHE_CAPACITY);

    FixedPageAdapter(UnifiedReaderActivity host, ReaderSessionCoordinator session) {
        this.host = host;
        this.session = session;
    }

    void buildContent(FrameLayout contentContainer) {
        viewPager = new ViewPager2(host);
        viewPager.setId(View.generateViewId());
        pagerAdapter = new PageAdapter(true);
        viewPager.setAdapter(pagerAdapter);
        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override public void onPageSelected(int position) {
                session.currentUnit = position;
                session.currentFraction = 0f;
                if (viewPager != null) {
                    viewPager.setUserInputEnabled(!host.gestures.isZoomedFixedPage());
                }
                host.chrome.updateProgressUi();
                session.savePosition();
            }
        });

        pageList = new RecyclerView(host) {
            @Override
            public boolean onInterceptTouchEvent(MotionEvent e) {
                if (e.getPointerCount() > 1 || ReaderGestureController.isZoomedPageUnder(this, e.getX(), e.getY())) {
                    return false;
                }
                return super.onInterceptTouchEvent(e);
            }
        };
        pageList.setId(View.generateViewId());
        listManager = new LinearLayoutManager(host, LinearLayoutManager.VERTICAL, false);
        pageList.setLayoutManager(listManager);
        listAdapter = new PageAdapter(false);
        pageList.setAdapter(listAdapter);
        pageList.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                int first = listManager.findFirstVisibleItemPosition();
                if (first >= 0) session.currentUnit = first;
                host.chrome.updateProgressUi();
            }
        });

        contentContainer.addView(viewPager, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        contentContainer.addView(pageList, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        host.chrome.applyPageModeVisibility();
        if (session.settings.pageMode() == io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.PageMode.PAGED) {
            viewPager.setCurrentItem(session.currentUnit, false);
        } else {
            listManager.scrollToPosition(session.currentUnit);
        }
    }

    final class PageAdapter extends RecyclerView.Adapter<PageAdapter.Holder> {
        private final boolean pagerMode;

        PageAdapter(boolean pagerMode) {
            this.pagerMode = pagerMode;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            FrameLayout wrapper = new FrameLayout(parent.getContext());
            PdfZoomImageView image = new PdfZoomImageView(parent.getContext());
            wrapper.addView(image, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            PdfHighlightOverlay overlay = new PdfHighlightOverlay(parent.getContext(), image);
            wrapper.addView(overlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            wrapper.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    pagerMode ? ViewGroup.LayoutParams.MATCH_PARENT : host.dp(800)));
            return new Holder(wrapper, image, overlay);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            bindPage(holder, position, session.engine, pagerMode);
        }

        @Override public int getItemCount() {
            ReaderEngine current = session.engine;
            return current == null ? 0 : current.unitCount();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final PdfZoomImageView image;
            final PdfHighlightOverlay overlay;

            Holder(FrameLayout wrapper, PdfZoomImageView imageView, PdfHighlightOverlay overlay) {
                super(wrapper);
                image = imageView;
                this.overlay = overlay;
            }
        }
    }

    private void bindPage(PageAdapter.Holder holder, int position, ReaderEngine pageEngine, boolean pagerMode) {
        boolean dark = host.theme.isDarkPalette(host.theme.themePalette());
        holder.image.setNightMode(dark);
        holder.image.setContrast(session.settings.contrast() / 100f);
        holder.image.setFitPage(session.settings.fitMode() == io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.FitMode.PAGE);
        holder.image.setAllowUnzoomedVerticalScroll(pagerMode);
        holder.overlay.setBitmapRects(Collections.emptyList());
        holder.image.setScaleChangeListener(scale -> {
            holder.overlay.invalidate();
            if (pagerMode && viewPager != null
                    && holder.getBindingAdapterPosition() == viewPager.getCurrentItem()) {
                viewPager.setUserInputEnabled(scale <= 1.05f);
            }
        });
        if (!pagerMode) {
            // Scroll list: size the item from the page aspect and list width.
            holder.image.post(() -> fitScrollItemHeight(holder, position, pageEngine));
        }
        Bitmap cached = bitmapCache.get(position);
        if (cached != null && !cached.isRecycled()) {
            holder.image.setImageBitmap(cached);
            updateOverlay(holder, position, pageEngine, cached);
            return;
        }
        holder.image.setImageBitmap(null);
        AppExecutors.io().execute(() -> {
            Bitmap bitmap;
            try {
                int target = host.getResources().getDisplayMetrics().widthPixels;
                int targetW = Math.min((int) (target * 1.5f), 2048);
                bitmap = pageEngine.renderPage(position, targetW);
            } catch (Exception e) {
                bitmap = null;
            }
            if (bitmap != null && !session.destroyed) bitmapCache.put(position, bitmap);
            final Bitmap rendered = bitmap;
            AppExecutors.runOnUiIfAlive(host, () -> {
                if (session.destroyed || session.engine != pageEngine) {
                    if (rendered != null && bitmapCache.get(position) != rendered) rendered.recycle();
                    return;
                }
                if (holder.getBindingAdapterPosition() == position) {
                    holder.image.setImageBitmap(rendered);
                    updateOverlay(holder, position, pageEngine, rendered);
                }
            });
        });
    }

    private void fitScrollItemHeight(PageAdapter.Holder holder, int position, ReaderEngine pageEngine) {
        if (pageList == null) return;
        int width = pageList.getWidth();
        int[] aspect = pageEngine.pageAspect(position);
        if (width <= 0 || aspect == null || aspect[0] <= 0) return;
        int height = Math.max(host.dp(240), (int) ((long) width * aspect[1] / aspect[0]));
        ViewGroup.LayoutParams params = holder.itemView.getLayoutParams();
        if (params != null && params.height != height) {
            params.height = height;
            holder.itemView.setLayoutParams(params);
        }
    }

    private void updateOverlay(PageAdapter.Holder holder, int position,
                               ReaderEngine pageEngine, Bitmap bitmap) {
        List<float[]> points = pageEngine == null ? Collections.emptyList() : pageEngine.searchQuads(position);
        if (points.isEmpty() || bitmap == null) {
            holder.overlay.setBitmapRects(Collections.emptyList());
            return;
        }
        int[] aspect = pageEngine.pageAspect(position);
        if (aspect == null || aspect[0] <= 0 || aspect[1] <= 0) {
            holder.overlay.setBitmapRects(Collections.emptyList());
            return;
        }
        float scaleX = (float) bitmap.getWidth() / aspect[0];
        float scaleY = (float) bitmap.getHeight() / aspect[1];
        List<float[]> rects = new ArrayList<>(points.size());
        for (float[] rect : points) {
            rects.add(new float[]{rect[0] * scaleX, rect[1] * scaleY,
                    rect[2] * scaleX, rect[3] * scaleY});
        }
        holder.overlay.setBitmapRects(rects);
    }

    void refreshFixedPages() {
        if (pagerAdapter != null) pagerAdapter.notifyDataSetChanged();
        if (listAdapter != null) listAdapter.notifyDataSetChanged();
    }

    void clearBitmapCache() {
        bitmapCache.evictAll();
    }
}
