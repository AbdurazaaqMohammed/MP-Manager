package io.github.abdurazaaqmohammed.domain.settings;

/**
 * Interface for enum options that have a human-readable display label.
 *
 * <p>Used with {@link SettingsOptionsRules#indexOfValue(Enum[], String, int)}
 * to find an enum constant by its display label in a type-safe way.
 */
public interface LabeledOption {
    /** Returns the display label used for matching in {@code indexOfValue}. */
    String displayLabel();
}
