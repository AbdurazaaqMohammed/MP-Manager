package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** Exposes the internal AAPT2 builder path helpers through a domain contract. */
public interface ApkOptBuildHelperPort {
    File resolveResDir(File folder, String resDirName);

    File assetsDir(File folder);

    Integer parseFrameworkApi(String fileName);

    List<File> frameworkCandidates(int preferredApi) throws IOException;
}
