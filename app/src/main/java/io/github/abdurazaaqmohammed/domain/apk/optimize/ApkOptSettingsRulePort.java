package io.github.abdurazaaqmohammed.domain.apk.optimize;

import io.github.abdurazaaqmohammed.feature.apk.ApkOptEngineBridge;

/** Exposes files-to-delete rule parsing through a domain contract. */
public interface ApkOptSettingsRulePort {
    String regexRuleBody(String entry);

    /** Returns the default engine-backed implementation. */
    static ApkOptSettingsRulePort defaultInstance() {
        return new ApkOptEngineBridge();
    }
}
