package io.github.abdurazaaqmohammed.domain.apk.extract;

/** Verification state of an APK signature. */
public enum SignatureVerifyStatus {
    VERIFIED,
    INVALID,
    NOT_SIGNED,
    UNKNOWN
}
