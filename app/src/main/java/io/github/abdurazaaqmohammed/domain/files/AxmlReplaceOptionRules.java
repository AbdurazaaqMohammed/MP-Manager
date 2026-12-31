package io.github.abdurazaaqmohammed.domain.files;

import io.github.abdurazaaqmohammed.util.io.BatchTextReplaceEngine;

/**
 * Replace-option validation extracted from
 * feature/files/AxmlBulkReplaceEngine.java:319-340 (card AXML-1).
 */
public final class AxmlReplaceOptionRules {

    private AxmlReplaceOptionRules() {
    }

    /**
     * Validates the pattern (and, for TEXT, the regex replacement) before any
     * scan or apply, reusing {@link BatchTextReplaceEngine}'s validator so an
     * invalid pattern or a group reference {@code Matcher.replaceAll} would
     * reject fails up front instead of mid-apply. STRING mode replaces whole
     * values literally, so only its pattern is compiled here.
     * Extracted from feature/files/AxmlBulkReplaceEngine.java:319-340.
     */
    public static void validateOptions(AxmlReplaceOptions options) {
        if (options == null || options.mode() == null || options.find() == null
                || options.replacement() == null) {
            throw new IllegalArgumentException("Missing replace options");
        }
        if (!options.regex()) return;
        if (options.mode() == AxmlReplaceMode.TEXT) {
            BatchTextReplaceEngine.validateReplacement(options.find(), options.replacement(),
                    true, options.matchCase());
        } else if (options.mode() == AxmlReplaceMode.STRING) {
            BatchTextReplaceEngine.buildPattern(options.find(), true, options.matchCase());
        }
        // RES_ID / COLOR ignore the pattern entirely (the dialog hides the
        // regex toggle for them), matching AxmlStringPoolPatcher.
    }
}