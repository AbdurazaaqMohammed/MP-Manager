package io.github.abdurazaaqmohammed.re.api;

import android.content.Context;

import java.io.File;
import java.io.IOException;

/**
 * Operation-level API over the ARSC write-back engine.
 *
 * <p>Screen code obtains one instance through {@link ReGateway} and calls
 * {@link #writeBack} instead of the write-back engine class. The
 * engine stays inside the re domain.
 *
 * <p>NOTE: the engine raises {@link IOException} only. Implementations pass
 * the engine message and cause through unchanged.
 */
public interface ArscWriteBackService {

    /**
     * Copies {@code staged} over the file addressed by {@code sourceFilePath}.
     * A same-file call returns without action. A {@code saf:} source path
     * goes through the SAF write-back path.
     *
     * @param context        used only for the privileged fallback copy
     * @param staged         the edited file; may be the source file itself
     * @param sourceFilePath absolute path of the original, or a {@code saf:} path
     * @throws IOException when the staged file or the source path is missing,
     *                     or when both the direct and the privileged copy fail
     */
    void writeBack(Context context, File staged, String sourceFilePath) throws IOException;
}
