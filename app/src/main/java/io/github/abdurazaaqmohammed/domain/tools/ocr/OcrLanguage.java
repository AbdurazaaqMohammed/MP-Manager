package io.github.abdurazaaqmohammed.domain.tools.ocr;

/** One OCR recognition language option with its label resource id and model artifact. */
public record OcrLanguage(String id, int label, OcrArtifact model) {
}
