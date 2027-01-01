package io.github.abdurazaaqmohammed.feature.reader.epub;

import io.github.abdurazaaqmohammed.domain.reader.epub.EpubBookPort;
import io.github.abdurazaaqmohammed.domain.reader.epub.EpubBookPortFactory;
import io.github.abdurazaaqmohammed.feature.epub.EpubBook;

import java.io.File;

/** Opens EPUB books via the existing EpubBook engine (which implements EpubBookPort directly). */
public final class EpubBookPortFactoryImpl implements EpubBookPortFactory {
    @Override
    public EpubBookPort open(File epub, File cacheRoot) throws Exception {
        return EpubBook.open(epub, cacheRoot);
    }
}
