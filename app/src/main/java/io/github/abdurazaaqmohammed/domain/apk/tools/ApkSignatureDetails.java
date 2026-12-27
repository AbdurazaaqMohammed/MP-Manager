package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Verified APK signature summary and primary certificate fingerprints.
 */
public record ApkSignatureDetails(
        String statusLabel,
        String schemes,
        boolean verified,
        List<String> errors,
        String certSha256,
        String certSha1,
        String certMd5,
        boolean hasSigningMaterial) {
    public ApkSignatureDetails {
        statusLabel = statusLabel == null ? "" : statusLabel;
        schemes = schemes == null ? "" : schemes;
        errors = errors == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(errors));
        certSha256 = certSha256 == null ? "" : certSha256;
        certSha1 = certSha1 == null ? "" : certSha1;
        certMd5 = certMd5 == null ? "" : certMd5;
    }

}
