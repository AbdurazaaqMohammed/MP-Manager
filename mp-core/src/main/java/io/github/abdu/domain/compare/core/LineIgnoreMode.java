package io.github.abdu.domain.compare.core;

/** How whitespace and case are treated while matching lines. */
public enum LineIgnoreMode {
    NONE,
    TRIM,
    WHITESPACE,
    WHITESPACE_EMPTY
}
