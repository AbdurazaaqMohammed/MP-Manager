package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** Native ABI lookup and pruning rules for APK native libraries. */
public interface ApkOptAbiRules {
    List<String> availableAbis(File apk) throws IOException;

    String extractAbi(String entryName);

    boolean shouldPruneAbi(String entryName, List<String> targetAbis);
}
