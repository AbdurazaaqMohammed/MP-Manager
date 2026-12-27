package io.github.abdurazaaqmohammed.data.reader.epub;

import io.github.abdurazaaqmohammed.domain.reader.epub.EpubBookPort;
import io.github.abdurazaaqmohammed.domain.reader.epub.EpubBookPortFactory;
import io.github.abdurazaaqmohammed.feature.epub.EpubBook;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/** Delegates EPUB book operations to the existing EpubBook model/engine. */
public final class EpubBookPortFactoryImpl implements EpubBookPortFactory {
    @Override
    public EpubBookPort open(File epub, File cacheRoot) throws Exception {
        return new Adapter(EpubBook.open(epub, cacheRoot));
    }

    private static final class Adapter implements EpubBookPort {
        private final EpubBook book;

        Adapter(EpubBook book) {
            this.book = book;
        }

        @Override
        public String title() {
            return book.title;
        }

        @Override
        public List<String> chapters() {
            return book.chapters;
        }

        @Override
        public File rootDir() {
            return book.rootDir;
        }

        @Override
        public InputStream openResource(String url) throws IOException {
            return book.openResource(url);
        }

        @Override
        public File resolveResource(String url) {
            return book.resolveResource(url);
        }

        @Override
        public String resourceUrl(File file) throws IOException {
            return book.resourceUrl(file);
        }

        @Override
        public int chapterIndex(File file) {
            return book.chapterIndex(file);
        }

        @Override
        public File prepareChapter(int index, String style) throws IOException {
            return book.prepareChapter(index, style);
        }

        @Override
        public String describe() {
            return book.describe();
        }

        @Override
        public void close() {
            book.close();
        }
    }
}
