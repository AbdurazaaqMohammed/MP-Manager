package io.github.abdurazaaqmohammed.domain.editor.text;

import java.io.File;
import java.io.IOException;

public final class PagedDocumentFactoryImpl implements PagedDocumentFactory {

    @Override
    public PagedDocument create(File source, File sessionDir, int pageChars) throws IOException {
        return PagedTextFile.create(source, sessionDir, pageChars);
    }

    @Override
    public PagedDocument openIfFresh(File source, File sessionDir) {
        return PagedTextFile.openIfFresh(source, sessionDir);
    }

    @Override
    public File newSessionDir(File cacheRoot, File source) {
        return PagedTextFile.newSessionDir(cacheRoot, source);
    }

    @Override
    public void deleteRecursively(File file) {
        PagedTextFile.deleteRecursively(file);
    }
}
