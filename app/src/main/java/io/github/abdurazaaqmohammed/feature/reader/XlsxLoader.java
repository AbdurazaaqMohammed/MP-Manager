package io.github.abdurazaaqmohammed.feature.reader;

import java.io.File;
import java.io.IOException;

/** xlsx workbook loader for {@link OfficeDocEngine}. Package-private contract. */
final class XlsxLoader {

    private XlsxLoader() {}

    /** Parse {@code book} and append one unit per sheet via {@code engine.addUnit}. */
    static void load(File book, OfficeDocEngine engine) throws Exception {
        throw new IOException("XLSX preview not implemented yet");
    }
}
