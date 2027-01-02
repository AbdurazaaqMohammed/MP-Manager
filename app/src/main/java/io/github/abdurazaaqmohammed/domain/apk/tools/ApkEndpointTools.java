package io.github.abdurazaaqmohammed.domain.apk.tools;

import io.github.abdurazaaqmohammed.domain.apk.endpoints.ApkEndpointEntry;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.ApkEndpointReport;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.EndpointCategory;
import io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** APK-wide DEX, ARSC, and Flutter endpoint extraction, filtering and report export. */
public interface ApkEndpointTools {

    ApkEndpointReport extract(File apkFile) throws IOException;

    ApkEndpointReport extract(File apkFile, TransferControl control,
                              OperationProgress progress) throws IOException;

    List<ApkEndpointEntry> filter(
            ApkEndpointReport report, String query, EndpointCategory category);

    void exportToFile(ApkEndpointReport report, File outputFile) throws IOException;
}
