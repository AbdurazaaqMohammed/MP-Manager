package io.github.abdurazaaqmohammed.ui.reader.pdf;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.reader.pdf.PdfRenderSession;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Page adapter for {@link PdfViewerActivity} rendering through {@link PdfRenderSession}. */
class PdfPageAdapter extends RecyclerView.Adapter<PdfPageAdapter.PageViewHolder> {

    private final PdfViewerActivity host;
    private final ViewPager2 viewPager;

    PdfPageAdapter(PdfViewerActivity host, ViewPager2 viewPager) {
        this.host = host;
        this.viewPager = viewPager;
    }

    @NonNull
    @Override
    public PageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_pdf_page, parent, false);
        return new PageViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PageViewHolder holder, int position) {
        holder.pageImageView.setNightMode(host.isNightMode);
        holder.pageImageView.setContrast(host.chrome.contrastFactor());
        holder.pageImageView.setFitPage(host.fitPage);
        holder.pageImageView.setOnClickListener(v -> host.chrome.toggleFullscreen());
        final int pos = position;

        holder.pageImageView.setScaleChangeListener(scale -> {
            // Disable ViewPager2 horizontal intercept when zoomed in so user can pan freely
            if (holder.getBindingAdapterPosition() == viewPager.getCurrentItem()) {
                viewPager.setUserInputEnabled(scale <= 1.05f);
            }
        });

        Bitmap cached = host.bitmapCache.get(pos);
        if (cached != null && !cached.isRecycled()) {
            holder.pageLoading.setVisibility(View.GONE);
            holder.pageImageView.setImageBitmap(cached);
            return;
        }

        holder.pageLoading.setVisibility(View.VISIBLE);
        holder.pageImageView.setImageBitmap(null);

        AppExecutors.io().execute(() -> {
            Bitmap bitmap = null;
            synchronized (host.rendererLock) {
                PdfRenderSession session = host.renderSession();
                if (session == null || host.isFinishing() || host.isDestroyed()) return;
                try {
                    int[] size = session.pageSize(pos);
                    int pw = size[0];
                    int ph = size[1];
                    if (pw <= 0 || ph <= 0) {
                        pw = 1080;
                        ph = 1920;
                    }
                    int screenW = host.getResources().getDisplayMetrics().widthPixels;
                    if (screenW <= 0) screenW = 1080;
                    // High-DPI target resolution for crystal clear text when zoomed
                    int targetW = Math.min((int) (screenW * 1.5f), 2048);
                    int targetH = Math.max(1, (int) ((float) ph / pw * targetW));

                    bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
                    bitmap.eraseColor(Color.WHITE);
                    session.renderPage(pos, bitmap);
                } catch (Throwable ignored) {
                }
            }

            final Bitmap renderedBitmap = bitmap;
            if (renderedBitmap != null) {
                host.bitmapCache.put(pos, renderedBitmap);
            }

            AppExecutors.runOnUiIfAlive(host, () -> {
                if (!host.isFinishing() && !host.isDestroyed()) {
                    if (holder.getBindingAdapterPosition() == pos) {
                        holder.pageLoading.setVisibility(View.GONE);
                        if (renderedBitmap != null) {
                            holder.pageImageView.setImageBitmap(renderedBitmap);
                        }
                    }
                }
            });
        });
    }

    @Override
    public void onViewAttachedToWindow(@NonNull PageViewHolder holder) {
        super.onViewAttachedToWindow(holder);
        // RecyclerView can return a cached, already-bound page without onBindViewHolder.
        holder.pageImageView.setNightMode(host.isNightMode);
        holder.pageImageView.setContrast(host.chrome.contrastFactor());
        holder.pageImageView.setFitPage(host.fitPage);
        host.updatePagerInputForCurrentPage();
    }

    @Override
    public void onViewRecycled(@NonNull PageViewHolder holder) {
        super.onViewRecycled(holder);
        holder.pageImageView.setImageBitmap(null);
        holder.pageImageView.resetZoom();
        holder.pageLoading.setVisibility(View.VISIBLE);
    }

    @Override
    public int getItemCount() {
        return host.pageCount;
    }

    static class PageViewHolder extends RecyclerView.ViewHolder {
        final PdfZoomImageView pageImageView;
        final ProgressBar pageLoading;

        PageViewHolder(@NonNull View itemView) {
            super(itemView);
            pageImageView = itemView.findViewById(R.id.pageImageView);
            pageLoading = itemView.findViewById(R.id.pageLoading);
        }
    }
}
