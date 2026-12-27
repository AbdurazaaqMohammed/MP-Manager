package io.github.abdurazaaqmohammed.domain.tools.ocr;

import java.io.File;
import java.util.List;

/** OCR model catalog, selection, storage readiness, and download status port. */
public interface OcrModelsPort {
    OcrArtifact detector();

    List<OcrLanguage> languages();

    /** Finds the language for {@code id}, falling back to the default language when unknown. */
    OcrLanguage findLanguage(String id);

    OcrLanguage selectedLanguage();

    void selectLanguage(String languageId);

    /** File location of the given model artifact inside no-backup storage. */
    File modelFile(OcrArtifact artifact);

    boolean isModelReady(String languageId);

    /** True when the optional OCR inference runtime pack is installed. */
    boolean isRuntimePackInstalled();

    OcrDownloadState downloadState();

    /** Starts downloading the detector and recognition model for {@code languageId}. */
    void downloadModel(String languageId);

    void cancelDownload();

    void observeDownloads(OcrDownloadListener listener);

    void removeDownloadObserver(OcrDownloadListener listener);

    /** Deletes the recognition model file for {@code languageId}; returns true when absent afterwards. */
    boolean deleteModelFiles(String languageId);
}
