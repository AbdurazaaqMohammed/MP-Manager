package io.github.abdurazaaqmohammed.domain.re;

/**
 * Display text for the signing key dialogs and feedback. The composition root
 * resolves the values from the app string resources; the re layer never reads
 * resources. Format fields keep the raw pattern; use sites apply String.format.
 */
public record SignToolsTexts(String defaultKeyFailed, String keyFileMissing,
                              String enterPassword, String rememberPassword,
                              String noPasswordEntered, String invalidPassword,
                              String authError, String authFailed,
                              String authSign, String authSignMsg) {
}
