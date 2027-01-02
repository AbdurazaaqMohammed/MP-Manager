package io.github.abdu.domain.viewer.image;

/** Callback for asynchronous bitmap loads. */
public interface ImageLoadListener {
    void onResult(ImageLoadResult result);
}
