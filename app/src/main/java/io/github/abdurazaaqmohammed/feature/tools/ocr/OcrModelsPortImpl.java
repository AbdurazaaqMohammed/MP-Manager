package io.github.abdurazaaqmohammed.feature.tools.ocr;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.github.abdurazaaqmohammed.domain.tools.ocr.OcrArtifact;
import io.github.abdurazaaqmohammed.domain.tools.ocr.OcrDownloadListener;
import io.github.abdurazaaqmohammed.domain.tools.ocr.OcrDownloadState;
import io.github.abdurazaaqmohammed.domain.tools.ocr.OcrLanguage;
import io.github.abdurazaaqmohammed.domain.tools.ocr.OcrModelsPort;
import io.github.abdurazaaqmohammed.feature.system.ocr.OcrModelDownloads;
import io.github.abdurazaaqmohammed.feature.system.ocr.OcrModels;
import io.github.abdurazaaqmohammed.plugins.packs.PackManager;

/** OCR model catalog, preference selection, and download status adapter. */
public final class OcrModelsPortImpl implements OcrModelsPort {
    private static final String OCR_PACK_ID = "ocr";

    private final Context appContext;
    private final Map<OcrDownloadListener, OcrModelDownloads.Listener> bridges =
            new ConcurrentHashMap<>();

    public OcrModelsPortImpl(android.content.Context context) {
        Context app = context.getApplicationContext();
        this.appContext = app != null ? app : context;
    }

    private static OcrArtifact toDomainArtifact(OcrModels.Artifact artifact) {
        if (artifact == null) return null;
        return new OcrArtifact(artifact.filename(), artifact.url(), artifact.sha256());
    }

    private static OcrModels.Artifact toModelArtifact(OcrArtifact artifact) {
        return new OcrModels.Artifact(artifact.filename(), artifact.url(), artifact.sha256());
    }

    private static OcrLanguage toDomainLanguage(OcrModels.Language language) {
        if (language == null) return null;
        return new OcrLanguage(language.id(), OcrModels.labelOf(language), toDomainArtifact(language.model()));
    }

    private static OcrDownloadState toDomainState(OcrModelDownloads.State state) {
        if (state == null) return new OcrDownloadState("", false, 0L, 0L, null);
        return new OcrDownloadState(state.language(), state.running(), state.bytes(), state.total(), state.error());
    }

    @Override
    public OcrArtifact detector() {
        return toDomainArtifact(OcrModels.DETECTOR);
    }

    @Override
    public List<OcrLanguage> languages() {
        List<OcrLanguage> out = new ArrayList<>();
        for (OcrModels.Language language : OcrModels.LANGUAGES) {
            OcrLanguage mapped = toDomainLanguage(language);
            if (mapped != null) out.add(mapped);
        }
        return Collections.unmodifiableList(out);
    }

    @Override
    public OcrLanguage findLanguage(String id) {
        return toDomainLanguage(OcrModels.find(id));
    }

    @Override
    public OcrLanguage selectedLanguage() {
        return toDomainLanguage(OcrModels.selected(appContext));
    }

    @Override
    public void selectLanguage(String languageId) {
        OcrModels.select(appContext, OcrModels.find(languageId));
    }

    @Override
    public File modelFile(OcrArtifact artifact) {
        if (artifact == null) return null;
        return OcrModels.file(appContext, toModelArtifact(artifact));
    }

    @Override
    public boolean isModelReady(String languageId) {
        return OcrModels.ready(appContext, OcrModels.find(languageId));
    }

    @Override
    public boolean isRuntimePackInstalled() {
        return PackManager.isInstalled(appContext, OCR_PACK_ID);
    }

    @Override
    public OcrDownloadState downloadState() {
        return toDomainState(OcrModelDownloads.state());
    }

    @Override
    public void downloadModel(String languageId) {
        OcrModelDownloads.download(appContext, OcrModels.find(languageId));
    }

    @Override
    public void cancelDownload() {
        OcrModelDownloads.cancel();
    }

    @Override
    public void observeDownloads(OcrDownloadListener listener) {
        if (listener == null) return;
        OcrModelDownloads.Listener bridge = new OcrModelDownloads.Listener() {
            @Override
            public void changed(OcrModelDownloads.State state) {
                listener.changed(toDomainState(state));
            }
        };
        OcrModelDownloads.Listener previous = bridges.put(listener, bridge);
        if (previous != null) OcrModelDownloads.removeObserver(previous);
        OcrModelDownloads.observe(bridge);
    }

    @Override
    public void removeDownloadObserver(OcrDownloadListener listener) {
        if (listener == null) return;
        OcrModelDownloads.Listener bridge = bridges.remove(listener);
        if (bridge != null) OcrModelDownloads.removeObserver(bridge);
    }

    @Override
    public boolean deleteModelFiles(String languageId) {
        try {
            File file = OcrModels.file(appContext, OcrModels.find(languageId).model());
            if (!file.exists()) return true;
            try {
                file.delete();
            } catch (Exception ignored) {
            }
            return !file.exists();
        } catch (Exception ignored) {
            return false;
        }
    }
}
