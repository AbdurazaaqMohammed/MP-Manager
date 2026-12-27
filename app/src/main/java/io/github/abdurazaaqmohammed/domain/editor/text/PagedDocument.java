package io.github.abdurazaaqmohammed.domain.editor.text;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.function.BiConsumer;

import io.github.abdurazaaqmohammed.util.io.TransferControl;

public interface PagedDocument {

    int DEFAULT_PAGE_CHARS = PagedTextFile.DEFAULT_PAGE_CHARS;

    int pageCount();

    String readPage(int pageIndex) throws IOException;

    void writePage(int pageIndex, CharSequence text) throws IOException;

    void saveTo(File target) throws IOException;

    void deleteSession();

    List<PagedSearch.Match> search(String query, boolean matchCase, int maxResults,
                                   int overridePage, String overrideText,
                                   TransferControl control,
                                   BiConsumer<Integer, Integer> onPage) throws IOException;
}
