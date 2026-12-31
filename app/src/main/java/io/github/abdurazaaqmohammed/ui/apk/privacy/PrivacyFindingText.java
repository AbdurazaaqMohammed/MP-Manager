package io.github.abdurazaaqmohammed.ui.apk.privacy;

import io.github.abdurazaaqmohammed.domain.privacy.DetectedThreat;

/**
 * Thin delegate to the domain renderer for typed privacy findings.
 */
public final class PrivacyFindingText {

    private PrivacyFindingText() {}

    /**
     * Returns the rendered description. Legacy threats keep their stored prose.
     */
    public static String description(DetectedThreat t) {
        return io.github.abdurazaaqmohammed.domain.privacy.PrivacyFindingText.describe(t);
    }
}