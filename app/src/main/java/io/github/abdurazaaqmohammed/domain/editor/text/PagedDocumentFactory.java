package io.github.abdurazaaqmohammed.domain.editor.text;

import java.io.File;
import java.io.IOException;

public interface PagedDocumentFactory {

    PagedDocument create(File source, File sessionDir, int pageChars) throws IOException;

    PagedDocument openIfFresh(File source, File sessionDir);

    File newSessionDir(File cacheRoot, File source);

    void deleteRecursively(File file);
}
