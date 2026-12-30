package io.github.abdurazaaqmohammed.re.impl;

import io.github.abdurazaaqmohammed.re.api.DexResourceResolveApi;
import io.github.abdurazaaqmohammed.re.dex.DexResourceIdResolver;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Delegates the dex editor resource-id port to the resolver engine. */
public class DexResourceResolveApiImpl implements DexResourceResolveApi {

    @Override
    public File findCandidateArscOrApk(List<String> dexPaths, String explicitApk) {
        return DexResourceIdResolver.findCandidateArscOrApk(dexPaths, explicitApk);
    }

    @Override
    public Set<Integer> extractUniqueResourceIds(String smaliText) {
        return DexResourceIdResolver.extractUniqueResourceIds(smaliText);
    }

    @Override
    public Map<Integer, String> loadResourceMapFromFile(File apkOrArsc) throws IOException {
        return DexResourceIdResolver.loadResourceMapFromFile(apkOrArsc);
    }

    @Override
    public Report annotateSmaliResourceIdsWithReport(String smaliText,
            Map<Integer, String> resourceMap) {
        DexResourceIdResolver.AnnotationResult result =
                DexResourceIdResolver.annotateSmaliResourceIdsWithReport(smaliText, resourceMap);
        return new Report(result.text, result.resolvedIds);
    }
}
