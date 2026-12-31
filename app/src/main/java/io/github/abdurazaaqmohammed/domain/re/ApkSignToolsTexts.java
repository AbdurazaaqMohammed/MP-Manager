package io.github.abdurazaaqmohammed.domain.re;

/**
 * Display text for the signature tools. The composition root resolves the
 * values from the app string resources; the re layer never reads resources.
 * Format fields keep the raw pattern; use sites apply String.format.
 */
public record ApkSignToolsTexts(String signingCard, String signing, String signed,
                                String opCancelled, String cancelled, String signature,
                                String loading, String signatureRemoved,
                                String failedToRemoveSignature, String signatureHealth,
                                String reSign, String fixAlignment,
                                String sigAlignedResignRequired) {
}
