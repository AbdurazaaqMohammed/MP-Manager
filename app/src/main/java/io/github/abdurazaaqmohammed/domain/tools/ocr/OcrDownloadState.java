package io.github.abdurazaaqmohammed.domain.tools.ocr;

/** Snapshot of the shared OCR model download state. */
public record OcrDownloadState(String language, boolean running, long bytes, long total, String error) {
}
