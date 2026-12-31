package io.github.abdurazaaqmohammed.domain.privacy;

import java.io.Serializable;

/**
 * Sanitization modes defining the aggressiveness and risk profile
 * for the privacy bytecode engine.
 */
public enum SanitizationMode implements Serializable {
    STANDARD("Standard Mode"),
    AGGRESSIVE("Aggressive Mode");

    public final String title;

    SanitizationMode(String title) {
        this.title = title;
    }

    public String getTitle() {
        return title;
    }
}