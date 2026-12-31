package io.github.abdurazaaqmohammed.domain.files;

/**
 * Extracted from feature/files/AxmlBulkReplaceEngine.java:66-68 (card AXML-1).
 * The components mode, find, replacement, regex and matchCase are unchanged.
 */
public record AxmlReplaceOptions(AxmlReplaceMode mode, String find, String replacement,
        boolean regex, boolean matchCase) {
}