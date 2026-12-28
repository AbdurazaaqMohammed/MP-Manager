package io.github.abdurazaaqmohammed.domain.apk.extract;

/** Machine-readable scan finding codes; UI maps each code to localized text. */
public enum SecurityReasonCode {
    UNSIGNED,
    INVALID_SIGNATURE,
    UNVERIFIED_SIGNATURE,
    DIFFERENT_SIGNER,
    DEBUG_CERT,
    V1_ONLY,
    PACKER,
    HIGH_PERMISSIONS,
    MEDIUM_PERMISSIONS
}
