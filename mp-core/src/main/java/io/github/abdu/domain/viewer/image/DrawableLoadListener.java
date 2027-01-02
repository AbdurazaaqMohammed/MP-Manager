package io.github.abdu.domain.viewer.image;

/** Callback for asynchronous drawable render and initial rasterization. */
public interface DrawableLoadListener {
    void onResult(DrawableLoadResult result);
}
