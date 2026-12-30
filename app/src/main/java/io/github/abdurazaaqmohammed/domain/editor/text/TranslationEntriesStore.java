package io.github.abdurazaaqmohammed.domain.editor.text;

import java.io.IOException;

/** Stores translation entry payloads. */
public interface TranslationEntriesStore {
    String readUri(String uri) throws IOException;
    void writeUri(String uri, String payload) throws IOException;
    void writeFile(String path, String payload) throws IOException;
    String displayName(String uri);
}
