package io.github.abdurazaaqmohammed.feature.reader;

import java.io.File;
import java.io.IOException;

/** pptx deck loader for {@link OfficeDocEngine}. Package-private contract. */
final class PptxLoader {

    private PptxLoader() {}

    /** Parse {@code book} and append one unit per slide via {@code engine.addUnit}. */
    static void load(File book, OfficeDocEngine engine) throws Exception {
        throw new IOException("PPTX preview not implemented yet");
    }
}
