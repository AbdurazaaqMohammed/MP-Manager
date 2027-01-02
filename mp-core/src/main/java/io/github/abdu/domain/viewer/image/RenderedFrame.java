package io.github.abdu.domain.viewer.image;

/** One rasterized preview frame as plain ARGB pixels. */
public record RenderedFrame(int width, int height, int[] pixels) {
}