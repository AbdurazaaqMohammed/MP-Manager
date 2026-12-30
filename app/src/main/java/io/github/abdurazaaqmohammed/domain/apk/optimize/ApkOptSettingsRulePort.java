package io.github.abdurazaaqmohammed.domain.apk.optimize;

/** Exposes files-to-delete rule parsing through a domain contract. */
public interface ApkOptSettingsRulePort {
    String regexRuleBody(String entry);
}
