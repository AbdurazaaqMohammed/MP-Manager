package io.github.abdurazaaqmohammed.domain.editor;

public interface EditorSessionFactory {
    EditorSession create(DocumentId id, String initialText);
}
