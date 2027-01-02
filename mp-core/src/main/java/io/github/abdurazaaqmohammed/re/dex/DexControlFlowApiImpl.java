package io.github.abdurazaaqmohammed.re.dex;

import io.github.abdurazaaqmohammed.re.api.DexControlFlowCleaner;

import io.github.abdurazaaqmohammed.re.api.DexControlFlowApi;

/** Default control-flow port backed by {@link DexControlFlowCleaner}. */
public final class DexControlFlowApiImpl implements DexControlFlowApi {

    @Override
    public String cleanSmaliControlFlow(String smali) {
        return DexControlFlowCleaner.cleanSmaliControlFlow(smali);
    }
}
