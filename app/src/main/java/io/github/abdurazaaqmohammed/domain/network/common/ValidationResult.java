package io.github.abdurazaaqmohammed.domain.network.common;

/**
 * Result of validating or applying a network settings form.
 * When invalid, {@code errorField} identifies the form field and
 * {@code message} holds localized, display-ready error text.
 */
public record ValidationResult(boolean valid, String errorField, String message) {

    public static ValidationResult ok() {
        return new ValidationResult(true, null, null);
    }

    public static ValidationResult error(String errorField, String message) {
        return new ValidationResult(false, errorField, message);
    }
}
