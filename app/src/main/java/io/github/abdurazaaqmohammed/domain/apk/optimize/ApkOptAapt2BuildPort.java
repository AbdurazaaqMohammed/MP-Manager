package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** Full AAPT2 build of a decompiled folder containing text AndroidManifest.xml. */
public interface ApkOptAapt2BuildPort {
    File buildApk(File folder, File outputFile, String resDirName, ApkOptLogCallback logger,
                  ApkOptTaskControl control) throws Exception;

    File resolveResDir(File folder, String resDirName);

    File assetsDir(File folder);

    Integer parseFrameworkApi(String fileName);

    /** Link framework candidates; preferredApi &lt;= 0 falls back to the default preferred API. */
    List<File> frameworkCandidates(int preferredApi) throws IOException;
}
