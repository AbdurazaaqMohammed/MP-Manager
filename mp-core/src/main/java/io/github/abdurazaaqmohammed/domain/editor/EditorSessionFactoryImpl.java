package io.github.abdurazaaqmohammed.domain.editor;

public final class EditorSessionFactoryImpl implements EditorSessionFactory {

    @Override
    public EditorSession create(DocumentId id, String initialText) {
        return new EditorSessionImpl(new EditorDocumentImpl(id, initialText != null ? initialText : ""));
    }
}
