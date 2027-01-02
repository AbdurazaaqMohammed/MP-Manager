package io.github.abdu.feature.reader.epub;

import io.github.abdu.domain.reader.epub.EpubBookPort;
import io.github.abdu.domain.reader.epub.EpubBookPortFactory;
import io.github.abdu.feature.epub.EpubBook;

import java.io.File;

/** Opens EPUB books via the existing EpubBook engine (which implements EpubBookPort directly). */
public final class EpubBookPortFactoryImpl implements EpubBookPortFactory {
    @Override
    public EpubBookPort open(File epub, File cacheRoot) throws Exception {
        return EpubBook.open(epub, cacheRoot);
    }
}
