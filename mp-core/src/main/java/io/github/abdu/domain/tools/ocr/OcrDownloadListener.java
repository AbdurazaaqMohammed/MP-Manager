package io.github.abdu.domain.tools.ocr;

/** Observer for OCR model download state changes. */
public interface OcrDownloadListener {
    void changed(OcrDownloadState state);
}
