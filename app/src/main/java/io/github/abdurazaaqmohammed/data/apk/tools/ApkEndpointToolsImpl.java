package io.github.abdurazaaqmohammed.data.apk.tools;

import io.github.abdurazaaqmohammed.domain.apk.endpoints.ApkEndpointEntry;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.ApkEndpointExtractor;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.ApkEndpointReport;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.EndpointCategory;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.EndpointEvidence;
import io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkEndpointTools;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Domain extractor adapter exposed through {@link ApkEndpointTools}. */
public final class ApkEndpointToolsImpl implements ApkEndpointTools {

    public ApkEndpointToolsImpl() {
    }

    public ApkEndpointToolsImpl(android.content.Context context) {
    }

    @Override
    public ApkEndpointReport extract(File apkFile) throws IOException {
        return ApkEndpointExtractor.extract(apkFile);
    }

    @Override
    public ApkEndpointReport extract(File apkFile, TransferControl control,
                                     OperationProgress progress) throws IOException {
        return ApkEndpointExtractor.extract(apkFile, control, progress);
    }

    @Override
    public List<ApkEndpointEntry> filter(
            ApkEndpointReport report, String query, EndpointCategory category) {
        if (report == null || report.entries().isEmpty()) return Collections.emptyList();
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<ApkEndpointEntry> out = new ArrayList<>();
        for (ApkEndpointEntry entry : report.entries()) {
            if (entry == null) continue;
            if (category != null && entry.category() != category) continue;
            if (!needle.isEmpty() && !matches(entry, needle)) continue;
            out.add(entry);
        }
        return Collections.unmodifiableList(out);
    }

    @Override
    public void exportToFile(ApkEndpointReport report, File outputFile) throws IOException {
        ApkEndpointExtractor.exportToFile(report, outputFile);
    }

    private static boolean matches(ApkEndpointEntry entry, String needle) {
        if (contains(entry.endpoint(), needle)
                || contains(entry.category().apiName(), needle)) {
            return true;
        }
        for (EndpointEvidence evidence : entry.evidence()) {
            if (contains(evidence.source(), needle)
                    || contains(evidence.className(), needle)
                    || contains(evidence.methodName(), needle)
                    || contains(evidence.display(), needle)) {
                return true;
            }
        }
        return false;
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }
}
