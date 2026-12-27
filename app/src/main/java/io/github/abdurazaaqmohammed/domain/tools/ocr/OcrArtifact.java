package io.github.abdurazaaqmohammed.domain.tools.ocr;

/** One downloadable OCR model file with its pinned release URL and SHA-256 digest. */
public record OcrArtifact(String filename, String url, String sha256) {
}
