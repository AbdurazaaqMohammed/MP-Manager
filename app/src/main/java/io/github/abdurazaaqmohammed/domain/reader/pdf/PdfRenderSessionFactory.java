package io.github.abdurazaaqmohammed.domain.reader.pdf;

import java.io.File;
import java.io.IOException;

/** Factory for opening framework-backed PDF render sessions. */
public interface PdfRenderSessionFactory {
    PdfRenderSession open(File pdf) throws IOException;
}
