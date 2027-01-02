package io.github.abdu.domain.reader.pack;

import java.io.File;

/**
 * On-disk cache of extracted per-page PDF texts for one book file.
 */
public interface TextCacheRepository {

    File cacheFile(File pdf);

    String[] loadPdfTexts(File pdf);

    void savePdfTexts(File pdf, String[] texts);
}
