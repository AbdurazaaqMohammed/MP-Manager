package io.github.abdu.domain.editor;

public interface EditorSessionFactory {
    EditorSession create(DocumentId id, String initialText);
}
