package io.github.abdurazaaqmohammed.ui.player.media;

/**
 * Rules for the picture-in-picture button in the media player.
 *
 * <p>Picture-in-picture needs API 26 and a device that declares the feature.
 * The platform only accepts an aspect ratio between 1/2.39 and 2.39, so a
 * portrait phone video or an ultra-wide recording has to be clamped; the
 * platform otherwise rejects the transition.
 */
public final class PipSupport {

    /** First API level with {@code enterPictureInPictureMode(PictureInPictureParams)}. */
    public static final int MIN_SDK = 26;

    /** Safe lower bound, slightly inside the platform's 1/2.39 limit. */
    public static final double MIN_RATIO = 0.42;

    /** Safe upper bound, slightly inside the platform's 2.39 limit. */
    public static final double MAX_RATIO = 2.38;

    private static final int[] FALLBACK = {16, 9};

    private PipSupport() {
    }

    /** Whether the PiP control should be offered at all. */
    public static boolean isSupported(int sdkInt, boolean hasFeature) {
        return sdkInt >= MIN_SDK && hasFeature;
    }

    /**
     * Returns a reduced {@code {width, height}} pair for
     * {@code enterPictureInPictureMode}, clamped into the accepted range.
     * Invalid dimensions fall back to 16:9.
     */
    public static int[] aspectRatio(int videoWidth, int videoHeight) {
        if (videoWidth <= 0 || videoHeight <= 0) {
            return FALLBACK.clone();
        }
        int gcd = gcd(videoWidth, videoHeight);
        int width = videoWidth / gcd;
        int height = videoHeight / gcd;
        double ratio = (double) width / height;
        if (ratio < MIN_RATIO) {
            return new int[]{21, 50};
        }
        if (ratio > MAX_RATIO) {
            return new int[]{119, 50};
        }
        return new int[]{width, height};
    }

    /** Aspect ratio of a reduced pair, for callers that want to log or assert it. */
    public static double ratio(int[] aspect) {
        if (aspect == null || aspect.length != 2 || aspect[0] <= 0 || aspect[1] <= 0) {
            return (double) FALLBACK[0] / FALLBACK[1];
        }
        return (double) aspect[0] / aspect[1];
    }

    private static int gcd(int a, int b) {
        while (b != 0) {
            int t = a % b;
            a = b;
            b = t;
        }
        return Math.max(1, Math.abs(a));
    }
}
