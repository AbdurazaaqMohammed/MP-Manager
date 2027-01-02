package io.github.abdu.re.dex;

import io.github.abdu.re.api.DexControlFlowCleaner;

import io.github.abdu.re.api.DexControlFlowApi;

/** Default control-flow port backed by {@link DexControlFlowCleaner}. */
public final class DexControlFlowApiImpl implements DexControlFlowApi {

    @Override
    public String cleanSmaliControlFlow(String smali) {
        return DexControlFlowCleaner.cleanSmaliControlFlow(smali);
    }
}
