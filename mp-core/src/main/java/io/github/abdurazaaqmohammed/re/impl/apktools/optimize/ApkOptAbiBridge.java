package io.github.abdurazaaqmohammed.re.impl.apktools.optimize;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAbiRules;
import io.github.abdurazaaqmohammed.re.apk.deepopt.AbiFilter;

/** Bridges native ABI filter rules to the RE deep-opt ABI helper. */
public final class ApkOptAbiBridge implements ApkOptAbiRules {
    public ApkOptAbiBridge() {
    }

    @Override
    public List<String> availableAbis(File apk) throws IOException {
        return new ArrayList<>(AbiFilter.getAvailableAbis(apk));
    }

    @Override
    public String extractAbi(String entryName) {
        return AbiFilter.extractAbi(entryName);
    }

    @Override
    public boolean shouldPruneAbi(String entryName, List<String> targetAbis) {
        return AbiFilter.shouldPruneAbi(entryName,
                targetAbis == null ? null : new HashSet<>(targetAbis));
    }
}
