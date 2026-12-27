package io.github.abdurazaaqmohammed.domain.reader.epub;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/** Domain port over an opened EPUB book model; reuses the existing EpubBook engine. */
public interface EpubBookPort extends AutoCloseable {
    String title();

    List<String> chapters();

    File rootDir();

    InputStream openResource(String url) throws IOException;

    File resolveResource(String url);

    String resourceUrl(File file) throws IOException;

    int chapterIndex(File file);

    File prepareChapter(int index, String style) throws IOException;

    String describe();

    @Override
    void close();
}
