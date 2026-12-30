package io.github.abdurazaaqmohammed.domain.apk.optimize;

import com.reandroid.apk.ApkBundle;

import net.lingala.zip4j.model.enums.CompressionLevel;

import java.io.File;
import java.io.IOException;

/** Compression and bundle merge entries exposed by the owning merge engine. */
public interface ApkMergeEnginePort {
    String compressionLevelKey();

    String preferredCompressionLevelName();

    CompressionLevel preferredCompressionLevel();

    int toDeflaterLevel(CompressionLevel level);

    int preferredDeflaterLevel();

    void applyPreferredCompression(ApkBundle bundle);

    File mergeBundle(ApkBundle bundle) throws IOException;
}
