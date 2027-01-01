package io.github.abdurazaaqmohammed.domain.reader.epub;

import java.io.File;

/** Factory port for opening EPUB books. */
public interface EpubBookPortFactory {
    EpubBookPort open(File epub, File cacheRoot) throws Exception;
}
