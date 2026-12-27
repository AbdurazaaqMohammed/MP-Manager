package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;

/**
 * Caller-supplied signing strategy (implemented by the UI lane around its
 * authenticated signing session or key wrapper) so domain and data layers never
 * reference concrete signing classes. Callers must support writing
 * {@code output} from {@code input}, including when both refer to the same file.
 */
public interface ApkOptSigner {
    void sign(File input, File output) throws Exception;

    /** Signs an APK that is already zip-aligned. */
    default void signPreAligned(File input, File output) throws Exception {
        sign(input, output);
    }
}
