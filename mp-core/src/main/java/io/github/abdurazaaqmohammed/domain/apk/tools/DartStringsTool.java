package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import java.util.List;

/** Extraction, filtering, and export of Dart/Flutter strings from libraries and APKs. */
public interface DartStringsTool {

    List<DartStringEntry> extractFromLibrary(File libFile, int minLength) throws IOException;

    List<DartStringEntry> extractFromApk(File apkFile, int minLength) throws IOException;

    List<DartStringEntry> extractFromLibrary(File libFile, int minLength,
                                             TransferControl control,
                                             OperationProgress progress) throws IOException;

    List<DartStringEntry> extractFromApk(File apkFile, int minLength,
                                         TransferControl control,
                                         OperationProgress progress) throws IOException;

    void exportToFile(List<DartStringEntry> items, File outputFile) throws IOException;

    List<DartStringEntry> filterByQuery(List<DartStringEntry> items, String query);
}
