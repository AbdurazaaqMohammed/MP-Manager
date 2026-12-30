package io.github.abdurazaaqmohammed.re.impl;

import android.content.Context;

import io.github.abdurazaaqmohammed.re.api.TranslationExportService;
import io.github.abdurazaaqmohammed.re.translation.TranslationExporter;

import java.io.File;
import java.util.List;

/** Adapter over the string extraction engine. */
public final class TranslationExportServiceImpl implements TranslationExportService {

    @Override
    public ExportResult exportStrings(Context context, File apkFile, String format,
            File outputDir) {
        return TranslationExporter.exportStrings(context, apkFile, format, outputDir);
    }

    @Override
    public List<StringEntry> extractStringsFromApk(Context context, File apkFile)
            throws Exception {
        return TranslationExporter.extractStringsFromApk(context, apkFile);
    }
}
