package io.github.abdurazaaqmohammed.domain.viewer.image;

/** One rasterized preview frame as plain ARGB pixels. */
public record RenderedFrame(int width, int height, int[] pixels) {
}