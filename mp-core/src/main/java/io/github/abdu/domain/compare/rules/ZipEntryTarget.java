package io.github.abdu.domain.compare.rules;

/** Routing target for a tapped archive entry. */
public enum ZipEntryTarget {
    NESTED_ARCHIVE,
    ARSC,
    DEX,
    AXML,
    TEXT,
    BINARY_HEX,
    SNIFF
}
