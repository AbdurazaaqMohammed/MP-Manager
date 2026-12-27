package io.github.abdurazaaqmohammed.domain.editor.arsc;

/** Read-only domain view of an ARSC config operation result. */
public interface ArscConfigOpResult {

    ArscConfigOpStatus status();

    String targetLabel();

    String errorDetail();

    int entryCount();
}
