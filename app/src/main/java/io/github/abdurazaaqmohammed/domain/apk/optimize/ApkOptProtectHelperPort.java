package io.github.abdurazaaqmohammed.domain.apk.optimize;

import io.github.abdurazaaqmohammed.feature.apk.ApkOptEngineBridge;

/** Exposes pinned protection pack metadata through a domain contract. */
public interface ApkOptProtectHelperPort {
    ApkOptPackSpec dptPackSpec() throws Exception;

    /** Returns the default engine-backed implementation. */
    static ApkOptProtectHelperPort defaultInstance() {
        return new ApkOptEngineBridge();
    }
}
