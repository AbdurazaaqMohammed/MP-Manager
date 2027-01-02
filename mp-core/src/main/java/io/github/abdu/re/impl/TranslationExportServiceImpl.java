package io.github.abdu.re.impl;

import android.content.Context;

import io.github.abdu.re.api.TranslationExportService;
import io.github.abdu.re.translation.TranslationExporter;

import java.io.File;
import java.util.List;

/** Adapter over the string extraction engine. */
final class TranslationExportServiceImpl implements TranslationExportService {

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
